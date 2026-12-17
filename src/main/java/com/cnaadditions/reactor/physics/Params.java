package com.cnaadditions.reactor.physics;

/**
 * Every tunable number of the reactor model. {@link #defaults()} matches the design plan; the server config builds
 * its own copy each tick so changes apply without a restart.
 */
public final class Params {
    // --- Kinetics (one delayed-neutron group). Legacy CNA fuel is thorium-based, so it breeds U-233: small beta.
    /** Delayed neutron fraction of the fuel. */
    public double beta = 0.0026;
    /** Precursor decay constant, 1/s. */
    public double lambda = 0.08;
    /** Prompt neutron generation time, s (graphite-moderated cores are around 1 ms). */
    public double generationTime = 1.0e-3;
    /** Power never falls below this while fuel is present: stands in for the neutron source that real start-ups use. */
    public double sourcePower = 1.0e-5;

    // --- Core reactivity.
    /** Infinite multiplication factor of a fresh legacy fuel assembly. */
    public double legacyKFresh = 1.11;
    /** Infinite multiplication factor of a legacy assembly at the end of its life (falls linearly with burnup). */
    public double legacyKEnd = 1.03;
    /** Life of a legacy assembly in ticks at full power: one full CNA rod (12 Nuclear Fuel). */
    public int legacyLifeTicks = 345_600;
    /** Leakage size: k_eff = sum(kInf) / (N + leakageRods). Small cores leak more neutrons and need more rods. */
    public double leakageRods = 0.5;
    /** Fuel rods per second that can enter or leave the core's reactivity balance. */
    public double fuelLoadRate = 0.2;
    /** Fastest rise of fuel reactivity as assemblies are loaded, in dollars per second (a fuelling machine's pace). */
    public double fuelReactivityRate = 0.1;
    /** The core asks for fresh fuel when the automatic rods hold less excess reactivity than this, in dollars. */
    public double refuelExcessDollars = 0.5;
    /** Seconds the excess reactivity must stay below {@link #refuelExcessDollars} before the core asks for fuel. */
    public double fuelLimitedDelay = 30;
    /**
     * Burnup at which an auto-swap port replaces an assembly before it runs out: a channel that runs dry drops out of
     * the core at once, a swap before then only adds reactivity, which the rods can absorb.
     */
    public double dischargeBurnup = 0.98;
    /** Seconds a refuelling port waits between two assembly swaps, so each swap's reactivity settles first. */
    public double portSwapInterval = 10;
    /** Doppler coefficient per unit of CNA rod heat. Always negative. */
    public double dopplerPerHeat = -4.0e-7;
    /** Smoothing time of the fuel temperature that feeds the Doppler term, s. */
    public double fuelTempTau = 2.0;

    // --- Control rods.
    public double graphiteWorth = 0.03;
    public double boronWorth = 0.045;
    /** Fully inserted rods needed to cover the hottest-case core; below this the controller refuses to take control. */
    public double minShutdownMargin = 0.01;
    /** Strength of the graphite displacer's positive spike, as a fraction of the rod's worth. */
    public double graphiteTipFraction = 0.025;
    /** Share of the stroke over which the graphite tip adds reactivity. */
    public double graphiteTipLength = 0.2;
    /** Full-stroke times in seconds. */
    public double graphiteStroke = 20, graphiteScramStroke = 15, boronStroke = 10, boronScramStroke = 3;
    /** ORM warning when fewer than this share of graphite rods' worth is inserted (RBMK rule). */
    public double ormMinFraction = 0.15;

    // --- Regulator.
    /** Time constant of the power regulator, s. */
    public double regulatorTau = 15;
    /** Shortest period the regulator will raise power with, s. */
    public double regulatorMinPeriod = 25;
    /** Fastest power reduction the regulator asks for, 1/s. */
    public double regulatorMaxDownRate = 0.02;
    /** How fast the regulator may change reactivity, in dollars per second. */
    public double regulatorRampDollars = 0.05;

    // --- Decay heat: three exponential groups, fractions of full power, time constants in s.
    public double[] decayFractions = {0.02, 0.02, 0.025};
    public double[] decayTaus = {5, 200, 3000};

    // --- Protection system.
    public double tripPower = 1.15;
    /** Trip when the period is shorter than this, s. */
    public double tripPeriod = 10;
    /** Trip when the hottest rod passes this share of the meltdown heat. */
    public double tripFuelTemp = 0.6;
    /** Trip when less than this share of the heat made is carried away, over {@link #coolingWindowTicks}. */
    public double tripCooling = 0.5;
    public int coolingWindowTicks = 40;
    /** Cooling windows in a row that must fail before the trip. */
    public int coolingWindowsToTrip = 2;
    /** Seconds all conditions must stay safe before an automatic restart. */
    public double restartDelay = 30;

    public static Params defaults() {
        return new Params();
    }

    /** Infinite multiplication factor of legacy fuel with the given share of its life used. */
    public double legacyK(double burnup) {
        return legacyKFresh - (legacyKFresh - legacyKEnd) * Math.clamp(burnup, 0, 1);
    }

    public double worth(RodType type) {
        return type == RodType.GRAPHITE_TIPPED ? graphiteWorth : boronWorth;
    }

    public double stroke(RodType type, boolean scram) {
        if (type == RodType.GRAPHITE_TIPPED) return scram ? graphiteScramStroke : graphiteStroke;
        return scram ? boronScramStroke : boronStroke;
    }

    public double decayFraction() {
        double total = 0;
        for (double f : decayFractions) total += f;
        return total;
    }
}
