package com.cnaadditions.radiation;

/**
 * Radiation settings, read from the server config. Dose rates are in mSv per second at one block from the source with
 * nothing in between; doses are in mSv. Defaults match the design plan.
 */
public final class RadiationParams {
    /** False: radiation works as in Create: New Age (working rods and corium poison anyone in sight without a leather suit). */
    public boolean enabled = true;
    /** Multiplier on every source. */
    public double strength = 1.0;
    /** A fuel channel at 100% power (one CNA rod's heat), and an uncontrolled lit CNA rod. */
    public double rodStrength = 200;
    /** A freshly discharged, fully burnt fuel assembly; it fades in proportion as the assembly cools. */
    public double hotFuelStrength = 100;
    /** Half-life of the dose a body carries, in minutes: how fast it recovers once away from radiation. */
    public double doseHalfLifeMinutes = 15;
    public double mildDose = 1000, sickDose = 2000, severeDose = 4000, lethalDose = 6000;
    /** Share of the dose a full lead-lined hazmat suit stops. */
    public double suitProtection = 0.9;
    /** False: only players take a dose. */
    public boolean affectsMobs = true;

    public static RadiationParams defaults() {
        return new RadiationParams();
    }

    /** Sickness stage for a dose: 0 healthy, 1 mild, 2 sick, 3 severe, 4 lethal. */
    public int stage(double dose) {
        if (dose >= lethalDose) return 4;
        if (dose >= severeDose) return 3;
        if (dose >= sickDose) return 2;
        if (dose >= mildDose) return 1;
        return 0;
    }

    /** Factor a dose falls by in the given seconds away from radiation. */
    public double decay(double seconds) {
        return Math.pow(0.5, seconds / (doseHalfLifeMinutes * 60));
    }
}
