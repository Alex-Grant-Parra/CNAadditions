package com.cnaadditions.selftest;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.Registration;
import com.cnaadditions.reactor.control.ReactorControllerBlock;
import com.cnaadditions.reactor.control.ReactorControllerBlockEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.antarcticgardens.cna.config.CNAConfig;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlockEntity;

/**
 * In-world check that an ordinary (unclassified) controlled core hands its heat to CNA heat vents at CNA's rate,
 * and that rods tell clients their heat rate. Seen from above (y = 0):
 * <pre>
 *   x: -1  0  1  2  3
 *   z-1        K           K = controller
 *   z0  V  F  F  F  V      F = CNA reactor rod, V = CNA heat vent
 *   z1        B            B = boron carbide control rod
 * </pre>
 */
final class VentSelfTest {
    private static final int FUEL = 200_000;
    private static BlockPos o, controller;
    private static final List<BlockPos> fuel = new ArrayList<>(), vents = new ArrayList<>();

    private VentSelfTest() {}

    static void tick(ServerLevel level, int tick, BlockPos origin, BiConsumer<String, Boolean> check) {
        switch (tick) {
            case 20 -> build(level, origin);
            case 60 -> {
                ReactorControllerBlockEntity c = controller(level);
                check.accept("plain core with a vent at each end runs under its controller: " + c.status(), c.status().operating);
                c.core().setSteadyState(1.0, fuel.size(), c.core().meanK() * fuel.size(), CnaConfig.params());
            }
            case 110 -> {
                ReactorControllerBlockEntity c = controller(level);
                double expected = fuel.size() * CNAConfig.getServer().nuclearReactorRodHeat.get() * c.core().thermalPower() * 20;
                double extracted = 0;
                for (BlockPos v : vents) extracted += level.getBlockEntity(v).saveWithoutMetadata(level.registryAccess()).getFloat("extract");
                check.accept(String.format("vents extract the controller's heat: %.0f per second, expected %.0f (%.0f%% thermal power)",
                        extracted, expected, c.core().thermalPower() * 100), Math.abs(extracted - expected) < 0.1 * expected);
                double maxRod = 0;
                for (BlockPos f : fuel) maxRod = Math.max(maxRod, rod(level, f).heat);
                check.accept(String.format("rods do not pile up heat with vents on them: hottest %.0f", maxRod), maxRod < 1000);
                CompoundTag update = rod(level, fuel.get(1)).getUpdateTag(level.registryAccess());
                float rate = update.getFloat("cnaadditions:heat_rate");
                check.accept(String.format("a rod's client update carries its heat rate: %.1f per tick", rate), rate > 1);
            }
            default -> {}
        }
    }

    private static void build(ServerLevel level, BlockPos origin) {
        o = origin;
        level.setChunkForced(o.getX() >> 4, o.getZ() >> 4, true);
        fuel.clear();
        vents.clear();
        for (int x = -2; x <= 4; x++)
            for (int y = -1; y <= 2; y++)
                for (int z = -2; z <= 2; z++)
                    level.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
        Block rodBlock = cna("reactor_rod");
        for (int x = 0; x <= 2; x++) {
            BlockPos pos = o.offset(x, 0, 0);
            level.setBlock(pos, rodBlock.defaultBlockState(), 3);
            rod(level, pos).fuel = FUEL;
            fuel.add(pos);
        }
        for (int x : new int[] {-1, 3}) {
            BlockPos pos = o.offset(x, 0, 0);
            level.setBlock(pos, cna("reactor_heat_vent").defaultBlockState(), 3);
            vents.add(pos);
        }
        level.setBlock(o.offset(1, 0, 1), Registration.BORON_CARBIDE_CONTROL_ROD.get().defaultBlockState(), 3);
        controller = o.offset(1, 0, -1);
        level.setBlock(controller, Registration.REACTOR_CONTROLLER.get().defaultBlockState().setValue(ReactorControllerBlock.FACING, Direction.NORTH), 3);
    }

    private static ReactorControllerBlockEntity controller(ServerLevel level) {
        return (ReactorControllerBlockEntity) level.getBlockEntity(controller);
    }

    private static ReactorRodBlockEntity rod(ServerLevel level, BlockPos pos) {
        return (ReactorRodBlockEntity) level.getBlockEntity(pos);
    }

    private static Block cna(String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create_new_age", id));
    }
}
