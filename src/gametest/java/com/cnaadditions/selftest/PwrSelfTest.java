package com.cnaadditions.selftest;

import net.neoforged.neoforge.items.IItemHandler;
import com.cnaadditions.reactor.physics.RodType;
import com.cnaadditions.CnaConfig;
import com.cnaadditions.Registration;
import com.cnaadditions.coolant.CoolantFluids;
import com.cnaadditions.coolant.CoolantPortBlockEntity;
import com.cnaadditions.coolant.EmergencyRadiatorBlockEntity;
import com.cnaadditions.coolant.HeatExchangerBlockEntity;
import com.cnaadditions.enrichment.GasCentrifugeBlockEntity;
import com.cnaadditions.enrichment.UraniumGrade;
import com.cnaadditions.fuel.FuelAssemblyItem;
import com.cnaadditions.fuel.FuelChannel;
import com.cnaadditions.fuel.ProcessFluids;
import com.cnaadditions.fuel.RefuellingPort;
import com.cnaadditions.fuel.RefuellingPortAccess;
import com.cnaadditions.pressure.PressuriserBlockEntity;
import com.cnaadditions.pressure.ReliefValveBlock;
import com.cnaadditions.pressure.SteamGeneratorBlockEntity;
import com.cnaadditions.radiation.Fallout;
import com.cnaadditions.reactor.control.ControlRodBlockEntity;
import com.cnaadditions.reactor.control.ReactorControllerBlock;
import com.cnaadditions.reactor.control.ReactorControllerBlockEntity;
import com.cnaadditions.reactor.control.ReactorReadout;
import com.cnaadditions.reactor.physics.ControlRod;
import com.cnaadditions.reactor.physics.FuelKind;
import com.cnaadditions.reactor.physics.Outage;
import com.cnaadditions.reactor.physics.Params;
import com.cnaadditions.reactor.physics.PrimaryLoop;
import com.cnaadditions.reactor.physics.ReactorCore;
import com.cnaadditions.reactor.physics.ReactorType;
import com.cnaadditions.reactor.physics.TripReason;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import org.antarcticgardens.cna.content.nuclear.reactor.fuelacceptor.ReactorFuelAcceptorBlockEntity;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlockEntity;

/**
 * In-world checks of the PWR-style reactor (phase 11), run from {@link SelfTest}. Each core is a 5 x 5 x 5 shell of Pressure
 * Vessel around a 3 x 3 x 3 inside, at y = 0..2:
 * <pre>
 *   z0  .  F  .     F = fuel column (3 CNA rods) with a refuelling port in the roof above it
 *   z1  F  C  F     C = boron carbide control rods
 *   z2  .  F  .     . = open space inside the vessel
 * </pre>
 * The Coolant Port is in the east wall, the controller in the west wall, the Pressuriser in the floor over a Blaze Burner,
 * and a Relief Valve in the roof. Loose Steam Generators, coolers and a centrifuge column stand beside them.
 */
final class PwrSelfTest {
    private static final class Core {
        BlockPos o, port, controller, pressuriser, valve, hole;
        final List<BlockPos> fuel = new ArrayList<>(), acceptors = new ArrayList<>();
    }

    private static final Core main = new Core(), open = new Core(), doomed = new Core(), relief = new Core();
    private static final List<Core> CORES = List.of(main, open, doomed, relief);
    private static BlockPos o, generator, safeGenerator, doomedGenerator, exchanger, radiator, centrifuge;
    private static Pig inside, atHole, atValve;
    private static double savedDepressurise;
    private static float valvePigHealth;

    private PwrSelfTest() {}

    static void tick(ServerLevel level, int tick, BlockPos origin, BiConsumer<String, Boolean> check) {
        if (tick > 20 && main.port != null) for (Core c : CORES) {
            if (c != main || tick < 200) circulate(level, c.port);
        }
        if (tick > 20 && doomedGenerator != null) for (BlockPos pos : List.of(safeGenerator, doomedGenerator)) feed(level, pos);
        switch (tick) {
            case 20 -> {
                setUp(level, origin, check);
                boron(check);
            }
            case 65 -> recognised(level, check);
            case 75 -> {
                ReactorControllerBlockEntity c = controller(level, main);
                check.accept(String.format("a fuelled Blaze Burner under the Pressuriser raises the pressure: %.1f bar", c.pressure()), c.pressure() > 1.5);
                // Straight to nominal pressure and full power.
                inside = pig(level, main.o);
                atValve = pig(level, relief.valve.above(2));
                c.loop().set(CnaConfig.params().nominalPressure);
                steady(level, c, 1);
                controller(level, relief).loop().set(CnaConfig.params().reliefOpen + 5);
                controller(level, doomed).loop().set(CnaConfig.params().burstPressure + 1);
            }
            case 87 -> insideAndRelief(level, check);
            case 100 -> {
                atPower(level, check);
                IItemHandler acid = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, main.pressuriser, Direction.NORTH);
                check.accept("a Pressuriser takes Boric Acid from funnels, and nothing else", acid != null
                        && acid.insertItem(0, new ItemStack(Registration.BORIC_ACID.get(), 64), false).isEmpty()
                        && !acid.insertItem(0, new ItemStack(Registration.BORON_OXIDE.get()), true).isEmpty());
            }
            // Boron only goes in at steady power; the core is still settling, so lower its target below where it is.
            case 101 -> target(controller(level, main), 50);
            case 103 -> {
                ReactorControllerBlockEntity c = controller(level, main);
                int left = ((PressuriserBlockEntity) level.getBlockEntity(main.pressuriser)).acid().getStackInSlot(0).getCount();
                target(c, 100);
                check.accept(String.format("... and the core doses it into its water: %.4f $ held, %d left (power %.2f, rods hold %.2f $, outage %s, trip %s, pressurisers %s)", c.loop().boron(), left, c.core().power(), ReactorCore.heldByRods(c.rods(), CnaConfig.params()), c.outage().phase(), c.core().tripReason(), c.lastInputs().targetPower),
                        c.loop().boron() > 0 && left < 64);
            }
            case 105 -> burst(level, check);
            case 110 -> beginOutage(level);
            case 125 -> {
                ReactorControllerBlockEntity c = controller(level, main);
                check.accept("worn fuel starts an outage by itself: " + c.outage().phase() + ", core not tripped", c.outage().phase() != Outage.Phase.NONE && !c.core().tripped());
                steady(level, c, 0); // skip the wait for decay heat
            }
            case 190 -> endOutage(level, check);
            case 195 -> {
                ReactorControllerBlockEntity c = controller(level, main);
                c.loop().set(CnaConfig.params().nominalPressure);
                steady(level, c, 1);
                circulate(level, main.port);
                atHole = pig(level, main.hole.south(2));
            }
            case 200 -> level.destroyBlock(main.hole, false);
            case 210 -> breached(level, check);
            case 215 -> level.setBlock(main.hole, Registration.PRESSURE_VESSEL.get().defaultBlockState(), 3);
            case 262 -> {
                ReactorControllerBlockEntity c = controller(level, main);
                check.accept("the hole closed again: no breach (" + c.breach() + "), still a PWR, still tripped until reset", c.breach() == null
                        && c.reactorType() == ReactorType.PWR && c.core().tripped());
            }
            case 270 -> generators(level, check);
            case 300 -> centrifugeGrade(level, check);
            default -> {}
        }
    }

    // ------------------------------------------------------------------ checks

    private static void recognised(ServerLevel level, BiConsumer<String, Boolean> check) {
        Params p = CnaConfig.params();
        ReactorControllerBlockEntity c = controller(level, main);
        check.accept(String.format("a sealed vessel with a Pressuriser and water is recognised as a PWR: %s, %s, %d blocks inside", c.reactorType(), c.status(),
                c.vessel().interior.size()), c.reactorType() == ReactorType.PWR && c.status().operating && c.vessel().interior.size() >= 24);
        double got = c.lastInputs() == null ? -1 : c.lastInputs().fuelKSum, expected = main.fuel.size() * FuelKind.LEU_45.k(p, ReactorType.PWR, 0);
        check.accept(String.format("the controller counts LEU 4.5%% at its PWR k: %.3f (expected %.3f)", got, expected), Math.abs(got - expected) < 0.01);
        check.accept("a fully loaded core closes by itself and holds the power at zero until it is at pressure: " + c.outage().phase() + ", target " + c.lastInputs().targetPower,
                c.outage().phase() == Outage.Phase.NONE && c.lastInputs().targetPower == 0);
        ReactorControllerBlockEntity u = controller(level, open);
        String hint = goggles(u);
        check.accept("a vessel with a gap is not a PWR: " + u.status() + ", " + u.reactorType(), u.status() == ReactorControllerBlockEntity.Status.VESSEL_OPEN && u.reactorType() != ReactorType.PWR);
        check.accept("... and the goggles say where (" + open.hole.toShortString() + "): " + hint, hint.contains(open.hole.toShortString()));
    }

    private static void insideAndRelief(ServerLevel level, BiConsumer<String, Boolean> check) {
        check.accept("nothing survives inside a vessel at full pressure: " + inside.getHealth() + " health after 12 ticks", !inside.isAlive());
        ReactorControllerBlockEntity r = controller(level, relief);
        boolean isOpen = level.getBlockState(relief.valve).getValue(ReliefValveBlock.OPEN);
        valvePigHealth = atValve.getHealth();
        check.accept(String.format("a Relief Valve opens by itself over %.0f bar (%.1f bar now) and scalds whoever is at its outlet (%.1f health)",
                CnaConfig.params().reliefOpen, r.pressure(), valvePigHealth), isOpen && valvePigHealth < atValve.getMaxHealth());
    }

    /** A 12-channel core of fresh fuel run for hours, with all the Boric Acid it asks for. */
    private static void boron(BiConsumer<String, Boolean> check) {
        Params p = CnaConfig.params();
        ReactorCore core = new ReactorCore();
        PrimaryLoop loop = new PrimaryLoop();
        ReactorCore.Inputs in = new ReactorCore.Inputs();
        in.type = ReactorType.PWR;
        in.fuelledRods = in.cooledChannels = 12;
        in.fuelKSum = 12 * p.leu45KFresh;
        in.pressure = p.nominalPressure;
        in.portFlow = (int) (12 * p.pwrCirculation * 2);
        in.outletRoom = 1;
        in.targetPower = 1;
        in.autoRestart = true;
        List<ControlRod> rods = new java.util.ArrayList<>();
        for (int i = 0; i < 3; i++) rods.add(new ControlRod(RodType.BORON_CARBIDE, p.boronWorth, 1));
        in.rods = rods;
        int[] items = {0};
        java.util.function.IntConsumer run = ticks -> {
            for (int i = 0; i < ticks; i++) {
                in.boron = loop.boron();
                core.step(in, p);
                if (core.tripped() || in.targetPower <= 0) continue;
                if (loop.dose(ReactorCore.heldByRods(rods, p), core.power() >= 0.95 * in.targetPower, true, p)) {
                    loop.addAcid(12, p);
                    items[0]++;
                }
            }
        };
        run.accept(3 * 72_000);
        double boron = loop.boron(), held = ReactorCore.heldByRods(rods, p);
        check.accept(String.format("soluble boron takes over a fresh core's excess: %.1f $ in the water from %d Boric Acid, %.2f $ on the rods, power %.0f%%, trip %s",
                boron, items[0], held, core.power() * 100, core.tripReason()), boron > 10 && held < 1 && held > 0.3 && !core.tripped() && core.power() > 0.98);
        in.scramSignal = true;
        run.accept(20);
        in.scramSignal = false;
        run.accept(3 * 72_000);
        check.accept(String.format("... and after a SCRAM it restarts and returns to full power by itself: %.0f%%, trip %s, %.1f $ boron",
                core.power() * 100, core.tripReason(), loop.boron()), !core.tripped() && core.power() > 0.98);
        for (ControlRod r : rods) r.manualTarget = 0.0;
        double most = 0;
        for (int i = 0; i < 1200; i++) {
            run.accept(1);
            most = Math.max(most, core.reactivity() / p.beta);
        }
        check.accept(String.format("... and pulling every rod out by hand cannot make it prompt critical: at most %.2f $", most), most < 1 && !core.exploded());
    }

    private static void target(ReactorControllerBlockEntity c, int percent) {
        c.getBehaviour(com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour.TYPE).setValue(percent);
    }

    private static void atPower(ServerLevel level, BiConsumer<String, Boolean> check) {
        Params p = CnaConfig.params();
        ReactorControllerBlockEntity c = controller(level, main);
        CoolantPortBlockEntity port = (CoolantPortBlockEntity) level.getBlockEntity(main.port);
        FluidStack hot = port.fluidHandler().getFluidInTank(1);
        check.accept(String.format("at power the port gives pressurised water: %d mB %s, power %.0f%%, trip %s", hot.getAmount(), BuiltInRegistries.FLUID.getKey(hot.getFluid()),
                c.core().power() * 100, c.core().tripReason()), hot.getAmount() > 0 && hot.getFluid().isSame(CoolantFluids.PRESSURISED_WATER.get())
                && !c.core().tripped() && c.core().power() > 0.5);
        PressuriserBlockEntity pressuriser = (PressuriserBlockEntity) level.getBlockEntity(main.pressuriser);
        check.accept("the Pressuriser's comparator reads " + pressuriser.signal() + " at normal pressure", pressuriser.signal() == 12);
        String goggles = goggles(c);
        check.accept("goggles show the type, pressure and outage: " + goggles, goggles.contains("PWR") && goggles.contains("bar") && goggles.contains("Outage"));
        check.accept("the vessel is closed to fuel at power: " + acceptor(level, main, 0).status, !c.openForFuel()
                && acceptor(level, main, 0).status.equals("cnaadditions.port.status.vessel_closed"));

        FakePlayer player = FakePlayerFactory.getMinecraft(level);
        player.setShiftKeyDown(false);
        boolean vessel = breaks(level, player, main.hole), channel = breaks(level, player, main.fuel.getFirst()), controller = breaks(level, player, main.controller);
        boolean openVessel = breaks(level, player, open.controller);
        player.setShiftKeyDown(true);
        boolean sneaking = breaks(level, player, main.hole);
        player.setShiftKeyDown(false);
        check.accept("parts under pressure break only while sneaking (wall " + vessel + ", controller " + controller + ", sneaking " + sneaking + "); others as usual",
                !vessel && !controller && sneaking && openVessel && channel);
        check.accept(String.format("... %.0f bar held", c.pressure()), c.holdsPressure(main.hole) && Math.abs(c.pressure() - p.nominalPressure) < 3);
    }

    private static void burst(ServerLevel level, BiConsumer<String, Boolean> check) {
        BlockEntity be = level.getBlockEntity(doomed.controller);
        int wall = 0;
        for (int x = -1; x <= 3; x++) for (int y = -1; y <= 3; y++) for (int z = -1; z <= 3; z++)
            if (level.getBlockState(doomed.o.offset(x, y, z)).is(Registration.PRESSURE_VESSEL.get())) wall++;
        int whole = 0;
        for (int x = -1; x <= 3; x++) for (int y = -1; y <= 3; y++) for (int z = -1; z <= 3; z++)
            if (level.getBlockState(open.o.offset(x, y, z)).is(Registration.PRESSURE_VESSEL.get())) whole++;
        long rods = doomed.fuel.stream().filter(pos -> level.getBlockEntity(pos) instanceof ReactorRodBlockEntity).count();
        double fallout = Fallout.get(level).level(level, doomed.o);
        boolean controller = be instanceof ReactorControllerBlockEntity;
        check.accept(String.format("too much pressure bursts the vessel: %d of %d wall blocks left, all %d channels and the controller stand, no fallout (%.4f mSv/s)",
                wall, whole + 1, rods, fallout), wall < whole && rods == doomed.fuel.size() && controller && fallout == 0);
        if (controller) check.accept("... the pressure is gone: " + ((ReactorControllerBlockEntity) be).pressure(), ((ReactorControllerBlockEntity) be).pressure() < PrimaryLoop.SAFE);

        ReactorControllerBlockEntity r = controller(level, relief);
        check.accept(String.format("the Relief Valve keeps its vessel whole and lets the pressure fall: %.1f bar", r.pressure()),
                r.reactorType() == ReactorType.PWR && r.breach() == null && r.pressure() < CnaConfig.params().reliefOpen);
    }

    /** Wears out one channel in each column, and stocks the ports. */
    private static void beginOutage(ServerLevel level) {
        savedDepressurise = CnaConfig.params().depressuriseRate;
        CnaConfig.params().depressuriseRate = 200;
        for (int i = 0; i < 4; i++) {
            rod(level, main.fuel.get(i * 3 + 1)).fuel = CnaConfig.params().leu45LifeTicks / 100;
            ((ReactorFuelAcceptorBlockEntity) level.getBlockEntity(main.acceptors.get(i))).container.setItem(0, new ItemStack(Registration.LEU45_FUEL_ASSEMBLY.get()));
        }
        // The rest is a little used too: the outage must leave it alone.
        for (int i = 0; i < 4; i++) rod(level, main.fuel.get(i * 3)).fuel = CnaConfig.params().leu45LifeTicks / 2;
    }

    private static void endOutage(ServerLevel level, BiConsumer<String, Boolean> check) {
        CnaConfig.params().depressuriseRate = savedDepressurise;
        ReactorControllerBlockEntity c = controller(level, main);
        int fresh = 0, kept = 0, spent = 0;
        for (int i = 0; i < 4; i++) {
            if (((FuelChannel) rod(level, main.fuel.get(i * 3 + 1))).cnaadditions$burnup() < 0.01) fresh++;
            if (((FuelChannel) rod(level, main.fuel.get(i * 3))).cnaadditions$burnup() > 0.4) kept++;
            spent += RefuellingPort.spentCount(((ReactorFuelAcceptorBlockEntity) level.getBlockEntity(main.acceptors.get(i))).container);
        }
        check.accept(String.format("the outage swaps the most burnt third (%d of 4 replaced, %d spent out), leaves the rest (%d of 4), and closes again: %s", fresh, spent, kept,
                c.outage().phase()), fresh == 4 && spent == 4 && kept == 4 && c.outage().phase() == Outage.Phase.NONE);
        check.accept("... with no trip: " + c.core().tripReason(), !c.core().tripped());
    }

    private static void breached(ServerLevel level, BiConsumer<String, Boolean> check) {
        ReactorControllerBlockEntity c = controller(level, main);
        int cold = ((CoolantPortBlockEntity) level.getBlockEntity(main.port)).coldAmount();
        check.accept(String.format("a wall block broken at power: open at %s, trip %s, still run as a PWR (%s), %.0f bar and falling, %d mB of water left", c.breach() == null ? "-" : c.breach().toShortString(),
                c.core().tripReason(), c.status(), c.pressure(), cold), main.hole.equals(c.breach()) && c.core().tripReason() == TripReason.LOW_PRESSURE
                && c.reactorType() == ReactorType.PWR && c.status().operating && c.pressure() < CnaConfig.params().nominalPressure * 0.95 && cold < 1000);
        check.accept(String.format("... the jet hurts whoever stands at the hole (%.1f health), no fallout from sound fuel", atHole.getHealth()),
                atHole.getHealth() < atHole.getMaxHealth() && Fallout.get(level).level(level, main.o) == 0);
    }

    private static void generators(ServerLevel level, BiConsumer<String, Boolean> check) {
        Params p = CnaConfig.params();
        SteamGeneratorBlockEntity g = (SteamGeneratorBlockEntity) level.getBlockEntity(generator);
        int back = g.fluidHandler(Direction.NORTH).getFluidInTank(1).getAmount();
        FluidStack steam = g.fluidHandler(Direction.UP).drain(10_000, FluidAction.SIMULATE);
        int fed = 4000 - g.fluidHandler(Direction.DOWN).getFluidInTank(0).getAmount();
        double heatIn = back * p.pwrHeatPerMb, heatOut = steam.getAmount() * p.waterHeatPerMb;
        check.accept(String.format("a Steam Generator turns %d mB of pressurised water back into water and boils %d mB into %d mB of steam: heat %.0f in, %.0f out",
                back, fed, steam.getAmount(), heatIn, heatOut), back == 3000 && steam.getFluid().isSame(CoolantFluids.STEAM.get()) && fed == steam.getAmount()
                && Math.abs(heatIn - heatOut) <= p.waterHeatPerMb);
        check.accept("... its faces keep the loops apart: no water in at the side, no steam out of it", g.fluidHandler(Direction.NORTH).fill(new FluidStack(Fluids.WATER, 10), FluidAction.SIMULATE) == 0
                && !g.fluidHandler(Direction.NORTH).drain(10, FluidAction.SIMULATE).getFluid().isSame(CoolantFluids.STEAM.get())
                && g.fluidHandler(Direction.UP).fill(new FluidStack(Fluids.WATER, 10), FluidAction.SIMULATE) == 0);
        SteamGeneratorBlockEntity safe = level.getBlockEntity(safeGenerator) instanceof SteamGeneratorBlockEntity be ? be : null;
        check.accept(String.format("steam not taken away: a Relief Valve holds the Steam Generator at %.0f bar", safe == null ? -1 : safe.pressure()),
                safe != null && safe.pressure() > p.steamReliefClose - 2 && safe.pressure() < p.steamReliefOpen + 5);
        check.accept("... and one without a valve bursts, with no fallout", !(level.getBlockEntity(doomedGenerator) instanceof SteamGeneratorBlockEntity)
                && Fallout.get(level).level(level, doomedGenerator) == 0);
        EmergencyRadiatorBlockEntity rad = (EmergencyRadiatorBlockEntity) level.getBlockEntity(radiator);
        FluidStack cooled = rad.fluidHandler().getFluidInTank(1);
        check.accept("an Emergency Radiator cools pressurised water to water: " + cooled.getAmount() + " mB", cooled.getAmount() == 1000 && cooled.getFluid().isSame(Fluids.WATER));
    }

    private static void centrifugeGrade(ServerLevel level, BiConsumer<String, Boolean> check) {
        GasCentrifugeBlockEntity bottom = (GasCentrifugeBlockEntity) level.getBlockEntity(centrifuge);
        GasCentrifugeBlockEntity top = (GasCentrifugeBlockEntity) level.getBlockEntity(centrifuge.above(10));
        FluidStack out = top.fluidHandler().drain(1000, FluidAction.SIMULATE);
        check.accept(String.format("a column set to 4.5%% makes LEU 4.5%% UF6: %s, assay %.2f%%, %d mB %s", bottom.status(), bottom.productAssay() * 100, out.getAmount(),
                BuiltInRegistries.FLUID.getKey(out.getFluid())), out.getAmount() > 0 && out.getFluid().isSame(ProcessFluids.LEU45_UF6.get())
                && bottom.productAssay() >= UraniumGrade.LEU_45.assay);
        top.setGrade(UraniumGrade.LEU_2);
        check.accept("set back to 2% on its top block, the column keeps its 4.5% product until it is piped out: " + bottom.grade() + ", tank " + bottom.productGrade(),
                bottom.grade() == UraniumGrade.LEU_2 && bottom.productGrade() == UraniumGrade.LEU_45);
        CompoundTag old = bottom.saveWithoutMetadata(level.registryAccess());
        old.remove("StoredGrade");
        old.remove("ScrollValue");
        GasCentrifugeBlockEntity loaded = new GasCentrifugeBlockEntity(Registration.GAS_CENTRIFUGE_BE.get(), centrifuge.offset(5, 0, 0), bottom.getBlockState());
        loaded.setLevel(level);
        loaded.loadWithComponents(old, level.registryAccess());
        check.accept("a column saved before grades could be set goes on making 2%: " + loaded.grade() + ", " + loaded.productGrade(),
                loaded.grade() == UraniumGrade.LEU_2 && loaded.productGrade() == UraniumGrade.LEU_2);
    }

    // ------------------------------------------------------------------ building

    private static void setUp(ServerLevel level, BlockPos origin, BiConsumer<String, Boolean> check) {
        o = origin.above(3);
        for (int cx = -1; cx <= 4; cx++)
            for (int cz = -1; cz <= 3; cz++)
                level.setChunkForced((o.getX() >> 4) + cx, (o.getZ() >> 4) + cz, true);
        for (int x = -4; x <= 40; x++)
            for (int y = -4; y <= 14; y++)
                for (int z = -4; z <= 40; z++)
                    if (!level.getBlockState(o.offset(x, y, z)).isAir()) level.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
        build(level, main, o);
        build(level, open, o.offset(12, 0, 0));
        level.setBlock(open.hole, Blocks.AIR.defaultBlockState(), 3);
        build(level, relief, o.offset(0, 0, 14));
        build(level, doomed, o.offset(28, 0, 28));

        generator = o.offset(26, 0, 0);
        safeGenerator = o.offset(26, 0, 4);
        doomedGenerator = o.offset(14, 0, 30);
        for (BlockPos pos : List.of(generator, safeGenerator, doomedGenerator)) level.setBlock(pos, Registration.STEAM_GENERATOR.get().defaultBlockState(), 3);
        level.setBlock(safeGenerator.north(), Registration.RELIEF_VALVE.get().defaultBlockState().setValue(ReliefValveBlock.FACING, Direction.NORTH), 3);
        SteamGeneratorBlockEntity g = (SteamGeneratorBlockEntity) level.getBlockEntity(generator);
        g.fluidHandler(Direction.NORTH).fill(new FluidStack(CoolantFluids.PRESSURISED_WATER.get(), 3000), FluidAction.EXECUTE);
        g.fluidHandler(Direction.DOWN).fill(new FluidStack(Fluids.WATER, 4000), FluidAction.EXECUTE);
        // Already full of steam: boiling goes on from there.
        for (BlockPos pos : List.of(safeGenerator, doomedGenerator)) {
            CompoundTag tag = level.getBlockEntity(pos).saveWithoutMetadata(level.registryAccess());
            tag.putInt("Steam", 10_500);
            level.getBlockEntity(pos).loadWithComponents(tag, level.registryAccess());
        }

        exchanger = o.offset(26, 0, 8);
        radiator = o.offset(28, 0, 8);
        level.setBlock(exchanger, Registration.HEAT_EXCHANGER.get().defaultBlockState(), 3);
        level.setBlock(radiator, Registration.EMERGENCY_RADIATOR.get().defaultBlockState(), 3);
        FluidStack hot = new FluidStack(CoolantFluids.PRESSURISED_WATER.get(), 1000);
        check.accept("a Heat Exchanger refuses a PWR's loop water", ((HeatExchangerBlockEntity) level.getBlockEntity(exchanger)).fluidHandler().fill(hot, FluidAction.SIMULATE) == 0);
        ((EmergencyRadiatorBlockEntity) level.getBlockEntity(radiator)).fluidHandler().fill(hot, FluidAction.EXECUTE);

        centrifuge = o.offset(33, 0, 2);
        for (int y = 0; y < 11; y++) level.setBlock(centrifuge.above(y), Registration.GAS_CENTRIFUGE.get().defaultBlockState(), 3);
        level.setBlock(centrifuge.below(), block("create", "creative_motor").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP), 3);
        ((CreativeMotorBlockEntity) level.getBlockEntity(centrifuge.below())).generatedSpeed.setValue(256);
        GasCentrifugeBlockEntity stage = (GasCentrifugeBlockEntity) level.getBlockEntity(centrifuge.above(3));
        stage.setGrade(UraniumGrade.LEU_45);
        stage.fluidHandler().fill(new FluidStack(ProcessFluids.UF6.get(), 1000), FluidAction.EXECUTE);

        for (String id : List.of("pressure_vessel", "pressuriser", "relief_valve", "steam_generator", "enrichment/leu45_uranium_dioxide", "enrichment/leu45_green_fuel_pellet",
                "enrichment/leu45_fuel_pellet", "enrichment/leu45_fuel_rod", "enrichment/leu45_fuel_assembly", "reprocessing/shearing_leu45_fuel",
                "reprocessing/dissolving_leu45_fuel", "reprocessing/separating_leu45_fuel"))
            check.accept("recipe cnaadditions:" + id + " is loaded", level.getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath("cnaadditions", id)).isPresent());
        check.accept("spent LEU 4.5% cools into its own cooled item", FuelAssemblyItem.cooledItem(FuelKind.LEU_45) == Registration.COOLED_LEU45_FUEL_ASSEMBLY.get());
    }

    private static void build(ServerLevel level, Core c, BlockPos base) {
        c.o = base;
        c.fuel.clear();
        c.acceptors.clear();
        for (int x = -1; x <= 3; x++) for (int y = -1; y <= 3; y++) for (int z = -1; z <= 3; z++) {
            if (x >= 0 && x <= 2 && y >= 0 && y <= 2 && z >= 0 && z <= 2) continue;
            level.setBlock(base.offset(x, y, z), Registration.PRESSURE_VESSEL.get().defaultBlockState(), 3);
        }
        for (int[] column : new int[][] {{1, 0}, {0, 1}, {2, 1}, {1, 2}}) {
            for (int y = 0; y <= 2; y++) {
                BlockPos pos = base.offset(column[0], y, column[1]);
                level.setBlock(pos, block("create_new_age", "reactor_rod").defaultBlockState(), 3);
                ((FuelChannel) rod(level, pos)).cnaadditions$load(new ItemStack(Registration.LEU45_FUEL_ASSEMBLY.get()));
                c.fuel.add(pos);
            }
            BlockPos acceptor = base.offset(column[0], 3, column[1]);
            level.setBlock(acceptor, block("create_new_age", "reactor_fuel_acceptor").defaultBlockState(), 3);
            c.acceptors.add(acceptor);
        }
        for (int y = 0; y <= 2; y++) level.setBlock(base.offset(1, y, 1), Registration.BORON_CARBIDE_CONTROL_ROD.get().defaultBlockState(), 3);
        c.port = base.offset(3, 1, 1);
        level.setBlock(c.port, Registration.COOLANT_PORT.get().defaultBlockState(), 3);
        c.valve = base.offset(0, 3, 0);
        level.setBlock(c.valve, Registration.RELIEF_VALVE.get().defaultBlockState().setValue(ReliefValveBlock.FACING, Direction.UP), 3);
        c.pressuriser = base.offset(0, -1, 0);
        level.setBlock(c.pressuriser, Registration.PRESSURISER.get().defaultBlockState(), 3);
        BlockPos burner = c.pressuriser.below();
        level.setBlock(burner, block("create", "blaze_burner").defaultBlockState().setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.KINDLED), 3);
        fuelBurner(level, burner);
        c.hole = base.offset(2, 1, 3);
        c.controller = base.offset(-1, 1, 1);
        level.setBlock(c.controller, Registration.REACTOR_CONTROLLER.get().defaultBlockState().setValue(ReactorControllerBlock.FACING, Direction.WEST), 3);
        circulate(level, c.port);
    }

    /** Gives a Blaze Burner fuel for a long while. */
    static void fuelBurner(ServerLevel level, BlockPos burner) {
        CompoundTag tag = level.getBlockEntity(burner).saveWithoutMetadata(level.registryAccess());
        tag.putInt("fuelLevel", 1);
        tag.putInt("burnTimeRemaining", 100_000);
        level.getBlockEntity(burner).loadWithComponents(tag, level.registryAccess());
    }

    /** Puts the main core at a steady power, with its rods where they hold it critical. */
    private static void steady(ServerLevel level, ReactorControllerBlockEntity c, double power) {
        Params p = CnaConfig.params();
        if (power > 0) {
            for (BlockPos pos : main.fuel) rod(level, pos).heat = (float) (p.coolantRatedHeat * p.rodMeltdownHeat);
            double rho = ReactorCore.fuelReactivity(main.fuel.size(), c.lastInputs().fuelKSum, p), worth = 3 * p.boronWorth;
            double lo = 0, hi = 1;
            for (int i = 0; i < 40; i++) {
                double mid = (lo + hi) / 2;
                if (ControlRod.integralWorth(mid) * worth < rho) lo = mid;
                else hi = mid;
            }
            for (int y = 0; y <= 2; y++)
                ((ControlRodBlockEntity) level.getBlockEntity(main.o.offset(1, y, 1))).update(hi, ControlRodBlockEntity.Drive.AUTOMATIC);
        }
        c.core().setSteadyState(power, main.fuel.size(), c.lastInputs().fuelKSum, p);
    }

    private static Pig pig(ServerLevel level, BlockPos pos) {
        Pig pig = EntityType.PIG.create(level);
        pig.setNoAi(true);
        pig.setNoGravity(true);
        pig.moveTo(pos.getX() + 0.5, pos.getY() + 0.02, pos.getZ() + 0.5);
        level.addFreshEntity(pig);
        return pig;
    }

    /** Whether a player breaking the block at pos succeeds. */
    private static boolean breaks(ServerLevel level, FakePlayer player, BlockPos pos) {
        return !NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, level.getBlockState(pos), player)).isCanceled();
    }

    /** Pumps: keeps a Coolant Port's cold tank full and its hot tank from filling up. */
    private static void circulate(ServerLevel level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof CoolantPortBlockEntity port)) return;
        int room = CoolantPortBlockEntity.CAPACITY - port.coldAmount();
        if (room > 0) port.fluidHandler().fill(new FluidStack(Fluids.WATER, room), FluidAction.EXECUTE);
        if (port.hotAmount() > 4000) port.fluidHandler().drain(2000, FluidAction.EXECUTE);
    }

    /** Keeps a loose Steam Generator boiling. */
    private static void feed(ServerLevel level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof SteamGeneratorBlockEntity g)) return;
        g.fluidHandler(Direction.NORTH).drain(8000, FluidAction.EXECUTE);
        g.fluidHandler(Direction.NORTH).fill(new FluidStack(CoolantFluids.PRESSURISED_WATER.get(), 8000), FluidAction.EXECUTE);
        g.fluidHandler(Direction.DOWN).fill(new FluidStack(Fluids.WATER, 8000), FluidAction.EXECUTE);
    }

    private static String goggles(ReactorControllerBlockEntity c) {
        return String.join(" | ", new ReactorReadout(c.readout(), false).goggleLines(true).stream().map(x -> x.getString()).toList());
    }

    private static com.cnaadditions.fuel.PortState acceptor(ServerLevel level, Core c, int i) {
        return ((RefuellingPortAccess) level.getBlockEntity(c.acceptors.get(i))).cnaadditions$port();
    }

    private static ReactorControllerBlockEntity controller(ServerLevel level, Core c) {
        return (ReactorControllerBlockEntity) level.getBlockEntity(c.controller);
    }

    private static ReactorRodBlockEntity rod(ServerLevel level, BlockPos pos) {
        return (ReactorRodBlockEntity) level.getBlockEntity(pos);
    }

    private static Block block(String namespace, String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(namespace, id));
    }
}
