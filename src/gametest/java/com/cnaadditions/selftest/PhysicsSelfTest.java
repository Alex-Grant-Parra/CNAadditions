package com.cnaadditions.selftest;

import com.cnaadditions.reactor.physics.ControlRod;
import com.cnaadditions.reactor.physics.Params;
import com.cnaadditions.reactor.physics.ReactorCore;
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
    private double storedHeat;
    private boolean coolingLost;
    private double minPeriod;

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
        in.fuelledRods = 12;
        reached = runUntil(10 * 60, () -> Math.abs(core.power() - 1) < 0.01);
        check.accept("losing 4 of 16 fuel rods: no trip, back to 100% in " + reached + " s", reached >= 0 && !core.tripped());
        in.fuelledRods = 16;
        boolean noTrip = runFor(5 * 60) && Math.abs(core.power() - 1) < 0.01;
        check.accept("refuelling 4 rods at full power: no trip, stays at 100% (" + pct(core.power()) + ")", noTrip);
        in.fuelledRods = 0;
        runFor(120);
        check.accept("all rods dry: control rods driven fully in (" + rods.getFirst().insertion + ")", rods.getFirst().insertion > 0.999);
        in.fuelledRods = 16;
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
        p.kInfinity = 16.5 / 16; // exactly critical with no rods inserted
        for (ControlRod r : rods) {
            r.insertion = 0;
            r.manualTarget = 0;
        }
        core.setSteadyState(0.5, 16, p);
        runFor(2);
        check.accept("all graphite rods out is flagged as low ORM", ReactorCore.ormLow(rods, p));
        in.scramSignal = true;
        double peak = peakDuring(10);
        check.accept(String.format("RBMK positive scram: SCRAM at zero ORM first raises power, peak %.0f%% from 50%%", peak * 100), peak > 0.75);
        check.accept("... and then shuts the reactor down (" + pct(core.power()) + " after 10 s)", core.power() < 0.05);
        p.kInfinity = Params.defaults().kInfinity;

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
        check.accept(String.format("two boron carbide rods can (margin %.3f)", twoBoron), twoBoron >= p.minShutdownMargin);
    }

    // ------------------------------------------------------------------ harness

    private void build(int fuelRods, RodType type, int controlRods) {
        core = new ReactorCore();
        in = new ReactorCore.Inputs();
        rods = new ArrayList<>();
        for (int i = 0; i < controlRods; i++) rods.add(new ControlRod(type, p.worth(type), 1));
        in.rods = rods;
        in.fuelledRods = fuelRods;
        in.targetPower = 1;
        storedHeat = 0;
        coolingLost = false;
        minPeriod = Double.POSITIVE_INFINITY;
        tick(); // let loaded fuel settle
        for (int i = 0; i < 100; i++) tick();
    }

    private void tick() {
        double added = core.thermalPower() * ROD_HEAT * 16;
        if (coolingLost) storedHeat += added; // nothing carries the heat away
        in.heatAddedLastTick = added;
        in.totalRodHeat = storedHeat;
        core.step(in, p);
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
