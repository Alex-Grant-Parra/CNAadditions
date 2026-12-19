package com.cnaadditions.pressure;

import com.cnaadditions.coolant.CoolantPortBlock;
import com.cnaadditions.reactor.control.ControlRodBlock;
import com.cnaadditions.reactor.control.NeutronDetectorBlock;
import com.cnaadditions.reactor.control.ReactorControllerBlock;
import com.cnaadditions.reactor.control.ReactorStructure;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.antarcticgardens.cna.content.nuclear.reactor.fuelacceptor.ReactorFuelAcceptorBlock;

/**
 * A PWR-style core's sealed vessel, recognised from the build: the space around the fuel channels, flooded through every
 * block that is not shell, must close. The shell is Pressure Vessel blocks, with the reactor's own fittings set in it
 * (Coolant Ports, refuelling ports, control rods, controller, detectors, Pressurisers, Relief Valves). Only faces
 * matter: edges and corners can be left open, as no steam passes between blocks that touch along an edge.
 */
public final class PressureVessel {
    private static final int MAX_VOLUME = ReactorStructure.MAX_BLOCKS;

    public final boolean sealed;
    /** Everything inside the shell, fuel channels included; empty when not sealed. */
    public final Set<BlockPos> interior;
    /** The shell blocks the interior touches. */
    public final Set<BlockPos> shell;
    /** Where the shell is open, or null when sealed. */
    @Nullable
    public final BlockPos leak;
    /** Box around the interior, or null when not sealed. */
    @Nullable
    public final AABB bounds;

    public static final PressureVessel NONE = new PressureVessel(false, Set.of(), Set.of(), null);

    private PressureVessel(boolean sealed, Set<BlockPos> interior, Set<BlockPos> shell, @Nullable BlockPos leak) {
        this.sealed = sealed;
        this.interior = interior;
        this.shell = shell;
        this.leak = leak;
        AABB box = null;
        for (BlockPos pos : interior) box = box == null ? new AABB(pos) : box.minmax(new AABB(pos));
        bounds = box;
    }

    /** True for a block that holds pressure. */
    public static boolean isShell(BlockState state) {
        Block b = state.getBlock();
        return b instanceof PressureVesselBlock || b instanceof CoolantPortBlock || b instanceof PressuriserBlock || b instanceof ReliefValveBlock
                || b instanceof ReactorFuelAcceptorBlock || b instanceof ControlRodBlock || b instanceof ReactorControllerBlock
                || b instanceof NeutronDetectorBlock;
    }

    public static PressureVessel scan(Level level, ReactorStructure s) {
        if (s.fuelRods.isEmpty()) return NONE;
        // Outside the box around the shell the flood can only have got out through a gap.
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (BlockPos pos : s.shell) {
            minX = Math.min(minX, pos.getX());
            minY = Math.min(minY, pos.getY());
            minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX());
            maxY = Math.max(maxY, pos.getY());
            maxZ = Math.max(maxZ, pos.getZ());
        }
        Set<BlockPos> channels = new HashSet<>(s.fuelRods), inside = new HashSet<>(s.fuelRods), shell = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>(s.fuelRods);
        while (!queue.isEmpty()) {
            BlockPos pos = queue.poll();
            for (Direction d : Direction.values()) {
                BlockPos next = pos.relative(d);
                if (inside.contains(next) || shell.contains(next)) continue;
                if (!level.isLoaded(next)) return new PressureVessel(false, Set.of(), Set.of(), next);
                if (isShell(level.getBlockState(next))) {
                    shell.add(next);
                    continue;
                }
                boolean out = next.getX() < minX || next.getY() < minY || next.getZ() < minZ
                        || next.getX() > maxX || next.getY() > maxY || next.getZ() > maxZ;
                // The gap is the last place inside the box, unless a channel itself sticks out.
                if (out || inside.size() >= MAX_VOLUME)
                    return new PressureVessel(false, Set.of(), Set.of(), channels.contains(pos) ? next : pos);
                inside.add(next);
                queue.add(next);
            }
        }
        return new PressureVessel(true, inside, shell, null);
    }

    /** The first shell block that is gone, or null while the shell stands. */
    @Nullable
    public BlockPos firstGap(Level level) {
        for (BlockPos pos : shell) if (level.isLoaded(pos) && !isShell(level.getBlockState(pos))) return pos;
        return null;
    }

    /** The way out of the vessel at a shell position: away from its interior. */
    public Direction outward(BlockPos pos) {
        for (Direction d : Direction.values()) if (interior.contains(pos.relative(d.getOpposite()))) return d;
        return Direction.UP;
    }
}
