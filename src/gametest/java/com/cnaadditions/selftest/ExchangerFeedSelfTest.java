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
import org.antarcticgardens.cna.content.heat.HeatBlockEntity;
import org.antarcticgardens.cna.content.heat.heater.HeaterBlock;

/**
 * A Heat Exchanger fed endless steam feeds a 5 x 9 grid of CNA Heaters through one heat pipe and a column of pipes
 * (a player's build that starved under CNA's heat averaging alone), seen from above:
 * <pre>
 *   x:  0  1  2..6
 *       .  P  H H H H H     z -4 .. 4: heaters at x 2..6
 *       E  P  H H H H H     E = exchanger (z 0), P = heat pipes at x 1, z -3..3
 * </pre>
 * Every heater must be kept seething and the steam used must match their demand; on 60% of the heat they want, the
 * exchanger must count only the heaters really seething. Also checks that a reactor whose
 * coolant ports run out of room for hot coolant trips for that reason, not for low coolant.
 */
final class ExchangerFeedSelfTest {
    private static final List<BlockPos> heaters = new ArrayList<>();
    private static BlockPos exchanger;
    private static int fewestSeething = Integer.MAX_VALUE;
    /** Null until sampled, empty while every sample matched, else the first mismatch. */
    private static String starvedMismatch, starvedSample;

    private ExchangerFeedSelfTest() {}

    static void tick(ServerLevel level, int tick, BlockPos o, BiConsumer<String, Boolean> check) {
        if (tick == 20) {
            build(level, o);
            tripReasons(check);
        }
        if (tick < 21 || exchanger == null || !(level.getBlockEntity(exchanger) instanceof HeatExchangerBlockEntity ex)) return;
        double want = heaters.size() * 500 * CNAConfig.getServer().heaterRequiredHeatMultiplier.get();
        // Endless steam, then after tick 240 only 60% of the heat the heaters want.
        int steam = tick <= 240 ? HeatExchangerBlockEntity.CAPACITY
                : (int) Math.round(0.6 * want / 20 / CnaConfig.params().waterHeatPerMb);
        if (tick == 241) {
            // Start the starved phase with no steam backlog and no heat stored in the grid.
            level.setBlock(exchanger, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(exchanger, Registration.HEAT_EXCHANGER.get().defaultBlockState(), 3);
            for (int x = 1; x <= 6; x++)
                for (int z = -4; z <= 4; z++)
                    if (level.getBlockEntity(o.offset(x, 0, z)) instanceof HeatBlockEntity hbe) hbe.setHeat(0);
            if (!(level.getBlockEntity(exchanger) instanceof HeatExchangerBlockEntity fresh)) return;
            ex = fresh;
        }
        ex.fluidHandler().fill(new FluidStack(CoolantFluids.STEAM.get(), steam), FluidAction.EXECUTE);
        ex.fluidHandler().drain(HeatExchangerBlockEntity.CAPACITY, FluidAction.EXECUTE);
        // Sample each second, just after the heaters' update, over the last five seconds.
        if (tick >= 140 && tick < 240 && level.getGameTime() % 20 == 1) {
            int now = 0;
            for (BlockPos pos : heaters)
                if (level.getBlockState(pos).getValue(HeaterBlock.STRENGTH) == HeatLevel.SEETHING) now++;
            fewestSeething = Math.min(fewestSeething, now);
        }
        // Starved: the exchanger's count must be the heaters really seething, which is no longer all of them. Heaters
        // change level only on game ticks divisible by 20; by now the exchanger has counted the last change.
        if (tick >= 340 && tick < 400 && level.getGameTime() % 20 == 19) {
            int now = 0;
            for (BlockPos pos : heaters)
                if (level.getBlockState(pos).getValue(HeaterBlock.STRENGTH) == HeatLevel.SEETHING) now++;
            if (now != ex.heatersFed() || now == heaters.size()) starvedMismatch = String.format("%d seething, %d counted", now, ex.heatersFed());
            else if (starvedMismatch == null) starvedMismatch = "";
            starvedSample = String.format("%d/%d seething", now, heaters.size());
        }
        if (tick == 400)
            check.accept("... on 60% of the heat it counts only the heaters really seething: "
                    + (starvedMismatch == null || starvedMismatch.isEmpty() ? starvedSample : starvedMismatch),
                    "".equals(starvedMismatch));
        if (tick == 240) {
            int seething = fewestSeething;
            check.accept(String.format("exchanger feeds a 5x9 heater grid through one pipe: at least %d/%d heaters seething over 5 s, %d fed",
                    seething, heaters.size(), ex.heatersFed()), seething == heaters.size() && ex.heatersFed() == heaters.size());
            check.accept(String.format("... converting %d mB/s, %.0f heat/s for heaters wanting %.0f", ex.mbPerSecond(), ex.heatPerSecond(), want),
                    ex.heatPerSecond() >= want * 0.95 && ex.heatPerSecond() <= want * 1.15);
        }
    }

    private static void tripReasons(BiConsumer<String, Boolean> check) {
        Params p = CnaConfig.params();
        check.accept("heat exchanger comparator: 1 level per 500 heat/s, any flow reads at least 1, capped at 15",
                HeatExchangerBlockEntity.comparatorLevel(0) == 0 && HeatExchangerBlockEntity.comparatorLevel(1) == 1
                        && HeatExchangerBlockEntity.comparatorLevel(500) == 1 && HeatExchangerBlockEntity.comparatorLevel(501) == 2
                        && HeatExchangerBlockEntity.comparatorLevel(6300) == 13 && HeatExchangerBlockEntity.comparatorLevel(1e6f) == 15);
        for (boolean hotFull : new boolean[] {true, false}) {
            ReactorCore core = new ReactorCore();
            ReactorCore.Inputs in = new ReactorCore.Inputs();
            in.type = ReactorType.RBMK;
            in.fuelledRods = 16;
            in.fuelKSum = 16 * p.legacyKFresh;
            in.targetPower = 1;
            in.portFlow = 16 * p.rbmkCirculation;
            if (hotFull) in.outletRoom = p.tripCoolantLevel / 2;
            core.setSteadyState(1, in.fuelledRods, in.fuelKSum, p);
            core.step(in, p);
            if (!hotFull) {
                in.portFlow = 0; // the pumps stop
                for (int t = 0; t < 60 && !core.tripped(); t++) core.step(in, p);
            }
            // With no flow the RBMK voids; its power may rise past the high-power trip before low flow's averaged signal acts.
            boolean expected = hotFull ? core.tripReason() == TripReason.HOT_COOLANT_BACKUP
                    : core.tripReason() == TripReason.LOW_FLOW || core.tripReason() == TripReason.HIGH_POWER;
            check.accept("coolant ports " + (hotFull ? "full of hot coolant" : "with no flow") + " trip as " + core.tripReason(),
                    core.tripped() && expected);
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
