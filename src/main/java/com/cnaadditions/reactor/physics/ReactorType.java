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
    MAGNOX(Coolant.CARBON_DIOXIDE);

    /** What a type's Coolant Ports carry. Cold coolant goes in; hot coolant (steam, hot CO2) comes out. */
    public enum Coolant {
        NONE, WATER, CARBON_DIOXIDE;

        public String key() {
            return "cnaadditions.coolant." + name().toLowerCase(Locale.ROOT);
        }

        /** Heat one mB of this coolant carries out of the core. */
        public double heatPerMb(Params p) {
            return switch (this) {
                case WATER -> p.waterHeatPerMb;
                case CARBON_DIOXIDE -> p.co2HeatPerMb;
                case NONE -> 0;
            };
        }
    }

    public final Coolant coolant;

    ReactorType(Coolant coolant) {
        this.coolant = coolant;
    }

    /** Graphite moderated core of the given coolant; UNCLASSIFIED when the coolant names no type. */
    public static ReactorType graphite(Coolant coolant) {
        return switch (coolant) {
            case WATER -> RBMK;
            case CARBON_DIOXIDE -> MAGNOX;
            case NONE -> UNCLASSIFIED;
        };
    }

    /** True when the coolant, not CNA's heat vents, carries the core's heat away. */
    public boolean coolantCooled() {
        return coolant != Coolant.NONE;
    }

    /** Heat per fuelled channel at 100% power, relative to CNA's normal rod heat. */
    public double heatMultiplier(Params p) {
        return switch (this) {
            case RBMK -> p.rbmkHeat;
            case MAGNOX -> p.magnoxHeat;
            case UNCLASSIFIED -> 1;
        };
    }

    /** Fuel life relative to the assembly's rated life: a channel burns 1 / this ticks of life per tick at 100%. */
    public double lifeMultiplier(Params p) {
        return switch (this) {
            case RBMK -> p.rbmkLife;
            case MAGNOX -> p.magnoxLife;
            case UNCLASSIFIED -> 1;
        };
    }

    /** Reactivity of a fully voided core, in dollars; zero for coolants that cannot boil. */
    public double voidDollars(Params p) {
        return this == RBMK ? p.rbmkVoidDollars : 0;
    }

    public String key() {
        return "cnaadditions.reactor_type." + name().toLowerCase(Locale.ROOT);
    }
}
