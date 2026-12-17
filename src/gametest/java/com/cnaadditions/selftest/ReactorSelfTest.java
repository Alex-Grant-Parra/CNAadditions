package com.cnaadditions.selftest;

import com.cnaadditions.reactor.ReactorDisplaySources;
import com.cnaadditions.reactor.ReactorMap;
import com.cnaadditions.reactor.ReactorScan;
import com.cnaadditions.reactor.ReactorStatusDisplaySource;
import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkBlock;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkBlockEntity;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.target.DisplayTargetStats;
import com.simibubi.create.content.trains.display.FlapDisplayBlock;
import com.simibubi.create.content.trains.display.FlapDisplayLayout;
import com.simibubi.create.content.trains.display.FlapDisplaySection;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlockEntity;

/**
 * In-world checks for the reactor display sources, run inside {@link SelfTest}. Builds this reactor (y = 0..1),
 * seen from above with north at the top:
 * <pre>
 *   x:  0   1   2
 *   z0  R   R   R     rod columns, 2 rods tall; a fuel acceptor sits on top of column x=0
 *   z1  C   V   C     casing, heat vent, casing
 *   z2  G             reactor glass
 * </pre>
 * plus one loose casing a block away that must not count as part of it.
 */
final class ReactorSelfTest {
    private ReactorSelfTest() {}

    static void run(ServerLevel level, BlockPos o, BiConsumer<String, Boolean> check) {
        Block casing = cna("reactor_casing"), glass = cna("reactor_glass"), rod = cna("reactor_rod"),
                acceptor = cna("reactor_fuel_acceptor"), vent = cna("reactor_heat_vent");
        for (int x = -1; x <= 6; x++)
            for (int y = -1; y <= 4; y++)
                for (int z = -1; z <= 3; z++)
                    level.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
        float[][] heats = {{2000, 5000}, {20000, 15000}, {0, 0}}; // [x][y]
        int[] fuel = {100, 0, 0};                                 // per column x
        for (int x = 0; x <= 2; x++) {
            for (int y = 0; y <= 1; y++) {
                level.setBlock(o.offset(x, y, 0), rod.defaultBlockState(), 3);
                ReactorRodBlockEntity be = (ReactorRodBlockEntity) level.getBlockEntity(o.offset(x, y, 0));
                be.setHeat(heats[x][y]);
                be.fuel = fuel[x];
            }
        }
        level.setBlock(o.offset(0, 2, 0), acceptor.defaultBlockState(), 3);
        level.setBlock(o.offset(0, 0, 1), casing.defaultBlockState(), 3);
        level.setBlock(o.offset(1, 0, 1), vent.defaultBlockState(), 3);
        level.setBlock(o.offset(2, 0, 1), casing.defaultBlockState(), 3);
        level.setBlock(o.offset(0, 0, 2), glass.defaultBlockState(), 3);
        level.setBlock(o.offset(5, 0, 0), casing.defaultBlockState(), 3); // separate, not connected

        // Every reactor block type finds the same reactor, and offers both display sources.
        List<BlockPos> starts = List.of(o.offset(0, 0, 1), o.offset(0, 0, 2), o.offset(1, 1, 0), o.offset(0, 2, 0), o.offset(1, 0, 1));
        for (BlockPos start : starts) {
            String name = BuiltInRegistries.BLOCK.getKey(level.getBlockState(start).getBlock()).getPath();
            ReactorScan scan = ReactorScan.scan(level, start);
            check.accept("scan from " + name + " finds 6 rods and 1 vent: "
                            + (scan == null ? "null" : scan.rods.size() + " rods, " + scan.vents.size() + " vents"),
                    scan != null && scan.rods.size() == 6 && scan.vents.size() == 1 && !scan.truncated);
            List<DisplaySource> sources = DisplaySource.getAll(level, start);
            check.accept(name + " offers both reactor display sources: " + sources.size() + " sources",
                    sources.contains(ReactorDisplaySources.MAP.get()) && sources.contains(ReactorDisplaySources.STATUS.get()));
        }
        ReactorScan loose = ReactorScan.scan(level, o.offset(5, 0, 0));
        check.accept("loose casing is its own reactor with no rods", loose != null && loose.rods.isEmpty());
        check.accept("scan from air gives no reactor", ReactorScan.scan(level, o.offset(4, 0, 0)) == null);

        ReactorScan scan = ReactorScan.scan(level, o.offset(0, 0, 1));
        check.accept("hotspot is 20000: " + scan.hottest().heat(), scan.hottest().heat() == 20000f);
        check.accept("average heat is 7000: " + scan.averageHeat(), scan.averageHeat() == 7000f);
        check.accept("2 of 6 rods fuelled: " + scan.activeRods(), scan.activeRods() == 2);
        check.accept("meltdown limit is positive: " + scan.meltdownHeat, scan.meltdownHeat > 0);

        // Map, viewed facing north: only the rod columns (z=0) appear, column = x. The vent row is left out.
        ReactorMap north = ReactorMap.build(scan, Direction.NORTH, false);
        check.accept("north map is 3x1 (no vent row): " + north.cols + "x" + north.rows, north.cols == 3 && north.rows == 1);
        char hot = ReactorMap.heatColour(scan.fraction(20000), false);
        char warm = ReactorMap.heatColour(scan.fraction(5000), true);
        check.accept("north map row 0 = [" + warm + "," + hot + ",inactive]: " + north.cell(0, 0) + north.cell(0, 1) + north.cell(0, 2),
                north.cell(0, 0) == warm && north.cell(0, 1) == hot && north.cell(0, 2) == ReactorMap.INACTIVE);
        // Viewed facing south it is rotated 180 degrees: the cold rod column x=2 is on the left.
        ReactorMap south = ReactorMap.build(scan, Direction.SOUTH, false);
        check.accept("south map is mirrored: x=2 on the left",
                south.rows == 1 && south.cell(0, 0) == ReactorMap.INACTIVE && south.cell(0, 2) == warm);
        // Viewed facing east, the rod row z=0 becomes a column: x=2 (furthest east) is on top.
        ReactorMap east = ReactorMap.build(scan, Direction.EAST, false);
        check.accept("east map is 1x3 with x=2 on top",
                east.cols == 1 && east.rows == 3 && east.cell(0, 0) == ReactorMap.INACTIVE && east.cell(2, 0) == warm);
        ReactorMap averaged = ReactorMap.build(scan, Direction.NORTH, true);
        check.accept("average mode colours column x=1 by 17500",
                averaged.cell(0, 1) == ReactorMap.heatColour(scan.fraction(17500), false));

        // Display Link sitting on the casing at (0,0,1), pointing at a 4x4 board facing south (read facing north).
        BlockPos linkPos = o.offset(0, 1, 1);
        BlockPos boardPos = o.offset(0, 3, 3);
        level.setBlock(boardPos, block("create", "display_board").defaultBlockState()
                .setValue(FlapDisplayBlock.HORIZONTAL_FACING, Direction.SOUTH), 3);
        level.setBlock(linkPos, block("create", "display_link").defaultBlockState().setValue(DisplayLinkBlock.FACING, Direction.UP), 3);
        DisplayLinkBlockEntity link = (DisplayLinkBlockEntity) level.getBlockEntity(linkPos);
        link.target(boardPos);
        DisplayLinkContext context = new DisplayLinkContext(level, link);
        check.accept("display link reads the casing below it", context.getSourcePos().equals(o.offset(0, 0, 1)));
        DisplayTargetStats board4x4 = new DisplayTargetStats(8, 17, null);
        List<List<MutableComponent>> text = ReactorDisplaySources.MAP.get().provideFlapDisplayText(context, board4x4);
        check.accept("board gets 1 map line + summary: " + text.size(), text.size() == 2);
        FlapDisplayLayout layout = new FlapDisplayLayout(17);
        ReactorDisplaySources.MAP.get().loadFlapDisplayLayout(context, null, layout, 0);
        List<FlapDisplaySection> sections = layout.getSections();
        float used = 0;
        for (FlapDisplaySection s : sections) used += s.getSize() + 1;
        check.accept("map line layout: " + sections.size() + " sections, " + used + " of 119 units",
                sections.size() == text.get(0).size() && used <= 17 * 7 && sections.size() >= 3);
        int firstCell = sections.size() - 3;
        String cell = text.get(0).get(firstCell + 1).getString();
        check.accept("hottest cell text keeps its colour code: " + cell.replace('§', '&'), cell.equals("§" + hot + "█"));
        check.accept("x=0 rod column is on the left (board read facing north)",
                text.get(0).get(firstCell).getString().equals("§" + warm + "█"));
        FlapDisplaySection section = sections.get(firstCell + 1);
        section.setText(text.get(0).get(firstCell + 1));
        section.refresh(false);
        check.accept("board section keeps the colour code after refresh", section.getText().getString().startsWith("§"));
        String summary = text.get(1).get(0).getString();
        check.accept("summary: " + summary.replace('§', '&'), summary.contains("↑N") && summary.contains("20.0K"));

        level.setBlock(boardPos, level.getBlockState(boardPos).setValue(FlapDisplayBlock.HORIZONTAL_FACING, Direction.NORTH), 3);
        text = ReactorDisplaySources.MAP.get().provideFlapDisplayText(context, board4x4);
        check.accept("board facing north (read facing south) puts x=2 on the left",
                text.get(0).get(firstCell).getString().equals("§" + ReactorMap.INACTIVE + "█"));

        DisplayTargetStats oneLine = new DisplayTargetStats(1, 17, null);
        check.accept("a 1-line board gets only the summary",
                ReactorDisplaySources.MAP.get().provideFlapDisplayText(context, oneLine).size() == 1);
        DisplayTargetStats narrow = new DisplayTargetStats(8, 2, null);
        List<List<MutableComponent>> cropped = ReactorDisplaySources.MAP.get().provideFlapDisplayText(context, narrow);
        check.accept("too-narrow board says so: " + cropped.getLast().getFirst().getString().replace('§', '&'),
                cropped.getLast().getFirst().getString().contains("SMALL"));

        // Status source, each statistic.
        CompoundTag config = new CompoundTag();
        String[] expected = {"20.0K", "7.0K", null, null, "5s", "2/6", "0", "0.0"};
        for (ReactorStatusDisplaySource.Stat stat : ReactorStatusDisplaySource.Stat.values()) {
            config.putInt("Mode", stat.ordinal());
            link.setSourceConfig(config.copy());
            List<MutableComponent> lines = ReactorDisplaySources.STATUS.get().provideText(context, new DisplayTargetStats(1, 20, null));
            String value = lines.isEmpty() ? "<none>" : lines.getFirst().getString();
            String want = expected[stat.ordinal()];
            check.accept("status " + stat + " = " + value, want == null ? !value.isEmpty() : value.equals(want));
        }
        link.setSourceConfig(new CompoundTag());
    }

    private static Block cna(String id) {
        return block("create_new_age", id);
    }

    private static Block block(String namespace, String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(namespace, id));
    }
}
