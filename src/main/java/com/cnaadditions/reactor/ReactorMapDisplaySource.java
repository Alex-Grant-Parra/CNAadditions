package com.cnaadditions.reactor;

import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.target.DisplayTargetStats;
import com.simibubi.create.content.trains.display.FlapDisplayBlock;
import com.simibubi.create.content.trains.display.FlapDisplayBlockEntity;
import com.simibubi.create.content.trains.display.FlapDisplayLayout;
import com.simibubi.create.content.trains.display.FlapDisplaySection;
import com.simibubi.create.foundation.gui.ModularGuiLineBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Draws a top-down heat map of the reactor the Display Link is attached to, with an optional summary line.
 *
 * <p>On a Display Board, ordinary sections upper-case their text, cut it to a fixed number of characters and
 * ignore text colours. Single-flap sections keep the raw string, and the board draws it with legacy colour codes
 * (§a etc.) applied. So each map cell is its own single-flap section holding "§&lt;colour&gt;█"; the section
 * width sets the grid spacing exactly, independent of glyph width. Other targets (signs, lecterns, clipboards)
 * get ordinary styled text instead.
 */
public class ReactorMapDisplaySource extends DisplaySource {
    /** Grid pitch in board font units. A board line is 16 units tall, so 16 keeps the cells square. */
    static final int CELL = 16;
    /** Narrowest pitch used before the map gets cropped: the 8-unit block glyph plus a 2-unit gap. */
    static final int MIN_CELL = 10;
    /** Drawn width of the █ glyph (advance 9 includes 1 unit of spacing). */
    static final int GLYPH_WIDTH = 8;
    /** Rough width of one character of summary text, for deciding what fits. */
    private static final int TEXT_CHAR_WIDTH = 6;
    private static final String CELL_GLYPH = "█";

    record LinePlan(String key, List<Float> sizes) {
        List<FlapDisplaySection> sections() {
            List<FlapDisplaySection> list = new ArrayList<>();
            for (float size : sizes) list.add(new FlapDisplaySection(size, "instant", true, false));
            return list;
        }
    }

    /** One coloured run of summary text. */
    record Segment(char colour, String text) {}

    @Override
    public List<MutableComponent> provideText(DisplayLinkContext context, DisplayTargetStats stats) {
        ReactorScan scan = ReactorScan.scan(context.level(), context.getSourcePos());
        if (scan == null) return List.of(Component.translatable("cnaadditions.display_source.no_reactor"));
        Direction forward = viewerForward(context);
        ReactorMap map = ReactorMap.build(scan, forward, average(context));
        List<MutableComponent> lines = new ArrayList<>();
        int mapRows = Math.min(map.rows, Math.max(0, stats.maxRows() - (showSummary(context, map) ? 1 : 0)));
        for (int row = 0; row < mapRows; row++) {
            MutableComponent line = Component.empty();
            for (int col = 0; col < map.cols; col++) {
                char c = map.cell(row, col);
                // Same glyph for blanks keeps the columns aligned in proportional sign/lectern text.
                line.append(c == ReactorMap.EMPTY
                        ? Component.literal("▒").withStyle(ChatFormatting.DARK_GRAY)
                        : Component.literal(CELL_GLYPH).withStyle(format(c)));
            }
            lines.add(line);
        }
        if (showSummary(context, map)) {
            MutableComponent line = Component.empty();
            for (Segment s : summary(scan, forward, mapRows < map.rows, Integer.MAX_VALUE))
                line.append(Component.literal(s.text()).withStyle(format(s.colour())));
            lines.add(line);
        }
        return lines;
    }

    @Override
    public List<List<MutableComponent>> provideFlapDisplayText(DisplayLinkContext context, DisplayTargetStats stats) {
        List<LinePlan> plans = new ArrayList<>();
        List<List<MutableComponent>> lines = new ArrayList<>();
        context.flapDisplayContext = plans;
        int width = Math.max(MIN_CELL, stats.maxColumns() * 7);
        int availableRows = Math.max(1, stats.maxRows() - context.blockEntity().targetLine);

        ReactorScan scan = ReactorScan.scan(context.level(), context.getSourcePos());
        if (scan == null) {
            addTextLine(plans, lines, width, List.of(new Segment('c', "NO REACTOR")));
            return lines;
        }
        Direction forward = viewerForward(context);
        ReactorMap map = ReactorMap.build(scan, forward, average(context));
        boolean summary = showSummary(context, map);
        int mapRows = Math.min(map.rows, summary ? availableRows - 1 : availableRows);

        int pitch = map.cols == 0 ? CELL : Math.min(CELL, width / map.cols);
        int shownCols = map.cols;
        if (pitch < MIN_CELL) {
            pitch = MIN_CELL;
            shownCols = width / MIN_CELL;
        }
        boolean cropped = mapRows < map.rows || shownCols < map.cols;
        int gridWidth = (shownCols - 1) * pitch + GLYPH_WIDTH;
        int offset = Math.max(0, (width - gridWidth) / 2);
        String key = "cnaadditions:map/" + offset + "/" + pitch + "/" + shownCols;

        for (int row = 0; row < mapRows; row++) {
            List<Float> sizes = new ArrayList<>();
            List<MutableComponent> texts = new ArrayList<>();
            // The board adds 1 unit after each section, so a section of size n advances n + 1.
            if (offset >= 2) {
                sizes.add(offset - 1f);
                texts.add(Component.empty());
            }
            for (int col = 0; col < shownCols; col++) {
                sizes.add(pitch - 1f);
                char c = map.cell(row, col);
                texts.add(c == ReactorMap.EMPTY ? Component.empty() : Component.literal("§" + c + CELL_GLYPH));
            }
            plans.add(new LinePlan(key, sizes));
            lines.add(texts);
        }
        if (summary) addTextLine(plans, lines, width, summary(scan, forward, cropped, width));
        return lines;
    }

    @Override
    public void loadFlapDisplayLayout(DisplayLinkContext context, FlapDisplayBlockEntity board, FlapDisplayLayout layout, int lineIndex) {
        if (!(context.flapDisplayContext instanceof List<?> plans) || lineIndex >= plans.size()) {
            super.loadFlapDisplayLayout(context, board, layout, lineIndex);
            return;
        }
        LinePlan plan = (LinePlan) plans.get(lineIndex);
        if (!layout.isLayout(plan.key())) layout.configure(plan.key(), plan.sections());
    }

    private static void addTextLine(List<LinePlan> plans, List<List<MutableComponent>> lines, int width, List<Segment> segments) {
        StringBuilder text = new StringBuilder();
        for (Segment s : segments) text.append('§').append(s.colour()).append(s.text());
        plans.add(new LinePlan("cnaadditions:text/" + width, List.of(width - 1f)));
        lines.add(List.of(Component.literal(text.toString())));
    }

    /** The most detailed summary that fits the width: direction marker, hotspot heat and % of meltdown. */
    static List<Segment> summary(ReactorScan scan, Direction forward, boolean cropped, int width) {
        String dir = "↑" + ReactorMap.directionLetter(forward) + " ";
        List<List<Segment>> options = new ArrayList<>();
        if (cropped) {
            options.add(List.of(new Segment('c', "BOARD TOO SMALL")));
            options.add(List.of(new Segment('c', "TOO SMALL")));
            options.add(List.of(new Segment('c', "SMALL")));
        } else if (!scan.hasRods()) {
            options.add(List.of(new Segment('7', dir), new Segment('7', "NO RODS")));
            options.add(List.of(new Segment('7', "NO RODS")));
        } else {
            float hot = scan.hottest().heat();
            float fraction = scan.fraction(hot);
            char colour = ReactorMap.heatColour(fraction, true);
            String heat = ReactorMap.heat(hot), pct = ReactorMap.percent(fraction);
            options.add(List.of(new Segment('7', dir), new Segment('f', "MAX "), new Segment(colour, heat), new Segment('7', " " + pct)));
            options.add(List.of(new Segment('7', dir), new Segment(colour, heat), new Segment('7', " " + pct)));
            options.add(List.of(new Segment('7', dir), new Segment(colour, pct)));
            options.add(List.of(new Segment(colour, pct)));
        }
        for (List<Segment> option : options) {
            int chars = 0;
            for (Segment s : option) chars += s.text().length();
            if (chars * TEXT_CHAR_WIDTH <= width) return option;
        }
        return options.getLast();
    }

    /** The direction someone reading the target faces: the opposite of the way its front points. */
    static Direction viewerForward(DisplayLinkContext context) {
        BlockState target = context.level().getBlockState(context.getTargetPos());
        Direction front = target.getOptionalValue(FlapDisplayBlock.HORIZONTAL_FACING)
                .or(() -> target.getOptionalValue(BlockStateProperties.HORIZONTAL_FACING))
                .orElse(null);
        return front == null ? Direction.NORTH : front.getOpposite();
    }

    private static boolean average(DisplayLinkContext context) {
        return context.sourceConfig().getInt("Column") == 1;
    }

    private static boolean showSummary(DisplayLinkContext context, ReactorMap map) {
        return context.sourceConfig().getInt("Summary") == 0 || map.rows == 0;
    }

    private static ChatFormatting format(char code) {
        ChatFormatting f = ChatFormatting.getByCode(code);
        return f == null ? ChatFormatting.WHITE : f;
    }

    @Override
    public int getPassiveRefreshTicks() {
        return 40;
    }

    @Override
    public void initConfigurationWidgets(DisplayLinkContext context, ModularGuiLineBuilder builder, boolean isFirstLine) {
        String prefix = "cnaadditions.display_source.reactor_map.";
        if (isFirstLine) {
            builder.addSelectionScrollInput(0, 120, (input, label) -> input
                    .forOptions(List.of(Component.translatable(prefix + "column.hottest"), Component.translatable(prefix + "column.average")))
                    .titled(Component.translatable(prefix + "column")), "Column");
        } else {
            builder.addSelectionScrollInput(0, 120, (input, label) -> input
                    .forOptions(List.of(Component.translatable(prefix + "summary.show"), Component.translatable(prefix + "summary.hide")))
                    .titled(Component.translatable(prefix + "summary")), "Summary");
        }
    }
}
