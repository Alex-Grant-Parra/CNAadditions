package com.cnaadditions.selftest;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.Registration;
import com.cnaadditions.coolant.CoolantFluids;
import com.cnaadditions.coolant.CoolantPortBlockEntity;
import com.cnaadditions.coolant.HeatExchangerBlockEntity;
import com.cnaadditions.fuel.FuelAssemblyItem;
import com.cnaadditions.fuel.FuelChannel;
import com.cnaadditions.fuel.RefuellingPort;
import com.cnaadditions.pebble.PebbleHopperBlockEntity;
import com.cnaadditions.pebble.PebbleOutletBlockEntity;
import com.cnaadditions.reactor.control.ControlRodBlockEntity;
import com.cnaadditions.reactor.control.ReactorControllerBlock;
import com.cnaadditions.reactor.control.ReactorControllerBlockEntity;
import com.cnaadditions.reactor.control.ReactorReadout;
import com.cnaadditions.reactor.physics.ControlRod;
import com.cnaadditions.reactor.physics.FuelKind;
import com.cnaadditions.reactor.physics.Params;
import com.cnaadditions.reactor.physics.ReactorCore;
import com.cnaadditions.reactor.physics.ReactorType;
import com.cnaadditions.reactor.physics.TripReason;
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
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.items.IItemHandler;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlockEntity;

/**
 * In-world checks of the pebble bed (phase 12), run from {@link SelfTest}. Each core, seen from above, at y = 0..2:
 * <pre>
 *   z0  G  F  G      F = fuel column: 3 CNA rods, a Pebble Hopper above (y 3), a Pebble Outlet below (y -1)
 *   z1  F  C  F  P   C = boron carbide control rods, G = graphite, P = Coolant Port (y 0), K = controller (y 1)
 *   z2  G  F  G
 * </pre>
 * with the controller west of the middle row. The bare core has no hoppers or outlets.
 */
final class PebbleSelfTest {
    private static final class Core {
        BlockPos o, port, controller;
        final List<BlockPos> hoppers = new ArrayList<>(), outlets = new ArrayList<>();
        /** Fuel channels, column by column, top first. */
        final List<List<BlockPos>> columns = new ArrayList<>();
    }

    private static final int[][] COLUMNS = {{1, 0}, {0, 1}, {2, 1}, {1, 2}};
    private static final Core main = new Core(), bare = new Core();
    private static BlockPos exchanger, loose, redstone;
    private static boolean pumping = true;
    private static double powerBeforeLoss;

    private PebbleSelfTest() {}

    static void tick(ServerLevel level, int tick, BlockPos origin, BiConsumer<String, Boolean> check) {
        if (tick > 20 && main.port != null) {
            if (pumping) circulate(level, main.port);
            circulate(level, bare.port);
        }
        switch (tick) {
            case 20 -> setUp(level, origin, check);
            case 65 -> recognised(level, check);
            case 70 -> steady(level, controller(level, main));
            case 100 -> atPower(level, check);
            case 102 -> pulse(level, 1);
            case 106 -> spentOut(level, check);
            case 108 -> pulse(level, 2);
            case 112 -> waiting(level, check);
            case 114 -> pulse(level, 2);
            case 118 -> returned(level, check);
            case 125 -> loseGas(level);
            case 200 -> gasLost(level, check);
            case 300 -> gasBack(level, check);
            case 310 -> breakCircuit(level);
            case 345 -> burning(level, check);
            case 346 -> level.setBlock(main.port, Registration.COOLANT_PORT.get().defaultBlockState(), 3);
            case 360 -> putOut(level, check);
            default -> {}
        }
    }

    // ------------------------------------------------------------------ checks

    private static void recognised(ServerLevel level, BiConsumer<String, Boolean> check) {
        ReactorControllerBlockEntity c = controller(level, main);
        check.accept(String.format("graphite with helium and 4 hopper-to-outlet columns is recognised as a pebble bed: %s, %s, %d columns, %.0f%% moderated",
                c.reactorType(), c.status(), c.pebbleColumns(), c.moderation() * 100), c.reactorType() == ReactorType.PEBBLE_BED && c.status().operating
                && c.pebbleColumns() == 4);
        Params p = CnaConfig.params();
        double got = c.lastInputs() == null ? -1 : c.lastInputs().fuelKSum, expected = 12 * FuelKind.PEBBLE_LEU.k(p, ReactorType.PEBBLE_BED, 0);
        check.accept(String.format("... it counts 12 fresh LEU 12%% loads at their pebble-bed k: %.3f (expected %.3f)", got, expected), Math.abs(got - expected) < 0.05);
        PebbleHopperBlockEntity h = hopper(level, main, 0);
        check.accept("a Pebble Hopper drops its load into an empty column top: " + h.status() + ", " + h.count() + " left, top loaded "
                + channel(level, main.columns.get(0).getFirst()).cnaadditions$hasAssembly(), h.count() == 0
                && channel(level, main.columns.get(0).getFirst()).cnaadditions$hasAssembly());
        ReactorControllerBlockEntity b = controller(level, bare);
        check.accept("the same core with no hoppers or outlets is no pebble bed: " + b.reactorType() + ", " + b.status() + " | " + goggles(b),
                b.reactorType() == ReactorType.UNCLASSIFIED && b.status() == ReactorControllerBlockEntity.Status.NO_PEBBLE_COLUMN);
    }

    private static void atPower(ServerLevel level, BiConsumer<String, Boolean> check) {
        ReactorControllerBlockEntity c = controller(level, main);
        CoolantPortBlockEntity port = (CoolantPortBlockEntity) level.getBlockEntity(main.port);
        FluidStack hot = port.fluidHandler().getFluidInTank(1);
        check.accept(String.format("at power the port gives hot helium: %d mB %s, power %.0f%%, trip %s", hot.getAmount(), BuiltInRegistries.FLUID.getKey(hot.getFluid()),
                c.core().power() * 100, c.core().tripReason()), hot.getAmount() > 0 && hot.getFluid().isSame(CoolantFluids.HOT_HELIUM.get())
                && !c.core().tripped() && c.core().power() > 0.2);
        String g = goggles(c);
        check.accept("goggles show the pebble columns: " + g, g.contains("4") && g.toLowerCase().contains("pebble"));
        // The bottom load of column 1 is nearly spent; a used load waits in its hopper to take its place.
        BlockPos bottom = main.columns.get(1).getLast();
        rod(level, bottom).fuel = CnaConfig.params().pebbleLeuLifeTicks / 20;
        hopper(level, main, 1).insert(used(0.5));
    }

    private static void spentOut(ServerLevel level, BiConsumer<String, Boolean> check) {
        unpulse(level);
        PebbleOutletBlockEntity out = outlet(level, main, 1);
        List<BlockPos> col = main.columns.get(1);
        boolean full = col.stream().allMatch(pos -> channel(level, pos).cnaadditions$hasAssembly());
        double topBurnup = channel(level, col.getFirst()).cnaadditions$burnup();
        check.accept(String.format("a redstone pulse on a Pebble Outlet takes the bottom load out: %.0f%% burnt, %d spent, %d returning, column full %s, hopper's load at the top (%.0f%% burnt)",
                out.lastBurnup() * 100, out.spentCount(), out.returningCount(), full, topBurnup * 100), out.spentCount() == 1 && out.returningCount() == 0 && full
                && Math.abs(topBurnup - 0.5) < 0.02 && hopper(level, main, 1).count() == 0);
        IItemHandler down = level.getCapability(Capabilities.ItemHandler.BLOCK, main.outlets.get(1), Direction.DOWN);
        IItemHandler side = level.getCapability(Capabilities.ItemHandler.BLOCK, main.outlets.get(1), Direction.NORTH);
        ItemStack spent = down == null ? ItemStack.EMPTY : down.extractItem(firstFull(down), 1, true);
        check.accept("... spent loads come out of its bottom face, not its sides: " + spent + ", sides hold " + (side == null ? -1 : count(side)),
                spent.is(Registration.LEU12_FUEL_PEBBLE.get()) && FuelAssemblyItem.isHot(spent) && side != null && count(side) == 0);
        check.accept("... nothing goes in through an outlet", down != null && !down.insertItem(0, used(0.5), true).isEmpty());
    }

    private static void waiting(ServerLevel level, BiConsumer<String, Boolean> check) {
        unpulse(level);
        PebbleOutletBlockEntity out = outlet(level, main, 2);
        check.accept("a load still good stays in while its hopper is empty, so the core is never short: " + out.status() + ", " + out.returningCount() + " returning",
                out.status().endsWith("waiting") && out.returningCount() == 0 && out.spentCount() == 0
                && channel(level, main.columns.get(2).getLast()).cnaadditions$hasAssembly());
        hopper(level, main, 2).insert(used(0.3));
    }

    private static void returned(ServerLevel level, BiConsumer<String, Boolean> check) {
        unpulse(level);
        PebbleOutletBlockEntity out = outlet(level, main, 2);
        IItemHandler side = level.getCapability(Capabilities.ItemHandler.BLOCK, main.outlets.get(2), Direction.EAST);
        ItemStack back = side == null ? ItemStack.EMPTY : side.extractItem(firstFull(side), 1, false);
        boolean accepted = !back.isEmpty() && hopper(level, main, 2).insert(back);
        check.accept(String.format("with a load waiting in the hopper it goes: %.0f%% burnt, returning by the side (%s), and the hopper takes it back (%s)",
                out.lastBurnup() * 100, back, accepted), out.returningCount() == 0 && back.is(Registration.LEU12_FUEL_PEBBLE.get()) && accepted
                && out.lastBurnup() < 0.5);
    }

    private static void loseGas(ServerLevel level) {
        ReactorControllerBlockEntity c = controller(level, main);
        powerBeforeLoss = c.core().power();
        pumping = false;
        CoolantPortBlockEntity port = (CoolantPortBlockEntity) level.getBlockEntity(main.port);
        port.takeCold(port.coldAmount());
    }

    private static void gasLost(ServerLevel level, BiConsumer<String, Boolean> check) {
        ReactorControllerBlockEntity c = controller(level, main);
        ReactorCore core = c.core();
        double hottest = 0;
        for (List<BlockPos> col : main.columns) for (BlockPos pos : col) hottest = Math.max(hottest, rod(level, pos).heat);
        hottest /= CnaConfig.params().rodMeltdownHeat;
        check.accept(String.format("the helium runs out at %.0f%%: no trip (%s), power set back to %.0f%% (setback %.2f), hottest fuel %.0f%% of meltdown, still a pebble bed",
                powerBeforeLoss * 100, core.tripReason(), core.power() * 100, core.gasSetback(), hottest * 100), !core.tripped() && core.gasSetback() < 0.3
                && core.power() < 0.5 && hottest < CnaConfig.params().tripFuelTemp && c.reactorType() == ReactorType.PEBBLE_BED);
        pumping = true;
    }

    private static void gasBack(ServerLevel level, BiConsumer<String, Boolean> check) {
        ReactorCore core = controller(level, main).core();
        check.accept(String.format("helium back: the setback lifts by itself (%.2f), no runback (%s), power %.0f%% and free to rise, no trip (%s)", core.gasSetback(),
                core.runningBack(), core.power() * 100, core.tripReason()), !core.tripped() && core.gasSetback() > 0.9 && !core.runningBack() && core.power() > 0.05);
    }

    private static int savedFireTicks;

    /** The Coolant Port torn out of a hot core. */
    private static void breakCircuit(ServerLevel level) {
        savedFireTicks = CnaConfig.params().graphiteFireTicks;
        CnaConfig.params().graphiteFireTicks = 5;
        pumping = false;
        level.removeBlock(main.port, false);
    }

    private static void burning(ServerLevel level, BiConsumer<String, Boolean> check) {
        ReactorControllerBlockEntity c = controller(level, main);
        int debris = 0;
        for (BlockPos pos : BlockPos.betweenClosed(main.o, main.o.offset(2, 2, 2)))
            if (level.getBlockState(pos).is(Registration.RADIOACTIVE_GRAPHITE_DEBRIS.get())) debris++;
        check.accept(String.format("a broken gas circuit lets air at the hot graphite: air at %d place(s), trip %s, %d Graphite Blocks burnt, type %s",
                c.airHoles().size(), c.core().tripReason(), debris, c.reactorType()), c.airHoles().contains(main.port)
                && c.core().tripReason() == TripReason.AIR_INGRESS && debris > 0 && c.reactorType() == ReactorType.PEBBLE_BED);
        String goggles = goggles(c);
        check.accept("... and the goggles say so: " + goggles, goggles.contains("burning"));
    }

    private static void putOut(ServerLevel level, BiConsumer<String, Boolean> check) {
        ReactorControllerBlockEntity c = controller(level, main);
        CnaConfig.params().graphiteFireTicks = savedFireTicks;
        check.accept("closing the hole puts the fire out: " + c.airHoles().size() + " left", c.airHoles().isEmpty());
    }

    // ------------------------------------------------------------------ building

    private static void setUp(ServerLevel level, BlockPos origin, BiConsumer<String, Boolean> check) {
        BlockPos o = origin.above(3);
        for (int cx = -1; cx <= 2; cx++)
            for (int cz = -1; cz <= 2; cz++)
                level.setChunkForced((o.getX() >> 4) + cx, (o.getZ() >> 4) + cz, true);
        for (int x = -4; x <= 30; x++)
            for (int y = -4; y <= 8; y++)
                for (int z = -4; z <= 20; z++)
                    if (!level.getBlockState(o.offset(x, y, z)).isAir()) level.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
        build(level, main, o, true);
        build(level, bare, o.offset(12, 0, 0), false);
        redstone = null;

        // The hopper's queue: fresh pebbles only into an empty one, used ones whenever there is room.
        loose = o.offset(20, 0, 0);
        level.setBlock(loose, Registration.PEBBLE_HOPPER.get().defaultBlockState(), 3);
        PebbleHopperBlockEntity h = (PebbleHopperBlockEntity) level.getBlockEntity(loose);
        boolean freshFirst = h.insert(new ItemStack(Registration.LEU12_FUEL_PEBBLE.get()));
        boolean freshBehind = h.accepts(new ItemStack(Registration.THORIUM_FUEL_PEBBLE.get()));
        boolean usedBehind = h.insert(used(0.4));
        boolean notPebble = h.accepts(new ItemStack(Registration.LEU45_FUEL_ASSEMBLY.get()));
        check.accept(String.format("a Pebble Hopper takes fresh pebbles only when empty (%s, then %s), used ones behind them (%s), nothing else (%s)",
                freshFirst, freshBehind, usedBehind, notPebble), freshFirst && !freshBehind && usedBehind && !notPebble && h.count() == 2);
        IItemHandler cap = level.getCapability(Capabilities.ItemHandler.BLOCK, loose, Direction.UP);
        check.accept("... funnels and chutes reach its queue but cannot take from it", cap != null
                && cap.insertItem(0, used(0.2), true).isEmpty() && cap.extractItem(0, 1, true).isEmpty());
        check.accept("refuelling ports never take fuel pebbles", !RefuellingPort.fits(new ItemStack(Registration.LEU12_FUEL_PEBBLE.get()), false)
                && !RefuellingPort.fits(new ItemStack(Registration.THORIUM_FUEL_PEBBLE.get()), true));

        exchanger = o.offset(24, 0, 0);
        level.setBlock(exchanger, Registration.HEAT_EXCHANGER.get().defaultBlockState(), 3);
        var ex = ((HeatExchangerBlockEntity) level.getBlockEntity(exchanger)).fluidHandler();
        check.accept("a Heat Exchanger takes hot helium and hot neon", ex.fill(new FluidStack(CoolantFluids.HOT_HELIUM.get(), 100), FluidAction.SIMULATE) == 100
                && ex.fill(new FluidStack(CoolantFluids.HOT_NEON.get(), 100), FluidAction.SIMULATE) == 100);
        check.accept("... and gives helium back for hot helium", CoolantFluids.cold(com.cnaadditions.reactor.physics.ReactorType.Coolant.HELIUM) == CoolantFluids.HELIUM.get());

        for (String id : List.of("pebble_hopper", "pebble_outlet", "enrichment/leu12_uranium_dioxide", "pebble/leu12_coated_particles", "pebble/thorium_coated_particles",
                "pebble/leu12_green_fuel_pebble", "pebble/thorium_green_fuel_pebble", "pebble/leu12_fuel_pebble", "pebble/thorium_fuel_pebble", "pebble/helium",
                "reprocessing/crushing_leu12_fuel_pebble", "reprocessing/crushing_thorium_fuel_pebble", "reprocessing/dissolving_leu12_fuel",
                "reprocessing/separating_leu12_fuel"))
            check.accept("recipe cnaadditions:" + id + " is loaded", level.getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath("cnaadditions", id)).isPresent());
        check.accept("spent pebbles cool into their own cooled items", FuelAssemblyItem.cooledItem(FuelKind.PEBBLE_LEU) == Registration.COOLED_LEU12_FUEL_PEBBLE.get()
                && FuelAssemblyItem.cooledItem(FuelKind.PEBBLE_THORIUM) == Registration.COOLED_THORIUM_FUEL_PEBBLE.get());
    }

    private static void build(ServerLevel level, Core c, BlockPos base, boolean flowing) {
        c.o = base;
        c.columns.clear();
        c.hoppers.clear();
        c.outlets.clear();
        for (int y = 0; y <= 2; y++) {
            for (int[] g : new int[][] {{0, 0}, {2, 0}, {0, 2}, {2, 2}})
                level.setBlock(base.offset(g[0], y, g[1]), Registration.GRAPHITE_BLOCK.get().defaultBlockState(), 3);
            level.setBlock(base.offset(1, y, 1), Registration.BORON_CARBIDE_CONTROL_ROD.get().defaultBlockState(), 3);
        }
        for (int i = 0; i < COLUMNS.length; i++) {
            List<BlockPos> col = new ArrayList<>();
            for (int y = 2; y >= 0; y--) {
                BlockPos pos = base.offset(COLUMNS[i][0], y, COLUMNS[i][1]);
                level.setBlock(pos, block("create_new_age", "reactor_rod").defaultBlockState(), 3);
                // Column 0's top is left empty for its hopper to fill.
                if (!(flowing && i == 0 && y == 2)) channel(level, pos).cnaadditions$load(new ItemStack(Registration.LEU12_FUEL_PEBBLE.get()));
                col.add(pos);
            }
            c.columns.add(col);
            if (!flowing) continue;
            BlockPos hopper = base.offset(COLUMNS[i][0], 3, COLUMNS[i][1]), outlet = base.offset(COLUMNS[i][0], -1, COLUMNS[i][1]);
            level.setBlock(hopper, Registration.PEBBLE_HOPPER.get().defaultBlockState(), 3);
            level.setBlock(outlet, Registration.PEBBLE_OUTLET.get().defaultBlockState(), 3);
            c.hoppers.add(hopper);
            c.outlets.add(outlet);
        }
        if (flowing) ((PebbleHopperBlockEntity) level.getBlockEntity(c.hoppers.get(0))).insert(new ItemStack(Registration.LEU12_FUEL_PEBBLE.get()));
        c.port = base.offset(3, 0, 1);
        level.setBlock(c.port, Registration.COOLANT_PORT.get().defaultBlockState(), 3);
        c.controller = base.offset(-1, 1, 1);
        level.setBlock(c.controller, Registration.REACTOR_CONTROLLER.get().defaultBlockState().setValue(ReactorControllerBlock.FACING, Direction.WEST), 3);
        circulate(level, c.port);
    }

    /** Puts the main core at full power, with its rods where they hold it critical. */
    private static void steady(ServerLevel level, ReactorControllerBlockEntity c) {
        Params p = CnaConfig.params();
        for (List<BlockPos> col : main.columns) for (BlockPos pos : col) rod(level, pos).heat = (float) (p.coolantRatedHeat * p.rodMeltdownHeat);
        double rho = ReactorCore.fuelReactivity(12, c.lastInputs().fuelKSum, p), worth = 3 * p.boronWorth;
        double lo = 0, hi = 1;
        for (int i = 0; i < 40; i++) {
            double mid = (lo + hi) / 2;
            if (ControlRod.integralWorth(mid) * worth < rho) lo = mid;
            else hi = mid;
        }
        for (int y = 0; y <= 2; y++)
            ((ControlRodBlockEntity) level.getBlockEntity(main.o.offset(1, y, 1))).update(hi, ControlRodBlockEntity.Drive.AUTOMATIC);
        c.core().setSteadyState(1, 12, c.lastInputs().fuelKSum, p);
    }

    /** A redstone block under the outlet of the given column. */
    private static void pulse(ServerLevel level, int column) {
        redstone = main.outlets.get(column).below();
        level.setBlock(redstone, Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
    }

    private static void unpulse(ServerLevel level) {
        if (redstone != null) level.setBlock(redstone, Blocks.AIR.defaultBlockState(), 3);
        redstone = null;
    }

    /** A load of LEU pebbles that has been round before, with the given burnup. */
    private static ItemStack used(double burnup) {
        ItemStack stack = new ItemStack(Registration.LEU12_FUEL_PEBBLE.get());
        return FuelAssemblyItem.withRemaining(stack, (int) Math.round(FuelAssemblyItem.life(stack) * (1 - burnup)));
    }

    /** Pumps: keeps a Coolant Port's cold tank full of helium and its hot tank from filling up. */
    private static void circulate(ServerLevel level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof CoolantPortBlockEntity port)) return;
        int room = CoolantPortBlockEntity.CAPACITY - port.coldAmount();
        if (room > 0) port.fluidHandler().fill(new FluidStack(CoolantFluids.HELIUM.get(), room), FluidAction.EXECUTE);
        if (port.hotAmount() > 4000) port.fluidHandler().drain(2000, FluidAction.EXECUTE);
    }

    private static int firstFull(IItemHandler h) {
        for (int i = 0; i < h.getSlots(); i++) if (!h.getStackInSlot(i).isEmpty()) return i;
        return 0;
    }

    private static int count(IItemHandler h) {
        int n = 0;
        for (int i = 0; i < h.getSlots(); i++) if (!h.getStackInSlot(i).isEmpty()) n++;
        return n;
    }

    private static String goggles(ReactorControllerBlockEntity c) {
        return String.join(" | ", new ReactorReadout(c.readout(), false).goggleLines(true).stream().map(x -> x.getString()).toList());
    }

    private static PebbleHopperBlockEntity hopper(ServerLevel level, Core c, int i) {
        return (PebbleHopperBlockEntity) level.getBlockEntity(c.hoppers.get(i));
    }

    private static PebbleOutletBlockEntity outlet(ServerLevel level, Core c, int i) {
        return (PebbleOutletBlockEntity) level.getBlockEntity(c.outlets.get(i));
    }

    private static ReactorControllerBlockEntity controller(ServerLevel level, Core c) {
        return (ReactorControllerBlockEntity) level.getBlockEntity(c.controller);
    }

    private static ReactorRodBlockEntity rod(ServerLevel level, BlockPos pos) {
        return (ReactorRodBlockEntity) level.getBlockEntity(pos);
    }

    private static FuelChannel channel(ServerLevel level, BlockPos pos) {
        return (FuelChannel) level.getBlockEntity(pos);
    }

    private static Block block(String namespace, String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(namespace, id));
    }
}
