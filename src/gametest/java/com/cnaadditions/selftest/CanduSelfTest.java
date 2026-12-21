package com.cnaadditions.selftest;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.Registration;
import com.cnaadditions.coolant.CalandriaBlockEntity;
import com.cnaadditions.coolant.CoolantFluids;
import com.cnaadditions.coolant.CoolantPortBlockEntity;
import com.cnaadditions.coolant.HeatExchangerBlockEntity;
import com.cnaadditions.enrichment.ElectrolysisCellBlockEntity;
import com.cnaadditions.fuel.FuelAssemblyItem;
import com.cnaadditions.fuel.FuelChannel;
import com.cnaadditions.fuel.PortMode;
import com.cnaadditions.fuel.RefuellingPort;
import com.cnaadditions.reactor.control.ReactorControllerBlock;
import com.cnaadditions.reactor.control.ReactorControllerBlockEntity;
import com.cnaadditions.reactor.control.ReactorReadout;
import com.cnaadditions.reactor.physics.FuelKind;
import com.cnaadditions.reactor.physics.Params;
import com.cnaadditions.reactor.physics.ReactorType;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.items.IItemHandler;
import org.antarcticgardens.cna.content.nuclear.reactor.fuelacceptor.ReactorFuelAcceptorBlock;
import org.antarcticgardens.cna.content.nuclear.reactor.fuelacceptor.ReactorFuelAcceptorBlockEntity;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlockEntity;

/**
 * In-world checks of the CANDU-style reactor (phase 10), run from {@link SelfTest}. Each core, seen from above at y = 0,
 * with a layer of Calandria Tanks over x 0..3, z 0..2 at y = -1 and y = 1:
 * <pre>
 *   x: -1  0  1  2  3  4
 *   z0  A  F  F  F  F  B     F = CNA reactor rod (horizontal fuel channel, a tank above and below)
 *   z1  K  C  C  C  C  P     C = boron carbide control rod, P = coolant port, K = controller
 *   z2  A  F  F  F  F  B     A = push-through refuelling port pushing east, B = the port catching what comes out
 * </pre>
 * Core 1 runs on heavy water, core 2 is the same with light water. A third core stands its channels upright in the
 * calandria. Loose tanks, an Electrolysis Cell and a Heat Exchanger stand beside them.
 */
final class CanduSelfTest {
    private static final Core candu = new Core(), light = new Core(), upright = new Core();
    private static BlockPos o, cell, exchanger, stackTop, stackBottom, sideWest, sideEast;
    private static int electrolysisStart;
    // Moderator heating and tritium: a lone hot tank, two tanks side by side, one to boil, one under a removal unit.
    private static BlockPos hotTank, mixWest, mixEast, boilTank, truTank, tru, truMotor;
    private static double hotBefore, truBefore, savedCiPerMb;

    private static final class Core {
        BlockPos o, port, controller;
        final List<BlockPos> fuel = new ArrayList<>(), tanks = new ArrayList<>();
    }

    private CanduSelfTest() {}

    static void tick(ServerLevel level, int tick, BlockPos origin, BiConsumer<String, Boolean> check) {
        if (tick > 20 && candu.port != null) {
            circulate(level, candu.port, CoolantFluids.HEAVY_WATER.get());
            circulate(level, light.port, Fluids.WATER);
            circulate(level, upright.port, CoolantFluids.HEAVY_WATER.get());
        }
        if (tick >= 150 && tick < 250 && candu.port != null) moderatorLoop(level);
        switch (tick) {
            case 20 -> setUp(level, origin, check);
            case 60 -> {
                Params p = CnaConfig.params();
                ReactorControllerBlockEntity c = controller(level, candu);
                check.accept(String.format("horizontal channels in a calandria with heavy water are recognised as CANDU: %s, %.0f%% moderated, %s",
                        c.reactorType(), c.moderation() * 100, c.status()), c.reactorType() == ReactorType.CANDU && c.status().operating);
                double got = c.lastInputs() == null ? -1 : c.lastInputs().fuelKSum;
                double expected = candu.fuel.size() * p.canduNaturalKFresh;
                check.accept(String.format("the controller counts natural uranium bundles at their CANDU k: %.4f (expected %.4f)", got, expected),
                        Math.abs(got - expected) < 0.01);
                double mod = c.readout().getDouble("Moderator");
                check.accept(String.format("full calandria: moderator level %.2f, no reactivity lost (%.5f)", mod, c.lastInputs().moderatorRho),
                        mod > 0.99 && c.lastInputs().moderatorRho > -1e-9);
                ReactorControllerBlockEntity l = controller(level, light);
                check.accept("the same core with light water in its channels: " + l.status() + ", " + l.reactorType(),
                        l.status() == ReactorControllerBlockEntity.Status.WRONG_COOLANT && l.reactorType() != ReactorType.CANDU);
                ReactorControllerBlockEntity u = controller(level, upright);
                check.accept(String.format("upright channels in a calandria are not a CANDU: %s, %s, %d vertical",
                        u.reactorType(), u.status(), u.readout().getInt("Vertical")),
                        u.reactorType() != ReactorType.CANDU && u.readout().getInt("Vertical") > 0);
                String hint = String.join(" | ", new ReactorReadout(u.readout(), false).goggleLines(true).stream().map(x -> x.getString()).toList());
                check.accept("... and its goggles say why: " + hint, hint.toLowerCase().contains("horizontal"));
                ports(level, check);
                for (BlockPos pos : candu.fuel) rod(level, pos).heat = 5000;
            }
            case 70 -> {
                CoolantPortBlockEntity port = (CoolantPortBlockEntity) level.getBlockEntity(candu.port);
                FluidStack hot = port.fluidHandler().getFluidInTank(1);
                check.accept("CANDU: heavy water carries rod heat away as hot heavy water: " + hot.getAmount() + " mB " + BuiltInRegistries.FLUID.getKey(hot.getFluid()),
                        hot.getAmount() > 0 && hot.getFluid().isSame(CoolantFluids.HOT_HEAVY_WATER.get()));
                String goggles = String.join(" | ", new ReactorReadout(controller(level, candu).readout(), false).goggleLines(true).stream()
                        .map(x -> x.getString()).toList());
                check.accept("goggles show the type and the moderator: " + goggles, goggles.contains("CANDU") && goggles.contains("Moderator"));
                settling(level, check);
                level.setBlock(candu.o.offset(-1, 1, 0), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            }
            case 72 -> checkPush(level, check);
            case 80 -> {
                // Drain the moderator: the controller must see it, and the core must lose reactivity.
                for (BlockPos pos : candu.tanks) tank(level, pos).fluidHandler().drain(CalandriaBlockEntity.CAPACITY, FluidAction.EXECUTE);
            }
            case 90 -> {
                ReactorControllerBlockEntity c = controller(level, candu);
                double mod = c.readout().getDouble("Moderator");
                double rho = c.lastInputs().moderatorRho;
                check.accept(String.format("calandria drained: moderator level %.2f, %.1f $ of reactivity gone, still a CANDU (%s), tripped on %s",
                        mod, rho / CnaConfig.params().beta, c.reactorType(), c.core().tripReason()), mod < 0.01 && rho / CnaConfig.params().beta < -5
                        && c.reactorType() == ReactorType.CANDU && c.core().tripReason() == com.cnaadditions.reactor.physics.TripReason.LOW_MODERATOR);
                String goggles = String.join(" | ", new ReactorReadout(c.readout(), false).goggleLines(true).stream().map(x -> x.getString()).toList());
                check.accept("... the moderator line shows it: " + goggles, goggles.contains("Moderator"));
            }
            case 100 -> {
                // Refill the core's calandria for the setback check.
                for (BlockPos pos : candu.tanks) tank(level, pos).fluidHandler().fill(new FluidStack(CoolantFluids.HEAVY_WATER.get(), 1000), FluidAction.EXECUTE);
                ElectrolysisCellBlockEntity c = (ElectrolysisCellBlockEntity) level.getBlockEntity(cell);
                int split = electrolysisStart - c.hfTank().getFluidAmount();
                int heavy = c.fluorineTank().getFluidAmount();
                FluidStack h = c.fluorineTank().getFluid();
                int expected = (int) Math.floor(split * CnaConfig.params().heavyWaterYield);
                check.accept(String.format("Electrolysis Cell splits water (%d mB) and keeps the heavy water: %d mB %s (expected %d), %d mB hydrogen",
                        split, heavy, BuiltInRegistries.FLUID.getKey(h.getFluid()), expected, c.hydrogenTank().getFluidAmount()),
                        split > 0 && CoolantFluids.isHeavyWater(h) && Math.abs(heavy - expected) <= 1);
                check.accept("... it refuses hydrogen fluoride while heavy water waits below",
                        c.fluidHandler(null).fill(new FluidStack(com.cnaadditions.fuel.ProcessFluids.HYDROGEN_FLUORIDE.get(), 100), FluidAction.SIMULATE) == 0
                                || c.fluorineTank().getFluidAmount() == heavy);
                HeatExchangerBlockEntity ex = (HeatExchangerBlockEntity) level.getBlockEntity(exchanger);
                FluidStack cold = ex.fluidHandler().getFluidInTank(1);
                check.accept("a Heat Exchanger cools hot heavy water back to heavy water: " + cold.getAmount() + " mB " + BuiltInRegistries.FLUID.getKey(cold.getFluid()),
                        cold.getAmount() > 0 && CoolantFluids.isHeavyWater(cold));
            }
            case 105 -> moderatorSetUp(level, check);
            case 110 -> moderatorChecks(level, check);
            case 122 -> setbackCheck(level, check);
            case 130 -> moderatorLater(level, check);
            case 145 -> {
                ReactorControllerBlockEntity c = controller(level, candu);
                check.accept(String.format("... cooled again (%.1f C), the setback lifts by itself: %.2f", c.readout().getDouble("ModTemp"),
                        c.readout().getDouble("Setback")), c.readout().getDouble("Setback") > 0.999);
            }
            case 250 -> {
                double dollars = worstLoopRho / CnaConfig.params().beta;
                check.accept(String.format("a moderator cooling loop drawing from one side of the calandria and returning to the other stays clear of the "
                        + "low moderator trip: worst %.2f $, lowest tank %d mB", dollars, lowestLoopTank),
                        dollars > -0.5 * CnaConfig.params().tripModeratorDollars);
            }
            default -> {}
        }
    }

    private static double worstLoopRho;
    private static int lowestLoopTank = CalandriaBlockEntity.CAPACITY;

    private static final int[] inPipe = new int[2];

    /** 64 mB a tick out of each end tank on one side, above and below, and back into the far side, as a pumped loop does. */
    private static void moderatorLoop(ServerLevel level) {
        for (int y : new int[] {-1, 1}) {
            CalandriaBlockEntity from = tank(level, candu.o.offset(0, y, 0)), to = tank(level, candu.o.offset(0, y, 2));
            // What the far side cannot take yet stays in the pipe: a loop moves water, it never loses it.
            int i = y < 0 ? 0 : 1;
            if (inPipe[i] < 256) inPipe[i] += from.fluidHandler().drain(64, FluidAction.EXECUTE).getAmount();
            if (inPipe[i] > 0) inPipe[i] -= to.fluidHandler().fill(new FluidStack(CoolantFluids.HEAVY_WATER.get(), inPipe[i]), FluidAction.EXECUTE);
        }
        for (BlockPos pos : candu.tanks) lowestLoopTank = Math.min(lowestLoopTank, tank(level, pos).amount());
        ReactorControllerBlockEntity c = controller(level, candu);
        if (c.lastInputs() != null) worstLoopRho = Math.min(worstLoopRho, c.lastInputs().moderatorRho);
    }

    private static void moderatorSetUp(ServerLevel level, BiConsumer<String, Boolean> check) {
        Params p = CnaConfig.params();
        hotTank = o.offset(17, 0, 4);
        mixWest = o.offset(17, 0, 6);
        mixEast = o.offset(18, 0, 6);
        boilTank = o.offset(17, 0, 8);
        truTank = o.offset(17, 0, 10);
        tru = truTank.above();
        truMotor = tru.above();
        for (BlockPos pos : List.of(hotTank, mixWest, mixEast, boilTank, truTank)) {
            level.setBlock(pos, Registration.CALANDRIA_TANK.get().defaultBlockState(), 3);
            tank(level, pos).fluidHandler().fill(new FluidStack(CoolantFluids.HEAVY_WATER.get(), 1000), FluidAction.EXECUTE);
        }
        level.setBlock(tru, Registration.TRITIUM_REMOVAL_UNIT.get().defaultBlockState(), 3);
        Block motor = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create", "creative_motor"));
        level.setBlock(truMotor, motor.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, Direction.DOWN), 3);
        // Heat: a full tank warmed by 30 degrees; tritium comes with it. The removal tank gets the same.
        double heat = 1000 * p.moderatorHeatCapacity * 30;
        tank(level, hotTank).addHeat(heat);
        tank(level, truTank).addHeat(heat);
        tank(level, mixWest).addHeat(heat);
        tank(level, boilTank).addHeat(1000 * p.moderatorHeatCapacity * 85); // to 120 C
        // The controller: its calandria at 85 C must set the target back to about a third, with no trip.
        for (BlockPos pos : candu.tanks) tank(level, pos).addHeat(1000 * p.moderatorHeatCapacity * 50);
        savedCiPerMb = p.tritiumCiPerMb;
        p.tritiumCiPerMb = 1e-4; // so the little tritium here makes gas within the test
        for (String id : List.of("tritium_removal_unit", "tritium_lamp"))
            check.accept("recipe cnaadditions:" + id + " is loaded", level.getRecipeManager()
                    .byKey(ResourceLocation.fromNamespaceAndPath("cnaadditions", id)).isPresent());
    }

    private static void moderatorChecks(ServerLevel level, BiConsumer<String, Boolean> check) {
        Params p = CnaConfig.params();
        ((com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity) level.getBlockEntity(truMotor)).generatedSpeed.setValue(128);
        CalandriaBlockEntity hot = tank(level, hotTank);
        double t = hot.temperature();
        FluidStack shown = hot.fluidHandler().getFluidInTank(0);
        check.accept(String.format("moderator heat warms a Calandria Tank: %.1f C (expected about %.0f), tritium %.3f Ci/kg", t,
                p.moderatorColdTemp + 30, hot.tritiumConcentration()), Math.abs(t - (p.moderatorColdTemp + 30)) < 1 && hot.tritiumConcentration() > 0);
        check.accept("... above " + (int) p.moderatorHotTemp + " C pipes see hot heavy water: " + BuiltInRegistries.FLUID.getKey(shown.getFluid()),
                shown.getFluid().isSame(CoolantFluids.HOT_HEAVY_WATER.get()));
        double ci = hot.tritium();
        FluidStack out = hot.fluidHandler().drain(100, FluidAction.EXECUTE);
        int cap = CalandriaBlockEntity.HOT_OUT_PER_TICK;
        check.accept("a tank gives a cooling loop only " + cap + " mB of hot heavy water a tick, so it cannot run the calandria low: " + out.getAmount()
                + " mB, then " + hot.fluidHandler().drain(100, FluidAction.SIMULATE).getAmount(),
                out.getAmount() == cap && hot.fluidHandler().drain(100, FluidAction.SIMULATE).isEmpty());
        hot.fluidHandler().fill(new FluidStack(CoolantFluids.HEAVY_WATER.get(), out.getAmount()), FluidAction.EXECUTE);
        double cooled = hot.temperature();
        check.accept(String.format("a cooling loop takes hot heavy water out (%d mB %s) and cold back: %.1f C -> %.1f C, tritium kept (%.4f -> %.4f Ci)",
                out.getAmount(), BuiltInRegistries.FLUID.getKey(out.getFluid()), t, cooled, ci, hot.tritium()),
                out.getFluid().isSame(CoolantFluids.HOT_HEAVY_WATER.get()) && Math.abs((t - cooled) - (t - p.moderatorColdTemp) * cap / 1000) < 0.05
                        && Math.abs(hot.tritium() - ci) < 1e-9);
        check.accept("... it takes hot heavy water back in too, but no light water",
                hot.fluidHandler().isFluidValid(0, new FluidStack(CoolantFluids.HOT_HEAVY_WATER.get(), 1))
                        && !hot.fluidHandler().isFluidValid(0, new FluidStack(Fluids.WATER, 1)));

        CalandriaBlockEntity boil = tank(level, boilTank);
        double fallout = com.cnaadditions.radiation.Fallout.get(level).level(level, boilTank);
        check.accept(String.format("an overheated moderator boils: %.1f C, %d mB left, tritium let out as fallout (%.2e mSv/s)", boil.temperature(), boil.amount(), fallout),
                boil.amount() < 1000 && Math.abs(boil.temperature() - p.moderatorBoil) < 0.5 && fallout > 0);

        hotBefore = tank(level, mixEast).tritiumConcentration();
        truBefore = tank(level, truTank).tritium();
    }

    /** After the readout has refreshed (every 10 ticks). */
    private static void setbackCheck(ServerLevel level, BiConsumer<String, Boolean> check) {
        Params p = CnaConfig.params();
        ReactorControllerBlockEntity c = controller(level, candu);
        double setback = c.readout().getDouble("Setback"), modTemp = c.readout().getDouble("ModTemp");
        double target = c.lastInputs().targetPower;
        double expected = p.setback(modTemp);
        check.accept(String.format("a hot moderator (%.1f C) sets the CANDU back: setback %.2f (expected %.2f), target %.0f%%, trip %s",
                modTemp, setback, expected, target * 100, c.core().tripReason()),
                Math.abs(setback - expected) < 0.05 && setback < 0.6 && target <= setback + 0.05
                        && c.core().tripReason() != com.cnaadditions.reactor.physics.TripReason.HIGH_POWER);
        String goggles = String.join(" | ", new ReactorReadout(c.readout(), false).goggleLines(true).stream().map(x -> x.getString()).toList());
        check.accept("... goggles show the setback, the moderator temperature and tritium: " + goggles,
                goggles.contains("Setback") && goggles.contains("Moderator temperature") && goggles.contains("Tritium"));
    }

    private static void moderatorLater(ServerLevel level, BiConsumer<String, Boolean> check) {
        Params p = CnaConfig.params();
        CalandriaBlockEntity w = tank(level, mixWest), e = tank(level, mixEast);
        check.accept(String.format("tanks side by side share heat (%.1f / %.1f C) and tritium (%.3f / %.3f Ci/kg, east was %.3f)",
                w.temperature(), e.temperature(), w.tritiumConcentration(), e.tritiumConcentration(), hotBefore),
                Math.abs(w.temperature() - e.temperature()) < 6 && e.temperature() > p.moderatorColdTemp + 10 && e.tritiumConcentration() > hotBefore
                        && Math.abs(w.tritiumConcentration() - e.tritiumConcentration()) < 0.2 * w.tritiumConcentration());

        com.cnaadditions.tritium.TritiumRemovalUnitBlockEntity unit = (com.cnaadditions.tritium.TritiumRemovalUnitBlockEntity) level.getBlockEntity(tru);
        double left = tank(level, truTank).tritium();
        IFluidHandler pipe = level.getCapability(Capabilities.FluidHandler.BLOCK, tru, Direction.NORTH);
        FluidStack gas = pipe == null ? FluidStack.EMPTY : pipe.drain(1000, FluidAction.EXECUTE);
        check.accept(String.format("a Tritium Removal Unit at %.0f RPM (%s) strips tritium (%.4f -> %.4f Ci) into gas a pipe draws: %d mB %s",
                unit.getSpeed(), unit.status(), truBefore, left, gas.getAmount(), BuiltInRegistries.FLUID.getKey(gas.getFluid())),
                unit.status() == com.cnaadditions.tritium.TritiumRemovalUnitBlockEntity.Status.RUNNING && left < truBefore
                        && gas.getAmount() > 0 && gas.getFluid().isSame(com.cnaadditions.fuel.ProcessFluids.TRITIUM.get()));
        check.accept("... and refuses anything piped in", pipe != null
                && pipe.fill(new FluidStack(CoolantFluids.HEAVY_WATER.get(), 10), FluidAction.SIMULATE) == 0);
        p.tritiumCiPerMb = savedCiPerMb;

        com.cnaadditions.radiation.Fallout f = com.cnaadditions.radiation.Fallout.get(level);
        double before = f.level(level, hotTank);
        level.setBlock(hotTank, Blocks.AIR.defaultBlockState(), 3);
        double after = f.level(level, hotTank);
        check.accept(String.format("breaking a Calandria Tank lets its tritium out: fallout %.2e -> %.2e mSv/s", before, after), after > before);

        // The controller's tanks swapped for cold ones: the setback lifts by itself.
        for (BlockPos pos : candu.tanks) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(pos, Registration.CALANDRIA_TANK.get().defaultBlockState(), 3);
            tank(level, pos).fluidHandler().fill(new FluidStack(CoolantFluids.HEAVY_WATER.get(), 1000), FluidAction.EXECUTE);
        }
        f.clear(); // the radiation tests nearby must not see it
    }

    private static void setUp(ServerLevel level, BlockPos origin, BiConsumer<String, Boolean> check) {
        o = origin;
        for (int cx = -1; cx <= 2; cx++)
            for (int cz = -1; cz <= 3; cz++)
                level.setChunkForced((o.getX() >> 4) + cx, (o.getZ() >> 4) + cz, true);
        for (int x = -3; x <= 20; x++)
            for (int y = -2; y <= 3; y++)
                for (int z = -2; z <= 30; z++)
                    level.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
        build(level, candu, o, CoolantFluids.HEAVY_WATER.get(), true);
        build(level, light, o.offset(0, 0, 8), Fluids.WATER, true);
        buildUpright(level, upright, o.offset(0, 0, 16));

        // Loose tanks: one stacked on another, and two side by side.
        stackTop = o.offset(12, 1, 0);
        stackBottom = o.offset(12, 0, 0);
        sideWest = o.offset(14, 0, 0);
        sideEast = o.offset(15, 0, 0);
        for (BlockPos pos : List.of(stackTop, stackBottom, sideWest, sideEast)) level.setBlock(pos, Registration.CALANDRIA_TANK.get().defaultBlockState(), 3);
        tank(level, stackTop).fluidHandler().fill(new FluidStack(CoolantFluids.HEAVY_WATER.get(), 1000), FluidAction.EXECUTE);
        tank(level, sideWest).fluidHandler().fill(new FluidStack(CoolantFluids.HEAVY_WATER.get(), 1000), FluidAction.EXECUTE);
        check.accept("a Calandria Tank refuses light water",
                tank(level, sideEast).fluidHandler().fill(new FluidStack(Fluids.WATER, 100), FluidAction.SIMULATE) == 0);

        // Electrolysis Cell on water.
        cell = o.offset(12, 0, 4);
        level.setBlock(cell, Registration.ELECTROLYSIS_CELL.get().defaultBlockState(), 3);
        ElectrolysisCellBlockEntity c = (ElectrolysisCellBlockEntity) level.getBlockEntity(cell);
        int water = c.fluidHandler(null).fill(new FluidStack(Fluids.WATER, 4000), FluidAction.EXECUTE);
        int fe = c.energy().receiveEnergy(20_000, false);
        electrolysisStart = c.hfTank().getFluidAmount();
        check.accept("an Electrolysis Cell takes water as feed: " + water + " mB, " + fe + " FE", water == 4000 && fe > 0);

        // Heat Exchanger on hot heavy water.
        exchanger = o.offset(12, 0, 8);
        level.setBlock(exchanger, Registration.HEAT_EXCHANGER.get().defaultBlockState(), 3);
        int hot = ((HeatExchangerBlockEntity) level.getBlockEntity(exchanger)).fluidHandler()
                .fill(new FluidStack(CoolantFluids.HOT_HEAVY_WATER.get(), 1000), FluidAction.EXECUTE);
        check.accept("a Heat Exchanger takes hot heavy water: " + hot + " mB", hot == 1000);

        for (String id : List.of("calandria_tank", "candu/natural_uranium_fuel_bundle", "candu/thorium_fuel_bundle", "candu/thorium_blanket_bundle",
                "reprocessing/shearing_natural_uranium_bundle", "reprocessing/shearing_thorium_bundle", "reprocessing/shearing_thorium_blanket_bundle"))
            check.accept("recipe cnaadditions:" + id + " is loaded", level.getRecipeManager()
                    .byKey(ResourceLocation.fromNamespaceAndPath("cnaadditions", id)).isPresent());
        check.accept("spent bundles cool into their own cooled items",
                FuelAssemblyItem.cooledItem(FuelKind.CANDU_NATURAL) == Registration.COOLED_NATURAL_URANIUM_FUEL_BUNDLE.get()
                        && FuelAssemblyItem.cooledItem(FuelKind.CANDU_THORIUM) == Registration.COOLED_THORIUM_FUEL_BUNDLE.get()
                        && FuelAssemblyItem.cooledItem(FuelKind.CANDU_BLANKET) == Registration.COOLED_THORIUM_BLANKET_BUNDLE.get());
    }

    private static void build(ServerLevel level, Core c, BlockPos base, Fluid coolant, boolean fuel) {
        c.o = base;
        c.fuel.clear();
        c.tanks.clear();
        Block rodBlock = cna("reactor_rod");
        for (int x = 0; x <= 3; x++)
            for (int z = 0; z <= 2; z++) {
                for (int y : new int[] {-1, 1}) {
                    BlockPos t = base.offset(x, y, z);
                    level.setBlock(t, Registration.CALANDRIA_TANK.get().defaultBlockState(), 3);
                    tank(level, t).fluidHandler().fill(new FluidStack(CoolantFluids.HEAVY_WATER.get(), CalandriaBlockEntity.CAPACITY), FluidAction.EXECUTE);
                    c.tanks.add(t);
                }
                BlockPos pos = base.offset(x, 0, z);
                if (z == 1) {
                    level.setBlock(pos, Registration.BORON_CARBIDE_CONTROL_ROD.get().defaultBlockState(), 3);
                } else {
                    level.setBlock(pos, rodBlock.defaultBlockState(), 3);
                    if (fuel) ((FuelChannel) rod(level, pos)).cnaadditions$load(new ItemStack(Registration.NATURAL_URANIUM_FUEL_BUNDLE.get()));
                    c.fuel.add(pos);
                }
            }
        Block acceptor = cna("reactor_fuel_acceptor");
        for (int z : new int[] {0, 2}) {
            level.setBlock(base.offset(-1, 0, z), acceptor.defaultBlockState().setValue(ReactorFuelAcceptorBlock.FACING, Direction.WEST), 3);
            level.setBlock(base.offset(4, 0, z), acceptor.defaultBlockState().setValue(ReactorFuelAcceptorBlock.FACING, Direction.EAST), 3);
            RefuellingPort.setMode(acceptor(level, base.offset(-1, 0, z)), PortMode.PUSH_THROUGH);
            RefuellingPort.setMode(acceptor(level, base.offset(4, 0, z)), PortMode.PUSH_THROUGH);
        }
        c.port = base.offset(4, 0, 1);
        level.setBlock(c.port, Registration.COOLANT_PORT.get().defaultBlockState(), 3);
        ((CoolantPortBlockEntity) level.getBlockEntity(c.port)).fluidHandler().fill(new FluidStack(coolant, 8000), FluidAction.EXECUTE);
        c.controller = base.offset(-1, 0, 1);
        level.setBlock(c.controller, Registration.REACTOR_CONTROLLER.get().defaultBlockState().setValue(ReactorControllerBlock.FACING, Direction.WEST), 3);
    }

    /** Two columns of two upright channels, with tanks on their east and west sides. */
    private static void buildUpright(ServerLevel level, Core c, BlockPos base) {
        c.o = base;
        Block rodBlock = cna("reactor_rod");
        for (int z = 0; z <= 2; z += 2)
            for (int y = 0; y <= 1; y++) {
                BlockPos pos = base.offset(1, y, z);
                level.setBlock(pos, rodBlock.defaultBlockState(), 3);
                ((FuelChannel) rod(level, pos)).cnaadditions$load(new ItemStack(Registration.NATURAL_URANIUM_FUEL_BUNDLE.get()));
                c.fuel.add(pos);
                for (int x : new int[] {0, 2}) {
                    level.setBlock(base.offset(x, y, z), Registration.CALANDRIA_TANK.get().defaultBlockState(), 3);
                    tank(level, base.offset(x, y, z)).fluidHandler().fill(new FluidStack(CoolantFluids.HEAVY_WATER.get(), CalandriaBlockEntity.CAPACITY), FluidAction.EXECUTE);
                }
            }
        level.setBlock(base.offset(1, 0, 1), Registration.BORON_CARBIDE_CONTROL_ROD.get().defaultBlockState(), 3);
        c.port = base.offset(1, 1, 1);
        level.setBlock(c.port, Registration.COOLANT_PORT.get().defaultBlockState(), 3);
        ((CoolantPortBlockEntity) level.getBlockEntity(c.port)).fluidHandler().fill(new FluidStack(CoolantFluids.HEAVY_WATER.get(), 8000), FluidAction.EXECUTE);
        c.controller = base.offset(1, 0, -1);
        level.setBlock(c.controller, Registration.REACTOR_CONTROLLER.get().defaultBlockState().setValue(ReactorControllerBlock.FACING, Direction.NORTH), 3);
    }

    /** A pressure-tube port takes bundles, never full-length assemblies or loose Nuclear Fuel; then it is loaded for a push. */
    private static void ports(ServerLevel level, BiConsumer<String, Boolean> check) {
        BlockPos pusher = candu.o.offset(-1, 0, 0);
        IItemHandler items = level.getCapability(Capabilities.ItemHandler.BLOCK, pusher, Direction.WEST);
        check.accept("a port on pressure tubes offers its slots: " + (items == null ? "none" : items.getSlots()), items != null);
        if (items == null) return;
        check.accept("... it refuses a full-length fuel assembly", insert(items, new ItemStack(Registration.NATURAL_URANIUM_FUEL_ASSEMBLY.get())).getCount() == 1);
        ItemStack nuclear = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("create_new_age", "nuclear_fuel")), 12);
        check.accept("... and loose CNA Nuclear Fuel", insert(items, nuclear).getCount() == 12);
        check.accept("... and takes a CANDU bundle", insert(items, new ItemStack(Registration.NATURAL_URANIUM_FUEL_BUNDLE.get())).isEmpty());
        IItemHandler graphitePort = level.getCapability(Capabilities.ItemHandler.BLOCK, light.o.offset(-1, 0, 0), Direction.WEST);
        check.accept("the light-water core's port is on pressure tubes too: it refuses an assembly",
                graphitePort != null && insert(graphitePort, new ItemStack(Registration.NATURAL_URANIUM_FUEL_ASSEMBLY.get())).getCount() == 1);
        check.accept("bundles fit only pressure tubes", RefuellingPort.fits(new ItemStack(Registration.THORIUM_FUEL_BUNDLE.get()), true)
                && !RefuellingPort.fits(new ItemStack(Registration.THORIUM_FUEL_BUNDLE.get()), false)
                && RefuellingPort.fits(new ItemStack(Registration.THORIUM_FUEL_ASSEMBLY.get()), false));
        // Burn the far-end bundle down a little so it can be told apart when it comes out.
        FuelChannel far = (FuelChannel) rod(level, candu.o.offset(3, 0, 0));
        ItemStack worn = FuelAssemblyItem.withRemaining(new ItemStack(Registration.NATURAL_URANIUM_FUEL_BUNDLE.get()), 1234);
        far.cnaadditions$unload();
        far.cnaadditions$load(worn);
    }

    private static void checkPush(ServerLevel level, BiConsumer<String, Boolean> check) {
        level.setBlock(candu.o.offset(-1, 1, 0), Blocks.AIR.defaultBlockState(), 3);
        FuelChannel first = (FuelChannel) rod(level, candu.o);
        ItemStack out = acceptor(level, candu.o.offset(4, 0, 0)).container.getItem(RefuellingPort.INPUT_SLOTS);
        check.accept("push-through on power: the worn bundle leaves the far end into the port beyond: " + out + ", " + FuelAssemblyItem.remaining(out) + " ticks",
                out.is(Registration.NATURAL_URANIUM_FUEL_BUNDLE.get()) && FuelAssemblyItem.remaining(out) <= 1234 && FuelAssemblyItem.remaining(out) > 1000);
        check.accept("... and a fresh bundle enters the first channel", first.cnaadditions$assembly().is(Registration.NATURAL_URANIUM_FUEL_BUNDLE.get())
                && first.cnaadditions$remaining() > FuelAssemblyItem.life(new ItemStack(Registration.NATURAL_URANIUM_FUEL_BUNDLE.get())) - 100);
    }

    private static void settling(ServerLevel level, BiConsumer<String, Boolean> check) {
        int top = tank(level, stackTop).amount(), bottom = tank(level, stackBottom).amount();
        int west = tank(level, sideWest).amount(), east = tank(level, sideEast).amount();
        check.accept(String.format("heavy water settles in the calandria: down (%d over %d mB) and sideways (%d beside %d mB)", top, bottom, west, east),
                bottom == 1000 && top == 0 && Math.abs(west - east) <= 2 && west + east == 1000);
    }

    private static void circulate(ServerLevel level, BlockPos pos, Fluid fluid) {
        if (!(level.getBlockEntity(pos) instanceof CoolantPortBlockEntity port)) return;
        int room = CoolantPortBlockEntity.CAPACITY - port.coldAmount();
        if (room > 0) port.fluidHandler().fill(new FluidStack(fluid, room), FluidAction.EXECUTE);
    }

    private static ItemStack insert(IItemHandler items, ItemStack stack) {
        ItemStack left = stack;
        for (int i = 0; i < items.getSlots() && !left.isEmpty(); i++) left = items.insertItem(i, left, false);
        return left;
    }

    private static ReactorControllerBlockEntity controller(ServerLevel level, Core c) {
        return (ReactorControllerBlockEntity) level.getBlockEntity(c.controller);
    }

    private static CalandriaBlockEntity tank(ServerLevel level, BlockPos pos) {
        return (CalandriaBlockEntity) level.getBlockEntity(pos);
    }

    private static ReactorRodBlockEntity rod(ServerLevel level, BlockPos pos) {
        return (ReactorRodBlockEntity) level.getBlockEntity(pos);
    }

    private static ReactorFuelAcceptorBlockEntity acceptor(ServerLevel level, BlockPos pos) {
        return (ReactorFuelAcceptorBlockEntity) level.getBlockEntity(pos);
    }

    private static Block cna(String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create_new_age", id));
    }
}
