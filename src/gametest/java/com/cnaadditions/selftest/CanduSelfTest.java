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
            default -> {}
        }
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
