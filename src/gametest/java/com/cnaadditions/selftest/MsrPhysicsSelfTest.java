package com.cnaadditions.selftest;

import com.cnaadditions.reactor.physics.ControlRod;
import com.cnaadditions.reactor.physics.OverrideMode;
import com.cnaadditions.reactor.physics.Params;
import com.cnaadditions.reactor.physics.ReactorCore;
import com.cnaadditions.reactor.physics.ReactorType;
import com.cnaadditions.reactor.physics.RodType;
import com.cnaadditions.reactor.physics.SaltLoop;
import com.cnaadditions.reactor.physics.TripReason;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * Molten salt reactor scenarios on the pure model (salt loop and core, as the controller couples them), hours of
 * reactor time each: a 5x5x5 core (31 channels) with three boron carbide rods, run from {@link SelfTest}.
 */
final class MsrPhysicsSelfTest {
    private static final int CHANNELS = 31, GRAPHITE = 125, LOOP_BLOCKS = 38, TANKS = 5;
    private static final double CORE_VOLUME = 31_250, LOOP_VOLUME = 4_250;
    private static final int MIN = 1200, HOUR = 72_000;

    /** One plant: its salt, core and rods, and what the world gives it. */
    private static final class Plant {
        final Params p = Params.defaults();
        final SaltLoop salt = new SaltLoop();
        final ReactorCore core = new ReactorCore();
        final List<ControlRod> rods = new ArrayList<>();
        final Set<OverrideMode> overrides = EnumSet.noneOf(OverrideMode.class);
        double pump = 124, target = 1, helium = 8000, exchanger = 200 * 37.5;
        boolean fan = true, forced, heaters = true, sparger = true, makeup = true, autoRestart = true;
        int capsules;
        long tick;
        // Extremes seen since the last reset.
        double maxOutlet, maxPower, minPower = Double.MAX_VALUE, maxDrain;
        boolean everTripped;

        Plant() {
            for (int i = 0; i < 3; i++) rods.add(new ControlRod(RodType.BORON_CARBIDE, p.boronWorth, 1));
            for (int i = 0; i < 36; i++) salt.addSalt(1000, 1, 0, 0, 1);
        }

        void resetExtremes() {
            maxOutlet = maxPower = maxDrain = 0;
            minPower = Double.MAX_VALUE;
            everTripped = false;
        }

        void run(int ticks) {
            for (int t = 0; t < ticks; t++) step();
        }

        void step() {
            tick++;
            SaltLoop.Inputs si = new SaltLoop.Inputs();
            si.channels = CHANNELS;
            si.coreVolume = CORE_VOLUME;
            si.loopVolume = LOOP_VOLUME;
            si.loopBlocks = LOOP_BLOCKS;
            si.graphiteBlocks = GRAPHITE;
            si.drainTanks = TANKS;
            si.ratedHeat = CHANNELS * 30 * p.msrHeat;
            si.thermalPower = core.thermalPower();
            si.fissionPower = core.power() * (1 - p.decayFraction());
            si.pumpFlow = pump;
            si.exchangerCapacity = exchanger;
            si.exchangerForced = forced;
            si.loopHeat = heaters ? 4 * p.msrSuperHeaterHeat : 0;
            si.loopHeaterMax = heaters ? p.msrSuperHeaterMaxTemp : 20;
            si.drainHeat = heaters ? 4 * p.msrSuperHeaterHeat : 0;
            si.drainHeaterMax = heaters ? p.msrSuperHeaterMaxTemp : 20;
            si.fanRunning = fan;
            si.wantFill = target > 0;
            si.helium = helium;
            salt.step(si, p);
            helium -= salt.heliumUsed();
            boolean sparging = sparger && salt.filled() && salt.flow() > 0.05;
            ReactorCore.Inputs in = new ReactorCore.Inputs();
            in.rods = rods;
            in.targetPower = target;
            in.autoRestart = autoRestart;
            in.type = ReactorType.MOLTEN_SALT;
            in.overrides.addAll(overrides);
            double fill = salt.coreSalt(si) / CORE_VOLUME;
            double k = salt.kInfinity(p) * SaltLoop.leakage(5, p);
            if (fill > 0.01 && k > 0) {
                in.fuelledRods = Math.max(1, (int) Math.round(CHANNELS * fill));
                in.fuelKSum = k * (0.5 + 0.5 * fill) * (in.fuelledRods + p.leakageRods);
            }
            in.saltRho = salt.reactivity(p);
            in.xenonReference = Math.min(p.msrSpargedXenonDollars, p.xenonDollars);
            in.xenonStripping = sparging ? SaltLoop.xenonStripping(p) : 0;
            in.saltFilled = salt.filled() && !salt.frozen(p);
            in.saltInlet = salt.inletTemp();
            in.saltOutlet = salt.outletTemp();
            in.saltFlow = salt.flow();
            core.step(in, p);
            // A Salt Feed Port with a hopper of capsules: one every 10 s while the core asks for fissile.
            if (makeup && core.fuelLimited(p) && tick % 200 == 0 && (salt.u233() + p.msrCapsuleFissile) / (salt.salt() / 1000) <= p.msrMaxConcentration) {
                salt.addFissile(p.msrCapsuleFissile, 0, 0);
                capsules++;
            }
            maxOutlet = Math.max(maxOutlet, salt.outletTemp());
            maxPower = Math.max(maxPower, core.power());
            minPower = Math.min(minPower, core.power());
            maxDrain = Math.max(maxDrain, salt.drainTemp());
            everTripped |= core.tripped();
        }

        String state() {
            return String.format(Locale.ROOT, "%s, power %.0f%%, inlet %.0f C, outlet %.0f C, drain %.0f C, flow %.2f, trip %s", salt.phase(),
                    core.power() * 100, salt.inletTemp(), salt.outletTemp(), salt.drainTemp(), salt.flow(), core.tripReason());
        }

        /** Heats, fills and runs up to full power: about half an hour. */
        Plant started() {
            run(30 * MIN);
            return this;
        }
    }

    private MsrPhysicsSelfTest() {}

    static void run(BiConsumer<String, Boolean> check) {
        startUp(check);
        pumpTrip(check);
        fanLoss(check);
        xenon(check);
        longRun(check);
        bypassedPumpTrip(check);
        coldSlug(check);
        shutdownMargin(check);
    }

    private static void startUp(BiConsumer<String, Boolean> check) {
        Plant m = new Plant();
        m.run(3 * MIN);
        boolean heating = m.salt.phase() == SaltLoop.Phase.DRAINED && m.core.power() == 0;
        m.run(27 * MIN);
        double outletAtFlow1 = m.p.msrInlet + (m.salt.outletTemp() - m.salt.inletTemp()) * m.salt.flow();
        check.accept(String.format("MSR: from cold, superheated Salt Heaters melt the salt, the loop fills and the core runs up to full power by itself: %s (stayed drained while heating: %s)",
                m.state(), heating), heating && m.salt.filled() && Math.abs(m.core.power() - 1) < 0.02 && !m.core.tripped());
        check.accept(String.format("MSR: at full power the inlet is held near %.0f C and the outlet near %.0f C at nominal flow (inlet %.0f C, outlet %.0f C at flow %.2f, %.0f C at flow 1)",
                m.p.msrInlet, m.p.msrOutlet, m.salt.inletTemp(), m.salt.outletTemp(), m.salt.flow(), outletAtFlow1),
                Math.abs(m.salt.inletTemp() - m.p.msrInlet) < 15 && Math.abs(outletAtFlow1 - m.p.msrOutlet) < 25);
        Plant kindled = new Plant();
        kindled.run(MIN);
        Params p = kindled.p;
        double saved = p.msrSuperHeaterMaxTemp;
        p.msrSuperHeaterMaxTemp = p.msrHeaterMaxTemp; // as if every burner were only heated
        kindled.run(20 * MIN);
        p.msrSuperHeaterMaxTemp = saved;
        check.accept(String.format("MSR: heated (not superheated) burners only keep the salt warm below its freezing point: drain tanks %.0f C, still %s",
                kindled.salt.drainTemp(), kindled.salt.phase()), kindled.salt.drainTemp() < p.msrFreezeTemp && kindled.salt.phase() == SaltLoop.Phase.DRAINED);
    }

    private static void pumpTrip(BiConsumer<String, Boolean> check) {
        Plant m = new Plant().started();
        m.resetExtremes();
        m.pump = 0;
        m.run(30 * 20);
        check.accept("MSR: losing the Salt Pumps at full power trips the core on low flow, and the salt stays in the loop: " + m.state(),
                m.core.tripReason() == TripReason.LOW_FLOW && m.salt.filled());
        m.run(30 * MIN);
        check.accept(String.format("MSR: ... with no flow the decay heat stays in the loop safely: hottest outlet %.0f C (vessel limit %.0f C)",
                m.maxOutlet, m.p.msrVesselLimit), m.maxOutlet < m.p.msrVesselLimit - 100);
        m.pump = 124;
        m.run(15 * MIN);
        check.accept("MSR: pumps back: it restarts by itself (automatic restart on) and returns to full power: " + m.state(),
                !m.core.tripped() && Math.abs(m.core.power() - 1) < 0.02);
    }

    private static void fanLoss(BiConsumer<String, Boolean> check) {
        Plant m = new Plant().started();
        m.resetExtremes();
        m.fan = false;
        m.run((int) (m.p.msrPlugMeltSeconds * 20) - 40);
        boolean holding = m.salt.filled();
        m.run(MIN);
        check.accept(String.format("MSR: with its fan stopped the Freeze Plug holds for about %.0f s (held at %.0f s: %s), then the salt drains into the tanks and the core trips: %s",
                m.p.msrPlugMeltSeconds, m.p.msrPlugMeltSeconds - 2, holding, m.state()), holding && m.core.tripped()
                && (m.salt.phase() == SaltLoop.Phase.DRAINING || m.salt.phase() == SaltLoop.Phase.DRAINED));
        m.heaters = false; // a station blackout: no heaters either
        m.run(60 * MIN);
        check.accept(String.format("MSR: drained, the decay heat is shed by the Drain Tanks by themselves, even with the heaters off: hottest %.0f C, now %.0f C, salt %s",
                m.maxDrain, m.salt.drainTemp(), m.salt.drainFrozen(m.p) ? "frozen (safe)" : "molten"), m.salt.phase() == SaltLoop.Phase.DRAINED
                && m.maxDrain < m.p.msrVesselLimit - 100 && m.core.power() < 1e-3);
        m.heaters = true;
        m.fan = true;
        m.run(40 * MIN);
        check.accept("MSR: power and fan back: it reheats the tanks, refills the loop, refreezes the plug and returns to full power with no player: " + m.state(),
                m.salt.filled() && m.salt.plug() < 0.01 && Math.abs(m.core.power() - 1) < 0.02);
    }

    private static void xenon(BiConsumer<String, Boolean> check) {
        // Both burnt down to the make-up equilibrium, where the rods hold little excess, as a real burner runs.
        Plant sparged = new Plant().started(), none = new Plant();
        none.sparger = false;
        none.started();
        none.run(3 * HOUR);
        sparged.run(3 * HOUR);
        double withX = sparged.core.xenon() * sparged.p.xenonDollars, withoutX = none.core.xenon() * none.p.xenonDollars;
        sparged.autoRestart = none.autoRestart = false;
        sparged.core.forceTrip(TripReason.MANUAL);
        none.core.forceTrip(TripReason.MANUAL);
        sparged.run(20);
        none.run(20);
        double waitSparged = sparged.core.xenonWait(), waitNone = none.core.xenonWait();
        check.accept(String.format("MSR: with the Sparger running xenon is worth %.2f $ at full power (without it %.2f $); after a trip it has no xenon pit (wait %.0f s, without a Sparger %s)",
                withX, withoutX, waitSparged, Double.isInfinite(waitNone) ? "never" : String.format(Locale.ROOT, "%.0f s", waitNone)),
                Math.abs(withX - sparged.p.msrSpargedXenonDollars) < 0.02 && Math.abs(withoutX - none.p.xenonDollars) < 0.05 && waitSparged == 0 && waitNone > 0);
    }

    private static void longRun(BiConsumer<String, Boolean> check) {
        Plant m = new Plant().started();
        m.resetExtremes();
        m.run(6 * HOUR);
        check.accept(String.format("MSR: six hours at full power fed only enriching capsules on the feed port's signal: never tripped (%s), power %.0f-%.0f%%, %d capsules, fissile %.3f per bucket",
                m.everTripped, m.minPower * 100, m.maxPower * 100, m.capsules, m.salt.concentration(m.p)), !m.everTripped && m.minPower > 0.97 && m.maxPower < 1.03 && m.capsules > 0);
        Plant starved = new Plant().started();
        starved.makeup = false;
        starved.run(4 * HOUR);
        check.accept(String.format("MSR: without make-up a burner runs short of fissile: the core asks for it (%s), power %.0f%%", starved.core.fuelLimited(starved.p),
                starved.core.power() * 100), starved.core.fuelLimited(starved.p) || starved.core.power() < 0.95);
    }

    private static void bypassedPumpTrip(BiConsumer<String, Boolean> check) {
        Plant m = new Plant().started();
        for (ControlRod r : m.rods) r.manualTarget = r.insertion;
        m.overrides.add(OverrideMode.LOW_FLOW);
        m.resetExtremes();
        m.pump = 0;
        m.run(20 * MIN);
        check.accept(String.format("MSR: pump trip with the rods held by hand and Low-flow running on: the salt's feedback stops it; hottest outlet %.0f C, below the vessel limit %.0f C",
                m.maxOutlet, m.p.msrVesselLimit), m.maxOutlet < m.p.msrVesselLimit && m.salt.filled());
        Plant low = new Plant();
        low.target = 0.02;
        low.run(30 * MIN);
        for (ControlRod r : low.rods) r.manualTarget = r.insertion;
        low.overrides.add(OverrideMode.LOW_FLOW);
        double before = low.core.power();
        low.resetExtremes();
        low.pump = 0;
        low.run(60 * 20);
        check.accept(String.format("MSR: ... at low power the delayed neutrons coming back raise the power (%.1f%% to a peak of %.1f%%) until the hotter salt stops it",
                before * 100, low.maxPower * 100), low.maxPower > before * 1.5 && low.maxOutlet < low.p.msrVesselLimit);
    }

    private static void coldSlug(BiConsumer<String, Boolean> check) {
        Plant m = new Plant().started();
        m.resetExtremes();
        m.target = 0.5;
        m.run(5 * MIN);
        m.forced = true;
        m.resetExtremes();
        m.run(2 * MIN);
        check.accept("MSR: a Primary Heat Exchanger forced to full cooling at half power sends cold salt in: the low inlet trip or the regulator catches it: " + m.state(),
                m.maxOutlet < m.p.msrVesselLimit && (m.core.tripReason() == TripReason.LOW_INLET_TEMP || m.core.power() < 0.6));
        Plant b = new Plant().started();
        for (ControlRod r : b.rods) r.manualTarget = r.insertion;
        b.overrides.addAll(List.of(OverrideMode.OVERPOWER, OverrideMode.FAST_START, OverrideMode.LOW_FLOW));
        b.resetExtremes();
        b.forced = true;
        b.run(2 * MIN);
        check.accept(String.format("MSR: ... with the rods held by hand and protection bypassed the cold slug raises the power (peak %.0f%%)", b.maxPower * 100),
                b.maxPower > 1.05);
    }

    private static void shutdownMargin(BiConsumer<String, Boolean> check) {
        Params p = Params.defaults();
        double k = p.msrK(p.msrMaxConcentration, 0, 0) * SaltLoop.leakage(5, p);
        double cold = p.beta * (p.msrSaltCoefficient + p.msrGraphiteCoefficient) * (p.msrFreezeTemp - p.msrReferenceTemp());
        double rho = (k - 1) / k + cold;
        check.accept(String.format("MSR: a 5x5x5 core at the highest concentration, cold, is %.1f $ above critical: two boron carbide rods (%.1f $) cannot hold it, three (%.1f $) can",
                rho / p.beta, 2 * p.boronWorth / p.beta, 3 * p.boronWorth / p.beta), rho - 2 * p.boronWorth > -0.01 && rho - 3 * p.boronWorth < -0.01);
    }
}
