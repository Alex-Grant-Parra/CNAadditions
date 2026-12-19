package com.cnaadditions.reactor.control;

import com.cnaadditions.Registration;
import com.cnaadditions.radiation.Fallout;
import com.cnaadditions.reactor.physics.Params;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * What a steam or hydrogen explosion does to the world. Inside a containment rated high enough it wrecks the interior
 * and the shell holds, so debris and contamination stay inside. Otherwise it blasts the site, throws radioactive
 * graphite and fuel debris around, and spreads fallout over a radius that grows with its energy. World damage,
 * debris and fallout each have a server config switch.
 */
public final class ReactorAccident {
    private ReactorAccident() {}

    /** What an explosion did: held by containment, breached it, or went off in the open; its radius; blocks queued. */
    public record Outcome(String kind, double radius, int blocks) {}

    /**
     * A steam explosion of the core: energy in reference full-power seconds ({@link #worldEnergy}). The blocks go over the next ticks ({@link Blast});
     * the core's debris lands once the crater is finished.
     */
    public static Outcome steamExplosion(ServerLevel level, List<BlockPos> fuel, List<BlockPos> graphite, Containment c, double energy, Params p) {
        Vec3 centre = centre(fuel);
        double radius = radius(energy, p);
        boolean held = c.contained && energy <= c.rating;
        Runnable debris = () -> {
            if (!p.explosionDebris) return;
            // The core itself: what is left of the channels is fuel debris, the stack graphite debris.
            for (BlockPos pos : fuel) level.setBlockAndUpdate(pos, Registration.FUEL_DEBRIS.get().defaultBlockState());
            for (BlockPos pos : graphite) if (level.random.nextFloat() < 0.5f) level.setBlockAndUpdate(pos, Registration.RADIOACTIVE_GRAPHITE_DEBRIS.get().defaultBlockState());
            if (!held) throwDebris(level, centre, radius, energy);
        };
        int queued;
        if (held) {
            queued = wreckInterior(level, c, centre, radius, p, debris);
        } else {
            queued = Blast.detonate(level, centre, (float) radius, breaks(p), debris);
            if (c.contained && c.weakest != null) queued += Blast.detonate(level, Vec3.atCenterOf(c.weakest), (float) Math.max(2, radius / 2), breaks(p), null);
        }
        if (!held && p.explosionFallout) falloutAround(level, BlockPos.containing(centre), energy, p);
        return new Outcome(held ? "held" : c.contained ? "breached" : "open", radius, queued);
    }

    /** A hydrogen burn: energy in full-power seconds. */
    public static Outcome hydrogenBurn(ServerLevel level, Vec3 centre, Containment c, double energy, Params p) {
        double radius = radius(energy, p);
        if (c.contained && energy <= c.rating) return new Outcome("held", radius, wreckInterior(level, c, centre, radius, p, null));
        BlockPos at = c.weakest != null ? c.weakest : BlockPos.containing(centre);
        int queued = Blast.detonate(level, Vec3.atCenterOf(at), (float) radius, breaks(p), null);
        if (p.explosionFallout) falloutAround(level, at, energy / 4, p);
        return new Outcome(c.contained ? "breached" : "open", radius, queued);
    }

    /**
     * Something under pressure bursts: a physical blast of steam, with no fuel in it. Blocks in {@code keep} (the fuel channels
     * and what controls them) stand. Fallout only when the water was contaminated by failed fuel.
     */
    public static Outcome pressureBurst(ServerLevel level, Vec3 at, Collection<BlockPos> keep, Containment c, double radius, boolean contaminated, Params p) {
        // The energy a steam explosion of the same radius has, to compare with a containment's rating.
        double energy = Math.pow(radius / Math.max(1e-6, p.blastPerRootEnergy), 2);
        boolean held = c.contained && energy <= c.rating;
        Predicate<BlockPos> breaks = pos -> !keep.contains(pos) && (!held || c.interior.contains(pos));
        int queued = Blast.detonate(level, at, (float) radius, p.explosionDamage ? breaks : null, null);
        if (contaminated && !held && p.explosionFallout) release(level, BlockPos.containing(at), energy / 4, p);
        return new Outcome(held ? "held" : c.contained ? "breached" : "open", radius, queued);
    }

    /** Contamination let out around a place, as fallout of an explosion of the given energy. */
    public static void release(ServerLevel level, BlockPos at, double energy, Params p) {
        falloutAround(level, at, energy, p);
    }

    /**
     * A core's explosion energy, in its own full-power seconds, as the energy the world sees: in full-power seconds of
     * a reference core of {@link Params#explosionReferenceChannels} fuelled channels. A core four times the size
     * releases four times the energy, for twice the blast radius.
     */
    public static double worldEnergy(double coreEnergy, int fuelledChannels, Params p) {
        return coreEnergy * fuelledChannels / Math.max(1, p.explosionReferenceChannels);
    }

    /** Blast radius for an energy in reference full-power seconds. */
    public static double radius(double energy, Params p) {
        return Math.min(p.blastMax, Math.max(2, p.blastPerRootEnergy * Math.sqrt(Math.max(0, energy))));
    }

    private static Predicate<BlockPos> breaks(Params p) {
        return p.explosionDamage ? pos -> true : null;
    }

    private static Vec3 centre(List<BlockPos> blocks) {
        double x = 0, y = 0, z = 0;
        for (BlockPos b : blocks) {
            x += b.getX() + 0.5;
            y += b.getY() + 0.5;
            z += b.getZ() + 0.5;
        }
        int n = Math.max(1, blocks.size());
        return new Vec3(x / n, y / n, z / n);
    }

    /** Hurts everything near the centre and breaks most of the interior the blast reaches; the shell is untouched. */
    private static int wreckInterior(ServerLevel level, Containment c, Vec3 centre, double radius, Params p, Runnable after) {
        RandomSource random = level.random;
        Predicate<BlockPos> inside = pos -> c.interior.contains(pos) && random.nextFloat() < 0.6f;
        return Blast.detonate(level, centre, (float) radius, p.explosionDamage ? inside : null, after);
    }

    /** Debris thrown out of the core onto the ground around it: three graphite blocks to one of fuel. */
    private static void throwDebris(ServerLevel level, Vec3 centre, double radius, double energy) {
        RandomSource random = level.random;
        int count = (int) Math.min(48, 4 * Math.sqrt(energy));
        double reach = radius * 2 + 4;
        for (int i = 0; i < count; i++) {
            double angle = random.nextDouble() * Math.PI * 2, dist = radius * 0.5 + random.nextDouble() * reach;
            int x = (int) Math.floor(centre.x + Math.cos(angle) * dist), z = (int) Math.floor(centre.z + Math.sin(angle) * dist);
            if (!level.hasChunk(x >> 4, z >> 4)) continue;
            BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
            if (!level.getBlockState(top).canBeReplaced()) continue;
            Block debris = random.nextInt(4) == 0 ? Registration.FUEL_DEBRIS.get() : Registration.RADIOACTIVE_GRAPHITE_DEBRIS.get();
            level.setBlockAndUpdate(top, debris.defaultBlockState());
        }
        if (level.getBlockState(BlockPos.containing(centre)).isAir()) level.setBlockAndUpdate(BlockPos.containing(centre), Blocks.FIRE.defaultBlockState());
    }

    private static void falloutAround(ServerLevel level, BlockPos at, double energy, Params p) {
        double peak = Math.min(p.falloutMax, p.falloutPerRootEnergy * Math.sqrt(Math.max(0, energy)));
        int radius = (int) Math.clamp(Math.round(1 + Math.sqrt(Math.max(0, energy)) / 3), 1, 12);
        if (peak > 0) Fallout.get(level).deposit(level, at, peak, radius);
    }
}
