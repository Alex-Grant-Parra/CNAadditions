package com.cnaadditions.selftest;

import com.cnaadditions.reactor.physics.ControlRod;
import com.cnaadditions.reactor.physics.FluxSplit;
import com.cnaadditions.reactor.physics.FuelKind;
import com.cnaadditions.reactor.physics.Params;
import com.cnaadditions.reactor.physics.ReactorCore;
import com.cnaadditions.reactor.physics.ReactorType;
import com.cnaadditions.reactor.physics.RodType;
import com.cnaadditions.reactor.physics.TripReason;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * Scenario tests of the reactor physics alone, at real time scale (each step is one game tick). They run in a
 * fraction of a second, so they can cover hours of reactor time: this is where "runs forever unattended" is proven.
 * <p>
 * The test core is 16 fuel rods with control rods beside them; heat removal is modelled as perfect unless a
 * scenario says otherwise.
 */
final class PhysicsSelfTest {
    private static final int TICKS_PER_SECOND = 20;
    private static final double ROD_HEAT = 30; // CNA's default heat per rod per tick

    private final Params p = Params.defaults();
    private ReactorCore core;
    private ReactorCore.Inputs in;
    private List<ControlRod> rods;
    /** Remaining life of each channel's assembly in ticks; null when a scenario sets fuel directly. */
    private double[] channels;
    /** Life left of each thorium blanket beside the fuel channels, or null; and how many have been finished and replaced. */
    private double[] blankets;
    private int blanketsDone;
    private int swapIn, swaps, limitedSwaps;
    private double dischargeBurnup;
    private double storedHeat;
    private boolean coolingLost;
    private double minPeriod;
    // Coolant-cooled types: one lumped rod heat, and the coolant ports' cold and hot tanks (two ports of 8000 mB).
    private ReactorType type = ReactorType.UNCLASSIFIED;
    private double rodHeat, cold, hot, inflow, outflow;
    /** Fuel in the channels of {@link #channels}, and the core type its multiplication factor is read for. */
    private FuelKind fuelKind = FuelKind.LEGACY;
    private ReactorType fuelCore = ReactorType.UNCLASSIFIED;
    private static final double TANKS = 16_000;

    private PhysicsSelfTest() {}

    static void run(BiConsumer<String, Boolean> check) {
        new PhysicsSelfTest().all(check);
    }

    private void all(BiConsumer<String, Boolean> check) {
        // Start-up and run forever.
        build(16, RodType.BORON_CARBIDE, 2);
        int reached = runUntil(8 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        check.accept(String.format("start-up from cold reaches 100%% unattended in %d s (limit 480), no trip", reached),
                reached >= 0 && !core.tripped());
        check.accept(String.format("start-up never rises faster than the %ss period trip (shortest %.1f s)", p.tripPeriod, minPeriod),
                minPeriod > p.tripPeriod);
        runFor(120); // settle the last percent of the approach
        double[] range = holdRange(3600, true);
        check.accept(String.format("holds 100%% (+-0.5%%) for an hour with no input while fuel temperature swings: %.2f%%..%.2f%%",
                range[0] * 100, range[1] * 100), range[0] > 0.995 && range[1] < 1.005 && !core.tripped());

        // Fuel changes.
        fuel(12);
        reached = runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        check.accept("losing 4 of 16 fuel rods: no trip, back to 100% in " + reached + " s", reached >= 0 && !core.tripped());
        fuel(16);
        boolean noTrip = runFor(5 * 60) && Math.abs(core.power() - 1) < 0.01;
        check.accept("refuelling 4 rods at full power: no trip, stays at 100% (" + pct(core.power()) + ")", noTrip);
        fuel(0);
        runFor(1);
        check.accept("all fuel pulled at full power: counted out at once, fission below 5% within 1 s (" + pct(core.power()) + ")",
                core.loadedRods() == 0 && core.power() < 0.05);
        runFor(119);
        check.accept("all rods dry: control rods driven fully in (" + rods.getFirst().insertion + ")", rods.getFirst().insertion > 0.999);
        fuel(16);
        reached = runUntil(15 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        check.accept("dry rods refilled: restarts by itself, no trip, back to 100% in " + reached + " s", reached >= 0 && !core.tripped());

        // SCRAM and decay heat.
        in.scramSignal = true;
        runFor(5);
        check.accept("boron carbide SCRAM: fission power below 10% within 5 s (" + pct(core.power()) + ")", core.power() < 0.1 && core.tripped());
        double thermal = core.thermalPower();
        check.accept("decay heat keeps thermal power at 3-8% just after SCRAM (" + pct(thermal) + ")", thermal > 0.03 && thermal < 0.08);
        runFor(600);
        check.accept("decay heat falls below 3% ten minutes after SCRAM (" + pct(core.thermalPower()) + ")",
                core.thermalPower() < 0.03 && core.decayHeat() > 0.001);
        TripReason blocked = core.reset(in, p);
        check.accept("reset refused while the SCRAM signal is still on", blocked == TripReason.MANUAL && core.tripped());
        in.scramSignal = false;
        check.accept("reset accepted once the SCRAM signal is off", core.reset(in, p) == null && !core.tripped());

        // Positive scram: graphite-tipped rods all fully withdrawn (ORM zero), core held critical with them out.
        build(16, RodType.GRAPHITE_TIPPED, 6);
        fuel(16, 16.5 / 16); // exactly critical with no rods inserted
        for (ControlRod r : rods) {
            r.insertion = 0;
            r.manualTarget = 0;
        }
        core.setSteadyState(0.5, 16, 16.5, p);
        runFor(2);
        check.accept("all graphite rods out is flagged as low ORM", ReactorCore.ormLow(rods, p));
        check.accept("low ORM is warned about only in RBMK-style cores, at power and not tripped",
                com.cnaadditions.reactor.control.ReactorControllerBlockEntity.ormWarning(com.cnaadditions.reactor.physics.ReactorType.RBMK, true, 0.5, false)
                        && !com.cnaadditions.reactor.control.ReactorControllerBlockEntity.ormWarning(com.cnaadditions.reactor.physics.ReactorType.UNCLASSIFIED, true, 0.5, false)
                        && !com.cnaadditions.reactor.control.ReactorControllerBlockEntity.ormWarning(com.cnaadditions.reactor.physics.ReactorType.MAGNOX, true, 0.5, false)
                        && !com.cnaadditions.reactor.control.ReactorControllerBlockEntity.ormWarning(com.cnaadditions.reactor.physics.ReactorType.RBMK, true, 0.5, true));
        check.accept("heat exchanger comparator: 1 level per 500 heat/s, any flow reads at least 1, capped at 15",
                com.cnaadditions.coolant.HeatExchangerBlockEntity.comparatorLevel(0) == 0
                        && com.cnaadditions.coolant.HeatExchangerBlockEntity.comparatorLevel(1) == 1
                        && com.cnaadditions.coolant.HeatExchangerBlockEntity.comparatorLevel(500) == 1
                        && com.cnaadditions.coolant.HeatExchangerBlockEntity.comparatorLevel(501) == 2
                        && com.cnaadditions.coolant.HeatExchangerBlockEntity.comparatorLevel(6300) == 13
                        && com.cnaadditions.coolant.HeatExchangerBlockEntity.comparatorLevel(1e6f) == 15);
        in.scramSignal = true;
        double peak = peakDuring(10);
        check.accept(String.format("RBMK positive scram: SCRAM at zero ORM first raises power, peak %.0f%% from 50%%", peak * 100), peak > 0.75);
        check.accept("... and then shuts the reactor down (" + pct(core.power()) + " after 10 s)", core.power() < 0.05);

        // Graphite rods under the regulator keep enough margin that a SCRAM goes straight down.
        build(16, RodType.GRAPHITE_TIPPED, 3);
        runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        check.accept(String.format("regulated graphite rods keep ORM above the limit (%.2f rods)", ReactorCore.orm(rods)),
                !ReactorCore.ormLow(rods, p) && !core.tripped());
        in.scramSignal = true;
        peak = peakDuring(5);
        check.accept(String.format("SCRAM with healthy ORM: no power rise (peak %.1f%%)", peak * 100), peak < 1.03);

        // Protection limits.
        build(16, RodType.BORON_CARBIDE, 2);
        runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        for (ControlRod r : rods) r.manualTarget = 0;
        runFor(30);
        check.accept("withdrawing all rods by hand at power trips the reactor: " + core.tripReason(),
                core.tripped() && (core.tripReason() == TripReason.SHORT_PERIOD || core.tripReason() == TripReason.HIGH_POWER));

        build(16, RodType.BORON_CARBIDE, 2);
        runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        coolingLost = true;
        runFor(6);
        check.accept("loss of cooling (station blackout) trips on low cooling within 6 s: " + core.tripReason(),
                core.tripReason() == TripReason.LOW_COOLING);
        double afterTrip = core.thermalPower();
        check.accept("decay heat still needs removing after a blackout trip (" + pct(afterTrip) + ")", afterTrip > 0.02);

        // Automatic restart.
        coolingLost = false;
        in.autoRestart = false;
        runFor(120);
        check.accept("automatic restart off: stays shut down", core.tripped());
        in.autoRestart = true;
        reached = runUntil(15 * 60, () -> !core.tripped() && Math.abs(core.power() - 1) < 0.01);
        check.accept("automatic restart on: resets after " + p.restartDelay + " s of safe conditions and returns to 100% in " + reached + " s",
                reached >= p.restartDelay);

        // Shutdown margin rule used by the controller.
        double oneGraphite = -ReactorCore.shutdownReactivity(16, List.of(new ControlRod(RodType.GRAPHITE_TIPPED, p.graphiteWorth, 1)), p);
        double twoBoron = -ReactorCore.shutdownReactivity(16, List.of(new ControlRod(RodType.BORON_CARBIDE, p.boronWorth, 1),
                new ControlRod(RodType.BORON_CARBIDE, p.boronWorth, 1)), p);
        check.accept(String.format("one graphite rod cannot hold 16 fuel rods down (margin %.3f)", oneGraphite), oneGraphite < p.minShutdownMargin);
        check.accept(String.format("two boron carbide rods can, even with every assembly fresh (margin %.3f)", twoBoron),
                twoBoron >= p.minShutdownMargin);

        fuelCycle(check);
        naturalUranium(check);
        thorium(check);
        fluxSplit(check);
        rackHeat(check);
        reactorTypes(check);
        xenon(check);
    }

    // ------------------------------------------------------------------ xenon

    /** Mid-life fuel for every channel such that the core, with its rods out and steady full-power xenon, has this much excess. */
    private void fuelForExcess(int n, double dollars) {
        double kEff = 1 / (1 - dollars * p.beta);
        fuel(n, kEff * (n + p.leakageRods) / n);
    }

    private void scramPulse() {
        in.scramSignal = true;
        tick();
        in.scramSignal = false;
    }

    /**
     * Xenon at real time scale (60 times faster than real): it builds up after a start-up, peaks after a trip, holds a
     * low-excess core down until it decays, and the automatic restart waits for that, then restarts on its own.
     */
    private void xenon(BiConsumer<String, Boolean> check) {
        build(16, RodType.BORON_CARBIDE, 2);
        fuelForExcess(16, 2.0);
        int reached = runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        runFor(120);
        double[] range = holdRange(2 * 3600, false);
        check.accept(String.format("xenon builds up after a start-up (%.3f of its full-power level after 2 h) while the regulator holds 100%%: %.2f%%..%.2f%%",
                core.xenon(), range[0] * 100, range[1] * 100), reached >= 0 && Math.abs(core.xenon() - 1) < 0.03
                && range[0] > 0.995 && range[1] < 1.005 && !core.tripped());

        // Trip from full power with 2 $ of excess reactivity: the iodine pit.
        in.autoRestart = true;
        scramPulse();
        runFor(1);
        double predicted = core.xenonWait();
        double peak = 0, peakAt = 0, restartAt = -1, fullAt = -1;
        boolean askedForFuel = false;
        for (int t = 0; t < 90 * 60 * TICKS_PER_SECOND; t++) {
            tick();
            double s = t / (double) TICKS_PER_SECOND;
            if (core.xenon() > peak) {
                peak = core.xenon();
                peakAt = s;
            }
            if (core.tripped() || restartAt < 0) askedForFuel |= core.fuelLimited(p);
            if (restartAt < 0 && !core.tripped()) restartAt = s;
            if (restartAt >= 0 && fullAt < 0 && Math.abs(core.power() - 1) < 0.01) fullAt = s;
        }
        check.accept(String.format("after a full-power trip xenon peaks at %.2f times its full-power level, %.1f min later", peak, peakAt / 60),
                peak > 2.2 && peak < 2.6 && peakAt > 7 * 60 && peakAt < 11 * 60);
        check.accept(String.format("with 2 $ of excess the controller predicts the pit holds it down for %.1f min", predicted / 60),
                predicted > 15 * 60 && predicted < 40 * 60);
        check.accept(String.format("automatic restart waits out the xenon: restarts after %.1f min, back at 100%% after %.1f min", restartAt / 60, fullAt / 60),
                restartAt >= predicted && restartAt < predicted + p.restartDelay + 60 && fullAt > restartAt && fullAt < 75 * 60);
        check.accept("... and never asks for fresh fuel while waiting for xenon", !askedForFuel);

        // Load follow: 100% -> 50% -> 100% with the same core, xenon settled again first.
        runFor(90 * 60);
        in.targetPower = 0.5;
        runUntil(10 * 60, () -> Math.abs(core.power() - 0.5) < 0.005);
        double low = Double.MAX_VALUE, high = 0, xenonTop = 0;
        askedForFuel = false;
        for (int t = 0; t < 3600 * TICKS_PER_SECOND; t++) {
            tick();
            low = Math.min(low, core.power());
            high = Math.max(high, core.power());
            xenonTop = Math.max(xenonTop, core.xenon());
            askedForFuel |= core.fuelLimited(p);
        }
        check.accept(String.format("cut to 50%%: xenon swells to %.2f, the rods make up for it, power holds %.1f%%..%.1f%%, no call for fuel",
                xenonTop, low * 100, high * 100), xenonTop > 1.2 && low > 0.49 && high < 0.51 && !askedForFuel && !core.tripped());
        in.targetPower = 1;
        reached = runUntil(15 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        check.accept("back to 100% after the cut in " + reached + " s, no trip", reached >= 0 && !core.tripped());

        // A core that could never restart, even once its xenon has gone, asks for fresh fuel; given it, restarts by itself.
        scramPulse();
        fuelForExcess(16, -3.0);
        runFor(5 * 60);
        check.accept(String.format("tripped core too weak to restart even without xenon: asks for fuel (%s), wait %s",
                core.fuelLimited(p), core.xenonWait()), core.fuelLimited(p) && Double.isInfinite(core.xenonWait()) && core.tripped());
        fuelForExcess(16, 2.0);
        reached = runUntil(90 * 60, () -> !core.tripped() && Math.abs(core.power() - 1) < 0.01);
        check.accept("... refuelled, it restarts by itself and returns to 100% in " + reached / 60 + " min", reached >= 0);
        in.autoRestart = false;
        runFor(90 * 60); // xenon steady again

        // A save from before xenon existed starts with steady xenon for its power, so loading it changes nothing.
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        core.save(tag);
        tag.remove("Iodine");
        tag.remove("Xenon");
        tag.remove("XenonWait");
        double before = core.power();
        core = new ReactorCore();
        core.load(tag);
        double[] after = holdRange(60, false);
        check.accept(String.format("loading a reactor saved before xenon: xenon starts at its steady level (%.3f), power stays put (%.1f%%..%.1f%%)",
                core.xenon(), after[0] * 100, after[1] * 100), Math.abs(core.xenon() - p.xenonEquilibrium(before)) < 0.01
                && after[0] > 0.98 && after[1] < 1.02);
    }

    // ------------------------------------------------------------------ reactor types

    private void reactorTypes(BiConsumer<String, Boolean> check) {
        for (ReactorType t : new ReactorType[] {ReactorType.RBMK, ReactorType.MAGNOX}) {
            String name = t.name();
            buildTyped(t);
            int reached = runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
            check.accept(String.format("%s: start-up from cold reaches 100%% in %d s, shortest period %.1f s, no trip", name, reached, minPeriod),
                    reached >= 0 && !core.tripped() && minPeriod > p.tripPeriod);
            runFor(120);
            double[] range = holdRange(3600, false);
            check.accept(String.format("%s: holds 100%% (+-0.5%%) for an hour on coolant alone: %.2f%%..%.2f%%", name, range[0] * 100, range[1] * 100),
                    range[0] > 0.995 && range[1] < 1.005 && !core.tripped());
            double share = rodHeat / p.rodMeltdownHeat;
            check.accept(String.format("%s: rods settle at %.0f%% of meltdown heat at full power", name, share * 100), Math.abs(share - p.coolantRatedHeat) < 0.02);
            if (t == ReactorType.RBMK)
                check.accept(String.format("RBMK: steam void %.0f%% at full power", core.voidFraction() * 100), Math.abs(core.voidFraction() - p.rbmkNominalVoid) < 0.03);
            else
                check.accept("MAGNOX: CO2 never voids", core.voidFraction() == 0);
            inflow = 0; // the coolant pump stops
            double peak = peakDuring(120);
            check.accept(String.format("%s: coolant pump failure trips on low coolant (%s), peak power %.1f%%", name, core.tripReason(), peak * 100),
                    core.tripReason() == TripReason.LOW_COOLANT && peak < 1.02);
            TripReason blocked = core.reset(in, p);
            check.accept(name + ": reset refused while the coolant ports are low", blocked == TripReason.LOW_COOLANT);
        }

        // Power coefficient: at 20% power, with the rods held still, add 0.1 dollars.
        double[] peaks = new double[2];
        for (int i = 0; i < 2; i++) {
            buildTyped(i == 0 ? ReactorType.RBMK : ReactorType.MAGNOX);
            in.targetPower = 0.2;
            runUntil(10 * 60, () -> Math.abs(core.power() - 0.2) < 0.002);
            runFor(600);
            for (ControlRod r : rods) r.manualTarget = r.insertion;
            in.fuelKSum += 0.1 * p.beta * (16 + p.leakageRods);
            peaks[i] = peakDuring(180);
        }
        check.accept(String.format("RBMK at 20%% with rods held: +0.1 $ runs away to %.0f%% (positive power coefficient at low power)", peaks[0] * 100),
                peaks[0] > 0.6);
        check.accept(String.format("MAGNOX at 20%% with rods held: the same +0.1 $ settles at %.0f%% (negative power coefficient)", peaks[1] * 100),
                peaks[1] < 0.35);

        // Loss of coolant with protection and regulator off: rods held where they were at full power.
        double[] saved = {p.tripPower, p.tripPeriod, p.tripFuelTemp, p.tripCooling, p.tripCoolantLevel};
        p.tripPower = 1e9;
        p.tripPeriod = 1e-9;
        p.tripFuelTemp = 1e9;
        p.tripCooling = -1;
        p.tripCoolantLevel = -1;
        for (int i = 0; i < 2; i++) {
            buildTyped(i == 0 ? ReactorType.RBMK : ReactorType.MAGNOX);
            runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
            runFor(300);
            for (ControlRod r : rods) r.manualTarget = r.insertion;
            inflow = 0;
            peaks[i] = peakDuring(240);
        }
        double magnoxEnd = core.power();
        check.accept(String.format("RBMK, protection off, coolant lost: the core voids and power surges to %.0f%%", peaks[0] * 100), peaks[0] > 10);
        check.accept(String.format("MAGNOX, protection off, coolant lost: no surge (peak %.0f%%), Doppler alone brings power down to %.0f%%",
                peaks[1] * 100, magnoxEnd * 100), peaks[1] < 1.02 && magnoxEnd < 0.5);
        p.tripPower = saved[0];
        p.tripPeriod = saved[1];
        p.tripFuelTemp = saved[2];
        p.tripCooling = saved[3];
        p.tripCoolantLevel = saved[4];
        type = ReactorType.UNCLASSIFIED;
    }

    private void buildTyped(ReactorType t) {
        type = t;
        rodHeat = 0;
        cold = TANKS;
        hot = 0;
        inflow = outflow = 1000; // pumps far faster than the core needs
        build(16, RodType.BORON_CARBIDE, 2);
    }

    /** One tick of rod heat and coolant for a coolant-cooled type: the same rules as the controller's. */
    private void coolantTick() {
        double perRodFull = ROD_HEAT * type.heatMultiplier(p);
        double add = core.thermalPower() * perRodFull;
        double want = rodHeat * p.coolantRemovalRate(perRodFull, p.rodMeltdownHeat);
        double needMb = 16 * want / type.coolant.heatPerMb(p);
        double avail = Math.min(cold, TANKS - hot);
        double f = needMb > 1e-9 ? Math.min(1, avail / needMb) : (cold > 0 ? 1 : 0);
        rodHeat += add - want * f;
        cold -= needMb * f;
        hot += needMb * f;
        cold = Math.min(TANKS, cold + inflow);
        hot = Math.max(0, hot - outflow);
        in.type = type;
        in.coolantShortfall = 1 - f;
        in.coolantMargin = Math.min(cold, TANKS - hot) / TANKS;
        in.averageRodHeat = rodHeat;
        in.totalRodHeat = 16 * rodHeat;
        in.heatAddedLastTick = 16 * add;
        in.hottestFraction = rodHeat / p.rodMeltdownHeat;
    }

    // ------------------------------------------------------------------ fuel assemblies and refuelling

    /**
     * Burnup and refuelling, with assembly life compressed to one hour so hours of operation cover several
     * generations of fuel. A model refuelling port swaps one assembly per swap interval: a spent one, or, when the
     * controller reports it has run out of excess reactivity, the most burnt one.
     */
    private void fuelCycle(BiConsumer<String, Boolean> check) {
        int life = 72_000;
        p.legacyLifeTicks = life;

        // A large core, refuelled staggered: assemblies are spread over their life, and each is replaced when spent.
        build(16, RodType.BORON_CARBIDE, 2);
        channels = new double[16];
        for (int i = 0; i < 16; i++) channels[i] = life * (i + 0.5) / 16;
        swaps = 0;
        limitedSwaps = 0;
        dischargeBurnup = 0;
        int reached = runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        runFor(120);
        minPeriod = Double.POSITIVE_INFINITY;
        double[] range = holdRange(3 * 3600, false);
        check.accept(String.format("16 channels, staggered refuelling: holds 100%% for 3 h (3 fuel lives) with no input: %.2f%%..%.2f%%, %d swaps, start-up %d s",
                range[0] * 100, range[1] * 100, swaps, reached), reached >= 0 && range[0] > 0.98 && range[1] < 1.02 && !core.tripped() && swaps >= 40);
        check.accept(String.format("... a fresh assembly entering never causes a short period (shortest %.0f s)", minPeriod), minPeriod > p.tripPeriod);
        check.accept(String.format("... assemblies leave at the discharge burnup, before running dry (mean %.1f%%)", dischargeBurnup / swaps * 100),
                swaps > 0 && dischargeBurnup / swaps >= p.dischargeBurnup && dischargeBurnup / swaps < 0.99);

        // A small core starts with all assemblies fresh and runs out of reactivity long before they are spent: the
        // regulator reports it, and the port replaces the most burnt assembly each time.
        build(8, RodType.BORON_CARBIDE, 2);
        channels = new double[8];
        java.util.Arrays.fill(channels, life);
        swaps = 0;
        limitedSwaps = 0;
        dischargeBurnup = 0;
        runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        runFor(120);
        range = holdRange(3 * 3600, false);
        double mean = swaps == 0 ? 0 : dischargeBurnup / swaps;
        check.accept(String.format("8 channels: refuelling on reactivity holds power for 3 h: %.2f%%..%.2f%%, %d swaps (%d on low reactivity)",
                range[0] * 100, range[1] * 100, swaps, limitedSwaps), range[0] > 0.95 && range[1] < 1.02 && !core.tripped() && limitedSwaps > 5);
        check.accept(String.format("... small cores leak neutrons, so assemblies leave part burnt (mean %.0f%%)", mean * 100), mean > 0.3 && mean < p.dischargeBurnup);

        channels = null;
        p.legacyLifeTicks = Params.defaults().legacyLifeTicks;
    }

    private double life() {
        return fuelKind.lifeTicks(p);
    }

    /**
     * Natural uranium: in a graphite-CO2 (Magnox) core it holds power for hours with staggered refuelling, like legacy
     * fuel but with a smaller margin, so the core must be larger. With light water or no moderator it never goes
     * critical, however many channels there are.
     */
    private void naturalUranium(BiConsumer<String, Boolean> check) {
        double rbmk = ReactorCore.fuelReactivity(1000, 1000 * FuelKind.NATURAL_URANIUM.k(p, ReactorType.RBMK, 0), p);
        double bare = ReactorCore.fuelReactivity(1000, 1000 * FuelKind.NATURAL_URANIUM.k(p, ReactorType.UNCLASSIFIED, 0), p);
        double magnox = ReactorCore.fuelReactivity(1000, 1000 * FuelKind.NATURAL_URANIUM.k(p, ReactorType.MAGNOX, 0), p);
        check.accept(String.format("natural uranium, 1000 fresh channels: subcritical with light water (%.3f) or no moderator (%.3f), supercritical in Magnox (%.3f)",
                rbmk, bare, magnox), rbmk < 0 && bare < 0 && magnox > 0);
        int smallest = 1;
        while (ReactorCore.fuelReactivity(smallest, smallest * FuelKind.NATURAL_URANIUM.k(p, ReactorType.MAGNOX, 0), p) <= 0) smallest++;
        check.accept("... fresh, a Magnox core needs at least " + smallest + " channels to go critical (legacy fuel: 5)", smallest >= 7 && smallest <= 10);

        int life = 72_000;
        p.naturalLifeTicks = life;
        fuelKind = FuelKind.NATURAL_URANIUM;
        fuelCore = ReactorType.MAGNOX;
        build(24, RodType.BORON_CARBIDE, 2);
        channels = new double[24];
        for (int i = 0; i < 24; i++) channels[i] = life * (i + 0.5) / 24;
        swaps = 0;
        limitedSwaps = 0;
        dischargeBurnup = 0;
        int reached = runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        runFor(120);
        minPeriod = Double.POSITIVE_INFINITY;
        double[] range = holdRange(3 * 3600, false);
        check.accept(String.format("natural uranium Magnox, 24 channels, staggered refuelling: holds 100%% for 3 h (3 fuel lives): %.2f%%..%.2f%%, %d swaps, start-up %d s",
                range[0] * 100, range[1] * 100, swaps, reached), reached >= 0 && range[0] > 0.98 && range[1] < 1.02 && !core.tripped() && swaps >= 60);
        check.accept(String.format("... no short period as fresh assemblies enter (shortest %.0f s)", minPeriod), minPeriod > p.tripPeriod);

        channels = null;
        fuelKind = FuelKind.LEGACY;
        fuelCore = ReactorType.UNCLASSIFIED;
        p.naturalLifeTicks = Params.defaults().naturalLifeTicks;
    }

    /**
     * Thorium + U-233 fuel runs both graphite types for hours. Two thorium blankets in a 24-channel natural uranium core
     * cost it reactivity, but it still holds full power while it breeds one blanket after another.
     */
    private void thorium(BiConsumer<String, Boolean> check) {
        double bare = ReactorCore.fuelReactivity(1000, 1000 * FuelKind.THORIUM_U233.k(p, ReactorType.UNCLASSIFIED, 0), p);
        double blanketOnly = ReactorCore.fuelReactivity(1000, 1000 * FuelKind.THORIUM_BLANKET.k(p, ReactorType.MAGNOX, 1), p);
        check.accept(String.format("thorium fuel needs a moderator (%.3f without), and blankets alone never go critical (%.3f)", bare, blanketOnly),
                bare < 0 && blanketOnly < 0);
        int life = 72_000;
        p.thoriumLifeTicks = p.naturalLifeTicks = p.blanketLifeTicks = life;
        for (ReactorType core : new ReactorType[] {ReactorType.MAGNOX, ReactorType.RBMK})
            longRun(check, "thorium + U-233 in a " + core + " core", FuelKind.THORIUM_U233, core, 16, 0);
        longRun(check, "natural uranium Magnox with thorium blankets", FuelKind.NATURAL_URANIUM, ReactorType.MAGNOX, 22, 2);
        check.accept("... and finishes a blanket per place per life: " + blanketsDone, blanketsDone >= 4);
        blankets = null;
        channels = null;
        build(23, RodType.BORON_CARBIDE, 2);
        runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        runFor(120);
        in.fuelledRods++;
        in.fuelKSum += p.blanketKFresh;
        double[] loading = holdRange(300, false);
        check.accept(String.format("loading a blanket into an empty channel at full power: the rods make up for it (%.1f%%..%.1f%%)", loading[0] * 100, loading[1] * 100),
                loading[0] > 0.97 && loading[1] < 1.03 && !core.tripped());
        fuelKind = FuelKind.LEGACY;
        fuelCore = ReactorType.UNCLASSIFIED;
        Params d = Params.defaults();
        p.thoriumLifeTicks = d.thoriumLifeTicks;
        p.naturalLifeTicks = d.naturalLifeTicks;
        p.blanketLifeTicks = d.blanketLifeTicks;
    }

    /** Three hours, with fuel life cut to one, of staggered refuelling at full power. */
    private void longRun(BiConsumer<String, Boolean> check, String name, FuelKind kind, ReactorType coreType, int n, int blanketCount) {
        fuelKind = kind;
        fuelCore = coreType;
        blankets = null;
        build(n, RodType.BORON_CARBIDE, 2);
        channels = new double[n];
        for (int i = 0; i < n; i++) channels[i] = life() * (i + 0.5) / n;
        if (blanketCount > 0) {
            blankets = new double[blanketCount];
            for (int i = 0; i < blanketCount; i++) blankets[i] = p.blanketLifeTicks * (i + 1.0) / blanketCount;
        }
        blanketsDone = swaps = limitedSwaps = 0;
        dischargeBurnup = 0;
        int reached = runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        runFor(120);
        minPeriod = Double.POSITIVE_INFINITY;
        double[] range = holdRange(3 * 3600, false);
        check.accept(String.format("%s, %d channels + %d blankets: holds 100%% for 3 h (3 fuel lives): %.2f%%..%.2f%%, %d swaps, start-up %d s, shortest period %.0f s",
                name, n, blanketCount, range[0] * 100, range[1] * 100, swaps, reached, minPeriod),
                reached >= 0 && range[0] > 0.98 && range[1] < 1.02 && !core.tripped() && swaps >= 2 * n && minPeriod > p.tripPeriod);
    }

    private void fluxSplit(BiConsumer<String, Boolean> check) {
        double[] flux = {1, 0.5, 1, 0.8};
        FluxSplit plain = FluxSplit.of(flux, new double[] {1, 1, 1, 1}, 4, 4);
        double heat = 0, burn = 0;
        for (int i = 0; i < 4; i++) {
            heat += plain.heat[i];
            burn += plain.burn[i];
        }
        check.accept(String.format("heat and burnup over 4 fuel channels add up to 4 (%.3f, %.3f) and follow the flux", heat, burn),
                Math.abs(heat - 4) < 1e-9 && Math.abs(burn - 4) < 1e-9 && Math.abs(plain.heat[1] / plain.heat[0] - 0.5) < 1e-9);
        double h = p.blanketHeatShare;
        FluxSplit mixed = FluxSplit.of(new double[] {1, 1, 1, 1}, new double[] {1, 1, 1, h}, 3 + h, 3 + h);
        check.accept(String.format("a blanket makes %.0f%% of a fuel channel's heat, is irradiated at the full rate, and leaves the fuel at full power (%.3f)",
                mixed.heat[3] * 100, mixed.heat[0]), Math.abs(mixed.heat[3] - h) < 1e-9 && Math.abs(mixed.heat[0] - 1) < 1e-9 && Math.abs(mixed.burn[3] - 1) < 1e-9);
        check.accept("a core with nothing to heat gets no heat", FluxSplit.of(new double[2], new double[2], 2, 0).heat[0] == 0);
    }

    /** Spent fuel racks at real time scale. */
    private void rackHeat(BiConsumer<String, Boolean> check) {
        int full = secondsToMelt(8), one = secondsToMelt(1);
        check.accept(String.format("a dry rack of 8 fresh spent assemblies melts in %d s, one with a single assembly in %d s", full, one),
                full > 60 && full < 300 && one > 900 && one < 3600);
        check.accept("air alone holds an assembly that is more than half cooled", secondsToMelt(0.45) < 0);
        double h = 0.9;
        for (int t = 0; t < 600; t += 20) h = p.rackHeat(h, 8, true, 20);
        check.accept(String.format("flooding a rack 90%% of the way to melting cools it within 30 s (%.4f)", h), h < 0.01);
    }

    private int secondsToMelt(double hot) {
        double h = 0;
        for (int s = 1; s <= 24 * 3600; s++) {
            h = p.rackHeat(h, hot, false, 20);
            if (h >= 1) return s;
        }
        return -1;
    }

    private void refuel() {
        if (channels == null) return;
        if (--swapIn > 0) return;
        swapIn = (int) Math.round(p.portSwapInterval * TICKS_PER_SECOND);
        int target = -1;
        for (int i = 0; i < channels.length; i++)
            if (1 - channels[i] / life() >= p.dischargeBurnup && (target < 0 || channels[i] < channels[target])) target = i;
        boolean limited = false;
        if (target < 0 && core.fuelLimited(p)) {
            for (int i = 0; i < channels.length; i++) if (target < 0 || channels[i] < channels[target]) target = i;
            limited = target >= 0 && 1 - channels[target] / life() >= 0.05;
            if (!limited) target = -1;
        }
        if (target < 0) return;
        dischargeBurnup += 1 - channels[target] / life();
        channels[target] = life();
        swaps++;
        if (limited) limitedSwaps++;
    }

    // ------------------------------------------------------------------ harness

    private void build(int fuelRods, RodType type, int controlRods) {
        core = new ReactorCore();
        in = new ReactorCore.Inputs();
        rods = new ArrayList<>();
        for (int i = 0; i < controlRods; i++) rods.add(new ControlRod(type, p.worth(type), 1));
        in.rods = rods;
        channels = null;
        fuel(fuelRods);
        in.targetPower = 1;
        storedHeat = 0;
        coolingLost = false;
        minPeriod = Double.POSITIVE_INFINITY;
        tick(); // let loaded fuel settle
        for (int i = 0; i < 100; i++) tick();
    }

    /** Mid-life legacy fuel (k = 1.08, as phase 1 assumed) in n channels, not burning. */
    private void fuel(int n) {
        fuel(n, 1.08);
    }

    private void fuel(int n, double k) {
        in.fuelledRods = n;
        in.fuelKSum = n * k;
    }

    private void tick() {
        if (type.coolantCooled()) {
            coolantTick();
        } else {
            double added = core.thermalPower() * ROD_HEAT * 16;
            if (coolingLost) storedHeat += added; // nothing carries the heat away
            in.heatAddedLastTick = added;
            in.totalRodHeat = storedHeat;
        }
        if (channels != null) {
            in.fuelledRods = 0;
            in.fuelKSum = 0;
            for (double c : channels) {
                if (c <= 0) continue;
                in.fuelledRods++;
                in.fuelKSum += fuelKind.k(p, fuelCore, 1 - c / life());
            }
            if (blankets != null) for (double b : blankets) {
                in.fuelledRods++;
                in.fuelKSum += FuelKind.THORIUM_BLANKET.k(p, fuelCore, 1 - b / p.blanketLifeTicks);
            }
        }
        core.step(in, p);
        if (channels != null) {
            for (int i = 0; i < channels.length; i++) if (channels[i] > 0) channels[i] = Math.max(0, channels[i] - core.power());
            if (blankets != null) for (int i = 0; i < blankets.length; i++) {
                blankets[i] -= core.power();
                if (blankets[i] > (1 - p.dischargeBurnup) * p.blanketLifeTicks) continue;
                blankets[i] = p.blanketLifeTicks;
                blanketsDone++;
            }
            refuel();
        }
        double period = core.period();
        if (period > 0 && core.power() > 1e-4) minPeriod = Math.min(minPeriod, period);
    }

    /** Seconds until done() first holds, or -1. */
    private int runUntil(int maxSeconds, java.util.function.BooleanSupplier done) {
        for (int t = 0; t < maxSeconds * TICKS_PER_SECOND; t++) {
            tick();
            if (done.getAsBoolean()) return t / TICKS_PER_SECOND;
        }
        return -1;
    }

    /** Runs; false if the reactor tripped meanwhile. */
    private boolean runFor(double seconds) {
        boolean tripped = core.tripped();
        for (int t = 0; t < seconds * TICKS_PER_SECOND; t++) tick();
        return tripped || !core.tripped();
    }

    private double peakDuring(double seconds) {
        double peak = core.power();
        for (int t = 0; t < seconds * TICKS_PER_SECOND; t++) {
            tick();
            peak = Math.max(peak, core.power());
        }
        return peak;
    }

    /** Power range over a long run; optionally swings the fuel temperature like changing heat removal would. */
    private double[] holdRange(int seconds, boolean swingTemperature) {
        double min = Double.MAX_VALUE, max = 0;
        for (int t = 0; t < seconds * TICKS_PER_SECOND; t++) {
            if (swingTemperature) in.averageRodHeat = 2500 * (1 - Math.cos(t / 4000.0)); // 0..5000 over ~21 min
            tick();
            min = Math.min(min, core.power());
            max = Math.max(max, core.power());
        }
        in.averageRodHeat = 0;
        return new double[] {min, max};
    }

    private static String pct(double fraction) {
        return String.format("%.2f%%", fraction * 100);
    }
}
