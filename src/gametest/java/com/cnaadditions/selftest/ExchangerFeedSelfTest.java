package com.cnaadditions.selftest;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.Registration;
import com.cnaadditions.coolant.CoolantFluids;
import com.cnaadditions.coolant.HeatExchangerBlockEntity;
import com.cnaadditions.reactor.physics.Params;
import com.cnaadditions.reactor.physics.ReactorCore;
import com.cnaadditions.reactor.physics.ReactorType;
import com.cnaadditions.reactor.physics.TripReason;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import org.antarcticgardens.cna.config.CNAConfig;
import org.antarcticgardens.cna.content.heat.heater.HeaterBlock;

/**
 * A Heat Exchanger fed endless steam feeds a 5 x 9 grid of CNA Heaters through one heat pipe and a column of pipes
 * (a player's build that starved under CNA's heat averaging alone), seen from above:
 * <pre>
 *   x:  0  1  2..6
 *       .  P  H H H H H     z -4 .. 4: heaters at x 2..6
 *       E  P  H H H H H     E = exchanger (z 0), P = heat pipes at x 1, z -3..3
 * </pre>
 * Every heater must be kept seething and the steam used must match their demand. Also checks that a reactor whose
 * coolant ports run out of room for hot coolant trips for that reason, not for low coolant.
 */
final class ExchangerFeedSelfTest {
    private static final List<BlockPos> heaters = new ArrayList<>();
    private static BlockPos exchanger;
    private static int fewestSeething = Integer.MAX_VALUE;

    private ExchangerFeedSelfTest() {}

    static void tick(ServerLevel level, int tick, BlockPos o, BiConsumer<String, Boolean> check) {
        if (tick == 20) {
            build(level, o);
            tripReasons(check);
        }
        if (tick < 21 || exchanger == null || !(level.getBlockEntity(exchanger) instanceof HeatExchangerBlockEntity ex)) return;
        ex.fluidHandler().fill(new FluidStack(CoolantFluids.STEAM.get(), HeatExchangerBlockEntity.CAPACITY), FluidAction.EXECUTE);
        ex.fluidHandler().drain(HeatExchangerBlockEntity.CAPACITY, FluidAction.EXECUTE);
        // Sample each second, just after the heaters' update, over the last five seconds.
        if (tick >= 140 && tick < 240 && level.getGameTime() % 20 == 1) {
            int now = 0;
            for (BlockPos pos : heaters)
                if (level.getBlockState(pos).getValue(HeaterBlock.STRENGTH) == HeatLevel.SEETHING) now++;
            fewestSeething = Math.min(fewestSeething, now);
        }
        if (tick == 240) {
            int seething = fewestSeething;
            double want = heaters.size() * 500 * CNAConfig.getServer().heaterRequiredHeatMultiplier.get();
            check.accept(String.format("exchanger feeds a 5x9 heater grid through one pipe: at least %d/%d heaters seething over 5 s, %d fed",
                    seething, heaters.size(), ex.heatersFed()), seething == heaters.size() && ex.heatersFed() == heaters.size());
            check.accept(String.format("... converting %d mB/s, %.0f heat/s for heaters wanting %.0f", ex.mbPerSecond(), ex.heatPerSecond(), want),
                    ex.heatPerSecond() >= want * 0.95 && ex.heatPerSecond() <= want * 1.15);
        }
    }

    private static void tripReasons(BiConsumer<String, Boolean> check) {
        Params p = CnaConfig.params();
        for (boolean hotFull : new boolean[] {true, false}) {
            ReactorCore core = new ReactorCore();
            ReactorCore.Inputs in = new ReactorCore.Inputs();
            in.type = ReactorType.RBMK;
            in.fuelledRods = 16;
            in.fuelKSum = 16 * p.legacyKFresh;
            in.targetPower = 1;
            in.coolantMargin = p.tripCoolantLevel / 2;
            in.hotSideFull = hotFull;
            core.setSteadyState(1, in.fuelledRods, in.fuelKSum, p);
            core.step(in, p);
            TripReason expected = hotFull ? TripReason.HOT_COOLANT_BACKUP : TripReason.LOW_COOLANT;
            check.accept("coolant ports " + (hotFull ? "full of hot coolant" : "short of cold coolant") + " trip as " + core.tripReason(),
                    core.tripped() && core.tripReason() == expected);
        }
    }

    private static void build(ServerLevel level, BlockPos o) {
        heaters.clear();
        for (int cx = -1; cx <= 1; cx++)
            for (int cz = -1; cz <= 1; cz++)
                level.setChunkForced((o.getX() >> 4) + cx, (o.getZ() >> 4) + cz, true);
        for (int x = -1; x <= 7; x++)
            for (int y = -1; y <= 1; y++)
                for (int z = -5; z <= 5; z++)
                    level.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
        exchanger = o;
        level.setBlock(exchanger, Registration.HEAT_EXCHANGER.get().defaultBlockState(), 3);
        Block pipe = cna("heat_pipe"), heater = cna("heater");
        for (int z = -3; z <= 3; z++) level.setBlock(o.offset(1, 0, z), pipe.defaultBlockState(), 3);
        for (int x = 2; x <= 6; x++)
            for (int z = -4; z <= 4; z++) {
                BlockPos pos = o.offset(x, 0, z);
                level.setBlock(pos, heater.defaultBlockState(), 3);
                heaters.add(pos);
            }
        // Let the pipes pick up their connections.
        for (int z = -3; z <= 3; z++) {
            BlockPos pos = o.offset(1, 0, z);
            level.setBlock(pos, Block.updateFromNeighbourShapes(level.getBlockState(pos), level, pos), 3);
        }
    }

    private static Block cna(String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create_new_age", id));
    }
}
