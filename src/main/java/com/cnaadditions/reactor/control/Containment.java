package com.cnaadditions.reactor.control;

import com.cnaadditions.Registration;
import com.cnaadditions.reactor.physics.Params;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A containment building, recognised from the build: the space around the reactor controller, flooded through every
 * block that is not shell, must close within the size limit. Shell blocks are concrete, steel blocks and Depleted
 * Uranium Blocks; Create fluid pipes, shafts and closed iron doors in the shell are sealed penetrations. The pressure
 * rating is the weakest point of the shell: the material and thickness where the interior meets it, counted up to
 * {@link Params#containmentMaxThickness} blocks deep. A penetration holds as well as the wall around it.
 */
public final class Containment {
    public static final TagKey<Block> CONCRETE = BlockTags.create(ResourceLocation.fromNamespaceAndPath("c", "concretes"));
    public static final TagKey<Block> STEEL = BlockTags.create(ResourceLocation.fromNamespaceAndPath("c", "storage_blocks/steel"));
    /** True when the interior closed within the size limit. */
    public final boolean contained;
    /** Interior blocks (empty when not contained). */
    public final Set<BlockPos> interior;
    /** Full-power seconds of explosion the shell holds at its weakest point; 0 when not contained. */
    public final double rating;
    /** Where the shell is weakest, or null. */
    @Nullable
    public final BlockPos weakest;
    /** Hydrogen Recombiners inside. */
    public final int recombiners;

    private Containment(boolean contained, Set<BlockPos> interior, double rating, @Nullable BlockPos weakest, int recombiners) {
        this.contained = contained;
        this.interior = interior;
        this.rating = rating;
        this.weakest = weakest;
        this.recombiners = recombiners;
    }

    public static final Containment NONE = new Containment(false, Set.of(), 0, null, 0);

    public int volume() {
        return interior.size();
    }

    public static Containment scan(Level level, BlockPos start, Params p) {
        Set<BlockPos> inside = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        inside.add(start);
        queue.add(start);
        double weakestRating = Double.MAX_VALUE;
        BlockPos weakestPos = null;
        int recombiners = 0;
        while (!queue.isEmpty()) {
            BlockPos pos = queue.poll();
            if (level.getBlockState(pos).is(Registration.HYDROGEN_RECOMBINER.get())) recombiners++;
            for (Direction d : Direction.values()) {
                BlockPos next = pos.relative(d);
                if (inside.contains(next)) continue;
                if (!level.isLoaded(next)) return NONE;
                BlockState state = level.getBlockState(next);
                double perBlock = shellRating(state, p);
                if (perBlock > 0) {
                    double r = wallRating(level, next, d, p);
                    if (r < weakestRating) {
                        weakestRating = r;
                        weakestPos = next;
                    }
                    continue;
                }
                if (isPenetration(state)) {
                    double r = penetrationRating(level, next, d, p);
                    if (r < weakestRating) {
                        weakestRating = r;
                        weakestPos = next;
                    }
                    continue;
                }
                if (inside.size() >= p.containmentMaxVolume) return NONE;
                inside.add(next);
                queue.add(next);
            }
        }
        return new Containment(true, inside, weakestRating == Double.MAX_VALUE ? 0 : weakestRating, weakestPos, recombiners);
    }

    /** Rating of the wall going outward from pos in direction d: each shell block's own rating, added up. */
    private static double wallRating(Level level, BlockPos pos, Direction d, Params p) {
        double total = 0;
        BlockPos at = pos;
        for (int i = 0; i < Math.max(1, p.containmentMaxThickness); i++) {
            double r = shellRating(level.getBlockState(at), p);
            if (r <= 0) break;
            total += r;
            at = at.relative(d);
        }
        return total;
    }

    /**
     * A sealed penetration met going in direction d: as strong as the weakest of the walls beside it (the shell blocks
     * around it, each measured outward along d). One with no shell beside it, as in a bank of pipes with no wall
     * between them, holds like one block of steel.
     */
    private static double penetrationRating(Level level, BlockPos pos, Direction d, Params p) {
        double weakest = Double.MAX_VALUE;
        for (Direction side : Direction.values()) {
            if (side.getAxis() == d.getAxis()) continue;
            BlockPos beside = pos.relative(side);
            if (!level.isLoaded(beside) || shellRating(level.getBlockState(beside), p) <= 0) continue;
            weakest = Math.min(weakest, wallRating(level, beside, d, p));
        }
        return weakest == Double.MAX_VALUE ? p.ratingSteel : weakest;
    }

    /** Rating of one shell block, or 0 for anything that is not shell. */
    public static double shellRating(BlockState state, Params p) {
        if (state.is(Registration.DEPLETED_URANIUM_BLOCK.get())) return p.ratingDepletedUranium;
        if (state.is(STEEL)) return p.ratingSteel;
        if (state.is(CONCRETE)) return p.ratingConcrete;
        return 0;
    }

    private static boolean isPenetration(BlockState state) {
        if (state.is(Blocks.IRON_DOOR)) return !state.getValue(DoorBlock.OPEN);
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (!id.getNamespace().equals("create")) return false;
        String path = id.getPath();
        return path.equals("shaft") || path.equals("encased_shaft") || path.endsWith("fluid_pipe") || path.equals("mechanical_pump")
                || path.equals("fluid_valve") || path.equals("smart_fluid_pipe") || path.endsWith("_encased_fluid_pipe");
    }
}
