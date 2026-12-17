package com.cnaadditions.reactor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.antarcticgardens.cna.util.StringFormatUtil;

/**
 * Top-down grid of a reactor: one cell per rod column, coloured by heat. Each cell holds a legacy formatting
 * code character (see {@link net.minecraft.ChatFormatting}), or {@link #EMPTY} where there is no rod.
 * Vents, casing, glass and fuel acceptors are left out.
 * Rows run away from the viewer: row 0 is the far side in the {@code forward} direction, columns run to the
 * viewer's right, so the map reads like looking down at the reactor while facing forward.
 */
public final class ReactorMap {
    public static final char EMPTY = 0;
    public static final char INACTIVE = '8'; // dark grey: no fuel and cold

    public final int cols;
    public final int rows;
    private final char[][] cells;

    private ReactorMap(int cols, int rows) {
        this.cols = cols;
        this.rows = rows;
        this.cells = new char[rows][cols];
    }

    public char cell(int row, int col) {
        return cells[row][col];
    }

    /**
     * @param forward the direction the viewer faces; it becomes the top of the map
     * @param average colour each column by the average of its rods instead of its hottest rod
     */
    public static ReactorMap build(ReactorScan scan, Direction forward, boolean average) {
        Direction right = forward.getClockWise();
        Map<Long, List<ReactorScan.Rod>> rodColumns = new HashMap<>();
        for (ReactorScan.Rod rod : scan.rods) {
            rodColumns.computeIfAbsent(column(rod.pos()), k -> new ArrayList<>()).add(rod);
        }
        Set<Long> all = rodColumns.keySet();
        if (all.isEmpty()) return new ReactorMap(0, 0);

        int minF = Integer.MAX_VALUE, maxF = Integer.MIN_VALUE, minR = Integer.MAX_VALUE, maxR = Integer.MIN_VALUE;
        for (long key : all) {
            int f = along(key, forward), r = along(key, right);
            minF = Math.min(minF, f);
            maxF = Math.max(maxF, f);
            minR = Math.min(minR, r);
            maxR = Math.max(maxR, r);
        }
        ReactorMap map = new ReactorMap(maxR - minR + 1, maxF - minF + 1);
        for (long key : all) {
            int row = maxF - along(key, forward);
            int col = along(key, right) - minR;
            map.cells[row][col] = columnColour(scan, rodColumns.get(key), average);
        }
        return map;
    }

    private static char columnColour(ReactorScan scan, List<ReactorScan.Rod> rods, boolean average) {
        float heat = average ? 0 : Float.NEGATIVE_INFINITY;
        boolean fuelled = false;
        for (ReactorScan.Rod rod : rods) {
            heat = average ? heat + rod.heat() : Math.max(heat, rod.heat());
            fuelled |= rod.fuel() > 0;
        }
        if (average) heat /= rods.size();
        return heatColour(scan.fraction(heat), fuelled);
    }

    /**
     * Colour code for a heat level, as a fraction of the meltdown limit. The 65/75/90% steps match the colours of
     * CNA's goggle tooltip; the cooler steps are added so heat spreading through a healthy core stays visible.
     */
    public static char heatColour(float fraction, boolean fuelled) {
        if (fraction >= 1.0f) return '4';  // dark red: melting down
        if (fraction >= 0.9f) return 'c';  // red
        if (fraction >= 0.75f) return '6'; // gold
        if (fraction >= 0.65f) return 'e'; // yellow
        if (fraction >= 0.4f) return 'a';  // green
        if (fraction >= 0.15f) return '2'; // dark green
        return fuelled ? '3' : INACTIVE;   // dark aqua: fuelled but still cold
    }

    private static long column(BlockPos pos) {
        return BlockPos.asLong(pos.getX(), 0, pos.getZ());
    }

    private static int along(long column, Direction dir) {
        return BlockPos.getX(column) * dir.getStepX() + BlockPos.getZ(column) * dir.getStepZ();
    }

    // ---- text helpers shared by the display sources ----

    /** Heat in CNA's own format, the same as its goggle tooltip (e.g. 12.3k). */
    public static String heat(float heat) {
        return StringFormatUtil.formatFloat(heat);
    }

    public static String percent(float fraction) {
        return Math.round(fraction * 100) + "%";
    }

    /** A duration in ticks as e.g. 4h 12m, 12m 30s or 45s. */
    public static String duration(long ticks) {
        long s = ticks / 20;
        if (s >= 3600) return (s / 3600) + "h " + (s % 3600) / 60 + "m";
        if (s >= 60) return (s / 60) + "m " + (s % 60) + "s";
        return s + "s";
    }

    public static String directionLetter(Direction dir) {
        return dir.getName().substring(0, 1).toUpperCase();
    }
}
