package com.cnaadditions.selftest;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.Registration;
import com.cnaadditions.coolant.CoolantFluids;
import com.cnaadditions.coolant.CoolantPortBlockEntity;
import com.cnaadditions.coolant.HeatExchangerBlockEntity;
import com.cnaadditions.msr.CalutronBlockEntity;
import com.cnaadditions.msr.FreezePlugBlock;
import com.cnaadditions.msr.MsrPlant;
import com.cnaadditions.msr.OffGasTankBlockEntity;
import com.cnaadditions.msr.PrimaryExchangerBlockEntity;
import com.cnaadditions.msr.SaltPipeBlock;
import com.cnaadditions.msr.SaltProcessorBlockEntity;
import com.cnaadditions.fuel.ProcessFluids;
import com.cnaadditions.reactor.ReactorDisplayOptions;
import com.cnaadditions.reactor.ReactorDisplaySources;
import com.cnaadditions.reactor.control.ControlRodBlockEntity;
import com.cnaadditions.reactor.control.ReactorControllerBlock;
import com.cnaadditions.reactor.control.ReactorControllerBlockEntity;
import com.cnaadditions.reactor.control.ReactorReadout;
import com.cnaadditions.reactor.control.ReactorStructure;
import com.cnaadditions.reactor.physics.ControlRod;
import com.cnaadditions.reactor.physics.Params;
import com.cnaadditions.reactor.physics.ReactorCore;
import com.cnaadditions.reactor.physics.ReactorType;
import com.cnaadditions.reactor.physics.SaltLoop;
import com.cnaadditions.reactor.physics.TripReason;
import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * In-world checks of the molten salt reactor (phase 13), run from {@link SelfTest}. The plant, relative to its base:
 * <pre>
 *   Core Vessel x 0..6, y 0..6, z 0..6 (5x5x5 Sealed Graphite inside); Salt Ports at (3,0,3) and (3,6,3);
 *   Control Rod Thimbles at (2|4, 6, 2|4) with boron carbide rods on them; controller at (-1,3,3).
 *   Loop: up from the top port to y 8, east to x 8 (High-Temperature Pump at (6,8,3), cogwheel and motor beside it), down x 8 (Salt Feed Port
 *   y 6, Sparger y 4 with an Off-gas Tank east of it, Primary Heat Exchanger y 2) to y -2, west to x 3, up into the
 *   bottom port. Freeze Plug at (5,-3,3) with an Encased Fan north of it; five Drain Tanks under it, a Salt Heater on a
 *   superheated blaze burner beside them and another beside the loop.
 * </pre>
 * The fill, drain and plug times are shortened for the test.
 */
final class MsrSelfTest {
    private static BlockPos processor, removal, o, controller, pumpMotor, fanMotor, exchanger, offGas, feed, plug, hole, calutron, slowCalutron, sizeController, portController;
    private static final List<BlockPos> rods = new ArrayList<>();
    private static double savedFill, savedDrain, savedMelt, savedFreeze, saltBeforeLeak;
    private static int savedLithium, savedUranium, savedSalvage;
    private static double savedProcess, savedStrip;
    private static boolean circulating;

    private MsrSelfTest() {}

    static void tick(ServerLevel level, int tick, BlockPos origin, BiConsumer<String, Boolean> check) {
        if (circulating && exchanger != null) circulate(level);
        switch (tick) {
            case 20 -> setUp(level, origin, check);
            case 26 -> feedSalt(level, check);
            case 75 -> filled(level, check);
            case 80 -> {
                var reply = controller(level).interact(false);
                check.accept("... with the flow up a right-click resets it: " + reply.getString() + " / " + controller(level).core().tripReason(),
                        !controller(level).core().tripped());
                steady(level);
            }
            case 110 -> atPower(level, check);
            case 120 -> motor(level, pumpMotor, 0);
            case 260 -> pumpTripped(level, check);
            case 265 -> motor(level, fanMotor, 0);
            case 330 -> drained(level, check);
            case 335 -> {
                motor(level, fanMotor, 64);
                motor(level, pumpMotor, 128);
            }
            case 390 -> refilled(level, check);
            case 400 -> breakPipe(level);
            case 430 -> leaked(level, check);
            case 440 -> calutrons(level, check);
            case 450 -> restore();
            case 500 -> meltedBack(level, check);
            default -> {}
        }
    }

    // ------------------------------------------------------------------ checks

    private static void feedSalt(ServerLevel level, BiConsumer<String, Boolean> check) {
        ReactorControllerBlockEntity c = controller(level);
        MsrPlant m = c.plant();
        check.accept(String.format("a hollow box of Core Vessel Walls round 5x5x5 Sealed Graphite, with its salt loop, is a molten salt reactor: %s, %s, problem %s",
                c.reactorType(), c.status(), m == null ? "no plant" : m.problem), c.reactorType() == ReactorType.MOLTEN_SALT && c.status().operating);
        if (m == null || !m.valid()) return;
        check.accept(String.format("... 125 Sealed Graphite Blocks count as %d channels, core %.0f mB, loop %.0f mB, 5 Drain Tanks hold %.0f mB, %d thimbles, %d heaters on the loop and %d on the tanks",
                m.channels, m.coreVolume, m.loopVolume, m.drainCapacity, m.thimbles.size(), m.loopHeaters.size(), m.drainHeaters.size()),
                m.channels == 31 && m.coreVolume == 31_250 && m.drainCapacity == 40_000 && m.thimbles.size() == 4 && m.loopHeaters.size() == 1 && m.drainHeaters.size() == 1);
        check.accept(String.format("... a control rod standing in each thimble gives a shutdown margin of %.1f $", c.shutdownMargin() / CnaConfig.params().beta),
                c.shutdownMargin() > ReactorControllerBlockEntity.requiredShutdownMargin(CnaConfig.params()));
        IItemHandler port = level.getCapability(Capabilities.ItemHandler.BLOCK, feed, Direction.UP);
        int taken = 0;
        for (int i = 0; i < 36; i++) if (port != null && port.insertItem(0, new ItemStack(Registration.U233_FUEL_SALT.get()), false).isEmpty()) taken++;
        for (int i = 0; i < 4; i++) if (port != null && port.insertItem(0, new ItemStack(Registration.CARRIER_SALT.get()), false).isEmpty()) taken++;
        boolean overflow = port != null && port.insertItem(0, new ItemStack(Registration.THORIUM_SALT.get()), false).isEmpty();
        boolean other = port != null && port.insertItem(0, new ItemStack(Registration.LEU12_FUEL_PEBBLE.get()), true).isEmpty();
        check.accept(String.format("a Salt Feed Port melts 40 buckets of salt into the Drain Tanks (%d taken, %.0f mB), refuses more than they hold (%s) and anything else (%s)",
                taken, c.salt().salt(), overflow, other), taken == 40 && c.salt().salt() == 40_000 && !overflow && !other);
        boolean capsule = port != null && port.insertItem(0, new ItemStack(Registration.U233_ENRICHING_CAPSULE.get()), false).isEmpty();
        boolean second = port != null && port.insertItem(0, new ItemStack(Registration.U233_ENRICHING_CAPSULE.get()), false).isEmpty();
        check.accept(String.format("... an enriching capsule goes in while the core is not running (%s), the next only after a pause (%s); fissile %.3f per bucket",
                capsule, second, c.salt().concentration(CnaConfig.params())), capsule && !second);
        int thorium = 0;
        for (int i = 0; i < 10; i++) if (port != null && port.insertItem(0, new ItemStack(Registration.THORIUM_TETRAFLUORIDE.get()), false).isEmpty()) thorium++;
        check.accept(String.format("... Thorium Tetrafluoride goes in until the salt holds what Thorium Salt does (%d taken, %.0f units in 40 buckets)", thorium, c.salt().thorium()),
                thorium == 4 && c.salt().thorium() == 40);
        // The plant has stood heating: its heaters hold it just under the inlet temperature.
        c.salt().setTemperatures(560, 560, 560, 560);
    }

    private static void filled(ServerLevel level, BiConsumer<String, Boolean> check) {
        ReactorControllerBlockEntity c = controller(level);
        SaltLoop s = c.salt();
        BlockState plugState = level.getBlockState(plug);
        check.accept(String.format("with the plant hot, helium in the Off-gas Tank and the fan turning, the salt is pushed up and the plug frozen: %s, %.0f / %.0f mB in the loop, plug %s, helium %d mB",
                s.phase(), s.inLoop(), c.plant().fullVolume(), plugState.getValue(FreezePlugBlock.MELTED) ? "melted" : "frozen", offGas(level).helium()),
                s.filled() && plugState.getValue(FreezePlugBlock.MELTED) == false && offGas(level).helium() < OffGasTankBlockEntity.CAPACITY);
        check.accept("... the core stays tripped until reset: " + c.core().tripReason(), c.core().tripped());
        var early = c.interact(false);
        check.accept("... a reset waits for the pumps to bring the flow up: " + early.getString() + ", flow " + String.format("%.2f", c.salt().flow()),
                c.core().tripped() && c.core().tripReason() == TripReason.SALT_DRAINED);
        c.salt().setFlow(1); // as if the pumps had run for a while
    }

    /** Puts the core at full power with the salt at its full-power temperatures and the rods where they hold it. */
    private static void steady(ServerLevel level) {
        ReactorControllerBlockEntity c = controller(level);
        Params p = CnaConfig.params();
        c.salt().setTemperatures(632, 565, 632, 560);
        ReactorCore.Inputs in = c.lastInputs();
        if (in == null) return;
        double rho = ReactorCore.fuelReactivity(in.fuelledRods, in.fuelKSum, p) + c.salt().reactivity(p);
        double worth = 4 * p.boronWorth, lo = 0, hi = 1;
        for (int i = 0; i < 40; i++) {
            double mid = (lo + hi) / 2;
            if (ControlRod.integralWorth(mid) * worth < rho) lo = mid;
            else hi = mid;
        }
        for (BlockPos r : rods) ((ControlRodBlockEntity) level.getBlockEntity(r)).update(hi, ControlRodBlockEntity.Drive.AUTOMATIC);
        c.core().setSteadyState(1, in.fuelledRods, in.fuelKSum, p);
        double sparged = (1 + p.xenonBurnRatio) / (1 + p.xenonBurnRatio + SaltLoop.xenonStripping(p));
        c.core().setXenon(p.iodineShare, sparged);
        c.salt().setBreeding(20, 30); // a while at power: something for the processing to take out
    }

    private static void atPower(ServerLevel level, BiConsumer<String, Boolean> check) {
        ReactorControllerBlockEntity c = controller(level);
        PrimaryExchangerBlockEntity ex = (PrimaryExchangerBlockEntity) level.getBlockEntity(exchanger);
        check.accept(String.format("at power the Primary Heat Exchanger heats coolant salt: power %.0f%%, trip %s, %d mB hot coolant salt, inlet %.0f C, outlet %.0f C",
                c.core().power() * 100, c.core().tripReason(), ex.hotAmount(), c.salt().inletTemp(), c.salt().outletTemp()),
                !c.core().tripped() && c.core().power() > 0.5 && ex.hotAmount() > 0);
        check.accept(String.format("... the Sparger sweeps xenon out into the Off-gas Tank (%s, fission gas %.1f)", c.sparging(), offGas(level).gas()),
                c.sparging() && offGas(level).gas() > 0);
        MsrPlant m = c.plant();
        SaltProcessorBlockEntity unit = (SaltProcessorBlockEntity) level.getBlockEntity(processor);
        check.accept(String.format("the plant takes in its Salt Processing Unit and Decay Tanks (%d, %d), which clean the running salt: %s, %d mB waste, Pa %.1f in the salt, %.1f in the tanks",
                m.processors.size(), m.decayTanks.size(), unit.status(), unit.waste(), c.salt().protactinium(), c.salt().tankProtactinium()),
                m.processors.size() == 1 && m.decayTanks.size() == 3 && unit.waste() > 500 && c.salt().tankProtactinium() > 10 && c.salt().protactinium() < 10
                        && c.salt().fissionProducts() < 10);
        check.accept("... it recovers U-233 from the Frozen Fuel Salt: " + unit.oxide(), unit.oxide().is(Registration.URANIUM_233_OXIDE.get()));
        IFluidHandler tritium = level.getCapability(Capabilities.FluidHandler.BLOCK, removal, Direction.NORTH);
        int mb = tritium == null ? 0 : tritium.getFluidInTank(0).getAmount();
        check.accept(String.format("a Tritium Removal Unit on the Off-gas Tank takes its tritium out: %.0f Ci left, %d mB of gas", offGas(level).tritium(), mb),
                offGas(level).tritium() < 450 && mb > 0);
        String g = goggles(c);
        check.accept("... goggles show the breeding: " + g, g.contains("Breeding") && g.contains("Protactinium"));
        check.accept("... goggles show the salt plant: " + g, g.contains("Molten salt") && g.contains("Inlet / outlet") && g.contains("Salt pumps"));
        List<DisplaySource> all = DisplaySource.getAll(level, c.getBlockPos());
        List<DisplaySource> shown = ReactorDisplayOptions.sources(level, c.getBlockPos(), all, null);
        check.accept("a Display Link on a salt plant leaves out the rod heat map and rod readings",
                shown.contains(ReactorDisplaySources.CONTROL.get()) && !shown.contains(ReactorDisplaySources.MAP.get())
                        && !shown.contains(ReactorDisplaySources.STATUS.get()));
        check.accept("... but a link already showing the heat map keeps it",
                ReactorDisplayOptions.sources(level, c.getBlockPos(), all, ReactorDisplaySources.MAP.get()).contains(ReactorDisplaySources.MAP.get()));
    }

    private static void pumpTripped(ServerLevel level, BiConsumer<String, Boolean> check) {
        ReactorControllerBlockEntity c = controller(level);
        check.accept("the Salt Pump stops: the core trips on low flow and the salt stays in the loop: " + c.core().tripReason() + ", " + c.salt().phase(),
                c.core().tripReason() == TripReason.LOW_FLOW && c.salt().filled());
    }

    private static void drained(ServerLevel level, BiConsumer<String, Boolean> check) {
        ReactorControllerBlockEntity c = controller(level);
        BlockState st = level.getBlockState(plug);
        check.accept(String.format("the Freeze Plug's fan stops: the plug melts and the salt drains into the tanks: %s, %.0f mB in the loop, plug %s, trip %s",
                c.salt().phase(), c.salt().inLoop(), st.getValue(FreezePlugBlock.MELTED) ? "melted" : "frozen", c.core().tripReason()),
                c.salt().phase() == SaltLoop.Phase.DRAINED && st.getValue(FreezePlugBlock.MELTED) && c.core().tripped());
    }

    private static void refilled(ServerLevel level, BiConsumer<String, Boolean> check) {
        ReactorControllerBlockEntity c = controller(level);
        check.accept("fan and pump back: the plant fills itself again, with no player: " + c.salt().phase() + ", " + c.salt().inLoop() + " mB in the loop",
                c.salt().filled());
    }

    private static net.minecraft.world.level.block.state.BlockState brokenState;
    private static final List<ItemStack> leftovers = new ArrayList<>();

    private static void breakPipe(ServerLevel level) {
        saltBeforeLeak = controller(level).salt().salt();
        // The test world is kept between runs: clear frozen salt left by earlier ones.
        for (BlockPos pos : BlockPos.betweenClosed(hole.offset(-6, -8, -6), hole.offset(6, 4, 6)))
            if (level.getBlockState(pos).is(Registration.FROZEN_FUEL_SALT.get())) level.removeBlock(pos.immutable(), false);
        leftovers.clear();
        brokenState = level.getBlockState(hole);
        level.destroyBlock(hole, false);
    }

    /** The loop repaired: the frozen blocks go back through a Salt Feed Port as they were. */
    private static void meltedBack(ServerLevel level, BiConsumer<String, Boolean> check) {
        ReactorControllerBlockEntity c = controller(level);
        double before = c.salt().salt(), u233 = c.salt().u233(), mb = 0, fissile = 0;
        boolean taken = !leftovers.isEmpty();
        for (ItemStack stack : leftovers) {
            var held = stack.get(Registration.SALT_CONTENT.get());
            mb += held.mb();
            fissile += held.u233();
            taken &= c.msrFeed(stack, false);
        }
        check.accept(String.format("frozen salt from the leak goes back through a Salt Feed Port: %d blocks, %.0f mB and %.2f U-233 returned (%s)",
                leftovers.size(), c.salt().salt() - before, c.salt().u233() - u233, taken), taken && Math.abs(c.salt().salt() - before - mb) < 1
                && Math.abs(c.salt().u233() - u233 - fissile) < 1e-6 && Math.abs(before + mb - saltBeforeLeak) < 1);
        check.accept("... and a frozen block with no record is refused there",
                !c.msrFeed(new ItemStack(Registration.FROZEN_FUEL_SALT.get()), true));
    }

    private static void leaked(ServerLevel level, BiConsumer<String, Boolean> check) {
        ReactorControllerBlockEntity c = controller(level);
        int frozen = 0;
        for (BlockPos pos : BlockPos.betweenClosed(hole.offset(-6, -8, -6), hole.offset(6, 4, 6)))
            if (level.getBlockState(pos).is(Registration.FROZEN_FUEL_SALT.get())) {
                frozen++;
                // What breaking it drops keeps the record.
                leftovers.addAll(net.minecraft.world.level.block.Block.getDrops(level.getBlockState(pos), level, pos.immutable(),
                        level.getBlockEntity(pos)));
                level.removeBlock(pos.immutable(), false);
            }
        check.accept(String.format("a broken Salt Pipe lets the loop's salt out: %.0f mB lost, %d Frozen Fuel Salt blocks around the hole, %s, trip %s",
                saltBeforeLeak - c.salt().salt(), frozen, c.salt().phase(), c.core().tripReason()), saltBeforeLeak - c.salt().salt() > 30_000 && frozen > 0
                && c.salt().inLoop() == 0 && c.core().tripped());
        check.accept("... and with the loop open the controller names the gap: " + c.status() + ", " + (c.plant() == null ? "-" : c.plant().problem + " at " + c.plant().problemAt),
                c.status() == ReactorControllerBlockEntity.Status.SALT_LOOP_INCOMPLETE);
        level.setBlock(hole, brokenState, 3);
    }

    private static void calutrons(ServerLevel level, BiConsumer<String, Boolean> check) {
        CalutronBlockEntity fast = (CalutronBlockEntity) level.getBlockEntity(calutron), slow = (CalutronBlockEntity) level.getBlockEntity(slowCalutron);
        check.accept(String.format("a Calutron at 256 RPM separates lithium into Lithium-7 (%s) and LEU 12%% into HEU 33%% (%s)", fast.output(0), fast.output(1)),
                fast.output(0).is(Registration.LITHIUM_7.get()) || fast.output(1).is(Registration.LITHIUM_7.get()));
        boolean heu = false;
        for (int i = 0; i < 3; i++) heu |= fast.output(i).is(Registration.HEU33_URANIUM_TETRAFLUORIDE.get());
        check.accept("... three LEU 12% uranium tetrafluoride give one HEU 33%", heu);
        check.accept(String.format("... at 128 RPM it separates nothing (%s), and its stress is %.0f SU per RPM: %,.0f SU at 256 RPM", slow.output(0),
                BlockStressValues.getImpact(Registration.CALUTRON.get()), BlockStressValues.getImpact(Registration.CALUTRON.get()) * 256),
                slow.output(0).isEmpty() && Math.abs(BlockStressValues.getImpact(Registration.CALUTRON.get()) * 256 - 2_949_120) < 1);
        ReactorControllerBlockEntity small = (ReactorControllerBlockEntity) level.getBlockEntity(sizeController);
        check.accept("a Core Vessel only 4 blocks inside is refused: " + small.status() + ", " + (small.plant() == null ? "-" : small.plant().problem),
                small.status() == ReactorControllerBlockEntity.Status.VESSEL_INCOMPLETE && small.plant() != null && small.plant().problem == MsrPlant.Problem.VESSEL_SIZE);
        ReactorControllerBlockEntity port = (ReactorControllerBlockEntity) level.getBlockEntity(portController);
        check.accept("a Core Vessel with no Salt Port in its bottom face is refused: " + port.status() + ", " + (port.plant() == null ? "-" : port.plant().problem),
                port.status() == ReactorControllerBlockEntity.Status.SALT_LOOP_INCOMPLETE && port.plant() != null && port.plant().problem == MsrPlant.Problem.NO_BOTTOM_PORT);
    }

    // ------------------------------------------------------------------ breeding, on the salt model alone

    /** What a run of the salt model at full power came to, over its last hours. */
    private record Bred(double ratio, int allCapsules, int capsules, double u233Out, double seedOut, double u235Left, double concentration) {}

    /**
     * A core of {@code side} at full power for 160 hours, topped up with capsules when below one unit per bucket as a
     * Salt Feed Port would, and with thorium; counted over the last 40 hours.
     */
    private static Bred run(Params p, int side, boolean processed, boolean heuSeed) {
        SaltLoop s = new SaltLoop();
        SaltLoop.Inputs in = new SaltLoop.Inputs();
        in.channels = side * side * side / p.msrGraphitePerChannel;
        in.coreVolume = side * side * side * (double) p.msrSaltPerGraphite;
        in.loopVolume = 4000;
        in.loopBlocks = 40;
        in.graphiteBlocks = side * side * side;
        in.drainTanks = 12;
        in.meanSide = side;
        in.fanRunning = true;
        in.wantFill = true;
        in.fissionPower = 1;
        in.sparging = processed;
        in.processing = processed ? 1 : 0;
        in.paCapacity = processed ? 5 * p.msrDecayTankCapacity : 0;
        double buckets = (in.coreVolume + in.loopVolume) / 1000;
        if (heuSeed) s.addSalt(buckets * 1000, 0, 1.2, 2.4, 1);
        else s.addSalt(buckets * 1000, 1, 0, 0, 1);
        s.setFilled(in, p);
        int capsules = 0, all = 0;
        double u233Out = 0, seedOut = 0;
        int hour = 72_000;
        for (int t = 0; t < 160 * hour; t++) {
            boolean last = t >= 120 * hour;
            if (t % 200 == 0) {
                if (s.concentration(p) < 1) {
                    s.addFissile(p.msrCapsuleFissile, 0, 0);
                    all++;
                    if (last) capsules++;
                }
                if (s.thorium() < buckets) s.addThorium(1);
            }
            s.setTemperatures(630, 565, 630, 560);
            in.skim = s.concentration(p) >= 1;
            s.step(in, p);
            if (last) {
                u233Out += s.skimmedU233();
                seedOut += s.skimmedSeed();
            }
        }
        return new Bred(s.breedingRatio(), all, capsules, u233Out, seedOut, s.u235(), s.concentration(p));
    }

    private static void breeding(Params p, BiConsumer<String, Boolean> check) {
        double processHours = p.msrProcessHours;
        p.msrProcessHours = 1;
        Bred breeder = run(p, 7, true, false), burner = run(p, 7, false, false), small = run(p, 5, true, false), heu = run(p, 7, true, true);
        check.accept(String.format("a 7x7x7 core with sparging, processing and Decay Tanks breeds (ratio %.3f): %d capsules and %.1f U-233 skimmed off in 40 h at full power",
                breeder.ratio, breeder.capsules, breeder.u233Out), breeder.ratio > 1.02 && breeder.capsules == 0 && breeder.u233Out > 5);
        check.accept(String.format("... without them it burns more than it makes (ratio %.3f, %d capsules in 40 h)", burner.ratio, burner.capsules),
                burner.ratio < 0.95 && burner.capsules > 0 && burner.u233Out == 0);
        check.accept(String.format("... and a 5x5x5 core never breaks even, however it is processed (ratio %.3f)", small.ratio), small.ratio < 1);
        check.accept(String.format("... a HEU 33%% seed is skimmed out as bred U-233 takes over: %.1f U-235 left, concentration %.2f", heu.u235Left, heu.concentration),
                heu.u235Left < 1 && heu.concentration > 1 && heu.concentration < p.msrMaxConcentration);
        check.accept(String.format("... starting a 7x7x7 breeder takes %d capsules of make-up in all", breeder.allCapsules), breeder.allCapsules > 0);
        // A shut down core full of protactinium: it stops turning into fissile at the port's limit.
        SaltLoop s = new SaltLoop();
        SaltLoop.Inputs idle = new SaltLoop.Inputs();
        s.addSalt(40_000, 1, 0, 0, 1);
        s.setBreeding(0, 500);
        for (int t = 0; t < 40 * 72_000; t++) s.step(idle, p);
        check.accept(String.format("... protactinium left in a shut down core's salt never enriches it past %.1f (%.3f, %.0f units still waiting)", p.msrMaxConcentration,
                s.concentration(p), s.protactinium()), s.concentration(p) <= p.msrMaxConcentration + 1e-6 && s.concentration(p) > p.msrMaxConcentration - 0.01
                && s.protactinium() > 400);
        p.msrProcessHours = processHours;
    }

    // ------------------------------------------------------------------ building

    private static void setUp(ServerLevel level, BlockPos origin, BiConsumer<String, Boolean> check) {
        Params p = CnaConfig.params();
        savedFill = p.msrFillRate;
        savedDrain = p.msrDrainRate;
        savedMelt = p.msrPlugMeltSeconds;
        savedFreeze = p.msrPlugFreezeSeconds;
        savedLithium = p.calutronLithiumTicks;
        savedUranium = p.calutronUraniumTicks;
        savedProcess = p.msrProcessHours;
        savedSalvage = p.msrSalvageTicks;
        savedStrip = p.msrTritiumStripPerTick;
        p.msrProcessHours = 0.0002;
        p.msrSalvageTicks = 20;
        p.msrTritiumStripPerTick = 1;
        breeding(p, check);
        p.msrFillRate = 2000;
        p.msrDrainRate = 2000;
        p.msrPlugMeltSeconds = 2;
        p.msrPlugFreezeSeconds = 0.5;
        p.calutronLithiumTicks = 20;
        p.calutronUraniumTicks = 40;

        o = origin.offset(0, 10, 0);
        for (int cx = -1; cx <= 3; cx++)
            for (int cz = -1; cz <= 2; cz++)
                level.setChunkForced((o.getX() >> 4) + cx, (o.getZ() >> 4) + cz, true);
        for (BlockPos pos : BlockPos.betweenClosed(o.offset(-4, -8, -4), o.offset(44, 12, 12)))
            if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);

        vessel(level, o, 5, true, true);
        rods.clear();
        for (int[] t : new int[][] {{2, 2}, {4, 2}, {2, 4}, {4, 4}}) {
            BlockPos r = o.offset(t[0], 7, t[1]);
            level.setBlock(r, Registration.BORON_CARBIDE_CONTROL_ROD.get().defaultBlockState(), 3);
            rods.add(r);
        }
        controller = o.offset(-1, 3, 3);
        level.setBlock(controller, Registration.REACTOR_CONTROLLER.get().defaultBlockState().setValue(ReactorControllerBlock.FACING, Direction.WEST), 3);
        // The loop.
        pipe(level, o.offset(3, 7, 3), o.offset(3, 8, 3));
        pipe(level, o.offset(4, 8, 3), o.offset(8, 8, 3));
        pipe(level, o.offset(8, -2, 3), o.offset(8, 7, 3));
        pipe(level, o.offset(3, -2, 3), o.offset(7, -2, 3));
        pipe(level, o.offset(3, -1, 3), o.offset(3, -1, 3));
        BlockState pumpState = Registration.SALT_PUMP.get().defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST);
        level.setBlock(o.offset(6, 8, 3), pumpState, 3);
        // Turned by a cogwheel beside it, as a Mechanical Pump is.
        level.setBlock(o.offset(6, 8, 4), block("create", "cogwheel").defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X), 3);
        pumpMotor = o.offset(7, 8, 4);
        level.setBlock(pumpMotor, block("create", "creative_motor").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.WEST), 3);
        feed = o.offset(8, 6, 3);
        level.setBlock(feed, Registration.FEED_PORT.get().defaultBlockState(), 3);
        level.setBlock(o.offset(8, 4, 3), Registration.SPARGER.get().defaultBlockState(), 3);
        offGas = o.offset(9, 4, 3);
        level.setBlock(offGas, Registration.OFF_GAS_TANK.get().defaultBlockState(), 3);
        offGas(level).fluidHandler().fill(new FluidStack(CoolantFluids.HELIUM.get(), OffGasTankBlockEntity.CAPACITY), FluidAction.EXECUTE);
        exchanger = o.offset(8, 2, 3);
        level.setBlock(exchanger, Registration.PRIMARY_EXCHANGER.get().defaultBlockState(), 3);
        hole = o.offset(4, -2, 3);
        // The drain system: the plug at the bottom, its fan, the tanks, and heaters.
        plug = o.offset(5, -3, 3);
        level.setBlock(plug, Registration.FREEZE_PLUG.get().defaultBlockState(), 3);
        level.setBlock(o.offset(5, -3, 2), block("create", "encased_fan").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.SOUTH), 3);
        fanMotor = o.offset(5, -3, 1);
        level.setBlock(fanMotor, block("create", "creative_motor").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.SOUTH), 3);
        for (int[] t : new int[][] {{5, 3}, {4, 3}, {6, 3}, {5, 2}, {5, 4}})
            level.setBlock(o.offset(t[0], -4, t[1]), Registration.DRAIN_TANK.get().defaultBlockState(), 3);
        heater(level, o.offset(4, -4, 4));
        heater(level, o.offset(7, -2, 4));
        // Breeding: a Salt Processing Unit beside the loop with three Decay Tanks, and a Tritium Removal Unit on the
        // Off-gas Tank, each turned from below.
        processor = o.offset(9, 1, 3);
        level.setBlock(processor, Registration.SALT_PROCESSOR.get().defaultBlockState(), 3);
        for (BlockPos t : new BlockPos[] {o.offset(10, 1, 3), o.offset(11, 1, 3), o.offset(10, 2, 3)})
            level.setBlock(t, Registration.DECAY_TANK.get().defaultBlockState(), 3);
        removal = o.offset(10, 4, 3);
        level.setBlock(removal, Registration.TRITIUM_REMOVAL_UNIT.get().defaultBlockState(), 3);
        for (BlockPos unit : new BlockPos[] {processor, removal}) {
            level.setBlock(unit.below(), block("create", "creative_motor").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP), 3);
            motor(level, unit.below(), 128);
        }
        offGas(level).addTritium(500);
        IFluidHandler f2 = level.getCapability(Capabilities.FluidHandler.BLOCK, processor, Direction.NORTH);
        IItemHandler salvage = level.getCapability(Capabilities.ItemHandler.BLOCK, processor, Direction.UP);
        int filledF2 = f2 == null ? 0 : f2.fill(new FluidStack(ProcessFluids.FLUORINE.get(), 4000), FluidAction.EXECUTE);
        boolean salt = salvage != null && salvage.insertItem(0, new ItemStack(Registration.FROZEN_FUEL_SALT.get()), false).isEmpty();
        check.accept("a Salt Processing Unit takes fluorine at its sides and Frozen Fuel Salt from funnels", filledF2 == 4000 && salt);
        motor(level, pumpMotor, 128);
        motor(level, fanMotor, 64);
        circulating = true;

        BlockState straight = level.getBlockState(o.offset(5, 8, 3)), bend = level.getBlockState(o.offset(8, 8, 3));
        check.accept("a High-Temperature Pipe joins its neighbours: straight along the run, a joint at the bend, a flange at the pump",
                straight.getValue(SaltPipeBlock.RUN) == SaltPipeBlock.Run.X && straight.getValue(SaltPipeBlock.end(Direction.EAST)) == SaltPipeBlock.End.RIM
                        && straight.getValue(SaltPipeBlock.end(Direction.WEST)) == SaltPipeBlock.End.PIPE && bend.getValue(SaltPipeBlock.RUN) == SaltPipeBlock.Run.JOINT
                        && bend.getValue(SaltPipeBlock.end(Direction.DOWN)) == SaltPipeBlock.End.PIPE);
        level.setBlock(o.offset(6, 8, 3), pumpState.setValue(BlockStateProperties.FACING, Direction.UP), 3);
        MsrPlant across = MsrPlant.scan(level, ReactorStructure.scan(level, controller), CnaConfig.params());
        level.setBlock(o.offset(6, 8, 3), pumpState, 3);
        MsrPlant inline = MsrPlant.scan(level, ReactorStructure.scan(level, controller), CnaConfig.params());
        check.accept("a pump across the pipe breaks the loop (" + across.problem + "), in line it closes it (" + inline.problem + ")",
                across.problem == MsrPlant.Problem.LOOP_OPEN && inline.problem == MsrPlant.Problem.NONE);
        // Two plants that must be refused, and two Calutrons.
        BlockPos small = o.offset(14, 0, 0);
        vessel(level, small, 4, true, true);
        sizeController = small.offset(-1, 2, 2);
        level.setBlock(sizeController, Registration.REACTOR_CONTROLLER.get().defaultBlockState().setValue(ReactorControllerBlock.FACING, Direction.WEST), 3);
        BlockPos portless = o.offset(24, 0, 0);
        vessel(level, portless, 5, false, true);
        portController = portless.offset(-1, 3, 3);
        level.setBlock(portController, Registration.REACTOR_CONTROLLER.get().defaultBlockState().setValue(ReactorControllerBlock.FACING, Direction.WEST), 3);
        calutron = o.offset(36, 0, 0);
        slowCalutron = o.offset(40, 0, 0);
        for (BlockPos pos : List.of(calutron, slowCalutron)) {
            level.setBlock(pos, Registration.CALUTRON.get().defaultBlockState(), 3);
            level.setBlock(pos.above(), block("create", "creative_motor").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.DOWN), 3);
            motor(level, pos.above(), pos.equals(calutron) ? 256 : 128);
            IItemHandler h = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.UP);
            Item lithium = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("tfmg", "lithium_ingot"));
            if (h != null) h.insertItem(0, new ItemStack(lithium), false);
        }

        // Fluids and recipes.
        var hx = new HeatExchangerBlockEntity(Registration.HEAT_EXCHANGER_BE.get(), BlockPos.ZERO, Registration.HEAT_EXCHANGER.get().defaultBlockState());
        check.accept("a Heat Exchanger takes hot coolant salt and gives coolant salt back", hx.fluidHandler().fill(new FluidStack(CoolantFluids.HOT_COOLANT_SALT.get(), 100), FluidAction.SIMULATE) == 100
                && CoolantFluids.cold(com.cnaadditions.reactor.physics.ReactorType.Coolant.SALT) == CoolantFluids.COOLANT_SALT.get());
        var port = new CoolantPortBlockEntity(Registration.COOLANT_PORT_BE.get(), BlockPos.ZERO, Registration.COOLANT_PORT.get().defaultBlockState());
        check.accept("a Coolant Port refuses coolant salt", port.fluidHandler().fill(new FluidStack(CoolantFluids.COOLANT_SALT.get(), 100), FluidAction.SIMULATE) == 0);
        for (String id : List.of("beryl_powder", "beryllium_fluoride_solution", "beryllium_fluoride", "lithium_7_fluoride", "lithium_fluoride", "carrier_salt",
                "coolant_salt", "thorium_tetrafluoride", "thorium_salt", "u233_fuel_salt", "heu33_fuel_salt", "leu12_uranium_tetrafluoride", "u233_enriching_capsule",
                "heu33_enriching_capsule", "nickel_alloy_ingot", "nickel_alloy_sheet", "sealed_graphite_block", "core_vessel_wall", "salt_port", "rod_thimble",
                "salt_processor", "decay_tank", "salt_pipe", "salt_pump", "primary_exchanger", "freeze_plug", "drain_tank", "salt_heater", "sparger", "off_gas_tank", "feed_port", "calutron"))
            check.accept("recipe cnaadditions:msr/" + id + " is loaded", level.getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath("cnaadditions", "msr/" + id)).isPresent());
    }

    /** Puts the LEU 12% feed into the fast Calutron once it has made its Lithium-7. */
    static void secondFeed(ServerLevel level) {
        IItemHandler h = level.getCapability(Capabilities.ItemHandler.BLOCK, calutron, Direction.UP);
        if (h != null) h.insertItem(0, new ItemStack(Registration.LEU12_URANIUM_TETRAFLUORIDE.get(), 3), false);
    }

    /** A Core Vessel with the given interior side, Sealed Graphite inside, Salt Ports in its bottom and top faces' middles. */
    private static void vessel(ServerLevel level, BlockPos base, int side, boolean bottomPort, boolean topPort) {
        int n = side + 1;
        for (BlockPos pos : BlockPos.betweenClosed(base, base.offset(n, n, n))) {
            int x = pos.getX() - base.getX(), y = pos.getY() - base.getY(), z = pos.getZ() - base.getZ();
            boolean shell = x == 0 || y == 0 || z == 0 || x == n || y == n || z == n;
            Block b = shell ? Registration.CORE_VESSEL_WALL.get() : Registration.SEALED_GRAPHITE_BLOCK.get();
            int mid = n / 2;
            if (shell && x == mid && z == mid && ((y == 0 && bottomPort) || (y == n && topPort))) b = Registration.SALT_PORT.get();
            if (shell && y == n && (x == 2 || x == n - 2) && (z == 2 || z == n - 2) && side == 5) b = Registration.ROD_THIMBLE.get();
            level.setBlock(pos, b.defaultBlockState(), 3);
        }
    }

    private static void pipe(ServerLevel level, BlockPos from, BlockPos to) {
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) level.setBlock(pos, Registration.SALT_PIPE.get().defaultBlockState(), 3);
    }

    private static void heater(ServerLevel level, BlockPos pos) {
        level.setBlock(pos, Registration.SALT_HEATER.get().defaultBlockState(), 3);
        level.setBlock(pos.below(), block("create", "blaze_burner").defaultBlockState(), 3);
        if (level.getBlockEntity(pos.below()) instanceof BlazeBurnerBlockEntity burner) {
            CompoundTag tag = burner.saveWithoutMetadata(level.registryAccess());
            tag.putInt("fuelLevel", 2);
            tag.putInt("burnTimeRemaining", 9000);
            burner.loadWithComponents(tag, level.registryAccess());
            burner.updateBlockState();
        }
    }

    private static void motor(ServerLevel level, BlockPos pos, int rpm) {
        if (level.getBlockEntity(pos) instanceof CreativeMotorBlockEntity m) m.generatedSpeed.setValue(rpm);
    }

    /** The coolant salt loop: keeps the Primary Heat Exchanger's cold tank full and its hot tank from filling. */
    private static void circulate(ServerLevel level) {
        if (!(level.getBlockEntity(exchanger) instanceof PrimaryExchangerBlockEntity ex)) return;
        int room = PrimaryExchangerBlockEntity.CAPACITY - ex.coldAmount();
        if (room > 0) ex.fluidHandler().fill(new FluidStack(CoolantFluids.COOLANT_SALT.get(), room), FluidAction.EXECUTE);
        if (ex.hotAmount() > 4000) ex.fluidHandler().drain(2000, FluidAction.EXECUTE);
        if (level.getGameTime() % 40 == 0 && calutron != null && level.getBlockEntity(calutron) instanceof CalutronBlockEntity c
                && (c.output(0).is(Registration.LITHIUM_7.get())) && c.progress() == 0) secondFeed(level);
    }

    private static void restore() {
        Params p = CnaConfig.params();
        p.msrFillRate = savedFill;
        p.msrDrainRate = savedDrain;
        p.msrPlugMeltSeconds = savedMelt;
        p.msrPlugFreezeSeconds = savedFreeze;
        p.calutronLithiumTicks = savedLithium;
        p.calutronUraniumTicks = savedUranium;
        p.msrProcessHours = savedProcess;
        p.msrSalvageTicks = savedSalvage;
        p.msrTritiumStripPerTick = savedStrip;
        circulating = false;
    }

    private static OffGasTankBlockEntity offGas(ServerLevel level) {
        return (OffGasTankBlockEntity) level.getBlockEntity(offGas);
    }

    private static ReactorControllerBlockEntity controller(ServerLevel level) {
        return (ReactorControllerBlockEntity) level.getBlockEntity(controller);
    }

    private static String goggles(ReactorControllerBlockEntity c) {
        return String.join(" | ", new ReactorReadout(c.readout(), false).goggleLines(true).stream().map(x -> x.getString()).toList());
    }

    private static Block block(String namespace, String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(namespace, id));
    }
}
