package com.cnaadditions.reactor.physics;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;

/**
 * The physics of one reactor, independent of Minecraft so it can be tested on its own. Each {@link #step} is one
 * game tick (0.05 s):
 * <ol>
 *   <li>fuel temperature, the cooling check and the coolant flow are updated,</li>
 *   <li>the protection system checks every limit (so a reloaded reactor is checked before power resumes),</li>
 *   <li>control rods move: SCRAM, the rods' own redstone, or the power regulator,</li>
 *   <li>point kinetics (one delayed group) is solved exactly over the tick for the new reactivity,</li>
 *   <li>decay heat, iodine-135 and xenon-135 follow the fission power, and a fast excursion is watched for.</li>
 * </ol>
 * A pebble bed is never tripped by its gas flow: the target power follows what the flow can carry away (a setback),
 * and falls fast when the flow does (a runback). Its strong Doppler feedback and the heat its graphite sheds by itself
 * do the rest, so it rides out a loss of its circulators and comes back to power when they restart.
 * Power is a fraction of nominal: 1.0 is 100%, where each fuelled CNA rod makes CNA's normal heat per tick.
 */
public final class ReactorCore {
    public static final double DT = 0.05;
    private static final double MAX_POWER = 1.0e4;
    /** Power below which the short period trip is not armed. */
    private static final double PERIOD_TRIP_POWER = 1.0e-4;
    /**
     * Power below which the regulator drives the rods out at full speed. Kept under {@link #PERIOD_TRIP_POWER}: that
     * fast a withdrawal gives a period of a few seconds, and must have stopped before the power reaches the trip.
     */
    private static final double FAST_WITHDRAW_POWER = PERIOD_TRIP_POWER / 2;
    /** Ticks of power history kept for the steam explosion check (10 s). */
    private static final int HISTORY = 200;

    /** What the controller measured in the world this tick. */
    public static final class Inputs {
        public int fuelledRods;
        /** Sum of the infinite multiplication factors of the fuelled channels' assemblies. */
        public double fuelKSum;
        /** Mean CNA heat of all fuel rods. */
        public double averageRodHeat;
        /** Hottest rod as a share of the meltdown heat. */
        public double hottestFraction;
        /** Sum of the heat of all rods, for the cooling check. */
        public double totalRodHeat;
        /** Heat the controller added to the rods on the previous tick. */
        public double heatAddedLastTick;
        public List<ControlRod> rods = List.of();
        /** Requested power, fraction of nominal; 0 shuts the reactor down. Above 1 only counts with the Overpower override. */
        public double targetPower;
        public boolean scramSignal;
        public boolean autoRestart;
        /** Recognised reactor type: sets the void and coolant behaviour. */
        public ReactorType type = ReactorType.UNCLASSIFIED;
        /** Channels the coolant must cool (those holding an assembly); 0 means the fuelled rods. */
        public int cooledChannels;
        /** Coolant reaching the Coolant Ports this tick, mB. Only read for coolant-cooled types. */
        public double portFlow;
        /**
         * Share of room left in the ports for what leaves the core (hot coolant and return water), 0 to 1. When it runs
         * out, hot coolant is backing up because too little of it is taken away.
         */
        public double outletRoom = 1;
        /** Operator overrides switched on. */
        public Set<OverrideMode> overrides = EnumSet.noneOf(OverrideMode.class);
        /** Soluble boron in the water, dollars held down. */
        public double boron;
        /**
         * Reactivity lost to a moderator below its full level (CANDU Calandria Tanks part drained), zero or negative. It
         * follows the moderator at once, without the fuel loading rate, and is not a fuel shortage: it never asks for fuel.
         */
        public double moderatorRho;
        /** Primary loop pressure, bar. Only read for PWR-style cores. */
        public double pressure;
        /**
         * Molten salt cores: reactivity from the salt and graphite temperatures and the delayed neutrons the flowing salt
         * carries out of the core. It follows them at once, not at the fuel loading rate.
         */
        public double saltRho;
        /** Xenon worth at steady full power now, and the worth the fuel's k is reckoned with, in dollars (NaN: the config's). */
        public double xenonDollars = Double.NaN, xenonReference = Double.NaN;
        /**
         * Xenon taken out of the fuel by other means than decay and burning, relative to its decay rate: a molten salt
         * core's Sparger bubbling it out of the salt. It lowers the steady xenon, and leaves next to nothing to build up
         * after a trip.
         */
        public double xenonStripping;
        /** Molten salt cores: salt in the core and flowing, core inlet and outlet temperatures (C), and pump flow as a share of nominal. */
        public boolean saltFilled = true;
        public double saltInlet, saltOutlet, saltFlow;
    }

    // State, all saved.
    private double power;
    private double precursors;
    private final double[] decay = new double[3];
    private double fuelTemp;
    private double loadedRods;
    private double loadedK;
    private boolean started;
    private double omega;
    private double reactivity;
    private double voidFraction;
    private boolean tripped;
    private TripReason tripReason = TripReason.NONE;
    private double restartTimer;
    private double decayFraction = Params.defaults().decayFraction();
    // Cooling check window.
    private int windowTicks;
    private double windowStartHeat = Double.NaN;
    private double windowHeatAdded;
    private int failedWindows;
    private double lastCoolingRatio = 1;

    private double fuelLimitedTime;
    /** Xenon worth at full power and the worth the fuel's k includes, in units of beta (reactivity). */
    private double xenonWorth = Params.defaults().xenonDollars * Params.defaults().beta, xenonRef = xenonWorth, xenonStrip;
    // Xenon, relative to steady 100% power: iodine as the rate it decays into xenon (steady: iodineShare x power), and
    // xenon (steady: Params#xenonEquilibrium).
    private double iodine;
    private double xenon;
    /** Set when a save from before xenon existed is loaded: start the xenon at its steady level for the saved power. */
    private boolean xenonUnset;
    /** Seconds until xenon lets a tripped core restart; 0 when it does now, infinite when only fresh fuel will. */
    private double xenonWait;
    private int xenonWaitIn;

    // Coolant flow: averaged at the ports, and through the core (which follows with the pumps' coastdown).
    private boolean flowStarted;
    private double flowAverage;
    private double coreFlow;
    private double lowFlowTime;
    private CoolantLoop.State loop = new CoolantLoop.State(0, 0, 0, 0, 0, 0);
    private int cooledChannels;
    /** Graphite tips' strength relative to normal, raised by the xenon flux tilt. */
    private double tipGain = 1;
    private boolean ormInterlocked;
    /** Pebble beds: share of full power the gas flow and the room for hot gas allow, 0 to 1 (1 for other types). */
    private double gasSetback = 1;
    private boolean runback;
    // Fast excursion watch: fission power of the last ticks, and an explosion once one is big enough.
    private final double[] history = new double[HISTORY];
    private int historyAt;
    private boolean excursionArmed;
    private boolean exploded;
    private double explosionEnergy;

    public void step(Inputs in, Params p) {
        boolean fuelled = in.fuelledRods > 0;
        xenonWorth = (Double.isNaN(in.xenonDollars) ? p.xenonDollars : in.xenonDollars) * p.beta;
        xenonRef = Double.isNaN(in.xenonReference) ? xenonWorth : in.xenonReference * p.beta;
        xenonStrip = Math.max(0, in.xenonStripping);
        double target = Math.clamp(in.targetPower, 0, in.overrides.contains(OverrideMode.OVERPOWER) ? p.overpowerLimit : 1);

        fuelTemp += (in.averageRodHeat - fuelTemp) * Math.min(1, DT / p.fuelTempTau);
        updateCooling(in, p);
        updateFlow(in, p);
        updateGasSetback(in, p);
        if (gasSetback < 1) target = Math.min(target, gasSetback);
        runback = target < power - 0.02 && gasSetback < 1;
        if (xenonUnset) {
            setXenonSteady(power, p);
            xenonUnset = false;
        }

        // Fuel enters or leaves the core at a finite rate, as with a real fuelling machine. This also stops a
        // refill of dry rods from adding all their reactivity in one tick.
        if (!started) {
            // A new controller sees the fuel already in the rods; the loading rate applies to changes after that.
            loadedRods = in.fuelledRods;
            loadedK = in.fuelKSum;
            started = true;
        }
        double rodsBefore = loadedRods;
        loadFuel(in, p);
        // Fresh fuel brings no xenon: the core's xenon is shared out over more fuel. Fuel taken out takes its own.
        if (loadedRods > rodsBefore + 1e-12) {
            double share = rodsBefore / loadedRods;
            iodine *= share;
            xenon *= share;
        }
        updateTilt(in, p);
        double rhoModerator = Math.min(0, in.moderatorRho);
        double rhoFuel = fuelReactivity(loadedRods, loadedK, p) + rhoModerator + in.saltRho;
        double rhoDoppler = p.dopplerPerHeat * fuelTemp * (in.type == ReactorType.PEBBLE_BED ? p.pebbleDopplerGain : 1);
        double voidDollars = in.type.voidDollars(p);
        double voidTarget = voidDollars != 0 ? loop.voidFraction() : 0;
        voidFraction += (voidTarget - voidFraction) * Math.min(1, DT / p.voidTau);
        double rhoVoid = voidDollars * p.beta * voidFraction;
        double rhoXenon = xenonReactivity(p);
        // Soluble boron: left out of rhoFree, as dilution can always take it back out.
        double rhoBoron = -in.boron * p.beta;
        // The core with the automatic rods fully out and the hand-set rods where their signals put them, without xenon.
        double rhoFree = rhoFuel + rhoDoppler + rhoVoid + manualRodsReactivity(in.rods, p);

        if (!tripped) {
            TripReason reason = in.scramSignal ? TripReason.MANUAL : checkLimits(in, p);
            if (reason != TripReason.NONE) trip(reason);
        } else {
            updateAutoRestart(in, p, rhoFree, target);
        }
        if (!tripped) xenonWait = 0;

        moveRods(in, p, rhoFuel + rhoDoppler + rhoVoid + rhoXenon + rhoBoron, target);
        updateFuelLimited(in, p, rhoFree - rhoModerator, target);

        reactivity = rhoFuel + rhoDoppler + rhoVoid + rhoXenon + rhoBoron + rodReactivity(in.rods, p, tipGain);
        solveKinetics(reactivity, p, fuelled);
        updateXenon(p);
        watchExcursion(in, p);

        decayFraction = p.decayFraction();
        for (int i = 0; i < decay.length; i++) {
            double t = p.decayFractions[i] * power;
            decay[i] = t + (decay[i] - t) * Math.exp(-DT / p.decayTaus[i]);
        }
    }

    // ---------------------------------------------------------------- coolant flow

    /**
     * The flow at the ports is averaged for the trip; the flow through the core follows it more slowly, as pumps coast
     * down and water keeps moving. The coolant's state (void, outlet temperature) follows from the flow through the core.
     */
    private void updateFlow(Inputs in, Params p) {
        cooledChannels = in.cooledChannels > 0 ? in.cooledChannels : in.fuelledRods;
        if (!in.type.coolantCooled()) {
            flowStarted = false;
            loop = new CoolantLoop.State(0, 0, 0, 0, 0, 0);
            return;
        }
        double flow = Math.max(0, in.portFlow);
        if (!flowStarted) {
            // A new or reloaded controller: start from what the ports deliver now.
            flowAverage = coreFlow = flow;
            flowStarted = true;
        }
        flowAverage += (flow - flowAverage) * Math.min(1, DT / p.flowAverageSeconds);
        coreFlow += (flow - coreFlow) * Math.min(1, DT / p.flowCoastdown);
        double nominal = cooledChannels * CoolantLoop.nominalFlow(in.type, p);
        loop = CoolantLoop.evaluate(in.type, thermalPower(), nominal > 0 ? coreFlow / nominal : 0, in.pressure, p);
    }

    /**
     * A pebble bed's power follows its gas: the flow at the ports (as a share of what full power needs) and the room left
     * for hot gas, which runs out when the Heat Exchangers stop taking it. The Low-flow running override turns this off.
     */
    private void updateGasSetback(Inputs in, Params p) {
        if (in.type != ReactorType.PEBBLE_BED || in.overrides.contains(OverrideMode.LOW_FLOW)) {
            gasSetback = 1;
            return;
        }
        double need = cooledChannels * CoolantLoop.nominalFlow(in.type, p);
        double flowShare = need > 0 ? flowAverage / need : 0;
        double roomShare = Math.clamp((in.outletRoom - p.tripCoolantLevel) / Math.max(1e-6, p.tripCoolantLevel), 0, 1);
        gasSetback = Math.clamp(Math.min(flowShare, roomShare), 0, 1);
    }

    /** Flow the core needs at a thermal power, mB/t. */
    public double requiredFlow(ReactorType type, double thermalPower, Params p) {
        return CoolantLoop.requiredFlow(type, cooledChannels, thermalPower, p);
    }

    // ---------------------------------------------------------------- reactivity

    /**
     * Moves the fuel counted in the core toward what is in the channels: at most {@link Params#fuelLoadRate} rods
     * per second, and fuel reactivity rises by at most {@link Params#fuelReactivityRate} dollars per second, as a
     * fuelling machine inserts an assembly gradually; below one dollar under critical it is not limited. Loading
     * something that absorbs more than it gives (a thorium blanket) is gradual too, at {@link Params#absorberLoadRate},
     * so the rods can make up for it. Burnup and removal follow at once.
     */
    private void loadFuel(Inputs in, Params p) {
        double dN = in.fuelledRods - loadedRods, dK = in.fuelKSum - loadedK;
        if (dN < 0 && dK <= 0) {
            // Fuel taken out (or burnt up) is gone at once: an emptied channel must not go on making fission heat.
            loadedRods = in.fuelledRods;
            loadedK = in.fuelKSum;
            return;
        }
        double f = 1;
        if (Math.abs(dN) > p.fuelLoadRate * DT) f = p.fuelLoadRate * DT / Math.abs(dN);
        double rhoNow = fuelReactivity(loadedRods, loadedK, p);
        double rise = fuelReactivity(loadedRods + f * dN, loadedK + f * dK, p) - rhoNow;
        // Deep subcritical (below one dollar under critical) fuel may enter freely, as at source level.
        double maxRise = p.fuelReactivityRate * p.beta * DT + Math.max(0, -p.beta - rhoNow);
        if (rise > maxRise) f *= maxRise / rise;
        // Ordinary burnup is far slower than this, so it passes unlimited.
        double maxFall = p.absorberLoadRate * p.beta * DT;
        if (rise < -maxFall && rhoNow > -p.beta) f *= maxFall / -rise;
        loadedRods += f * dN;
        loadedK += f * dK;
    }

    /** Reactivity of N fuelled channels whose assemblies' infinite multiplication factors add up to kSum. */
    public static double fuelReactivity(double fuelledRods, double kSum, Params p) {
        if (fuelledRods <= 1e-6 || kSum <= 1e-9) return -0.5;
        double k = kSum / (fuelledRods + p.leakageRods);
        return Math.max((k - 1) / k, -0.5);
    }

    public static double rodReactivity(List<ControlRod> rods, Params p) {
        return rodReactivity(rods, p, 1);
    }

    /** Reactivity of the rods, with a running SCRAM's graphite-tip spike multiplied by tipGain. */
    public static double rodReactivity(List<ControlRod> rods, Params p, double tipGain) {
        double rho = 0;
        for (ControlRod r : rods) rho += ControlRod.reactivity(r.type, r.worth, r.insertion, p, tipGain, r.scramFrom);
        return rho;
    }

    /**
     * Reactivity of the cold core with every rod fully in. The controller refuses to run a core where this is above
     * {@code -minShutdownMargin}, because then it could never shut it down.
     */
    /** The reactivity the automatic rods are holding back from where they are now to fully out, in dollars. */
    public static double heldByRods(List<ControlRod> rods, Params p) {
        double held = 0;
        for (ControlRod r : rods)
            if (r.automatic())
                held += ControlRod.reactivity(r.type, r.worth, 0, p) - ControlRod.reactivity(r.type, r.worth, r.insertion, p);
        return held / p.beta;
    }

    public static double shutdownReactivity(int fuelledRods, List<ControlRod> rods, Params p) {
        return shutdownReactivity(fuelledRods, p.legacyKFresh, rods, p);
    }

    /** As above, for a core whose most reactive fresh fuel has the given infinite multiplication factor. */
    public static double shutdownReactivity(int fuelledRods, double kFresh, List<ControlRod> rods, Params p) {
        double rho = fuelReactivity(fuelledRods, fuelledRods * kFresh, p);
        for (ControlRod r : rods) rho -= r.worth;
        return rho;
    }

    /**
     * Xenon flux tilt, RBMK-style cores only: while xenon is above its steady level at low power (after a power cut),
     * the flux shifts to the bottom of the core, where the graphite tips enter. It follows the xenon over a few seconds.
     */
    private void updateTilt(Inputs in, Params p) {
        double wanted = 1;
        if (in.type == ReactorType.RBMK && p.fluxTiltGain > 0 && p.xenonDollars > 0) {
            double excess = xenon - p.xenonEquilibrium(power);
            double lowPower = Math.clamp((0.5 - power) / 0.3, 0, 1);
            wanted = 1 + p.fluxTiltGain * Math.clamp(excess / p.fluxTiltXenon, 0, 1) * lowPower;
        }
        tipGain += (wanted - tipGain) * Math.min(1, DT / 5);
    }

    // ---------------------------------------------------------------- kinetics

    /**
     * Exact solution of dP/dt = (rho-beta)/L P + lambda C, dC/dt = beta/L P - lambda C over one tick with rho held
     * constant. The system's two eigenvalues are always real and distinct, so e^(Mt) is closed-form and stable even
     * far beyond prompt criticality.
     */
    private void solveKinetics(double rho, Params p, boolean fuelled) {
        double l = p.generationTime, lam = p.lambda, beta = p.beta;
        double a = (rho - beta) / l, b = beta / l;
        double tr = a - lam;
        double disc = Math.sqrt((a + lam) * (a + lam) + 4 * lam * b);
        double r1 = (tr + disc) / 2, r2 = (tr - disc) / 2;
        double e1 = Math.exp(Math.min(r1 * DT, 50)), e2 = Math.exp(Math.max(r2 * DT, -700));
        double mp = a * power + lam * precursors, mc = b * power - lam * precursors;
        double newP = (e1 * (mp - r2 * power) - e2 * (mp - r1 * power)) / disc;
        double newC = (e1 * (mc - r2 * precursors) - e2 * (mc - r1 * precursors)) / disc;
        power = Math.clamp(newP, 0, MAX_POWER);
        precursors = Math.max(newC, 0);
        omega = power > 0 ? (a * power + lam * precursors) / power : 0;
        if (fuelled && power < p.sourcePower) {
            power = p.sourcePower;
            precursors = Math.max(precursors, equilibriumPrecursors(power, p));
            omega = 0; // held by the source: steady
        }
    }

    private static double equilibriumPrecursors(double power, Params p) {
        return p.beta * power / (p.generationTime * p.lambda);
    }

    // ---------------------------------------------------------------- steam explosion

    /**
     * A prompt-critical excursion in a water-cooled core puts more energy into the fuel than the water can carry away:
     * past {@link Params#explosionPower} times nominal, with more than {@link Params#explosionEnergy} full-power seconds
     * within {@link Params#explosionWindow} seconds, the core explodes. The excursion is armed once power passes the
     * limit and lasts until power falls under half of it: a spike that ends before enough energy is out only heats the
     * fuel; a slow cooling failure melts down instead.
     */
    private void watchExcursion(Inputs in, Params p) {
        history[historyAt] = power * DT;
        historyAt = (historyAt + 1) % HISTORY;
        if (exploded || !in.type.coolant.isWater() || p.explosionPower <= 0) return;
        if (power > p.explosionPower) excursionArmed = true;
        else if (power < p.explosionPower / 2) excursionArmed = false;
        if (!excursionArmed) return;
        int window = (int) Math.clamp(Math.round(p.explosionWindow / DT), 1, HISTORY);
        double energy = 0;
        for (int i = 1; i <= window; i++) energy += history[(historyAt - i + HISTORY) % HISTORY];
        if (energy > p.explosionEnergy) {
            exploded = true;
            explosionEnergy = energy;
            if (!tripped) trip(TripReason.EXCURSION);
        }
    }

    /** True once the core has blown apart in a steam explosion. The controller acts on it once. */
    public boolean exploded() {
        return exploded;
    }

    /** Full-power seconds of the excursion that blew the core apart. */
    public double explosionEnergy() {
        return explosionEnergy;
    }

    /** Fission energy of the last given seconds, in full-power seconds. */
    public double recentEnergy(double seconds) {
        int window = (int) Math.clamp(Math.round(seconds / DT), 1, HISTORY);
        double energy = 0;
        for (int i = 1; i <= window; i++) energy += history[(historyAt - i + HISTORY) % HISTORY];
        return energy;
    }

    // ---------------------------------------------------------------- control rods

    private void moveRods(Inputs in, Params p, double rhoOther, double target) {
        ormInterlocked = false;
        if (tripped) {
            for (ControlRod r : in.rods) {
                if (r.scramFrom < 0) r.scramFrom = r.insertion;
                r.insertion = approach(r.insertion, 1, DT / p.stroke(r.type, true));
            }
            return;
        }
        for (ControlRod r : in.rods) r.scramFrom = -1;
        double autoTarget = regulatorInsertion(in, p, rhoOther, target);
        for (ControlRod r : in.rods) {
            double t = r.automatic() ? autoTarget : r.manualTarget;
            r.insertion = approach(r.insertion, t, DT / p.stroke(r.type, false));
        }
    }

    /**
     * Running short of excess reactivity. Real plants refuel while the automatic rods still hold a margin, so they can
     * absorb a fresh assembly's reactivity (fully out, they barely bite at first). The margin is judged with xenon at
     * its steady level for the target power, so a xenon transient (after a trip or a power change) never calls for
     * fuel: it passes by itself. A tripped core waiting to restart asks for fuel only when it could never restart,
     * even with all its xenon gone.
     */
    private void updateFuelLimited(Inputs in, Params p, double rhoFree, double target) {
        boolean anyAuto = false;
        for (ControlRod r : in.rods) anyAuto |= r.automatic();
        boolean limited;
        if (!anyAuto || target <= 0 || in.fuelledRods == 0) limited = false;
        else if (tripped) limited = in.autoRestart && resetBlocker(in, p) == null && rhoFree + xenonFreeBonus() < p.restartExcessDollars * p.beta;
        else limited = rhoFree + xenonRef - xenonWorth * xenonEquilibrium(Math.min(target, 1), p) < p.refuelExcessDollars * p.beta;
        fuelLimitedTime = limited ? fuelLimitedTime + DT : 0;
    }

    /** Reactivity gained when all xenon has decayed, compared with steady full power. */
    private double xenonFreeBonus() {
        return xenonRef;
    }

    /** Xenon worth at steady full power now, in dollars: less in a molten salt core whose Sparger sweeps it out. */
    public double xenonDollars(Params p) {
        return xenonWorth / p.beta;
    }

    private static double manualRodsReactivity(List<ControlRod> rods, Params p) {
        double rho = 0;
        for (ControlRod r : rods) if (!r.automatic()) rho += ControlRod.reactivity(r.type, r.worth, r.manualTarget, p);
        return rho;
    }

    // ---------------------------------------------------------------- xenon

    /** Xenon reactivity: zero at steady 100% power, positive with less xenon, negative with more. */
    public double xenonReactivity(Params p) {
        return xenonRef - xenonWorth * xenon;
    }

    /**
     * One tick of iodine and xenon at the present fission power. Implicit in time, so it stays stable through power
     * excursions far above nominal, where the flux burns xenon very fast.
     */
    private void updateXenon(Params p) {
        double lI = p.iodineLambda(), lX = p.xenonLambda(), r = p.xenonBurnRatio, g = p.iodineShare;
        iodine = (iodine + DT * lI * g * power) / (1 + DT * lI);
        xenon = (xenon + DT * lX * (1 + r) * ((1 - g) * power + iodine)) / (1 + DT * lX * (1 + r * power + xenonStrip));
    }

    /** Steady xenon at the given power, relative to its level at 100% with nothing stripping it out. */
    public double xenonEquilibrium(double power, Params p) {
        double x = Math.max(0, power), r = p.xenonBurnRatio;
        return (1 + r) * x / (1 + r * x + xenonStrip);
    }

    private void setXenonSteady(double power, Params p) {
        iodine = p.iodineShare * Math.max(0, power);
        xenon = p.xenonEquilibrium(power);
    }

    /** Xenon t seconds from now if the core stays shut down. */
    private double xenonShutDown(double t, Params p) {
        double lI = p.iodineLambda(), lX = p.xenonLambda(), lR = lX * (1 + xenonStrip);
        if (Math.abs(lR - lI) < 1e-9 * lI) lR *= 1.001; // the solution needs the two rates apart
        double eI = Math.exp(-lI * t), eX = Math.exp(-lR * t);
        return xenon * eX + (1 + p.xenonBurnRatio) * iodine * lX / (lR - lI) * (eI - eX);
    }

    /**
     * Seconds until a shut-down core can restart through its xenon: from then on, with the automatic rods out, it
     * keeps at least {@link Params#restartExcessDollars} of excess reactivity, through the xenon peak still to come.
     * 0 when it can now; infinite when it never can without fresh fuel.
     */
    public double restartWait(double rhoFree, Params p) {
        double margin = p.restartExcessDollars * p.beta;
        double w = xenonWorth;
        if (w <= 0) return rhoFree + xenonRef >= margin ? 0 : Double.POSITIVE_INFINITY;
        double allowed = (xenonRef + rhoFree - margin) / w; // most xenon the core can restart with
        if (allowed < 0) return Double.POSITIVE_INFINITY;
        // Shut down, xenon rises to one peak and then only falls: find the last time it is above the allowed level.
        double step = 10, horizon = 12 * Math.max(p.iodineHalfLife, p.xenonHalfLife) + 3600;
        double lastAbove = -1;
        for (double t = 0; t <= horizon; t += step) if (xenonShutDown(t, p) > allowed) lastAbove = t;
        if (lastAbove < 0) return 0;
        if (lastAbove + step > horizon) return Double.POSITIVE_INFINITY;
        return lastAbove + step;
    }

    // ---------------------------------------------------------------- control rods

    /**
     * Insertion for the automatically driven rods. The regulator asks for the reactivity that gives a power period
     * toward the target (one-group inhour relation), limits how fast reactivity changes, then finds the common
     * insertion of the automatic rods that gives it. In an RBMK-style core the ORM interlock then keeps the
     * graphite-tipped rods in far enough, unless the Xenon override is on.
     */
    private double regulatorInsertion(Inputs in, Params p, double rhoOther, double target) {
        double sumWorth = 0, sumTip = 0, meanX = 0, manualRho = 0;
        int autoCount = 0;
        for (ControlRod r : in.rods) {
            if (r.automatic()) {
                autoCount++;
                sumWorth += r.worth;
                if (r.type == RodType.GRAPHITE_TIPPED) sumTip += r.worth * p.graphiteTipFraction;
                meanX += r.insertion;
            } else {
                manualRho += ControlRod.reactivity(r.type, r.worth, r.insertion, p);
            }
        }
        if (autoCount == 0) return 1;
        meanX /= autoCount;
        if (target <= 0 || in.fuelledRods == 0) return 1;

        double minPeriod = in.overrides.contains(OverrideMode.FAST_START) ? p.fastStartPeriod : p.regulatorMinPeriod;
        double rhoNow = rhoOther + rodReactivity(in.rods, p, tipGain);
        double error = Math.log(target / Math.max(power, 1e-12));
        // Fast start shortens the regulator's time constant in step with its period.
        double tau = p.regulatorTau * minPeriod / p.regulatorMinPeriod;
        double down = runback ? p.pebbleRunbackRate : p.regulatorMaxDownRate;
        double wanted = Math.clamp(error / (runback ? 1 : tau), -down, 1 / minPeriod);
        double rhoNeed = inhour(wanted, p);
        // The inhour relation assumes precursors in equilibrium. After a fast power drop they are not: power then
        // rebounds faster than the reactivity alone suggests. If the measured period gets shorter than the
        // regulator's minimum, take off the reactivity difference between the two periods. The 5% allowance keeps
        // this out of an ordinary climb at exactly the minimum period, where rounding alone would make it chatter.
        double fastest = 1 / minPeriod;
        if (power > PERIOD_TRIP_POWER && omega > 1.05 * fastest) rhoNeed = Math.min(rhoNeed, rhoNow + inhour(fastest, p) - inhour(omega, p));
        // Adding reactivity makes power jump promptly by about (beta - rho_before)/(beta - rho_after), so the
        // withdrawal rate is limited to keep that prompt rise at half the regulator's allowed rate, plus a floor
        // rate near critical. Inserting rods is never limited beyond drive speed.
        // At source level, deep subcritical, the rods drive out at full speed up to one dollar below critical:
        // prompt jumps there stay far below the range the period trip watches.
        double rateUp = Math.max(p.regulatorRampDollars * p.beta, (p.beta - rhoNow) * 0.5 / minPeriod);
        double rhoCommand;
        if (rhoNeed <= rhoNow) rhoCommand = rhoNeed;
        // A runback only ever drives rods in: if Doppler is already bringing the power down faster, let it.
        else if (runback) rhoCommand = rhoNow;
        // (The 1% band hands over cleanly to the rate limit: burnup lowers reactivity a hair every tick.)
        else if (power < FAST_WITHDRAW_POWER && rhoNow < -1.01 * p.beta) rhoCommand = Math.min(rhoNeed, -p.beta);
        else rhoCommand = Math.min(rhoNeed, rhoNow + rateUp * DT);

        double fixed = rhoOther + manualRho;
        // Solve fixed - W*S(x) + tip(x) = rhoCommand: grid for brackets, then bisection; the root nearest the rods'
        // present insertion wins (the graphite tip makes the curve non-monotonic near x = 0).
        int steps = 200;
        double bestX = Double.NaN, bestErr = Double.MAX_VALUE, closestX = meanX;
        double prevX = 0, prevF = autoResidual(0, fixed, sumWorth, sumTip, rhoCommand, p);
        if (Math.abs(prevF) < bestErr) { bestErr = Math.abs(prevF); closestX = 0; }
        for (int i = 1; i <= steps; i++) {
            double x = (double) i / steps;
            double f = autoResidual(x, fixed, sumWorth, sumTip, rhoCommand, p);
            if (Math.abs(f) < bestErr) { bestErr = Math.abs(f); closestX = x; }
            if (prevF == 0 || (prevF < 0) != (f < 0)) {
                double lo = prevX, hi = x, flo = prevF;
                for (int k = 0; k < 40; k++) {
                    double mid = (lo + hi) / 2, fm = autoResidual(mid, fixed, sumWorth, sumTip, rhoCommand, p);
                    if ((fm < 0) == (flo < 0)) { lo = mid; flo = fm; } else hi = mid;
                }
                double root = (lo + hi) / 2;
                if (Double.isNaN(bestX) || Math.abs(root - meanX) < Math.abs(bestX - meanX)) bestX = root;
            }
            prevX = x;
            prevF = f;
        }
        double x = Double.isNaN(bestX) ? closestX : bestX;
        if (in.type == ReactorType.RBMK && !in.overrides.contains(OverrideMode.XENON)) {
            double floor = ormInterlockInsertion(in.rods, p);
            if (x < floor) {
                x = floor;
                ormInterlocked = true;
            }
        }
        return x;
    }

    /**
     * ORM interlock: the least common insertion of the automatic graphite-tipped rods that keeps the inserted
     * graphite-tipped worth (hand-set rods included) at the ORM limit. 0 when there are none or the limit is met.
     */
    private static double ormInterlockInsertion(List<ControlRod> rods, Params p) {
        double limit = ormLimit(rods, p), manual = 0, autoWorth = 0;
        for (ControlRod r : rods) {
            if (r.type != RodType.GRAPHITE_TIPPED) continue;
            if (r.automatic()) autoWorth += r.worth;
            else manual += r.worth * ControlRod.integralWorth(r.insertion);
        }
        double need = limit - manual;
        if (autoWorth <= 0 || need <= 0) return 0;
        double share = Math.min(1, need / autoWorth), lo = 0, hi = 1;
        for (int k = 0; k < 40; k++) {
            double mid = (lo + hi) / 2;
            if (ControlRod.integralWorth(mid) < share) lo = mid;
            else hi = mid;
        }
        return hi;
    }

    /** Reactivity that holds a steady inverse period omega (one-group inhour equation). */
    private static double inhour(double omega, Params p) {
        return omega * p.generationTime + omega * p.beta / (p.lambda + omega);
    }

    private static double autoResidual(double x, double fixed, double sumWorth, double sumTip, double rhoCommand, Params p) {
        return fixed - sumWorth * ControlRod.integralWorth(x) + sumTip * ControlRod.tipBump(x, p.graphiteTipLength) - rhoCommand;
    }

    private static double approach(double from, double to, double maxStep) {
        return from + Math.clamp(to - from, -maxStep, maxStep);
    }

    /** Operational reactivity margin: inserted graphite-tipped rod worth, in fully-inserted-rod equivalents. */
    public static double orm(List<ControlRod> rods) {
        double inserted = 0, total = 0;
        int count = 0;
        for (ControlRod r : rods) {
            if (r.type != RodType.GRAPHITE_TIPPED) continue;
            inserted += r.worth * ControlRod.integralWorth(r.insertion);
            total += r.worth;
            count++;
        }
        return count == 0 ? Double.NaN : inserted / (total / count);
    }

    /** Inserted graphite-tipped rod worth (reactivity). */
    public static double ormReactivity(List<ControlRod> rods) {
        double inserted = 0;
        for (ControlRod r : rods) if (r.type == RodType.GRAPHITE_TIPPED) inserted += r.worth * ControlRod.integralWorth(r.insertion);
        return inserted;
    }

    /**
     * The ORM limit, as reactivity: what the graphite-tipped rods hold with every one at {@link Params#ormMinInsertion}.
     * core with so few that they could not hold even that.
     */
    public static double ormLimit(List<ControlRod> rods, Params p) {
        double total = 0;
        for (ControlRod r : rods) if (r.type == RodType.GRAPHITE_TIPPED) total += r.worth;
        return total * ControlRod.integralWorth(p.ormMinInsertion);
    }

    /** True when graphite-tipped rods are so far out that a SCRAM would first add reactivity in a dangerous amount. */
    public static boolean ormLow(List<ControlRod> rods, Params p) {
        boolean any = false;
        for (ControlRod r : rods) any |= r.type == RodType.GRAPHITE_TIPPED;
        return any && ormReactivity(rods) < ormLimit(rods, p) * (1 - 1e-6);
    }

    /**
     * The low-ORM warning is given only in RBMK-style cores, where the graphite tips' positive scram combines with the
     * steam void. Elsewhere graphite-tipped rods are just the cheap, slow option.
     */
    public static boolean ormWarning(ReactorType type, boolean ormLow, double power, boolean tripped) {
        return type == ReactorType.RBMK && ormLow && power > 0.01 && !tripped;
    }

    // ---------------------------------------------------------------- protection

    private TripReason checkLimits(Inputs in, Params p) {
        Set<OverrideMode> o = in.overrides;
        if (!o.contains(OverrideMode.OVERPOWER) && power > p.tripPower) return TripReason.HIGH_POWER;
        if (!o.contains(OverrideMode.FAST_START) && power > PERIOD_TRIP_POWER && omega > 1 / p.tripPeriod) return TripReason.SHORT_PERIOD;
        if (in.hottestFraction > p.tripFuelTemp) return TripReason.HIGH_FUEL_TEMP;
        if (in.moderatorRho < -p.tripModeratorDollars * p.beta) return TripReason.LOW_MODERATOR;
        // At power only: an outage takes the pressure off a shut-down core on purpose.
        if (in.type == ReactorType.PWR && power > 1e-3 && in.pressure < p.tripLowPressure) return TripReason.LOW_PRESSURE;
        // The cooling check is for vent-cooled cores; coolant-cooled ones are guarded by their flow.
        if (!in.type.coolantCooled() && failedWindows >= p.coolingWindowsToTrip) return TripReason.LOW_COOLING;
        if (in.type.moltenSalt()) return saltLimits(in, p);
        if (in.type.coolantCooled()) {
            // A pebble bed's flow and hot gas set its power back instead (see updateGasSetback).
            boolean gas = in.type == ReactorType.PEBBLE_BED;
            if (!o.contains(OverrideMode.LOW_FLOW)) {
                double thermal = thermalPower();
                boolean low = !gas && thermal > 0.01 && flowAverage < p.tripLowFlow * requiredFlow(in.type, thermal, p);
                lowFlowTime = low ? lowFlowTime + DT : 0;
                if (lowFlowTime >= p.tripLowFlowSeconds) return TripReason.LOW_FLOW;
                // While a pebble bed's setback is bringing its power down to its gas, the runback is the protection: the
                // gas comes out too hot only for the moments the power takes to follow it. The trip stays as a backstop.
                boolean followingGas = gas && gasSetback < 1;
                if (thermal > 0.01 && !followingGas && outletTooHot(in.type, p)) return TripReason.HIGH_OUTLET_TEMP;
            }
            if (!gas && in.outletRoom < p.tripCoolantLevel) return TripReason.HOT_COOLANT_BACKUP;
        }
        return TripReason.NONE;
    }

    /**
     * A molten salt core: no salt in the core, too little pump flow for its heat, the outlet too hot, or a cold slug
     * coming in. The Low-flow running override takes the flow trip off.
     */
    private TripReason saltLimits(Inputs in, Params p) {
        if (!in.saltFilled) return TripReason.SALT_DRAINED;
        if (!in.overrides.contains(OverrideMode.LOW_FLOW)) {
            double thermal = thermalPower();
            boolean low = thermal > 0.01 && in.saltFlow < p.tripLowFlow * thermal;
            lowFlowTime = low ? lowFlowTime + DT : 0;
            if (lowFlowTime >= p.tripLowFlowSeconds) return TripReason.LOW_FLOW;
        }
        if (in.saltOutlet > p.msrTripOutlet) return TripReason.HIGH_OUTLET_TEMP;
        if (in.saltInlet < p.msrTripInlet) return TripReason.LOW_INLET_TEMP;
        return TripReason.NONE;
    }

    private boolean outletTooHot(ReactorType type, Params p) {
        return switch (type) {
            case MAGNOX -> loop.outletTemp() > p.tripMagnoxOutlet;
            case RBMK -> loop.exitQuality() > p.tripSteamQuality;
            case CANDU, PWR -> loop.exitQuality() > p.tripCanduQuality;
            case PEBBLE_BED -> loop.outletTemp() > p.tripPebbleOutlet;
            case MOLTEN_SALT, UNCLASSIFIED -> false;
        };
    }

    private void trip(TripReason reason) {
        tripped = true;
        tripReason = reason;
        restartTimer = 0;
        xenonWaitIn = 0;
        lowFlowTime = 0;
    }

    /** Conditions that must hold before a tripped reactor may be reset; null when safe, else the blocking reason. */
    public TripReason resetBlocker(Inputs in, Params p) {
        if (exploded) return TripReason.EXCURSION;
        if (in.scramSignal) return TripReason.MANUAL;
        if (in.hottestFraction > p.tripFuelTemp * 0.75) return TripReason.HIGH_FUEL_TEMP;
        if (!in.type.coolantCooled() && failedWindows > 0) return TripReason.LOW_COOLING;
        // Half the trip level, so a reset waits until the calandria is all but full again.
        if (in.moderatorRho < -0.5 * p.tripModeratorDollars * p.beta) return TripReason.LOW_MODERATOR;
        if (in.type == ReactorType.PWR && in.pressure < p.startPressure) return TripReason.LOW_PRESSURE;
        if (in.type.moltenSalt()) {
            if (!in.saltFilled) return TripReason.SALT_DRAINED;
            if (in.saltInlet < p.msrTripInlet + 10) return TripReason.LOW_INLET_TEMP;
            if (in.saltOutlet > p.msrTripOutlet - 20) return TripReason.HIGH_OUTLET_TEMP;
            double power = Math.max(Math.min(in.targetPower, 1), thermalPower());
            if (!in.overrides.contains(OverrideMode.LOW_FLOW) && in.saltFlow < p.tripLowFlow / 0.75 * power) return TripReason.LOW_FLOW;
        }
        if (in.type.coolantCooled() && in.type != ReactorType.PEBBLE_BED) {
            if (!in.overrides.contains(OverrideMode.LOW_FLOW)) {
                // Enough flow for the target power, with a margin, so a restart does not trip again on low flow.
                double power = Math.max(Math.min(in.targetPower, 1), thermalPower());
                if (flowAverage < p.tripLowFlow / 0.75 * requiredFlow(in.type, power, p)) return TripReason.LOW_FLOW;
            }
            // Twice the trip level, so a reset does not trip again at once as the ports fill a little.
            if (in.outletRoom < Math.min(1, 2 * p.tripCoolantLevel)) return TripReason.HOT_COOLANT_BACKUP;
        }
        return null;
    }

    /** Operator reset. Returns null on success, else what still blocks it. */
    public TripReason reset(Inputs in, Params p) {
        if (!tripped) return null;
        TripReason blocker = resetBlocker(in, p);
        if (blocker == null) {
            tripped = false;
            tripReason = TripReason.NONE;
        }
        return blocker;
    }

    private void updateAutoRestart(Inputs in, Params p, double rhoFree, double target) {
        // Xenon only changes over minutes: once a second is plenty.
        if (--xenonWaitIn <= 0) {
            xenonWaitIn = 20;
            xenonWait = restartWait(rhoFree, p);
        }
        // The Xenon override restarts without waiting for the xenon: the regulator pulls the rods out as far as it takes.
        boolean xenonHolds = xenonWait > 0 && !in.overrides.contains(OverrideMode.XENON);
        if (!in.autoRestart || target <= 0 || resetBlocker(in, p) != null || power > 0.01 || xenonHolds) {
            restartTimer = 0;
            return;
        }
        restartTimer += DT;
        if (restartTimer >= p.restartDelay) {
            tripped = false;
            tripReason = TripReason.NONE;
            restartTimer = 0;
        }
    }

    // Heat carried away = heat added - rise in stored rod heat, over a window long enough to include vent pulls.
    private void updateCooling(Inputs in, Params p) {
        if (Double.isNaN(windowStartHeat)) {
            windowStartHeat = in.totalRodHeat;
            windowHeatAdded = 0;
            windowTicks = 0;
            return;
        }
        windowHeatAdded += in.heatAddedLastTick;
        if (++windowTicks < p.coolingWindowTicks) return;
        double removed = windowHeatAdded - (in.totalRodHeat - windowStartHeat);
        boolean significant = thermalPower() > 0.2 && windowHeatAdded > 0;
        lastCoolingRatio = windowHeatAdded > 0 ? removed / windowHeatAdded : 1;
        if (significant && lastCoolingRatio < p.tripCooling) failedWindows++;
        else failedWindows = 0;
        windowStartHeat = in.totalRodHeat;
        windowHeatAdded = 0;
        windowTicks = 0;
    }

    // ---------------------------------------------------------------- results

    /** Fission power, fraction of nominal. */
    public double power() {
        return power;
    }

    /** Fission power plus decay heat: what actually heats the rods. */
    public double thermalPower() {
        double total = power * (1 - decayFraction);
        for (double d : decay) total += d;
        return total;
    }

    public double decayHeat() {
        double total = 0;
        for (double d : decay) total += d;
        return total;
    }

    /** Inverse period, 1/s. Positive when power rises. */
    public double omega() {
        return omega;
    }

    /** Period in seconds; infinite when steady. */
    public double period() {
        return Math.abs(omega) < 1e-6 ? Double.POSITIVE_INFINITY : 1 / omega;
    }

    public double reactivity() {
        return reactivity;
    }

    /** Fuel rods counted into the core's reactivity; follows the fuelled rods at {@link Params#fuelLoadRate}. */
    public double loadedRods() {
        return loadedRods;
    }

    /** Mean infinite multiplication factor of the fuel counted into the core. */
    public double meanK() {
        return loadedRods > 1e-6 ? loadedK / loadedRods : 0;
    }

    /**
     * True when the automatic rods have held less than {@link Params#refuelExcessDollars} of excess reactivity for
     * {@link Params#fuelLimitedDelay} seconds: the core needs a burnt assembly replaced to keep holding its power.
     */
    public boolean fuelLimited(Params p) {
        return fuelLimitedTime >= p.fuelLimitedDelay;
    }

    public double fuelTemp() {
        return fuelTemp;
    }

    public boolean tripped() {
        return tripped;
    }

    public TripReason tripReason() {
        return tripReason;
    }

    public double restartTimer() {
        return restartTimer;
    }

    public double coolingRatio() {
        return lastCoolingRatio;
    }

    /** Steam void fraction of the core, 0 to 1 (always 0 for coolants that cannot boil). */
    public double voidFraction() {
        return voidFraction;
    }

    /** Flow at the ports averaged over {@link Params#flowAverageSeconds}, mB/t. */
    public double flowAverage() {
        return flowAverage;
    }

    /** Flow through the core, mB/t: follows the ports' flow with the pumps' coastdown. */
    public double coreFlow() {
        return coreFlow;
    }

    /** The coolant's state on the last step (void, steam quality, outlet temperature, fuel heat targets). */
    public CoolantLoop.State coolant() {
        return loop;
    }

    /** Pebble beds: share of full power the gas flow and the room for hot gas allow (1 when they do not limit it). */
    public double gasSetback() {
        return gasSetback;
    }

    /** True while a pebble bed's power is following its falling gas flow down fast. */
    public boolean runningBack() {
        return runback;
    }

    /** Graphite tips' positive scram relative to normal: above 1 while the xenon flux tilt is on. */
    public double tipGain() {
        return tipGain;
    }

    /** True when the ORM interlock held the regulator's graphite-tipped rods in on the last step. */
    public boolean ormInterlocked() {
        return ormInterlocked;
    }

    /** Xenon relative to its steady level at 100% power. */
    public double xenon() {
        return xenon;
    }

    /** Iodine, as the rate it becomes xenon, relative to steady 100% power. */
    public double iodine() {
        return iodine;
    }

    /** True while xenon is building up rather than burning or decaying away. */
    public boolean xenonRising(Params p) {
        return (1 + p.xenonBurnRatio) * ((1 - p.iodineShare) * power + iodine) > xenon * (1 + p.xenonBurnRatio * power + xenonStrip);
    }

    /**
     * While tripped: seconds until xenon lets the core restart (0 when it already does, infinite when only fresh fuel
     * will). Not tripped: 0.
     */
    public double xenonWait() {
        return xenonWait;
    }

    /** Starts the core at a given power with everything in equilibrium (tests, and taking over a running core). */
    public void setSteadyState(double power, int fuelledRods, double kSum, Params p) {
        this.loadedRods = fuelledRods;
        this.loadedK = kSum;
        this.started = true;
        this.power = power;
        this.precursors = equilibriumPrecursors(power, p);
        for (int i = 0; i < decay.length; i++) decay[i] = p.decayFractions[i] * power;
        this.decayFraction = p.decayFraction();
        this.omega = 0;
        setXenonSteady(power, p);
        xenonUnset = false;
    }

    /** Sets iodine and xenon directly, relative to steady 100% power (tests). */
    public void setXenon(double iodine, double xenon) {
        this.iodine = iodine;
        this.xenon = xenon;
        xenonUnset = false;
    }

    public void forceTrip(TripReason reason) {
        if (!tripped) trip(reason);
    }

    // ---------------------------------------------------------------- saving

    public void save(CompoundTag tag) {
        tag.putDouble("Power", power);
        tag.putDouble("Precursors", precursors);
        for (int i = 0; i < decay.length; i++) tag.putDouble("Decay" + i, decay[i]);
        tag.putDouble("FuelTemp", fuelTemp);
        tag.putDouble("LoadedRods", loadedRods);
        tag.putDouble("LoadedK", loadedK);
        tag.putDouble("FuelLimited", fuelLimitedTime);
        tag.putBoolean("Started", started);
        tag.putDouble("Omega", omega);
        tag.putDouble("Reactivity", reactivity);
        tag.putDouble("Void", voidFraction);
        tag.putBoolean("Tripped", tripped);
        tag.putString("TripReason", tripReason.name());
        tag.putDouble("RestartTimer", restartTimer);
        tag.putInt("FailedWindows", failedWindows);
        tag.putDouble("Iodine", iodine);
        tag.putDouble("Xenon", xenon);
        tag.putDouble("XenonWait", xenonWait);
        if (flowStarted) {
            tag.putDouble("FlowAverage", flowAverage);
            tag.putDouble("CoreFlow", coreFlow);
        }
        tag.putDouble("TipGain", tipGain);
        tag.putBoolean("Exploded", exploded);
        tag.putDouble("ExplosionEnergy", explosionEnergy);
    }

    public void load(CompoundTag tag) {
        power = tag.getDouble("Power");
        precursors = tag.getDouble("Precursors");
        for (int i = 0; i < decay.length; i++) decay[i] = tag.getDouble("Decay" + i);
        fuelTemp = tag.getDouble("FuelTemp");
        loadedRods = tag.getDouble("LoadedRods");
        loadedK = tag.getDouble("LoadedK");
        fuelLimitedTime = tag.getDouble("FuelLimited");
        // A core saved before fuel assemblies existed has no fuel k: take the channels as they are on the next step.
        started = tag.getBoolean("Started") && tag.contains("LoadedK");
        omega = tag.getDouble("Omega");
        reactivity = tag.getDouble("Reactivity");
        voidFraction = tag.getDouble("Void");
        tripped = tag.getBoolean("Tripped");
        try {
            tripReason = TripReason.valueOf(tag.getString("TripReason"));
        } catch (IllegalArgumentException e) {
            tripReason = tripped ? TripReason.MANUAL : TripReason.NONE;
        }
        restartTimer = tag.getDouble("RestartTimer");
        failedWindows = tag.getInt("FailedWindows");
        iodine = tag.getDouble("Iodine");
        xenon = tag.getDouble("Xenon");
        xenonWait = tag.getDouble("XenonWait");
        xenonWaitIn = 0;
        // Saved before xenon existed: start it at its steady level for the saved power, so a running reactor does not
        // suddenly find itself without its xenon (several dollars of reactivity).
        xenonUnset = !tag.contains("Xenon");
        // Saved before flow was measured: the first measurement sets it.
        flowStarted = tag.contains("CoreFlow");
        flowAverage = tag.getDouble("FlowAverage");
        coreFlow = tag.getDouble("CoreFlow");
        tipGain = tag.contains("TipGain") ? tag.getDouble("TipGain") : 1;
        exploded = tag.getBoolean("Exploded");
        explosionEnergy = tag.getDouble("ExplosionEnergy");
        // The cooling window restarts after a load: stored rod heat may have changed while unloaded.
        windowStartHeat = Double.NaN;
    }
}
