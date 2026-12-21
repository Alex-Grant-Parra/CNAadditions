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
    LEU_2,
    /**
     * Low-enriched uranium, 4.5% U-235: the PWR's fuel. Light water is a poor moderator for anything weaker, and the extra
     * U-235 makes it last far longer. It runs in graphite cores too, at a price in control rods.
     */
    LEU_45,
    /**
     * Thorium driven by recovered U-233. Th-232 becomes U-233 about as fast as U-233 is burnt, so its reactivity hardly
     * falls over a long life. Graphite loses few neutrons, so it runs in both graphite cores, best with CO2.
     */
    THORIUM_U233,
    /**
     * Thorium with no fissile driver. It absorbs neutrons that would keep the reaction going (a cost in reactivity) and
     * makes little heat, but the thorium becomes U-233, which is recovered by reprocessing. As U-233 builds up it
     * costs the core less. It cannot run a core by itself.
     */
    THORIUM_BLANKET,
    /**
     * CANDU bundle of natural uranium. Short bundles sit end to end in a horizontal pressure tube and are pushed through
     * it on power. Heavy water loses so few neutrons that natural uranium burns further than in a Magnox core.
     */
    CANDU_NATURAL,
    /** CANDU bundle of thorium driven by U-233: the thorium workhorse, its reactivity held up by breeding. */
    CANDU_THORIUM,
    /** CANDU bundle of thorium with no driver: breeds U-233 like a blanket assembly. */
    CANDU_BLANKET,
    /**
     * Fuel pebbles of LEU 12%: graphite spheres holding thousands of coated fuel particles, each its own tiny pressure
     * vessel. They carry most of their moderator with them, so they need the enrichment; real pebble beds use 8-17%.
     * They fit only the columns of a pebble bed, fed by a Pebble Hopper. Their reactivity falls far over their life, but
     * pebbles of every burnup are mixed in the core.
     */
    PEBBLE_LEU,
    /** Fuel pebbles of thorium driven by U-233, as Germany's THTR-300 burnt: breeding holds up their reactivity. */
    PEBBLE_THORIUM;

    /** Life of a fresh assembly in ticks at 100% power, before the reactor type's life multiplier. */
    public int lifeTicks(Params p) {
        return switch (this) {
            case LEGACY -> p.legacyLifeTicks;
            case NATURAL_URANIUM -> p.naturalLifeTicks;
            case LEU_2 -> p.leu2LifeTicks;
            case LEU_45 -> p.leu45LifeTicks;
            case THORIUM_U233 -> p.thoriumLifeTicks;
            case THORIUM_BLANKET -> p.blanketLifeTicks;
            case CANDU_NATURAL -> p.canduNaturalLifeTicks;
            case CANDU_THORIUM -> p.canduThoriumLifeTicks;
            case CANDU_BLANKET -> p.canduBlanketLifeTicks;
            case PEBBLE_LEU -> p.pebbleLeuLifeTicks;
            case PEBBLE_THORIUM -> p.pebbleThoriumLifeTicks;
        };
    }

    /** Infinite multiplication factor of this fuel in a core of the given type, with the given share of its life used. */
    public double k(Params p, ReactorType type, double burnup) {
        return switch (this) {
            case LEGACY -> p.legacyK(burnup);
            case NATURAL_URANIUM -> p.naturalK(burnup) * switch (type) {
                case MAGNOX, CANDU -> 1.0;
                case RBMK, PWR -> p.naturalLightWaterFactor;
                case PEBBLE_BED, MOLTEN_SALT, UNCLASSIFIED -> p.naturalUnmoderatedFactor;
            };
            case LEU_2 -> p.leu2K(burnup) * switch (type) {
                case RBMK -> 1.0;
                case MAGNOX, CANDU -> p.leu2MagnoxFactor;
                case PWR -> p.leu2PwrFactor;
                case PEBBLE_BED, MOLTEN_SALT, UNCLASSIFIED -> p.leu2UnmoderatedFactor;
            };
            case LEU_45 -> p.leu45K(burnup) * switch (type) {
                case PWR -> 1.0;
                case RBMK, MAGNOX, CANDU, PEBBLE_BED -> p.leu45GraphiteFactor;
                case MOLTEN_SALT, UNCLASSIFIED -> p.leu45UnmoderatedFactor;
            };
            case THORIUM_U233 -> p.thoriumK(burnup) * switch (type) {
                case MAGNOX, CANDU -> 1.0;
                case RBMK, PWR -> p.thoriumLightWaterFactor;
                case PEBBLE_BED -> 1.0;
                case MOLTEN_SALT, UNCLASSIFIED -> p.thoriumUnmoderatedFactor;
            };
            case THORIUM_BLANKET, CANDU_BLANKET -> p.blanketK(burnup);
            case CANDU_NATURAL -> p.canduNaturalK(burnup) * (type == ReactorType.CANDU ? 1 : p.bundleOutOfPlaceFactor);
            case CANDU_THORIUM -> p.canduThoriumK(burnup) * (type == ReactorType.CANDU ? 1 : p.bundleOutOfPlaceFactor);
            // Pebbles anywhere else (a channel of another core) lack the pebble bed's graphite and helium-cooled design.
            case PEBBLE_LEU -> p.pebbleLeuK(burnup) * (type == ReactorType.PEBBLE_BED ? 1 : p.bundleOutOfPlaceFactor);
            case PEBBLE_THORIUM -> p.pebbleThoriumK(burnup) * (type == ReactorType.PEBBLE_BED ? 1 : p.bundleOutOfPlaceFactor);
        };
    }

    /** Heat this fuel makes in the same flux, relative to ordinary fuel. */
    public double heatShare(Params p) {
        return drivesCore() ? 1 : p.blanketHeatShare;
    }

    /** True for fuel that keeps a core going; false for a blanket, which only absorbs and breeds. */
    public boolean drivesCore() {
        return this != THORIUM_BLANKET && this != CANDU_BLANKET;
    }

    /**
     * True for a CANDU bundle. Bundles fit only the pressure tubes of a heavy-water core (channels touching a Calandria
     * Tank), and assemblies only other channels.
     */
    public boolean bundle() {
        return this == CANDU_NATURAL || this == CANDU_THORIUM || this == CANDU_BLANKET;
    }

    /** True for fuel pebbles: they go into a pebble bed's columns through a Pebble Hopper, never through a refuelling port. */
    public boolean pebble() {
        return this == PEBBLE_LEU || this == PEBBLE_THORIUM;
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
