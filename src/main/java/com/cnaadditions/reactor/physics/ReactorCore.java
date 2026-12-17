package com.cnaadditions.reactor.physics;

import java.util.List;
import net.minecraft.nbt.CompoundTag;

/**
 * The physics of one reactor, independent of Minecraft so it can be tested on its own. Each {@link #step} is one
 * game tick (0.05 s):
 * <ol>
 *   <li>fuel temperature and the cooling check are updated,</li>
 *   <li>the protection system checks every limit (so a reloaded reactor is checked before power resumes),</li>
 *   <li>control rods move: SCRAM, the rods' own redstone, or the power regulator,</li>
 *   <li>point kinetics (one delayed group) is solved exactly over the tick for the new reactivity,</li>
 *   <li>decay heat follows the fission power.</li>
 * </ol>
 * Power is a fraction of nominal: 1.0 is 100%, where each fuelled CNA rod makes CNA's normal heat per tick.
 */
public final class ReactorCore {
    public static final double DT = 0.05;
    private static final double MAX_POWER = 1.0e4;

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
        /** Requested power, fraction of nominal; 0 shuts the reactor down. */
        public double targetPower;
        public boolean scramSignal;
        public boolean autoRestart;
        /** Recognised reactor type: sets the void and coolant behaviour. */
        public ReactorType type = ReactorType.UNCLASSIFIED;
        /**
         * Coolant ports' state, 0 to 1: the smaller of the share of cold coolant held and the share of room left for
         * hot coolant. Only read for coolant-cooled types.
         */
        public double coolantMargin = 1;
        /** True when the coolant margin is set by the hot side: no room left for steam or hot CO2. */
        public boolean hotSideFull;
        /** Share of last tick's wanted heat removal the coolant could not supply (0 = enough coolant, 1 = none). */
        public double coolantShortfall;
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

    public void step(Inputs in, Params p) {
        boolean fuelled = in.fuelledRods > 0;

        fuelTemp += (in.averageRodHeat - fuelTemp) * Math.min(1, DT / p.fuelTempTau);
        updateCooling(in, p);

        // Fuel enters or leaves the core at a finite rate, as with a real fuelling machine. This also stops a
        // refill of dry rods from adding all their reactivity in one tick.
        if (!started) {
            // A new controller sees the fuel already in the rods; the loading rate applies to changes after that.
            loadedRods = in.fuelledRods;
            loadedK = in.fuelKSum;
            started = true;
        }
        loadFuel(in, p);
        double rhoFuel = fuelReactivity(loadedRods, loadedK, p);
        double rhoDoppler = p.dopplerPerHeat * fuelTemp;
        double voidDollars = in.type.voidDollars(p);
        double voidTarget = voidDollars > 0 ? p.voidFraction(thermalPower(), in.coolantShortfall) : 0;
        voidFraction += (voidTarget - voidFraction) * Math.min(1, DT / p.voidTau);
        double rhoVoid = voidDollars * p.beta * voidFraction;

        if (!tripped) {
            TripReason reason = in.scramSignal ? TripReason.MANUAL : checkLimits(in, p);
            if (reason != TripReason.NONE) trip(reason);
        } else {
            updateAutoRestart(in, p);
        }

        moveRods(in, p, rhoFuel + rhoDoppler + rhoVoid);

        reactivity = rhoFuel + rhoDoppler + rhoVoid + rodReactivity(in.rods, p);
        solveKinetics(reactivity, p, fuelled);

        decayFraction = p.decayFraction();
        for (int i = 0; i < decay.length; i++) {
            double target = p.decayFractions[i] * power;
            decay[i] = target + (decay[i] - target) * Math.exp(-DT / p.decayTaus[i]);
        }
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
        double rho = 0;
        for (ControlRod r : rods) rho += r.reactivity(p);
        return rho;
    }

    /**
     * Reactivity of the cold core with every rod fully in. The controller refuses to run a core where this is above
     * {@code -minShutdownMargin}, because then it could never shut it down.
     */
    public static double shutdownReactivity(int fuelledRods, List<ControlRod> rods, Params p) {
        return shutdownReactivity(fuelledRods, p.legacyKFresh, rods, p);
    }

    /** As above, for a core whose most reactive fresh fuel has the given infinite multiplication factor. */
    public static double shutdownReactivity(int fuelledRods, double kFresh, List<ControlRod> rods, Params p) {
        double rho = fuelReactivity(fuelledRods, fuelledRods * kFresh, p);
        for (ControlRod r : rods) rho -= r.worth;
        return rho;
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

    // ---------------------------------------------------------------- control rods

    private void moveRods(Inputs in, Params p, double rhoOther) {
        if (tripped) {
            for (ControlRod r : in.rods) r.insertion = approach(r.insertion, 1, DT / p.stroke(r.type, true));
            fuelLimitedTime = 0;
            return;
        }
        double autoTarget = regulatorInsertion(in, p, rhoOther);
        // Running short of excess reactivity: the automatic rods are nearly out. Real plants refuel on this margin,
        // while the rods can still absorb a fresh assembly's reactivity (fully out, they barely bite at first).
        boolean anyAuto = false;
        double excess = 0;
        for (ControlRod r : in.rods) {
            if (!r.automatic()) continue;
            anyAuto = true;
            excess += r.worth * ControlRod.integralWorth(r.insertion);
        }
        boolean limited = anyAuto && in.targetPower > 0 && in.fuelledRods > 0 && excess < p.refuelExcessDollars * p.beta;
        fuelLimitedTime = limited ? fuelLimitedTime + DT : 0;
        for (ControlRod r : in.rods) {
            double target = r.automatic() ? autoTarget : r.manualTarget;
            r.insertion = approach(r.insertion, target, DT / p.stroke(r.type, false));
        }
    }

    /**
     * Insertion for the automatically driven rods. The regulator asks for the reactivity that gives a power period
     * toward the target (one-group inhour relation), limits how fast reactivity changes, then finds the common
     * insertion of the automatic rods that gives it.
     */
    private double regulatorInsertion(Inputs in, Params p, double rhoOther) {
        double sumWorth = 0, sumTip = 0, meanX = 0, manualRho = 0;
        int autoCount = 0;
        for (ControlRod r : in.rods) {
            if (r.automatic()) {
                autoCount++;
                sumWorth += r.worth;
                if (r.type == RodType.GRAPHITE_TIPPED) sumTip += r.worth * p.graphiteTipFraction;
                meanX += r.insertion;
            } else {
                manualRho += r.reactivity(p);
            }
        }
        if (autoCount == 0) return 1;
        meanX /= autoCount;
        if (in.targetPower <= 0 || in.fuelledRods == 0) return 1;

        double rhoNow = rhoOther + rodReactivity(in.rods, p);
        double error = Math.log(in.targetPower / Math.max(power, 1e-12));
        double wanted = Math.clamp(error / p.regulatorTau, -p.regulatorMaxDownRate, 1 / p.regulatorMinPeriod);
        double rhoNeed = inhour(wanted, p);
        // The inhour relation assumes precursors in equilibrium. After a fast power drop they are not: power then
        // rebounds faster than the reactivity alone suggests. If the measured period gets shorter than the
        // regulator's minimum, take off the reactivity difference between the two periods.
        double fastest = 1 / p.regulatorMinPeriod;
        if (power > 1e-4 && omega > fastest) rhoNeed = Math.min(rhoNeed, rhoNow + inhour(fastest, p) - inhour(omega, p));
        // Adding reactivity makes power jump promptly by about (beta - rho_before)/(beta - rho_after), so the
        // withdrawal rate is limited to keep that prompt rise at half the regulator's allowed rate, plus a floor
        // rate near critical. Inserting rods is never limited beyond drive speed.
        // At source level, deep subcritical, the rods drive out at full speed up to one dollar below critical:
        // prompt jumps there stay far below the range the period trip watches.
        double rateUp = Math.max(p.regulatorRampDollars * p.beta, (p.beta - rhoNow) * 0.5 / p.regulatorMinPeriod);
        double rhoCommand;
        if (rhoNeed <= rhoNow) rhoCommand = rhoNeed;
        // (The 1% band hands over cleanly to the rate limit: burnup lowers reactivity a hair every tick.)
        else if (power < 1e-4 && rhoNow < -1.01 * p.beta) rhoCommand = Math.min(rhoNeed, -p.beta);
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
        return Double.isNaN(bestX) ? closestX : bestX;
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

    /** True when graphite-tipped rods are so far out that a SCRAM would first add reactivity in a dangerous amount. */
    public static boolean ormLow(List<ControlRod> rods, Params p) {
        int count = 0;
        for (ControlRod r : rods) if (r.type == RodType.GRAPHITE_TIPPED) count++;
        return count > 0 && orm(rods) < p.ormMinFraction * count;
    }

    // ---------------------------------------------------------------- protection

    private TripReason checkLimits(Inputs in, Params p) {
        if (power > p.tripPower) return TripReason.HIGH_POWER;
        if (power > 1e-4 && omega > 1 / p.tripPeriod) return TripReason.SHORT_PERIOD;
        if (in.hottestFraction > p.tripFuelTemp) return TripReason.HIGH_FUEL_TEMP;
        if (failedWindows >= p.coolingWindowsToTrip) return TripReason.LOW_COOLING;
        if (in.type.coolantCooled() && in.coolantMargin < p.tripCoolantLevel) return coolantReason(in);
        return TripReason.NONE;
    }

    private static TripReason coolantReason(Inputs in) {
        return in.hotSideFull ? TripReason.HOT_COOLANT_BACKUP : TripReason.LOW_COOLANT;
    }

    private void trip(TripReason reason) {
        tripped = true;
        tripReason = reason;
        restartTimer = 0;
    }

    /** Conditions that must hold before a tripped reactor may be reset; null when safe, else the blocking reason. */
    public TripReason resetBlocker(Inputs in, Params p) {
        if (in.scramSignal) return TripReason.MANUAL;
        if (in.hottestFraction > p.tripFuelTemp * 0.75) return TripReason.HIGH_FUEL_TEMP;
        if (failedWindows > 0) return TripReason.LOW_COOLING;
        // Twice the trip level, so a reset does not trip again at once as the ports drain a little.
        if (in.type.coolantCooled() && in.coolantMargin < Math.min(1, 2 * p.tripCoolantLevel)) return coolantReason(in);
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

    private void updateAutoRestart(Inputs in, Params p) {
        if (!in.autoRestart || resetBlocker(in, p) != null || power > 0.01) {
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
        // The cooling window restarts after a load: stored rod heat may have changed while unloaded.
        windowStartHeat = Double.NaN;
    }
}
