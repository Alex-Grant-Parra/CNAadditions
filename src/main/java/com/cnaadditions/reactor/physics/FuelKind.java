package com.cnaadditions.reactor.physics;

/**
 * What a fuel assembly is made of, which sets its life and how it multiplies neutrons in each type of core.
 */
public enum FuelKind {
    /**
     * Create: New Age's thorium Nuclear Fuel. CNA's rods always fissioned it with no moderator, so it keeps working in
     * every core and in rods with no controller.
     */
    LEGACY,
    /**
     * Uranium dioxide at natural assay (0.71% U-235). Fast neutrons barely fission it, so it needs a moderator; light
     * water absorbs too many neutrons for it to go critical. It runs only in a graphite core with a coolant that
     * absorbs few neutrons (CO2: Magnox), as real natural-uranium reactors did.
     */
    NATURAL_URANIUM;

    /** Life of a fresh assembly in ticks at 100% power, before the reactor type's life multiplier. */
    public int lifeTicks(Params p) {
        return switch (this) {
            case LEGACY -> p.legacyLifeTicks;
            case NATURAL_URANIUM -> p.naturalLifeTicks;
        };
    }

    /** Infinite multiplication factor of this fuel in a core of the given type, with the given share of its life used. */
    public double k(Params p, ReactorType type, double burnup) {
        return switch (this) {
            case LEGACY -> p.legacyK(burnup);
            case NATURAL_URANIUM -> p.naturalK(burnup) * switch (type) {
                case MAGNOX -> 1.0;
                case RBMK -> p.naturalLightWaterFactor;
                case UNCLASSIFIED -> p.naturalUnmoderatedFactor;
            };
        };
    }

    /** True when the fuel fissions in a CNA reactor rod with no Reactor Controller, as CNA's own fuel does. */
    public boolean runsWithoutController() {
        return this == LEGACY;
    }
}
