package com.cnaadditions.selftest;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.Registration;
import com.cnaadditions.reactor.physics.Params;
import com.cnaadditions.waste.WasteCaskBlockEntity;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import org.antarcticgardens.cna.content.heat.stirling.StirlingEngineBlockEntity;

/**
 * High Level Waste under Stirling Engines (columns of 1, 4 and 9 blocks at x 0, 3 and 6), two Waste Casks passing a
 * block down the grades (x 9 and 11), and the recipes that lead to boron.
 */
final class WasteSelfTest {
    private static final int[] COLUMNS = {1, 4, 9};
    private static BlockPos o;
    private static int intermediate, low;

    private WasteSelfTest() {}

    static void tick(ServerLevel level, int tick, BlockPos origin, BiConsumer<String, Boolean> check) {
        Params p = CnaConfig.params();
        switch (tick) {
            case 20 -> {
                o = origin;
                level.setChunkForced(o.getX() >> 4, o.getZ() >> 4, true);
                for (int x = -1; x <= 12; x++)
                    for (int y = -1; y <= 11; y++)
                        for (int z = -1; z <= 1; z++) level.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
                for (int c = 0; c < COLUMNS.length; c++) {
                    for (int y = 0; y < COLUMNS[c]; y++)
                        level.setBlock(o.offset(c * 3, y, 0), Registration.VITRIFIED_WASTE_BLOCK.get().defaultBlockState(), 3);
                    level.setBlock(o.offset(c * 3, COLUMNS[c], 0), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create_new_age:stirling_engine")).defaultBlockState(), 3);
                }
                for (String id : new String[] {"boron/boric_acid", "boron/boron_oxide", "boron/boron_carbide", "boron_carbide_control_rod", "waste_cask"})
                    check.accept("recipe loads: " + id, level.getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath("cnaadditions", id)).isPresent());
                level.setBlock(o.offset(9, 0, 0), Registration.WASTE_CASK.get().defaultBlockState(), 3);
                level.setBlock(o.offset(11, 0, 0), Registration.WASTE_CASK.get().defaultBlockState(), 3);
                intermediate = p.intermediateDecayTicks;
                low = p.lowDecayTicks;
                p.intermediateDecayTicks = 200;
                p.lowDecayTicks = 100;
                var cask = cask(level, 9);
                check.accept("a cask takes Cladding Scrap", cask.itemHandler().insertItem(0, new ItemStack(Registration.CLADDING_SCRAP_BLOCK.get()), false).isEmpty());
                check.accept("a cask refuses High Level Waste", !cask.insert(new ItemStack(Registration.VITRIFIED_WASTE_BLOCK.get())));
            }
            case 120 -> {
                double[] turns = {2, 8, 16};
                for (int c = 0; c < COLUMNS.length; c++) {
                    StirlingEngineBlockEntity e = engine(level, c);
                    double su = Math.abs(e.getSpeed()) * e.calculateAddedStressCapacity();
                    check.accept(String.format("an engine on %d waste blocks turns %.0f RPM for %.0f SU", COLUMNS[c], e.getSpeed(), su),
                            e.getSpeed() == turns[c] && su == 32 * turns[c]);
                }
                check.accept("nothing can be pulled from a cask while it decays", cask(level, 9).itemHandler().extractItem(0, 1, true).isEmpty());
            }
            case 121 -> level.setBlock(o.offset(3, 2, 0), Blocks.STONE.defaultBlockState(), 3);
            case 180 -> check.accept("a gap in the column counts only the blocks above it: " + engine(level, 1).getSpeed() + " RPM", engine(level, 1).getSpeed() == 2);
            case 181 -> level.setBlock(o.offset(0, 0, 0), Blocks.STONE.defaultBlockState(), 3);
            case 240 -> {
                check.accept("an engine taken off its waste stops", engine(level, 0).getSpeed() == 0);
                check.accept("the waste is still there, not corium", level.getBlockState(o.offset(6, 0, 0)).is(Registration.VITRIFIED_WASTE_BLOCK.get()));
                var cask = cask(level, 9);
                var saved = cask.saveWithoutMetadata(level.registryAccess());
                cask.loadWithComponents(saved, level.registryAccess());
                ItemStack out = cask.itemHandler().extractItem(0, 1, false);
                check.accept("Cladding Scrap decays to Low Level Waste, which then waits to be taken out: " + out,
                        out.is(Registration.LOW_LEVEL_WASTE_BLOCK.get().asItem()) && cask.count() == 0);
                check.accept("the next cask takes it", cask(level, 11).insert(out));
            }
            case 380 -> {
                ItemStack out = cask(level, 11).itemHandler().extractItem(0, 1, false);
                check.accept("Low Level Waste decays to Dark Glass: " + out, out.is(Registration.DARK_GLASS.get().asItem()));
                p.intermediateDecayTicks = intermediate;
                p.lowDecayTicks = low;
            }
            default -> {}
        }
    }

    private static StirlingEngineBlockEntity engine(ServerLevel level, int column) {
        return (StirlingEngineBlockEntity) level.getBlockEntity(o.offset(column * 3, COLUMNS[column], 0));
    }

    private static WasteCaskBlockEntity cask(ServerLevel level, int x) {
        return (WasteCaskBlockEntity) level.getBlockEntity(o.offset(x, 0, 0));
    }
}
