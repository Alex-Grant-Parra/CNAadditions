package com.cnaadditions.selftest;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.Registration;
import com.cnaadditions.coolant.CoolantFluids;
import com.cnaadditions.coolant.CoolantPortBlockEntity;
import com.cnaadditions.coolant.EmergencyRadiatorBlockEntity;
import com.cnaadditions.coolant.HeatExchangerBlockEntity;
import com.cnaadditions.fuel.FuelChannel;
import net.minecraft.world.item.ItemStack;
import com.cnaadditions.reactor.control.ReactorControllerBlock;
import com.cnaadditions.reactor.control.ReactorControllerBlockEntity;
import com.cnaadditions.reactor.control.ReactorReadout;
import com.cnaadditions.reactor.physics.Params;
import com.cnaadditions.reactor.physics.CoolantLoop;
import com.cnaadditions.reactor.physics.ReactorType;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlockEntity;
import org.antarcticgardens.cna.content.nuclear.reactor.vent.ReactorHeatVentBlockEntity;

/**
 * In-world checks of reactor types and coolant, run from {@link SelfTest}. Two graphite cores, seen from above
 * (y = 0..1), one with water (RBMK-style) and one with TFMG carbon dioxide (Magnox-style):
 * <pre>
 *   x: -1  0  1  2  3  4  5
 *   z0     G  F  G  F  G        F = CNA reactor rod (fuel channel), G = graphite block
 *   z1  P  F  C  F  C  F  K     C = boron carbide control rod, K = controller
 *   z2     G  F  G  F  G        P = coolant port (y 0), V = CNA heat vent (y 1, above P)
 * </pre>
 * Every channel touches graphite on two faces. A lone Heat Exchanger and a lone Emergency Radiator stand beside them.
 */
final class TypesSelfTest {
    private static final int FUEL = 200_000;
    private static final Core rbmk = new Core(), magnox = new Core();
    private static int coldBefore, hotBefore;
    private static BlockPos exchanger, radiator;
    private static Fluid co2 = Fluids.EMPTY;

    private static final class Core {
        BlockPos o, port, vent, controller;
        final List<BlockPos> fuel = new ArrayList<>();
        double fuelBefore;
        double powerTicks;
    }

    private TypesSelfTest() {}

    static void tick(ServerLevel level, int tick, BlockPos origin, BiConsumer<String, Boolean> check) {
        // Feed pumps keep the inlets full (the RBMK's stop at tick 100: from then on its port only loses what boils).
        if (tick > 20 && rbmk.port != null) {
            if (tick < 100) circulate(level, rbmk.port, Fluids.WATER, false);
            if (co2 != Fluids.EMPTY) circulate(level, magnox.port, co2, true);
        }
        if (tick > 140 && tick <= 160) {
            sumPower(level, rbmk);
            sumPower(level, magnox);
        }
        switch (tick) {
            case 20 -> {
                for (int cx = -1; cx <= 1; cx++)
                    for (int cz = -1; cz <= 2; cz++)
                        level.setChunkForced((origin.getX() >> 4) + cx, (origin.getZ() >> 4) + cz, true);
                co2 = BuiltInRegistries.FLUID.get(ResourceLocation.fromNamespaceAndPath("tfmg", "carbon_dioxide"));
                build(level, rbmk, origin, new FluidStack(Fluids.WATER, 8000));
                build(level, magnox, origin.offset(0, 0, 8), co2 == Fluids.EMPTY ? FluidStack.EMPTY : new FluidStack(co2, 8000));
                exchanger = origin.offset(10, 0, 4);
                level.setBlock(exchanger, Blocks.AIR.defaultBlockState(), 3); // the test world is kept between runs
                level.setBlock(exchanger, Registration.HEAT_EXCHANGER.get().defaultBlockState(), 3);
                radiator = origin.offset(12, 0, 4);
                level.setBlock(radiator, Blocks.AIR.defaultBlockState(), 3);
                level.setBlock(radiator, Registration.EMERGENCY_RADIATOR.get().defaultBlockState(), 3);
                fluidRules(level, check);
                for (String id : List.of("graphite", "graphite_block", "graphite_from_block", "coolant_port", "heat_exchanger", "emergency_radiator"))
                    check.accept("recipe cnaadditions:" + id + " is loaded", level.getRecipeManager()
                            .byKey(ResourceLocation.fromNamespaceAndPath("cnaadditions", id)).isPresent());
            }
            case 100 -> {
                check.accept("TFMG carbon dioxide is in the coolant tag: " + BuiltInRegistries.FLUID.getKey(co2),
                        co2 != Fluids.EMPTY && CoolantFluids.cold(ReactorType.Coolant.CARBON_DIOXIDE) == co2);
                classified(level, check, rbmk, ReactorType.RBMK);
                classified(level, check, magnox, ReactorType.MAGNOX);
                // Heat the rods: only the coolant may take it away (the vent above the port must not).
                for (BlockPos pos : rbmk.fuel) rod(level, pos).heat = 5000;
                coldBefore = port(level, rbmk).coldAmount();
                hotBefore = port(level, rbmk).hotAmount();
            }
            case 120 -> {
                double mean = 0;
                for (BlockPos pos : rbmk.fuel) mean += rod(level, pos).heat;
                mean /= rbmk.fuel.size();
                CoolantPortBlockEntity port = port(level, rbmk);
                check.accept(String.format("RBMK: coolant carries rod heat away (mean 5000 -> %.0f in 1 s)", mean), mean < 4800);
                check.accept(String.format("... boiling water to steam in the port: %d mB water, %d mB steam", port.coldAmount(), port.hotAmount()),
                        port.hotAmount() > 0 && port.fluidHandler().getFluidInTank(1).getFluid().isSame(CoolantFluids.STEAM.get()));
                float vent = ((ReactorHeatVentBlockEntity) level.getBlockEntity(rbmk.vent)).getHeat();
                check.accept("a heat vent takes no heat from coolant-cooled rods: vent heat " + vent, vent == 0);
                String goggles = String.join(" | ", new ReactorReadout(controller(level, rbmk).readout(), false).goggleLines(true).stream()
                        .map(c -> c.getString()).toList());
                check.accept("goggles show type, coolant and steam void: " + goggles,
                        goggles.contains("RBMK") && goggles.contains("Coolant") && goggles.contains("void"));
            }
            case 140 -> {
                // Unheated water stays in the port: it loses only what became steam, however much flows.
                CoolantPortBlockEntity port = port(level, rbmk);
                int lost = coldBefore - port.coldAmount(), steam = port.hotAmount() - hotBefore;
                check.accept(String.format("RBMK port with no feed for 2 s: %d mB water used, %d mB steam made, %d mB still in the port",
                        lost, steam, port.coldAmount()), lost == steam && port.coldAmount() > CoolantPortBlockEntity.CAPACITY / 2);
                for (Core c : new Core[] {rbmk, magnox}) {
                    c.fuelBefore = totalFuel(level, c);
                    c.powerTicks = 0;
                }
            }
            case 160 -> {
                Params p = CnaConfig.params();
                double rb = (rbmk.fuelBefore - totalFuel(level, rbmk)) / Math.max(rbmk.powerTicks, 1e-12) / rbmk.fuel.size();
                double mx = (magnox.fuelBefore - totalFuel(level, magnox)) / Math.max(magnox.powerTicks, 1e-12) / magnox.fuel.size();
                check.accept(String.format("RBMK burns %.2f ticks of fuel per channel per full-power tick (rated life x%.1f)", rb, p.rbmkLife),
                        Math.abs(rb - 1 / p.rbmkLife) < 0.01);
                check.accept(String.format("MAGNOX burns %.2f (fuel lasts x%.1f)", mx, p.magnoxLife), Math.abs(mx - 1 / p.magnoxLife) < 0.01);
                // Coolant pump failure: the RBMK's port runs dry.
                port(level, rbmk).takeCold(8000);
            }
            case 165 -> exchangerRun(level);
            case 220 -> {
                radiatorDone(level, check);
                ReactorControllerBlockEntity c = controller(level, rbmk);
                // The core sits near zero power here, below where the low-flow trip acts (the physics tests cover the trip).
                // Its flow reading is averaged over 2 s, so 3 s after the port ran dry it has fallen to about a fifth.
                double flow = c.readout().getDouble("Flow");
                double full = CnaConfig.params().maxFlowMultiple * CoolantLoop.nominalFlow(ReactorType.RBMK, CnaConfig.params()) * rbmk.fuel.size();
                check.accept(String.format("RBMK pumps stop and the port runs dry: the controller's flow reading falls from %.0f to %.1f mB/t", full, flow),
                        flow >= 0 && flow < full * 0.35);
                // A second port holding the other coolant makes the reactor's coolant ambiguous.
                BlockPos second = rbmk.o.offset(5, 1, 1);
                level.setBlock(second, Registration.COOLANT_PORT.get().defaultBlockState(), 3);
                if (co2 != Fluids.EMPTY) ((CoolantPortBlockEntity) level.getBlockEntity(second)).fluidHandler().fill(new FluidStack(co2, 1000), FluidAction.EXECUTE);
            }
            case 175 -> {
                exchangerChecks(level, check);
                // Natural uranium in one Magnox channel: the controller must count it at its Magnox k.
                FuelChannel ch = (FuelChannel) rod(level, magnox.fuel.getFirst());
                ch.cnaadditions$unload();
                ch.cnaadditions$load(new ItemStack(Registration.NATURAL_URANIUM_FUEL_ASSEMBLY.get()));
                FuelChannel leu = (FuelChannel) rod(level, magnox.fuel.get(1));
                leu.cnaadditions$unload();
                leu.cnaadditions$load(new ItemStack(Registration.LEU2_FUEL_ASSEMBLY.get()));
            }
            case 180 -> {
                Params p = CnaConfig.params();
                ReactorControllerBlockEntity c = controller(level, magnox);
                double legacy = 0;
                for (BlockPos pos : magnox.fuel.subList(2, magnox.fuel.size()))
                    legacy += p.legacyK(((FuelChannel) rod(level, pos)).cnaadditions$burnup());
                double got = c.lastInputs() == null ? -1 : c.lastInputs().fuelKSum - legacy;
                double expected = p.naturalKFresh + p.leu2KFresh * p.leu2MagnoxFactor;
                check.accept(String.format("Magnox controller counts fresh natural uranium and LEU 2%% assemblies at their graphite-CO2 k: %.4f (expected %.4f)",
                        got, expected), Math.abs(got - expected) < 1e-3);
            }
            case 300 -> {
                ReactorControllerBlockEntity c = controller(level, rbmk);
                check.accept("ports holding water and CO2 in one reactor: " + c.status(), c.status() == ReactorControllerBlockEntity.Status.MIXED_COOLANT);
            }
            default -> {}
        }
    }

    private static void circulate(ServerLevel level, BlockPos pos, Fluid fluid, boolean drainHot) {
        if (!(level.getBlockEntity(pos) instanceof CoolantPortBlockEntity port)) return;
        int room = CoolantPortBlockEntity.CAPACITY - port.coldAmount();
        if (room > 0) port.fluidHandler().fill(new FluidStack(fluid, room), FluidAction.EXECUTE);
        if (drainHot) port.fluidHandler().drain(CoolantPortBlockEntity.CAPACITY, FluidAction.EXECUTE);
    }

    private static void build(ServerLevel level, Core c, BlockPos o, FluidStack coolant) {
        c.o = o;
        c.fuel.clear();
        for (int x = -2; x <= 7; x++)
            for (int y = -1; y <= 3; y++)
                for (int z = -1; z <= 3; z++)
                    level.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
        Block rodBlock = cna("reactor_rod");
        for (int y = 0; y <= 1; y++) {
            for (int x = 0; x <= 4; x++) {
                for (int z = 0; z <= 2; z++) {
                    BlockPos pos = o.offset(x, y, z);
                    boolean fuel = (x + z) % 2 == 1;
                    if (fuel) {
                        level.setBlock(pos, rodBlock.defaultBlockState(), 3);
                        rod(level, pos).fuel = FUEL;
                        c.fuel.add(pos);
                    } else if (z == 1) {
                        level.setBlock(pos, Registration.BORON_CARBIDE_CONTROL_ROD.get().defaultBlockState(), 3);
                    } else {
                        level.setBlock(pos, Registration.GRAPHITE_BLOCK.get().defaultBlockState(), 3);
                    }
                }
            }
        }
        c.port = o.offset(-1, 0, 1);
        c.vent = o.offset(-1, 1, 1);
        level.setBlock(c.port, Registration.COOLANT_PORT.get().defaultBlockState(), 3);
        level.setBlock(c.vent, cna("reactor_heat_vent").defaultBlockState(), 3);
        if (!coolant.isEmpty()) ((CoolantPortBlockEntity) level.getBlockEntity(c.port)).fluidHandler().fill(coolant, FluidAction.EXECUTE);
        c.controller = o.offset(5, 0, 1);
        level.setBlock(c.controller, Registration.REACTOR_CONTROLLER.get().defaultBlockState().setValue(ReactorControllerBlock.FACING, Direction.EAST), 3);
    }

    private static void classified(ServerLevel level, BiConsumer<String, Boolean> check, Core c, ReactorType expected) {
        ReactorControllerBlockEntity ctl = controller(level, c);
        check.accept(String.format("graphite core with %s coolant is recognised as %s: %s, %.0f%% moderated, %s", expected.coolant, expected,
                ctl.reactorType(), ctl.moderation() * 100, ctl.status()), ctl.reactorType() == expected && ctl.status().operating);
    }

    private static void fluidRules(ServerLevel level, BiConsumer<String, Boolean> check) {
        var port = ((CoolantPortBlockEntity) level.getBlockEntity(rbmk.port)).fluidHandler();
        check.accept("a coolant port refuses lava", port.fill(new FluidStack(Fluids.LAVA, 100), FluidAction.SIMULATE) == 0);
        check.accept("a water-filled port refuses steam from pipes", port.fill(new FluidStack(CoolantFluids.STEAM.get(), 100), FluidAction.SIMULATE) == 0);
        if (co2 != Fluids.EMPTY)
            check.accept("a water-filled port refuses carbon dioxide", port.fill(new FluidStack(co2, 100), FluidAction.SIMULATE) == 0);
        check.accept("pipes cannot pull cold water back out of a port", port.drain(100, FluidAction.SIMULATE).isEmpty());
        var ex = ((HeatExchangerBlockEntity) level.getBlockEntity(exchanger)).fluidHandler();
        check.accept("a heat exchanger refuses cold water", ex.fill(new FluidStack(Fluids.WATER, 100), FluidAction.SIMULATE) == 0);
        var rad = ((EmergencyRadiatorBlockEntity) level.getBlockEntity(radiator)).fluidHandler();
        check.accept("an emergency radiator refuses cold water", rad.fill(new FluidStack(Fluids.WATER, 100), FluidAction.SIMULATE) == 0);
        check.accept("an emergency radiator refuses lava", rad.fill(new FluidStack(Fluids.LAVA, 100), FluidAction.SIMULATE) == 0);
    }

    private static void exchangerRun(ServerLevel level) {
        HeatExchangerBlockEntity ex = (HeatExchangerBlockEntity) level.getBlockEntity(exchanger);
        ex.fluidHandler().fill(new FluidStack(CoolantFluids.STEAM.get(), 1000), FluidAction.EXECUTE);
        EmergencyRadiatorBlockEntity rad = (EmergencyRadiatorBlockEntity) level.getBlockEntity(radiator);
        rad.fluidHandler().fill(new FluidStack(CoolantFluids.STEAM.get(), EmergencyRadiatorBlockEntity.CAPACITY), FluidAction.EXECUTE);
    }

    private static void exchangerChecks(ServerLevel level, BiConsumer<String, Boolean> check) {
        HeatExchangerBlockEntity ex = (HeatExchangerBlockEntity) level.getBlockEntity(exchanger);
        FluidStack water = ex.fluidHandler().getFluidInTank(1);
        FluidStack steam = ex.fluidHandler().getFluidInTank(0);
        double perMb = CnaConfig.params().waterHeatPerMb;
        int expected = (int) Math.floor(HeatExchangerBlockEntity.HEAT_LIMIT / perMb);
        check.accept(String.format("heat exchanger turns steam into water until its heat store is full: %d mB water, %d mB steam left, heat %.0f",
                        water.getAmount(), steam.getAmount(), ex.getHeat()),
                water.getFluid() == Fluids.WATER && Math.abs(water.getAmount() - expected) <= 1 && steam.getAmount() == 1000 - water.getAmount()
                        && ex.getHeat() > HeatExchangerBlockEntity.HEAT_LIMIT - perMb);
        FluidStack out = ex.fluidHandler().drain(50, FluidAction.EXECUTE);
        check.accept("pipes drain the cold water from the exchanger: " + out.getAmount() + " mB", out.getAmount() == 50 && out.getFluid() == Fluids.WATER);
        // 10 ticks in, the radiator has cooled far more than the exchanger could hold the heat of, with nothing taking heat from it.
        EmergencyRadiatorBlockEntity rad = (EmergencyRadiatorBlockEntity) level.getBlockEntity(radiator);
        FluidStack rWater = rad.fluidHandler().getFluidInTank(1), rSteam = rad.fluidHandler().getFluidInTank(0);
        check.accept(String.format("emergency radiator cools steam past the exchanger's heat limit (%d mB): %d mB water, %d mB steam left",
                        expected, rWater.getAmount(), rSteam.getAmount()),
                rWater.getFluid() == Fluids.WATER && rWater.getAmount() > 4 * expected
                        && rWater.getAmount() + rSteam.getAmount() == EmergencyRadiatorBlockEntity.CAPACITY);
    }

    private static void radiatorDone(ServerLevel level, BiConsumer<String, Boolean> check) {
        EmergencyRadiatorBlockEntity rad = (EmergencyRadiatorBlockEntity) level.getBlockEntity(radiator);
        FluidStack water = rad.fluidHandler().getFluidInTank(1), steam = rad.fluidHandler().getFluidInTank(0);
        check.accept(String.format("emergency radiator cools a full tank of steam: %d mB water, %d mB steam left", water.getAmount(), steam.getAmount()),
                steam.isEmpty() && water.getAmount() == EmergencyRadiatorBlockEntity.CAPACITY);
        FluidStack out = rad.fluidHandler().drain(EmergencyRadiatorBlockEntity.CAPACITY, FluidAction.EXECUTE);
        check.accept("pipes drain the cold water from the radiator: " + out.getAmount() + " mB",
                out.getAmount() == EmergencyRadiatorBlockEntity.CAPACITY && out.getFluid() == Fluids.WATER);
    }

    private static void sumPower(ServerLevel level, Core c) {
        if (level.getBlockEntity(c.controller) instanceof ReactorControllerBlockEntity ctl) c.powerTicks += ctl.core().power();
    }

    /** Fuel left in all channels, exact to the fraction of a tick (whole ticks less the burn carried over). */
    private static double totalFuel(ServerLevel level, Core c) {
        double total = 0;
        for (BlockPos pos : c.fuel) total += rod(level, pos).fuel - ((FuelChannel) rod(level, pos)).cnaadditions$burnCarry();
        return total;
    }

    private static ReactorControllerBlockEntity controller(ServerLevel level, Core c) {
        return (ReactorControllerBlockEntity) level.getBlockEntity(c.controller);
    }

    private static CoolantPortBlockEntity port(ServerLevel level, Core c) {
        return (CoolantPortBlockEntity) level.getBlockEntity(c.port);
    }

    private static ReactorRodBlockEntity rod(ServerLevel level, BlockPos pos) {
        return (ReactorRodBlockEntity) level.getBlockEntity(pos);
    }

    private static Block cna(String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create_new_age", id));
    }
}
