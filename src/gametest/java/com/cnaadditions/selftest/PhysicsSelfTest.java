package com.cnaadditions.selftest;

import com.cnaadditions.reactor.physics.ControlRod;
import com.cnaadditions.reactor.physics.CoolantLoop;
import com.cnaadditions.reactor.physics.Outage;
import com.cnaadditions.reactor.physics.OverrideMode;
import com.cnaadditions.reactor.physics.PrimaryLoop;
import com.cnaadditions.reactor.physics.FluxSplit;
import com.cnaadditions.reactor.physics.FuelKind;
import com.cnaadditions.reactor.physics.Moderator;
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
    // Coolant-cooled types: one lumped rod heat, and the flow the pumps deliver to the ports (mB/t).
    private ReactorType type = ReactorType.UNCLASSIFIED;
    private double rodHeat, inflow, maxHeatShare;
    /** Fuel in the channels of {@link #channels}, and the core type its multiplication factor is read for. */
    private FuelKind fuelKind = FuelKind.LEGACY;
    private ReactorType fuelCore = ReactorType.UNCLASSIFIED;
    /**
     * Pebble columns: {@link #channels} is read as columns of {@link #pebbleHeight}, top first. Every so often one column
     * moves down: its bottom load goes round again to the top, or is spent and replaced by a fresh one.
     */
    private boolean pebbles;
    private int pebbleHeight = 4, shiftIn, nextColumn, pebblesSpent, pebbleShifts;
    private double pebbleSpentBurnup;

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
        core.setXenon(p.iodineShare * 0.5, 1); // the fuel k counts full-power xenon: exactly critical
        check.accept(String.format("all graphite rods out is flagged as low ORM (%.2f $ inserted, limit %.2f $)", ReactorCore.ormReactivity(rods) / p.beta,
                ReactorCore.ormLimit(rods, p) / p.beta), ReactorCore.ormLow(rods, p));
        runFor(2);
        check.accept("low ORM is warned about only in RBMK-style cores, at power and not tripped",
                ReactorCore.ormWarning(ReactorType.RBMK, true, 0.5, false)
                        && !ReactorCore.ormWarning(ReactorType.UNCLASSIFIED, true, 0.5, false)
                        && !ReactorCore.ormWarning(ReactorType.MAGNOX, true, 0.5, false)
                        && !ReactorCore.ormWarning(ReactorType.RBMK, true, 0.5, true));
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
        restartWhilePowerDecays(check);
        thorium(check);
        fluxSplit(check);
        rackHeat(check);
        reactorTypes(check);
        candu(check);
        pwr(check);
        pebbleBed(check);
        xenon(check);
        accidents(check);
        overrides(check);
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
            buildTyped(t, RodType.BORON_CARBIDE, 2);
            int reached = runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
            check.accept(String.format("%s: start-up from cold reaches 100%% in %d s, shortest period %.1f s, no trip", name, reached, minPeriod),
                    reached >= 0 && !core.tripped() && minPeriod > p.tripPeriod);
            runFor(120);
            double[] range = holdRange(3600, false);
            check.accept(String.format("%s: holds 100%% (+-0.5%%) for an hour on coolant alone: %.2f%%..%.2f%%", name, range[0] * 100, range[1] * 100),
                    range[0] > 0.995 && range[1] < 1.005 && !core.tripped());
            double share = rodHeat / p.rodMeltdownHeat;
            check.accept(String.format("%s: rods settle at %.0f%% of meltdown heat at full power", name, share * 100), Math.abs(share - p.coolantRatedHeat) < 0.02);
            if (t == ReactorType.RBMK) {
                check.accept(String.format("RBMK: steam void %.0f%% at full power, steam quality %.1f%% leaving the core", core.voidFraction() * 100,
                        core.coolant().exitQuality() * 100), Math.abs(core.voidFraction() - p.rbmkNominalVoid) < 0.03);
            } else {
                check.accept(String.format("MAGNOX: CO2 never voids; gas leaves at %.0f C", core.coolant().outletTemp()),
                        core.voidFraction() == 0 && Math.abs(core.coolant().outletTemp() - p.magnoxOutlet) < 10);
            }
            inflow = 0; // the coolant pumps stop
            maxHeatShare = 0;
            double peak = peakDuring(120);
            check.accept(String.format("%s: coolant pump failure trips on low flow (%s), peak power %.1f%%, hottest fuel %.0f%% of meltdown",
                    name, core.tripReason(), peak * 100, maxHeatShare * 100), core.tripReason() == TripReason.LOW_FLOW && peak < 1.02
                    && maxHeatShare < p.tripFuelTemp && !core.exploded());
            TripReason blocked = core.reset(in, p);
            check.accept(name + ": reset refused while there is no flow: " + blocked, blocked == TripReason.LOW_FLOW);
        }

        // Full flow at low power: the water warms but never boils. Flow cut back: the whole core boils.
        buildTyped(ReactorType.RBMK, RodType.BORON_CARBIDE, 2);
        in.targetPower = 0.2;
        runUntil(10 * 60, () -> Math.abs(core.power() - 0.2) < 0.002);
        runFor(600);
        double fullFlowVoid = core.voidFraction();
        inflow = 0.3 * nominalFlow();
        runFor(120);
        check.accept(String.format("RBMK at 20%%: full flow holds no steam (void %.1f%%); at 30%% flow the core boils (void %.0f%%), no trip",
                fullFlowVoid * 100, core.voidFraction() * 100), fullFlowVoid < 0.005 && core.voidFraction() > 0.05 && !core.tripped());

        // Power coefficient: at 20% power and 30% flow, with the rods held still and protection off, add 0.1 dollars.
        double[] peaks = new double[2];
        double[] saved = {p.tripPower, p.tripPeriod, p.tripFuelTemp, p.tripCooling, p.tripLowFlow, p.tripMagnoxOutlet, p.tripSteamQuality};
        for (int i = 0; i < 2; i++) {
            buildTyped(i == 0 ? ReactorType.RBMK : ReactorType.MAGNOX, RodType.BORON_CARBIDE, 2);
            in.targetPower = 0.2;
            runUntil(10 * 60, () -> Math.abs(core.power() - 0.2) < 0.002);
            inflow = 0.3 * nominalFlow();
            runFor(600);
            for (ControlRod r : rods) r.manualTarget = r.insertion;
            in.fuelKSum += 0.1 * p.beta * (16 + p.leakageRods);
            protectionOff();
            peaks[i] = peakDuring(180);
            protectionOn(saved);
        }
        check.accept(String.format("RBMK at 20%% and low flow, rods held, protection off: +0.1 $ runs away to %.0f%% (positive power coefficient)", peaks[0] * 100),
                peaks[0] > 0.6);
        check.accept(String.format("MAGNOX likewise: the same +0.1 $ settles at %.0f%% (negative power coefficient)", peaks[1] * 100),
                peaks[1] < 0.35);

        // Magnox outlet temperature follows flow.
        buildTyped(ReactorType.MAGNOX, RodType.BORON_CARBIDE, 2);
        runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        runFor(60);
        inflow = 0.5 * nominalFlow();
        runFor(60);
        check.accept(String.format("MAGNOX: half flow at 100%% (gas heading for %.0f C) trips: %s", 250 + 150 / 0.5, core.tripReason()),
                core.tripReason() == TripReason.HIGH_OUTLET_TEMP || core.tripReason() == TripReason.LOW_FLOW);
        buildTyped(ReactorType.MAGNOX, RodType.BORON_CARBIDE, 2);
        in.targetPower = 0.5;
        runUntil(10 * 60, () -> Math.abs(core.power() - 0.5) < 0.005);
        inflow = 0.5 * nominalFlow();
        runFor(300);
        check.accept(String.format("MAGNOX: half flow at 50%% is fine (gas at %.0f C, no trip)", core.coolant().outletTemp()),
                !core.tripped() && Math.abs(core.coolant().outletTemp() - p.magnoxOutlet) < 10);

        // Decay heat after shutdown: a core that loses all flow early heats up; after about 45 min it can sit dry.
        buildTyped(ReactorType.RBMK, RodType.BORON_CARBIDE, 2);
        runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        runFor(1800);
        scramPulse();
        runFor(45 * 60);
        inflow = 0;
        maxHeatShare = 0;
        runFor(60 * 60);
        check.accept(String.format("RBMK shut down 45 min, then all flow lost: decay heat %.1f%%, graphite sheds it, hottest fuel %.0f%% of meltdown",
                core.thermalPower() * 100, maxHeatShare * 100), maxHeatShare < 0.45);

        // Loss of coolant with protection and regulator off: rods held where they were at full power.
        protectionOff();
        for (int i = 0; i < 2; i++) {
            buildTyped(i == 0 ? ReactorType.RBMK : ReactorType.MAGNOX, RodType.BORON_CARBIDE, 2);
            runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
            runFor(300);
            for (ControlRod r : rods) r.manualTarget = r.insertion;
            inflow = 0;
            peaks[i] = peakDuring(240);
        }
        double magnoxEnd = core.power();
        check.accept(String.format("RBMK, protection off, coolant lost: the core voids and power surges to %.0f%%", peaks[0] * 100), peaks[0] > 10);
        check.accept(String.format("MAGNOX, protection off, coolant lost: no surge (peak %.0f%%), Doppler alone brings power down to %.0f%%, no explosion",
                peaks[1] * 100, magnoxEnd * 100), peaks[1] < 1.02 && magnoxEnd < 0.5 && !core.exploded());
        protectionOn(saved);
        type = ReactorType.UNCLASSIFIED;
    }

    /**
     * CANDU: heavy water moderator in a calandria, pressurised heavy water coolant in horizontal channels. It holds
     * power on coolant alone without boiling, trips cleanly when its pumps stop, has a small positive void coefficient
     * (a loss of coolant with protection off surges, but far less than an RBMK), and shuts down when its moderator is
     * drained, without asking for fuel. Natural uranium and thorium bundles run it for hours with on-power refuelling.
     */
    private void candu(BiConsumer<String, Boolean> check) {
        buildTyped(ReactorType.CANDU, RodType.BORON_CARBIDE, 2);
        int reached = runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        check.accept(String.format("CANDU: start-up from cold reaches 100%% in %d s, shortest period %.1f s, no trip", reached, minPeriod),
                reached >= 0 && !core.tripped() && minPeriod > p.tripPeriod);
        runFor(120);
        double[] range = holdRange(3600, false);
        check.accept(String.format("CANDU: holds 100%% (+-0.5%%) for an hour on coolant alone: %.2f%%..%.2f%%", range[0] * 100, range[1] * 100),
                range[0] > 0.995 && range[1] < 1.005 && !core.tripped());
        double share = rodHeat / p.rodMeltdownHeat;
        check.accept(String.format("CANDU: rods settle at %.0f%% of meltdown heat at full power", share * 100), Math.abs(share - p.coolantRatedHeat) < 0.02);
        check.accept(String.format("CANDU: pressurised, the heavy water never boils at full flow (void %.2f%%) and leaves at %.0f C",
                core.voidFraction() * 100, core.coolant().outletTemp()),
                core.voidFraction() < 0.005 && Math.abs(core.coolant().outletTemp() - p.canduOutlet) < 10);

        inflow = 0;
        maxHeatShare = 0;
        double peak = peakDuring(120);
        check.accept(String.format("CANDU: coolant pump failure trips (%s), peak power %.1f%%, hottest fuel %.0f%% of meltdown",
                core.tripReason(), peak * 100, maxHeatShare * 100), core.tripped() && peak < 1.1
                && maxHeatShare < p.tripFuelTemp && !core.exploded());

        // Loss of coolant with protection off and the rods held: the void coefficient is positive but small.
        double[] saved = {p.tripPower, p.tripPeriod, p.tripFuelTemp, p.tripCooling, p.tripLowFlow, p.tripMagnoxOutlet, p.tripSteamQuality};
        double savedQuality = p.tripCanduQuality;
        protectionOff();
        p.tripCanduQuality = 2;
        double[] peaks = new double[2];
        for (int i = 0; i < 2; i++) {
            buildTyped(i == 0 ? ReactorType.RBMK : ReactorType.CANDU, RodType.BORON_CARBIDE, 2);
            runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
            runFor(300);
            for (ControlRod r : rods) r.manualTarget = r.insertion;
            inflow = 0;
            peaks[i] = peakDuring(240);
        }
        check.accept(String.format("CANDU, protection off, coolant lost: power rises (peak %.0f%%) but far less than an RBMK (%.0f%%): it needs a fast shutdown",
                peaks[1] * 100, peaks[0] * 100), peaks[1] > 1.02 && peaks[1] < peaks[0] / 3);
        protectionOn(saved);
        p.tripCanduQuality = savedQuality;

        // With protection on, the same loss of coolant is caught before the surge.
        buildTyped(ReactorType.CANDU, RodType.BORON_CARBIDE, 2);
        runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        runFor(300);
        inflow = 0;
        peak = peakDuring(120);
        check.accept(String.format("CANDU, protection on, coolant lost: trips (%s) with peak %.1f%%, no explosion", core.tripReason(), peak * 100),
                core.tripped() && peak < 1.1 && !core.exploded());

        // Draining the moderator at power: the chain reaction stops, and the controller does not call for fuel.
        buildTyped(ReactorType.CANDU, RodType.BORON_CARBIDE, 2);
        runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        runFor(300);
        double drained = ReactorCore.fuelReactivity(16, in.fuelKSum * p.moderatorFactor(0), p) - ReactorCore.fuelReactivity(16, in.fuelKSum, p);
        in.moderatorRho = drained;
        boolean limited = false;
        for (int t = 0; t < 600 * TICKS_PER_SECOND; t++) {
            tick();
            limited |= core.fuelLimited(p);
        }
        check.accept(String.format("CANDU: draining the calandria at power (%.1f $) trips it (%s) and shuts it down to %.3f%% with no call for fuel",
                drained / p.beta, core.tripReason(), core.power() * 100), core.tripReason() == TripReason.LOW_MODERATOR
                && core.power() < 0.01 && !limited && !core.exploded());
        TripReason held = core.reset(in, p);
        check.accept("... no reset while the calandria is empty: " + held, held == TripReason.LOW_MODERATOR && core.tripped());
        in.moderatorRho = 0;
        core.reset(in, p);
        in.targetPower = 1;
        minPeriod = Double.POSITIVE_INFINITY;
        int back = runUntil(20 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        check.accept(String.format("... refilled and reset, it starts up from rods in to 100%% in %d s (shortest period %.0f s), no trip", back, minPeriod),
                back > 60 && !core.tripped() && minPeriod > p.tripPeriod);

        // Moderator heating: with its cooling lost the controller sets back (never trips) and the moderator never boils;
        // with cooling back, power returns by itself. A tank touching 4 channels (each shared with another tank) gets
        // twice a channel's moderator heat, the worst case; one touching a single channel gets half.
        for (double tankShare : new double[] {2.0, 0.5}) {
            buildTyped(ReactorType.CANDU, RodType.BORON_CARBIDE, 2);
            runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
            runFor(300);
            double temp = p.moderatorHotTemp, hottest = temp;
            boolean tripped = false;
            for (int t = 0; t < 3 * 3600 * TICKS_PER_SECOND; t++) {
                in.targetPower = p.setback(temp);
                tick();
                temp = Moderator.warm(temp, 1000, tankShare * Moderator.channelHeat(core.thermalPower(), p), p);
                hottest = Math.max(hottest, temp);
                tripped |= core.tripped();
            }
            double settled = core.power();
            check.accept(String.format("CANDU moderator (tank heat x%.1f), cooling lost for 3 h: setback holds %.0f%% power at %.1f C (peak %.1f C), no trip, no boiling",
                    tankShare, settled * 100, temp, hottest), !tripped && hottest < p.moderatorBoil - 5 && settled > 0.02 && temp > p.setbackStart);
            // Cooling back: a pump loop through a Heat Exchanger with twice the moderator heat of full power to spare.
            double capacity = 2 * tankShare * Moderator.channelHeat(1, p);
            double[] tempNow = {temp};
            int recovered = runUntil(2 * 3600, () -> {
                in.targetPower = p.setback(tempNow[0]);
                double t2 = Moderator.warm(tempNow[0], 1000, tankShare * Moderator.channelHeat(core.thermalPower(), p), p);
                if (t2 > p.moderatorHotTemp) t2 = Math.max(p.moderatorHotTemp, t2 - capacity / (1000 * p.moderatorHeatCapacity));
                tempNow[0] = t2;
                return core.power() > 0.99;
            });
            check.accept(String.format("... cooling restored: back to 100%% in %d s with no restart and no trip (moderator %.0f C)", recovered, tempNow[0]),
                    recovered >= 0 && !core.tripped());
        }
        in.targetPower = 1;

        // Fuel: bundles only work in a CANDU, and run it for hours with staggered on-power refuelling.
        type = ReactorType.UNCLASSIFIED; // heat removal modelled as perfect for the long runs
        double natural = ReactorCore.fuelReactivity(1000, 1000 * FuelKind.CANDU_NATURAL.k(p, ReactorType.CANDU, 0), p);
        double outOfPlace = ReactorCore.fuelReactivity(1000, 1000 * FuelKind.CANDU_NATURAL.k(p, ReactorType.MAGNOX, 0), p);
        double thoriumOut = ReactorCore.fuelReactivity(1000, 1000 * FuelKind.CANDU_THORIUM.k(p, ReactorType.RBMK, 0), p);
        check.accept(String.format("bundles: critical in a CANDU (%.3f), never in a graphite core (%.3f, %.3f)", natural, outOfPlace, thoriumOut),
                natural > 0 && outOfPlace < 0 && thoriumOut < 0);
        int life = 72_000;
        Params d = Params.defaults();
        p.canduNaturalLifeTicks = p.canduThoriumLifeTicks = p.blanketLifeTicks = life;
        longRun(check, "natural uranium bundles in a CANDU", FuelKind.CANDU_NATURAL, ReactorType.CANDU, 16, 0);
        longRun(check, "thorium + U-233 bundles in a CANDU", FuelKind.CANDU_THORIUM, ReactorType.CANDU, 16, 0);
        longRun(check, "natural uranium CANDU with thorium blanket bundles", FuelKind.CANDU_NATURAL, ReactorType.CANDU, 22, 2);
        check.accept("... and finishes blankets as it goes: " + blanketsDone, blanketsDone >= 4);
        blankets = null;
        channels = null;
        fuelKind = FuelKind.LEGACY;
        fuelCore = ReactorType.UNCLASSIFIED;
        p.canduNaturalLifeTicks = d.canduNaturalLifeTicks;
        p.canduThoriumLifeTicks = d.canduThoriumLifeTicks;
        p.blanketLifeTicks = d.blanketLifeTicks;
        type = ReactorType.UNCLASSIFIED;
    }

    /**
     * PWR: pressurised light water in a sealed vessel. The pressure is kept by heated Pressurisers, relieved by valves, and
     * bursts the vessel when neither heat removal nor valves hold it. Boiling shuts the core down. It refuels itself in
     * outages, forever.
     */
    private void pwr(BiConsumer<String, Boolean> check) {
        check.accept(String.format("water boils at %.0f C at 1 bar, %.0f C at 70 bar and %.0f C at 155 bar (steam tables: 100, 286, 345)",
                PrimaryLoop.saturation(1), PrimaryLoop.saturation(70), PrimaryLoop.saturation(155)),
                Math.abs(PrimaryLoop.saturation(1) - 100) < 5 && Math.abs(PrimaryLoop.saturation(70) - 286) < 3 && Math.abs(PrimaryLoop.saturation(155) - 345) < 3);
        loopPressure(check);

        buildTyped(ReactorType.PWR, RodType.BORON_CARBIDE, 3);
        int reached = runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        check.accept(String.format("PWR: start-up from cold reaches 100%% in %d s, shortest period %.1f s, no trip", reached, minPeriod),
                reached >= 0 && !core.tripped() && minPeriod > p.tripPeriod);
        runFor(120);
        double[] range = holdRange(3600, false);
        check.accept(String.format("PWR: holds 100%% (+-0.5%%) for an hour: %.2f%%..%.2f%%", range[0] * 100, range[1] * 100),
                range[0] > 0.995 && range[1] < 1.005 && !core.tripped());
        double share = rodHeat / p.rodMeltdownHeat;
        check.accept(String.format("PWR: rods settle at %.0f%% of meltdown heat; water leaves at %.0f C with no boiling (void %.2f%%)", share * 100,
                core.coolant().outletTemp(), core.voidFraction() * 100), Math.abs(share - p.coolantRatedHeat) < 0.02
                && Math.abs(core.coolant().outletTemp() - p.pwrOutlet) < 5 && core.voidFraction() < 0.005);

        inflow = 0;
        maxHeatShare = 0;
        double peak = peakDuring(120);
        check.accept(String.format("PWR: coolant pump failure trips (%s), peak power %.1f%%, hottest fuel %.0f%% of meltdown", core.tripReason(), peak * 100,
                maxHeatShare * 100), core.tripped() && peak < 1.1 && maxHeatShare < p.tripFuelTemp && !core.exploded());

        buildTyped(ReactorType.PWR, RodType.BORON_CARBIDE, 3);
        runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        runFor(300);
        in.pressure = p.tripLowPressure - 1;
        runFor(1);
        check.accept("PWR: losing pressure at power trips the core: " + core.tripReason(), core.tripReason() == TripReason.LOW_PRESSURE);
        runFor(60);
        check.accept("... it cannot be reset until the pressure is back: " + core.resetBlocker(in, p), core.resetBlocker(in, p) == TripReason.LOW_PRESSURE);
        in.pressure = p.nominalPressure;
        check.accept("... then it can: " + core.resetBlocker(in, p), core.reset(in, p) == null && !core.tripped());

        // Protection off and the rods held: the other water-cooled types surge, this one shuts itself down.
        double[] saved = {p.tripPower, p.tripPeriod, p.tripFuelTemp, p.tripCooling, p.tripLowFlow, p.tripMagnoxOutlet, p.tripSteamQuality};
        double savedQuality = p.tripCanduQuality, savedPressure = p.tripLowPressure;
        protectionOff();
        p.tripCanduQuality = 2;
        p.tripLowPressure = 0;
        for (boolean pressureLost : new boolean[] {false, true}) {
            buildTyped(ReactorType.PWR, RodType.BORON_CARBIDE, 3);
            runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
            runFor(300);
            for (ControlRod r : rods) r.manualTarget = r.insertion;
            if (pressureLost) in.pressure = 60;
            else inflow = 0;
            peak = peakDuring(60);
            check.accept(String.format("PWR, protection off, %s lost: power never surges (peak %.1f%%) and falls by itself to %.1f%%",
                    pressureLost ? "pressure" : "coolant", peak * 100, core.power() * 100), peak < 1.03 && core.power() < 0.6 && !core.exploded());
        }
        protectionOn(saved);
        p.tripCanduQuality = savedQuality;
        p.tripLowPressure = savedPressure;

        double leu45 = ReactorCore.fuelReactivity(16, 16 * FuelKind.LEU_45.k(p, ReactorType.PWR, 0), p);
        double natural = ReactorCore.fuelReactivity(1000, 1000 * FuelKind.NATURAL_URANIUM.k(p, ReactorType.PWR, 0), p);
        double bare = ReactorCore.fuelReactivity(1000, 1000 * FuelKind.LEU_45.k(p, ReactorType.UNCLASSIFIED, 0), p);
        check.accept(String.format("LEU 4.5%%: critical in a PWR (%.3f), not unmoderated (%.3f); natural uranium never in a PWR (%.3f)", leu45, bare, natural),
                leu45 > 0 && bare < 0 && natural < 0);
        check.accept("outage batch: a third of 16 is " + Outage.batch(16, 0.33) + ", 10% of 4 is " + Outage.batch(4, 0.1) + ", all of 16 is " + Outage.batch(16, 1),
                Outage.batch(16, 0.33) == 6 && Outage.batch(4, 0.1) == 1 && Outage.batch(16, 1) == 16 && Outage.batch(0, 0.5) == 0);
        outages(check, 0.33, 3);
        outages(check, 1.0, 3);
        fuelKind = FuelKind.LEGACY;
        fuelCore = ReactorType.UNCLASSIFIED;
        channels = null;
        type = ReactorType.UNCLASSIFIED;
    }

    private static PrimaryLoop.Inputs loopInputs(int heated, int superheated, double flow, double stuck, int valves) {
        PrimaryLoop.Inputs l = new PrimaryLoop.Inputs();
        l.channels = 16;
        l.heated = heated;
        l.superheated = superheated;
        l.flowShare = flow;
        l.stuckHeat = stuck;
        l.valves = valves;
        return l;
    }

    /** Runs a loop; returns {seconds run, lowest, highest, 1 if it burst}. Stops at a burst or past the target pressure. */
    private double[] runLoop(PrimaryLoop loop, PrimaryLoop.Inputs l, int seconds, double until) {
        double min = loop.pressure(), max = min;
        boolean up = until > loop.pressure();
        for (int t = 1; t <= seconds * TICKS_PER_SECOND; t++) {
            loop.step(l, p);
            min = Math.min(min, loop.pressure());
            max = Math.max(max, loop.pressure());
            if (loop.burst()) return new double[] {t / 20.0, min, max, 1};
            if (!Double.isNaN(until) && (up ? loop.pressure() >= until : loop.pressure() <= until)) return new double[] {t / 20.0, min, max, 0};
        }
        return new double[] {seconds, min, max, 0};
    }

    private void loopPressure(BiConsumer<String, Boolean> check) {
        PrimaryLoop loop = new PrimaryLoop();
        double heated = runLoop(loop, loopInputs(1, 0, 1, 0, 1), 3600, p.startPressure)[0];
        double[] hold = runLoop(loop, loopInputs(1, 0, 1, 0, 1), 3600, Double.NaN);
        PrimaryLoop fast = new PrimaryLoop();
        double superheated = runLoop(fast, loopInputs(0, 1, 1, 0, 1), 3600, p.startPressure)[0];
        double[] fastHold = runLoop(fast, loopInputs(0, 1, 1, 0, 1), 3600, Double.NaN);
        check.accept(String.format("a heated Pressuriser brings the loop to pressure in %.0f s, superheated in %.0f s; both then hold it (%.1f, %.1f bar)",
                heated, superheated, loop.pressure(), fast.pressure()), heated > 120 && heated < 600 && superheated < heated * 0.6
                && Math.abs(loop.pressure() - p.nominalPressure) < 0.5 && hold[2] < p.nominalPressure + 1 && fastHold[2] < p.nominalPressure + 1);
        double lost = runLoop(loop, loopInputs(0, 0, 1, 0, 1), 3600, p.tripLowPressure)[0];
        check.accept(String.format("heat lost: the loop stays above the trip for %.0f s", lost), lost > 120 && lost < 900);

        loop.set(p.nominalPressure);
        double[] gentle = runLoop(loop, loopInputs(1, 0, 0, 0, 0), 1800, Double.NaN);
        check.accept(String.format("coolant stopped with the Pressuriser only heated: the pressure never climbs (%.1f bar)", gentle[2]), gentle[2] < p.nominalPressure + 1);
        loop.set(p.nominalPressure);
        double[] over = runLoop(loop, loopInputs(0, 1, 0, 0, 0), 1800, Double.NaN);
        check.accept(String.format("coolant stopped with it superheated and no Relief Valve: the vessel bursts after %.0f s", over[0]), over[3] == 1 && over[0] > 15);
        loop.set(p.nominalPressure);
        over = runLoop(loop, loopInputs(0, 1, 0, 0, 1), 1800, Double.NaN);
        check.accept(String.format("... one Relief Valve holds it below %.1f bar for as long as it lasts", over[2]), over[3] == 0 && over[2] < p.reliefOpen + 2);
        // Decay heat with nowhere to go: 5% of full power, as just after a trip.
        loop.set(p.nominalPressure);
        over = runLoop(loop, loopInputs(1, 0, 1, 0.05, 0), 1800, Double.NaN);
        loop.set(p.nominalPressure);
        double[] valve = runLoop(loop, loopInputs(1, 0, 1, 0.05, 1), 1800, Double.NaN);
        check.accept(String.format("heat removal lost after a trip: bursts after %.0f s with no Relief Valve, held to %.1f bar with one", over[0], valve[2]),
                over[3] == 1 && over[0] > 30 && valve[3] == 0 && valve[2] < p.reliefOpen + 2);
        PrimaryLoop.Inputs hole = loopInputs(1, 0, 1, 0, 1);
        hole.breached = true;
        loop.set(p.nominalPressure);
        check.accept("a hole in the vessel empties it of pressure within 20 s", runLoop(loop, hole, 60, PrimaryLoop.SAFE)[0] < 20);
    }

    /**
     * A PWR left alone for six hours with its fuel life cut to one, so it goes through many outages: the controller's own
     * outage and pressure logic, with a refuelling port swapping one chosen assembly every ten seconds.
     */
    private void outages(BiConsumer<String, Boolean> check, double share, int atLeast) {
        int life = 72_000, n = 16;
        p.leu45LifeTicks = life;
        fuelKind = FuelKind.LEU_45;
        fuelCore = ReactorType.PWR;
        type = ReactorType.PWR;
        rodHeat = 0;
        inflow = nominalFlow();
        build(n, RodType.BORON_CARBIDE, 4);
        double[] fuel = new double[n];
        java.util.Arrays.fill(fuel, life);
        PrimaryLoop loop = new PrimaryLoop();
        Outage outage = new Outage();
        List<Integer> chosen = new ArrayList<>();
        int done = 0, wait = 0, ticks = 6 * 3600 * TICKS_PER_SECOND;
        double energy = 0, discharged = 0, maxPressure = 0, longest = 0, down = 0;
        int out = 0;
        boolean movedClosed = false;
        minPeriod = Double.POSITIVE_INFINITY;
        for (int t = 0; t < ticks; t++) {
            in.fuelledRods = 0;
            in.fuelKSum = 0;
            double most = 0;
            for (double left : fuel) {
                most = Math.max(most, 1 - left / life);
                if (left <= 0) continue;
                in.fuelledRods++;
                in.fuelKSum += fuelKind.k(p, fuelCore, 1 - left / life);
            }
            Outage.Inputs o = new Outage.Inputs();
            o.fuelled = in.fuelledRods;
            o.pending = chosen.size();
            o.needsFuel = core.fuelLimited(p) || most >= p.dischargeBurnup;
            o.power = core.power();
            o.decayHeat = core.decayHeat();
            o.pressure = loop.pressure();
            if (outage.step(o, p)) {
                done++;
                List<Integer> order = new ArrayList<>();
                for (int i = 0; i < n; i++) order.add(i);
                order.sort(java.util.Comparator.comparingDouble(i -> fuel[i]));
                chosen.addAll(order.subList(0, Outage.batch(n, share)));
            }
            in.pressure = loop.pressure();
            boolean cold = core.power() < 1e-3 && loop.pressure() < p.startPressure;
            in.targetPower = outage.phase() != Outage.Phase.NONE || cold ? 0 : 1;
            tick();
            PrimaryLoop.Inputs l = loopInputs(1, 0, core.coreFlow() / nominalFlow(), 0, 1);
            l.depressurise = outage.depressurising();
            loop.step(l, p);
            maxPressure = Math.max(maxPressure, loop.pressure());
            if (outage.phase() == Outage.Phase.REFUEL && loop.pressure() < PrimaryLoop.SAFE && !chosen.isEmpty() && --wait <= 0) {
                int i = chosen.removeFirst();
                discharged += 1 - fuel[i] / life;
                fuel[i] = life;
                out++;
                wait = (int) (p.portSwapInterval * TICKS_PER_SECOND);
                movedClosed |= core.power() > 1e-3;
            }
            for (int i = 0; i < n; i++) fuel[i] = Math.max(0, fuel[i] - core.power());
            energy += core.power();
            down = core.power() < 0.5 ? down + ReactorCore.DT : 0;
            if (t > 1200 * TICKS_PER_SECOND) longest = Math.max(longest, down);
        }
        double mean = out == 0 ? 0 : discharged / out, perCycle = done == 0 ? 0 : energy / done / TICKS_PER_SECOND / 3600;
        check.accept(String.format("PWR, %.0f%% of the fuel an outage: 6 h alone with 1 h fuel: %d outages, %d assemblies changed at %.0f%% burnup, longest %.1f min, "
                        + "highest pressure %.0f bar, shortest period %.0f s, trips: %s", share * 100, done, out, mean * 100, longest / 60, maxPressure, minPeriod, core.tripReason()),
                done >= atLeast && out >= (done - 1) * Outage.batch(n, share) && !core.tripped() && !movedClosed && longest < 30 * 60 && maxPressure < p.reliefOpen
                        && minPeriod > p.tripPeriod && mean > 0.4);
        check.accept(String.format("... each batch lasts %.2f h at full power, so %.1f h with real 12 h fuel", perCycle, perCycle * 12), perCycle > 0.2);
        p.leu45LifeTicks = Params.defaults().leu45LifeTicks;
    }

    private void protectionOff() {
        p.tripPower = 1e9;
        p.tripPeriod = 1e-9;
        p.tripFuelTemp = 1e9;
        p.tripCooling = -1;
        p.tripLowFlow = 0;
        p.tripMagnoxOutlet = 1e9;
        p.tripSteamQuality = 2;
    }

    private void protectionOn(double[] saved) {
        p.tripPower = saved[0];
        p.tripPeriod = saved[1];
        p.tripFuelTemp = saved[2];
        p.tripCooling = saved[3];
        p.tripLowFlow = saved[4];
        p.tripMagnoxOutlet = saved[5];
        p.tripSteamQuality = saved[6];
    }

    // ------------------------------------------------------------------ accidents

    /**
     * Chernobyl-style accidents. An RBMK-style core with graphite-tipped rods, run by an operator who does not
     * understand it, explodes through the same chain of mistakes as in 1986; run correctly, the same core survives
     * every pump stop. Deliberate routes (overrides) explode it too, and a Magnox core never does.
     */
    private void accidents(BiConsumer<String, Boolean> check) {
        // The 1986 chain, protection on.
        chernobylCore();
        check.accept(String.format("RBMK, 8 graphite-tipped rods at steady 100%%: ORM %.2f $, no ORM warning", ReactorCore.ormReactivity(rods) / p.beta),
                !ReactorCore.ormLow(rods, p) && !core.tripped());
        in.targetPower = 0.2;
        double lowest = 1, minOrm = Double.MAX_VALUE;
        boolean interlocked = false;
        for (int t = 0; t < 7 * 60 * TICKS_PER_SECOND; t++) {
            tick();
            lowest = Math.min(lowest, core.power());
            minOrm = Math.min(minOrm, ReactorCore.ormReactivity(rods));
            interlocked |= core.ormInterlocked();
        }
        check.accept(String.format("cut to 20%% for 7 min: xenon swells, the ORM interlock keeps the tips in (ORM never below %.2f $) and lets power sag to %.1f%%",
                minOrm / p.beta, lowest * 100), interlocked && minOrm >= ReactorCore.ormLimit(rods, p) * 0.999 && lowest < 0.15 && !core.tripped());
        // The operator overrides the interlock to fight the xenon at 7%, then pulls 6 of the 8 rods fully out by hand.
        in.overrides.add(OverrideMode.XENON);
        in.targetPower = 0.07;
        runFor(4 * 60);
        pullByHand(6, 0.005);
        runFor(120);
        boolean warned = ReactorCore.ormWarning(ReactorType.RBMK, ReactorCore.ormLow(rods, p), core.power(), core.tripped());
        check.accept(String.format("... Xenon override on, 6 rods pulled out by hand: power held at %.1f%%, ORM %.2f $ and the warning is on; xenon flux tilt x%.1f",
                core.power() * 100, ReactorCore.ormReactivity(rods) / p.beta, core.tipGain()), warned && core.tipGain() > 2 && Math.abs(core.power() - 0.07) < 0.01 && !core.tripped());
        // The pumps' network is overstressed: they stop.
        inflow = 0;
        double peak = peakDuring(60);
        check.accept(String.format("... the pumps stop: the %s SCRAM drives the tips into the bottom, power peaks at %.0fx nominal and the core explodes (%.0f full-power s)",
                core.tripReason(), peak, core.explosionEnergy()), core.exploded() && peak > p.explosionPower && core.tripReason() == TripReason.LOW_FLOW);

        // The same core run correctly: no rods pulled by hand, the interlock respected.
        chernobylCore();
        in.targetPower = 0.2;
        runFor(20 * 60);
        inflow = 0;
        peak = peakDuring(120);
        check.accept(String.format("the same core run correctly (interlock respected): pumps stop in the xenon pit, it trips on %s, peak %.1f%%, no explosion",
                core.tripReason(), peak * 100), core.tripped() && !core.exploded() && peak < 0.3);
        chernobylCore();
        inflow = 0;
        maxHeatShare = 0;
        peak = peakDuring(120);
        check.accept(String.format("... pumps stop at 100%%: trips on %s, peak %.1f%%, hottest fuel %.0f%% of meltdown, no explosion",
                core.tripReason(), peak * 100, maxHeatShare * 100), core.tripped() && !core.exploded() && peak < 1.1 && maxHeatShare < p.tripFuelTemp);

        // Loss of flow at power with the Low-flow running override on: nothing trips before the fuel dries out.
        chernobylCore();
        in.overrides.add(OverrideMode.LOW_FLOW);
        inflow = 0;
        maxHeatShare = 0;
        double voidPeak = 0;
        int trippedAt = -1;
        for (int t = 0; t < 10 * 60 * TICKS_PER_SECOND; t++) {
            tick();
            voidPeak = Math.max(voidPeak, core.voidFraction());
            if (trippedAt < 0 && core.tripped()) trippedAt = t / TICKS_PER_SECOND;
        }
        check.accept(String.format("Low-flow running override on, pumps stop at 100%%: void reaches %.0f%%, the fuel dries out and trips on %s after %d s, "
                + "then decay heat with no flow takes the fuel to %.0f%% of meltdown heat", voidPeak * 100, core.tripReason(), trippedAt, maxHeatShare * 100),
                voidPeak > 0.9 && core.tripReason() == TripReason.HIGH_FUEL_TEMP && maxHeatShare > p.claddingLimit);

        // Deliberate: overrides on and every rod pulled out at once, 4.5 $ in a few seconds.
        chernobylCore();
        in.overrides.add(OverrideMode.OVERPOWER);
        in.overrides.add(OverrideMode.FAST_START);
        for (ControlRod r : rods) r.manualTarget = 0;
        peak = peakDuring(60);
        check.accept(String.format("deliberate: Overpower and Fast start on, every rod pulled by hand: power peaks at %.0fx, exploded: %s",
                peak, core.exploded()), core.exploded());

        // A Magnox core cannot explode this way: no water, no void.
        buildTyped(ReactorType.MAGNOX, RodType.GRAPHITE_TIPPED, 8);
        fuelForExcess(16, 3.0);
        runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        in.overrides.add(OverrideMode.LOW_FLOW);
        inflow = 0;
        for (ControlRod r : rods) r.manualTarget = 0;
        peakDuring(120);
        check.accept("a Magnox core with flow lost, rods pulled and protection overridden never has a steam explosion", !core.exploded());
        type = ReactorType.UNCLASSIFIED;
    }

    /**
     * An RBMK-style core with 8 graphite-tipped rods and 1 $ of excess (low, as Chernobyl 4's was late in its fuel
     * cycle), run 2 hours at 100% so its xenon is steady.
     */
    private void chernobylCore() {
        buildTyped(ReactorType.RBMK, RodType.GRAPHITE_TIPPED, 8);
        fuelForExcess(16, 5.0);
        runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        runFor(2 * 3600);
    }

    /** The operator pulls the first count rods fully out by hand, one at a time, at rate (stroke share) per second. */
    private void pullByHand(int count, double rate) {
        for (int i = 0; i < count; i++) {
            ControlRod r = rods.get(i);
            r.manualTarget = r.insertion;
            while (r.manualTarget > 0 && !core.tripped()) {
                r.manualTarget = Math.max(0, r.manualTarget - rate / TICKS_PER_SECOND);
                tick();
            }
        }
    }

    /** Operator overrides: each one's reward is real, and its guard is gone. */
    private void overrides(BiConsumer<String, Boolean> check) {
        buildTyped(ReactorType.RBMK, RodType.BORON_CARBIDE, 2);
        fuelForExcess(16, 3.0);
        runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        in.targetPower = 1.5;
        double[] range = holdRange(300, false);
        check.accept(String.format("target 150%% without the Overpower override: held at 100%% (%.1f%%..%.1f%%)", range[0] * 100, range[1] * 100),
                range[1] < 1.01 && !core.tripped());
        in.overrides.add(OverrideMode.OVERPOWER);
        int reached = runUntil(15 * 60, () -> Math.abs(core.power() - 1.5) < 0.015);
        runFor(300);
        check.accept(String.format("Overpower override: reaches 150%% in %d s and holds it, fuel at %.0f%% of meltdown heat, no trip",
                reached, rodHeat / p.rodMeltdownHeat * 100), reached >= 0 && Math.abs(core.power() - 1.5) < 0.02 && !core.tripped());

        buildTyped(ReactorType.RBMK, RodType.BORON_CARBIDE, 2);
        fuelForExcess(16, 3.0);
        int normal = runUntil(20 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        buildTyped(ReactorType.RBMK, RodType.BORON_CARBIDE, 2);
        fuelForExcess(16, 3.0);
        in.overrides.add(OverrideMode.FAST_START);
        minPeriod = Double.MAX_VALUE;
        reached = runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        check.accept(String.format("Fast start override: cold to 100%% in %d s against %d s without (period down to %.1f s), no trip", reached, normal, minPeriod),
                reached >= 0 && reached * 3 < normal && minPeriod < p.tripPeriod && !core.tripped());

        buildTyped(ReactorType.RBMK, RodType.BORON_CARBIDE, 2);
        runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        inflow = 0.5 * nominalFlow();
        runFor(10);
        TripReason without = core.tripReason();
        buildTyped(ReactorType.RBMK, RodType.BORON_CARBIDE, 2);
        runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        in.overrides.add(OverrideMode.LOW_FLOW);
        inflow = 0.5 * nominalFlow();
        range = holdRange(600, false);
        check.accept(String.format("half flow at 100%% trips (%s); with the Low-flow running override it runs on: %.1f%%..%.1f%%, void %.0f%%",
                without, range[0] * 100, range[1] * 100, core.voidFraction() * 100), without == TripReason.LOW_FLOW && !core.tripped());

        // Xenon override: a trip from full power restarts at once instead of waiting out the pit.
        buildTyped(ReactorType.RBMK, RodType.BORON_CARBIDE, 2);
        fuelForExcess(16, 2.0);
        runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        runFor(2 * 3600);
        in.autoRestart = true;
        in.overrides.add(OverrideMode.XENON);
        scramPulse();
        runFor(1);
        double predicted = core.xenonWait();
        int restarted = runUntil(30 * 60, () -> !core.tripped());
        check.accept(String.format("Xenon override: restarts after %d s instead of waiting %.0f min for the xenon", restarted, predicted / 60),
                restarted >= 0 && restarted < predicted / 2);
        in.autoRestart = false;
        type = ReactorType.UNCLASSIFIED;
    }

    /**
     * An automatic restart can come while the power is still dying away, above the level where the short period trip is
     * armed. As it then drops below that level the rods must not be driven out so fast that it shoots back up and trips.
     * Restart delays from 5 s to 5 min meet the crossing at different points.
     */
    private void restartWhilePowerDecays(BiConsumer<String, Boolean> check) {
        double delay = p.restartDelay;
        List<String> failed = new ArrayList<>();
        for (int rodCount : new int[] {2, 4, 8})
            for (int wait = 5; wait <= 300; wait += 5) {
                p.restartDelay = wait;
                build(16, RodType.BORON_CARBIDE, rodCount);
                core.setSteadyState(1, 16, in.fuelKSum, p);
                runFor(60);
                in.autoRestart = true;
                core.forceTrip(TripReason.LOW_MODERATOR);
                runUntil(60 * 60, () -> !core.tripped());
                runUntil(15 * 60, () -> core.tripped() || core.power() > 0.5);
                if (core.tripped()) failed.add(rodCount + " rods/" + wait + " s: " + core.tripReason());
            }
        p.restartDelay = delay;
        in.autoRestart = false;
        check.accept("an automatic restart while the power is still dying away never trips again: " + failed.size() + " did " + failed.stream().limit(5).toList(),
                failed.isEmpty());
    }

    private double nominalFlow() {
        return 16 * CoolantLoop.nominalFlow(type, p);
    }

    private void buildTyped(ReactorType t, RodType rodType, int count) {
        type = t;
        rodHeat = 0;
        inflow = nominalFlow(); // pumps at the core's nominal circulation
        build(16, rodType, count);
    }

    /** One tick of rod heat and coolant for a coolant-cooled type: the same rules as the controller's. */
    private void coolantTick() {
        double perRodFull = ROD_HEAT * type.heatMultiplier(p);
        double add = core.thermalPower() * perRodFull;
        CoolantLoop.State s = core.coolant();
        double want = CoolantLoop.rodRemoval(rodHeat, perRodFull, p.rodMeltdownHeat, s);
        double cap = CoolantLoop.capacity(type, core.coreFlow() / 16, p) * perRodFull;
        double removed = (want < 0 ? (cap > 0 ? want : 0) : Math.min(want, cap)) + CoolantLoop.passiveRemoval(type, rodHeat, perRodFull, p.rodMeltdownHeat, p);
        rodHeat = Math.max(0, rodHeat + add - removed);
        maxHeatShare = Math.max(maxHeatShare, rodHeat / p.rodMeltdownHeat);
        in.type = type;
        in.cooledChannels = 16;
        in.portFlow = Math.min(inflow, p.maxFlowMultiple * nominalFlow());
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

    // ------------------------------------------------------------------ pebble bed

    /**
     * Pebble bed: helium or neon through graphite. It starts up and holds power like the others, but losing its gas
     * never trips it: power follows the flow down, the graphite sheds the decay heat, and it comes back by itself. With
     * its protection and regulator off it still settles at what its graphite can shed, on Doppler feedback alone. On
     * circulating pebbles sorted by burnup it holds full power for fuel life after fuel life.
     */
    private void pebbleBed(BiConsumer<String, Boolean> check) {
        buildTyped(ReactorType.PEBBLE_BED, RodType.BORON_CARBIDE, 2);
        int reached = runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        check.accept(String.format("PEBBLE_BED: start-up from cold reaches 100%% in %d s, shortest period %.1f s, no trip", reached, minPeriod),
                reached >= 0 && !core.tripped() && minPeriod > p.tripPeriod);
        runFor(120);
        double[] range = holdRange(3600, false);
        check.accept(String.format("PEBBLE_BED: holds 100%% (+-0.5%%) for an hour on gas: %.2f%%..%.2f%%", range[0] * 100, range[1] * 100),
                range[0] > 0.995 && range[1] < 1.005 && !core.tripped());
        double share = rodHeat / p.rodMeltdownHeat;
        check.accept(String.format("PEBBLE_BED: rods settle at %.0f%% of meltdown heat; gas leaves at %.0f C; no void (%.3f)", share * 100,
                core.coolant().outletTemp(), core.voidFraction()), Math.abs(share - p.coolantRatedHeat) < 0.02
                && Math.abs(core.coolant().outletTemp() - p.pebbleOutlet) < 10 && core.voidFraction() == 0);

        // The circulators stop.
        inflow = 0;
        maxHeatShare = 0;
        runFor(20);
        double after20 = core.power();
        boolean ranBack = !core.tripped();
        runFor(30 * 60);
        check.accept(String.format("PEBBLE_BED: all gas flow lost: no trip (%s), power runs back to %.1f%% within 20 s and %.2f%% after 30 min, hottest fuel %.0f%% of meltdown (rated %.0f%%, trip at %.0f%%)",
                core.tripReason(), after20 * 100, core.power() * 100, maxHeatShare * 100, p.coolantRatedHeat * 100, p.tripFuelTemp * 100),
                ranBack && !core.tripped() && after20 < 0.15 && core.power() < 0.01 && maxHeatShare < p.coolantRatedHeat + 0.05);
        inflow = nominalFlow();
        reached = runUntil(15 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        check.accept(String.format("PEBBLE_BED: gas back: power returns to 100%% by itself in %d s, no trip, shortest period %.0f s", reached, minPeriod),
                reached >= 0 && !core.tripped() && minPeriod > p.tripPeriod);

        inflow = 0.5 * nominalFlow();
        runFor(300);
        check.accept(String.format("PEBBLE_BED: half the gas flow: settles at %.1f%% (setback %.2f), gas still leaves at %.0f C, no trip", core.power() * 100,
                core.gasSetback(), core.coolant().outletTemp()), Math.abs(core.power() - 0.5) < 0.05 && !core.tripped()
                && Math.abs(core.coolant().outletTemp() - p.pebbleOutlet) < 40);
        inflow = nominalFlow();
        runUntil(15 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        in.outletRoom = 0.2;
        runFor(120);
        double backed = core.power();
        in.outletRoom = 1;
        check.accept(String.format("PEBBLE_BED: hot gas backing up sets the power back to %.1f%% instead of tripping (%s)", backed * 100, core.tripReason()),
                backed < 0.1 && !core.tripped());

        // Protection, setback and regulator off, rods held where they were at full power: the circulators stop.
        double[] saved = {p.tripPower, p.tripPeriod, p.tripFuelTemp, p.tripCooling, p.tripLowFlow, p.tripMagnoxOutlet, p.tripSteamQuality};
        double savedOutlet = p.tripPebbleOutlet;
        buildTyped(ReactorType.PEBBLE_BED, RodType.BORON_CARBIDE, 2);
        runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        runFor(300);
        protectionOff();
        p.tripPebbleOutlet = 1e9;
        in.overrides.add(OverrideMode.LOW_FLOW);
        for (ControlRod r : rods) r.manualTarget = r.insertion;
        inflow = 0;
        maxHeatShare = 0;
        double peak = peakDuring(60 * 60);
        check.accept(String.format("PEBBLE_BED, no protection, no setback, rods held, gas lost: no surge (peak %.0f%%), Doppler alone settles it at %.1f%%, hottest fuel %.0f%% of meltdown",
                peak * 100, core.power() * 100, maxHeatShare * 100), peak < 1.02 && core.power() < 0.1 && maxHeatShare < 0.9 && !core.exploded());
        in.overrides.clear();
        protectionOn(saved);
        p.tripPebbleOutlet = savedOutlet;

        pebbleLongRun(check, FuelKind.PEBBLE_LEU, "LEU 12%");
        pebbleLongRun(check, FuelKind.PEBBLE_THORIUM, "thorium");
        type = ReactorType.UNCLASSIFIED;
    }

    /** Sixteen channels in four columns of four, on pebbles that go round about ten times; short fuel lives to save time. */
    private void pebbleLongRun(BiConsumer<String, Boolean> check, FuelKind kind, String name) {
        int savedLeu = p.pebbleLeuLifeTicks, savedThorium = p.pebbleThoriumLifeTicks;
        p.pebbleLeuLifeTicks = 144_000;
        p.pebbleThoriumLifeTicks = 144_000;
        fuelKind = kind;
        fuelCore = ReactorType.PEBBLE_BED;
        buildTyped(ReactorType.PEBBLE_BED, RodType.BORON_CARBIDE, 3);
        channels = new double[16];
        double discharge = 0.9;
        for (int i = 0; i < 16; i++) channels[i] = life() * (1 - discharge * ((i * 7) % 16 + 0.5) / 16);
        pebbles = true;
        shiftIn = nextColumn = pebblesSpent = pebbleShifts = 0;
        pebbleSpentBurnup = 0;
        int reached = runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        runFor(120);
        minPeriod = Double.POSITIVE_INFINITY;
        int lives = 3;
        double[] range = holdRange((int) (lives * life() / TICKS_PER_SECOND), false);
        double passes = pebblesSpent == 0 ? 0 : (double) pebbleShifts / pebblesSpent;
        check.accept(String.format("PEBBLE_BED on %s pebbles, 4 columns of 4: holds 100%% for %d fuel lives: %.2f%%..%.2f%%, %d loads spent at %.0f%% mean burnup, %.1f passes each, start-up %d s",
                name, lives, range[0] * 100, range[1] * 100, pebblesSpent, pebblesSpent == 0 ? 0 : pebbleSpentBurnup / pebblesSpent * 100, passes, reached),
                reached >= 0 && range[0] > 0.98 && range[1] < 1.02 && !core.tripped() && pebblesSpent >= 2 * 16 && minPeriod > p.tripPeriod
                && passes > 5 && passes < 15);
        check.accept(String.format("... it never runs short of reactivity (%s)", core.fuelLimited(p) ? "fuel limited" : "fine"), !core.fuelLimited(p));
        pebbles = false;
        channels = null;
        fuelKind = FuelKind.LEGACY;
        fuelCore = ReactorType.UNCLASSIFIED;
        p.pebbleLeuLifeTicks = savedLeu;
        p.pebbleThoriumLifeTicks = savedThorium;
    }

    /** The Pebble Outlets: one column at a time moves down, so each column moves once per outlet interval. */
    private void pebbleShift() {
        if (--shiftIn > 0) return;
        int columns = channels.length / pebbleHeight;
        double interval = life() * p.pebbleLife / (p.pebblePasses * pebbleHeight);
        shiftIn = (int) Math.max(1, Math.round(interval / columns));
        int top = (nextColumn++ % columns) * pebbleHeight, bottom = top + pebbleHeight - 1;
        double out = channels[bottom], burnup = 1 - out / life();
        System.arraycopy(channels, top, channels, top + 1, pebbleHeight - 1);
        pebbleShifts++;
        if (out <= 0 || burnup >= 0.9 - 1e-9) {
            pebblesSpent++;
            pebbleSpentBurnup += burnup;
            channels[top] = life();
        } else {
            channels[top] = out;
        }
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
        in.pressure = p.nominalPressure;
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
            if (pebbles) pebbleShift();
            else refuel();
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
