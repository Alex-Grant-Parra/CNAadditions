package com.cnaadditions.reactor.physics;

import java.util.Locale;

/**
 * Reactor types, recognised by the controller from the build: the moderator around the fuel channels and the coolant
 * in the reactor's Coolant Ports. A core without enough moderator stays {@link #UNCLASSIFIED} and keeps Create: New
 * Age's heat path (vents), with no type-specific physics.
 */
public enum ReactorType {
    /** No moderator: the original CNA reactor, cooled by heat vents. */
    UNCLASSIFIED(Coolant.NONE),
    /** Graphite moderated, boiling water cooled: powerful, with a positive void coefficient. */
    RBMK(Coolant.WATER),
    /** Graphite moderated, carbon dioxide cooled: low power density, long fuel life, very stable. */
    MAGNOX(Coolant.CARBON_DIOXIDE),
    /**
     * Heavy water moderated (in Calandria Tanks around horizontal channels), pressurised heavy water cooled: the best
     * neutron economy, so it burns natural uranium and thorium + U-233 bundles. Slightly positive void coefficient.
     */
    CANDU(Coolant.HEAVY_WATER),
    /**
     * Light water under pressure, as moderator and coolant, in a sealed Pressure Vessel: the most heat per channel and the
     * most stable core (losing water loses moderator too), refuelled only when shut down and unpressurised.
     */
    PWR(Coolant.PRESSURISED_WATER),
    /**
     * Graphite fuel pebbles flowing down columns of channels between a Pebble Hopper and a Pebble Outlet, in a graphite
     * reflector, cooled by neon or (better) helium. Gas cannot boil, the fuel's temperature feedback is strong and the
     * graphite sheds decay heat by itself: losing its gas flow only sets its power back. Refuelled continuously.
     */
    PEBBLE_BED(Coolant.NEON),
    /**
     * Fuel dissolved in molten FLiBe salt, pumped round a Core Vessel of Sealed Graphite and through a Primary Heat
     * Exchanger, near atmospheric pressure. No CNA fuel channels: the most heat of any core, no water to flash, no xenon
     * pit while its Sparger runs, and a Freeze Plug that drains the salt into Drain Tanks whenever its fan stops.
     */
    MOLTEN_SALT(Coolant.SALT);

    /**
     * What a type's Coolant Ports carry. Cold coolant goes in; hot coolant (steam, hot CO2, hot heavy water, hot neon or
     * helium) comes out. A pebble bed takes either neon or helium: {@link #coolant} names the one it falls back on.
     */
    public enum Coolant {
        NONE, WATER, CARBON_DIOXIDE, HEAVY_WATER, NEON, HELIUM,
        /** Coolant salt: FLiBe with natural lithium, carrying a molten salt reactor's heat from its Primary Heat Exchanger. */
        SALT,
        /** Water heated under pressure without boiling. It goes in as ordinary water: see {@link #cold}. */
        PRESSURISED_WATER;

        /** The coolant this is when cold: pressurised water goes into the core as plain water. */
        public Coolant cold() {
            return this == PRESSURISED_WATER ? WATER : this;
        }

        public String key() {
            return "cnaadditions.coolant." + name().toLowerCase(Locale.ROOT);
        }

        /** Heat one mB of this coolant carries out of the core. */
        public double heatPerMb(Params p) {
            return switch (this) {
                case WATER -> p.waterHeatPerMb;
                case CARBON_DIOXIDE -> p.co2HeatPerMb;
                case HEAVY_WATER -> p.heavyWaterHeatPerMb;
                case PRESSURISED_WATER -> p.pwrHeatPerMb;
                case NEON -> p.neonHeatPerMb;
                case HELIUM -> p.heliumHeatPerMb;
                case SALT -> p.coolantSaltHeatPerMb;
                case NONE -> 0;
            };
        }

        /** A noble gas: a pebble bed's coolant. */
        public boolean isNobleGas() {
            return this == NEON || this == HELIUM;
        }

        /** Water of either kind: it can flash to steam (explosions) and reacts with hot zirconium (hydrogen). */
        public boolean isWater() {
            return this == WATER || this == HEAVY_WATER || this == PRESSURISED_WATER;
        }
    }

    public final Coolant coolant;

    ReactorType(Coolant coolant) {
        this.coolant = coolant;
    }

    /** Graphite moderated core of the given coolant; UNCLASSIFIED when the coolant names no graphite type. */
    public static ReactorType graphite(Coolant coolant) {
        return switch (coolant) {
            case WATER -> RBMK;
            case CARBON_DIOXIDE -> MAGNOX;
            case NEON, HELIUM -> PEBBLE_BED;
            case HEAVY_WATER, PRESSURISED_WATER, SALT, NONE -> UNCLASSIFIED;
        };
    }

    /**
     * True when coolant in Coolant Ports, not CNA's heat vents, carries the core's heat away. A molten salt reactor has
     * neither: its fuel is its coolant (see {@link #moltenSalt}).
     */
    public boolean coolantCooled() {
        return coolant != Coolant.NONE && this != MOLTEN_SALT;
    }

    public boolean moltenSalt() {
        return this == MOLTEN_SALT;
    }

    /** Heat per fuelled channel at 100% power, relative to CNA's normal rod heat (a pebble bed: cooled by neon). */
    public double heatMultiplier(Params p) {
        return heatMultiplier(p, coolant);
    }

    /** As above, for a core cooled by the given coolant: a pebble bed makes more heat with helium. */
    public double heatMultiplier(Params p, Coolant cooledBy) {
        return switch (this) {
            case RBMK -> p.rbmkHeat;
            case MAGNOX -> p.magnoxHeat;
            case CANDU -> p.canduHeat;
            case PWR -> p.pwrHeat;
            case PEBBLE_BED -> p.pebbleHeat(cooledBy == Coolant.HELIUM);
            case MOLTEN_SALT -> p.msrHeat;
            case UNCLASSIFIED -> 1;
        };
    }

    /** Fuel life relative to the assembly's rated life: a channel burns 1 / this ticks of life per tick at 100%. */
    public double lifeMultiplier(Params p) {
        return switch (this) {
            case RBMK -> p.rbmkLife;
            case MAGNOX -> p.magnoxLife;
            case CANDU -> p.canduLife;
            case PWR -> p.pwrLife;
            case PEBBLE_BED -> p.pebbleLife;
            case MOLTEN_SALT, UNCLASSIFIED -> 1;
        };
    }

    /** Reactivity of a fully voided core, in dollars; zero for coolants that cannot boil. */
    public double voidDollars(Params p) {
        return switch (this) {
            case RBMK -> p.rbmkVoidDollars;
            case CANDU -> p.canduVoidDollars;
            case PWR -> p.pwrVoidDollars;
            default -> 0;
        };
    }

    public String key() {
        return "cnaadditions.reactor_type." + name().toLowerCase(Locale.ROOT);
    }
}
