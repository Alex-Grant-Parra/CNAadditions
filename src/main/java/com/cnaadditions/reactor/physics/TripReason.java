package com.cnaadditions.reactor.physics;

import java.util.Locale;

/** Why the protection system shut the reactor down. */
public enum TripReason {
    NONE, MANUAL, HIGH_POWER, SHORT_PERIOD, HIGH_FUEL_TEMP, LOW_COOLING, LOW_COOLANT, HOT_COOLANT_BACKUP, CORE_CHANGED,
    /** Coolant flow at the ports too low for the power. */
    LOW_FLOW,
    /** Magnox gas outlet too hot, or RBMK steam quality too high (dryout). */
    HIGH_OUTLET_TEMP,
    /** A prompt-critical excursion blew the core apart. */
    EXCURSION,
    /** A heavy-water core's calandria lost moderator: the rods go in, so refilling it cannot restart the core at once. */
    LOW_MODERATOR,
    /** A PWR-style core's loop lost the pressure that keeps its water from boiling. */
    LOW_PRESSURE,
    /** A molten salt core's inlet salt came in too cold: overcooling sends a cold slug into the core. */
    LOW_INLET_TEMP,
    /** A molten salt core's fuel salt is not in the core: drained, filling, frozen in its pipes, or leaked. */
    SALT_DRAINED,
    /** Air got into a hot pebble bed's gas circuit and its graphite is burning. */
    AIR_INGRESS;

    public String key() {
        return "cnaadditions.trip." + name().toLowerCase(Locale.ROOT);
    }
}
