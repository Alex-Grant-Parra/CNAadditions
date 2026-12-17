package com.cnaadditions.reactor;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import com.cnaadditions.reactor.control.ReactorStructure;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.antarcticgardens.cna.CNATags;
import org.antarcticgardens.cna.config.CNAConfig;
import org.antarcticgardens.cna.content.nuclear.reactor.fuelacceptor.ReactorFuelAcceptorBlockEntity;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlockEntity;
import org.antarcticgardens.cna.content.nuclear.reactor.vent.ReactorHeatVentBlockEntity;

/**
 * A snapshot of one reactor: every reactor block (CNA's casing, glass, rod, fuel acceptor and heat vent, plus this
 * mod's controller, control rods and detectors) connected face-to-face to the starting block.
 * Only loaded chunks are read, and the search stops after {@link #MAX_BLOCKS} blocks.
 */
public final class ReactorScan {
    public static final int MAX_BLOCKS = 4096;
    /** The fuel acceptor fills each rod up to this many ticks of fuel (from CNA 1.2.0's fuel acceptor). */
    public static final int ROD_FUEL_CAPACITY = 345_600;
    /** CNA's reactor rod overheat limit before the overheating multiplier, used when no rod is found. */
    private static final float DEFAULT_ROD_MAX_HEAT = 26_000f;

    public record Rod(BlockPos pos, float heat, int fuel) {}

    public final List<Rod> rods = new ArrayList<>();
    public final List<BlockPos> vents = new ArrayList<>();
    public float ventHeatTotal;
    public int fuelItems;
    /** True when the search stopped at {@link #MAX_BLOCKS}: the stats then cover only part of the reactor. */
    public boolean truncated;
    /** Rod heat at which CNA melts the reactor down. */
    public float meltdownHeat = DEFAULT_ROD_MAX_HEAT;

    private ReactorScan() {}

    /** CNA reactor blocks and this mod's controller, control rods and detectors all join a reactor. */
    public static boolean isReactorBlock(Level level, BlockPos pos) {
        return ReactorStructure.isPart(level.getBlockState(pos).getBlock());
    }

    /** Scans the reactor that the block at start belongs to; null if that block is not a reactor block. */
    @Nullable
    public static ReactorScan scan(Level level, BlockPos start) {
        if (!level.isLoaded(start) || !isReactorBlock(level, start)) return null;
        ReactorScan scan = new ReactorScan();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        seen.add(start.immutable());
        queue.add(start.immutable());
        boolean limitSet = false;
        while (!queue.isEmpty()) {
            BlockPos pos = queue.poll();
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof ReactorRodBlockEntity rod) {
                scan.rods.add(new Rod(pos, rod.getHeat(), rod.fuel));
                if (!limitSet) {
                    scan.meltdownHeat = meltdownHeat(rod.maxHeat());
                    limitSet = true;
                }
            } else if (be instanceof ReactorHeatVentBlockEntity vent) {
                scan.vents.add(pos);
                scan.ventHeatTotal += vent.getHeat();
            } else if (be instanceof ReactorFuelAcceptorBlockEntity acceptor) {
                for (ItemStack stack : acceptor.container.getItems()) {
                    if (stack.is(CNATags.Item.NUCLEAR_FUEL.tag)) scan.fuelItems += stack.getCount();
                }
            }
            for (Direction d : Direction.values()) {
                BlockPos next = pos.relative(d);
                if (seen.contains(next) || !level.isLoaded(next) || !isReactorBlock(level, next)) continue;
                if (seen.size() >= MAX_BLOCKS) {
                    scan.truncated = true;
                    continue;
                }
                seen.add(next);
                queue.add(next);
            }
        }
        if (!limitSet) scan.meltdownHeat = meltdownHeat(DEFAULT_ROD_MAX_HEAT);
        return scan;
    }

    // Same rule as CNA's HeatBlockEntity.handleOverheat: maxHeat times the multiplier, unless overheating is off (<= 0).
    private static float meltdownHeat(float maxHeat) {
        double multiplier = 1;
        try {
            multiplier = CNAConfig.getServer().overheatingMultiplier.get();
        } catch (RuntimeException ignored) {
            // Config not loaded (e.g. client-side preview): fall back to the bare limit.
        }
        return multiplier > 0 ? (float) (maxHeat * multiplier) : maxHeat;
    }

    public boolean hasRods() {
        return !rods.isEmpty();
    }

    public Rod hottest() {
        Rod best = rods.getFirst();
        for (Rod r : rods) if (r.heat() > best.heat()) best = r;
        return best;
    }

    public float averageHeat() {
        float total = 0;
        for (Rod r : rods) total += r.heat();
        return rods.isEmpty() ? 0 : total / rods.size();
    }

    public int activeRods() {
        int n = 0;
        for (Rod r : rods) if (r.fuel() > 0) n++;
        return n;
    }

    public long totalFuel() {
        long total = 0;
        for (Rod r : rods) total += r.fuel();
        return total;
    }

    /** Ticks of fuel left in the emptiest rod that still has fuel, or 0 if none has any. */
    public int lowestActiveFuel() {
        int min = Integer.MAX_VALUE;
        for (Rod r : rods) if (r.fuel() > 0) min = Math.min(min, r.fuel());
        return min == Integer.MAX_VALUE ? 0 : min;
    }

    public float fraction(float heat) {
        return meltdownHeat <= 0 ? 0 : heat / meltdownHeat;
    }
}
