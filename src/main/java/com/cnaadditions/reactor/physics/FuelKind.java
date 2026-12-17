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
    NATURAL_URANIUM,
    /**
     * Low-enriched uranium, 2% U-235: the RBMK's fuel. Enough U-235 to go critical with light water in a graphite
     * core; CO2 absorbs even less, so it runs hotter still in a Magnox core. Fast neutrons still cannot sustain it, so
     * it needs a moderator. More U-235 to burn makes it last longer than natural uranium.
     */
    LEU_2;

    /** Life of a fresh assembly in ticks at 100% power, before the reactor type's life multiplier. */
    public int lifeTicks(Params p) {
        return switch (this) {
            case LEGACY -> p.legacyLifeTicks;
            case NATURAL_URANIUM -> p.naturalLifeTicks;
            case LEU_2 -> p.leu2LifeTicks;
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
            case LEU_2 -> p.leu2K(burnup) * switch (type) {
                case RBMK -> 1.0;
                case MAGNOX -> p.leu2MagnoxFactor;
                case UNCLASSIFIED -> p.leu2UnmoderatedFactor;
            };
        };
    }

    /** The largest multiplication factor this fuel can have in a core of the given type: fresh. */
    public double kFresh(Params p, ReactorType type) {
        return k(p, type, 0);
    }

    /** True when the fuel fissions in a CNA reactor rod with no Reactor Controller, as CNA's own fuel does. */
    public boolean runsWithoutController() {
        return this == LEGACY;
    }
}
