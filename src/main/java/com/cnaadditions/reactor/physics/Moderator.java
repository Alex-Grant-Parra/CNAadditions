package com.cnaadditions.reactor.physics;

/** Heat balance of one Calandria Tank's heavy water, shared by the block and the physics self-test. */
public final class Moderator {
    private Moderator() {}

    /**
     * The tank's temperature after a tick in which it took in the given heat and lost its own small heat leak to the
     * vault around the calandria. Boiling is the caller's business (it loses heavy water).
     */
    public static double warm(double temp, int amountMb, double heat, Params p) {
        if (amountMb <= 0) return p.moderatorColdTemp;
        double mass = amountMb * p.moderatorHeatCapacity;
        temp += heat / mass;
        double above = temp - p.moderatorColdTemp;
        if (above > 0) temp -= Math.min(above, p.moderatorPassiveLoss * above / mass);
        return temp;
    }

    /** Heat one fuel channel puts into its moderator this tick, at the given thermal power (1 = 100%). */
    public static double channelHeat(double thermalPower, Params p) {
        return p.moderatorHeatShare * p.canduCirculation * p.heavyWaterHeatPerMb * Math.max(0, thermalPower);
    }
}
