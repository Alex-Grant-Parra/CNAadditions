package com.cnaadditions.pebble;

import com.cnaadditions.fuel.FuelAssemblyItem;
import com.cnaadditions.fuel.FuelChannel;
import com.cnaadditions.reactor.physics.FuelKind;
import com.cnaadditions.reactor.physics.Params;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlockEntity;

/**
 * A pebble column: fuel channels (CNA reactor rods) stacked straight down from a Pebble Hopper to a Pebble Outlet. Each
 * channel holds one load of fuel pebbles. Pebbles fall: an empty channel is filled from the one above it, and a load
 * the outlet takes from the bottom lets every load above it move down one channel while the hopper puts a new one in
 * at the top, all in the same tick, so the core never sees a channel go empty on the way.
 */
public final class PebbleColumn {
    /** Tallest column a hopper or outlet looks along. */
    public static final int MAX_HEIGHT = 32;

    private PebbleColumn() {}

    /** The channels straight below a hopper, top first. */
    public static List<ReactorRodBlockEntity> below(Level level, BlockPos hopper) {
        List<ReactorRodBlockEntity> column = new ArrayList<>();
        BlockPos pos = hopper.below();
        while (column.size() < MAX_HEIGHT && level.isLoaded(pos) && level.getBlockEntity(pos) instanceof ReactorRodBlockEntity rod) {
            column.add(rod);
            pos = pos.below();
        }
        return column;
    }

    /** The channels straight above an outlet, top first. */
    public static List<ReactorRodBlockEntity> above(Level level, BlockPos outlet) {
        List<ReactorRodBlockEntity> column = new ArrayList<>();
        BlockPos pos = outlet.above();
        while (column.size() < MAX_HEIGHT && level.isLoaded(pos) && level.getBlockEntity(pos) instanceof ReactorRodBlockEntity rod) {
            column.add(0, rod);
            pos = pos.above();
        }
        return column;
    }

    /** The hopper on top of a column (top first), or null. */
    @Nullable
    public static PebbleHopperBlockEntity hopper(Level level, List<ReactorRodBlockEntity> column) {
        if (column.isEmpty()) return null;
        return level.getBlockEntity(column.getFirst().getBlockPos().above()) instanceof PebbleHopperBlockEntity h ? h : null;
    }

    /** The outlet under a column (top first), or null. */
    @Nullable
    public static PebbleOutletBlockEntity outlet(Level level, List<ReactorRodBlockEntity> column) {
        if (column.isEmpty()) return null;
        return level.getBlockEntity(column.getLast().getBlockPos().below()) instanceof PebbleOutletBlockEntity o ? o : null;
    }

    /** True when a hopper stands on a column of channels that ends in a Pebble Outlet: a column pebbles can flow through. */
    public static boolean complete(Level level, BlockPos hopper) {
        List<ReactorRodBlockEntity> column = below(level, hopper);
        return !column.isEmpty() && outlet(level, column) != null;
    }

    static FuelChannel channel(ReactorRodBlockEntity rod) {
        return (FuelChannel) rod;
    }

    /** Loads fall into empty channels below them, keeping their order. Returns true when any moved. */
    static boolean settle(List<ReactorRodBlockEntity> column) {
        boolean moved = false;
        int write = column.size() - 1;
        for (int read = column.size() - 1; read >= 0; read--) {
            if (!channel(column.get(read)).cnaadditions$hasAssembly()) continue;
            if (read != write) {
                channel(column.get(write)).cnaadditions$load(channel(column.get(read)).cnaadditions$unload());
                moved = true;
            }
            write--;
        }
        return moved;
    }

    /**
     * Takes the bottom load out and moves every load above it down one channel; {@code refill}, when not empty, goes
     * into the top. Returns the load taken out, with its remaining life written on it.
     */
    static ItemStack shift(List<ReactorRodBlockEntity> column, ItemStack refill) {
        ItemStack out = channel(column.getLast()).cnaadditions$unload();
        for (int i = column.size() - 1; i > 0; i--) {
            ItemStack moving = channel(column.get(i - 1)).cnaadditions$unload();
            if (!moving.isEmpty()) channel(column.get(i)).cnaadditions$load(moving);
        }
        if (!refill.isEmpty()) channel(column.getFirst()).cnaadditions$load(refill);
        return out;
    }

    /** Burnup of a load of pebbles still in a channel, 0 to 1. */
    static double burnup(ReactorRodBlockEntity rod) {
        return channel(rod).cnaadditions$burnup();
    }

    /**
     * Ticks between two loads taken out of a column of this height, so that each pebble passes through it
     * {@link Params#pebblePasses} times in its life at full power. Never faster than a refuelling port's swaps.
     */
    static int interval(List<ReactorRodBlockEntity> column, Params p) {
        FuelKind kind = FuelKind.PEBBLE_LEU;
        for (ReactorRodBlockEntity rod : column)
            if (channel(rod).cnaadditions$hasAssembly()) {
                kind = FuelAssemblyItem.kind(channel(rod).cnaadditions$assembly());
                break;
            }
        double life = kind.lifeTicks(p) * p.pebbleLife;
        double ticks = life / Math.max(1, p.pebblePasses * Math.max(1, column.size()));
        return (int) Math.max(p.portSwapInterval * 20, Math.round(ticks));
    }
}
