package com.cnaadditions.reactor.physics;

import java.util.Locale;

/** Why the protection system shut the reactor down. */
public enum TripReason {
    NONE, MANUAL, HIGH_POWER, SHORT_PERIOD, HIGH_FUEL_TEMP, LOW_COOLING, LOW_COOLANT, HOT_COOLANT_BACKUP, CORE_CHANGED;

    public String key() {
        return "cnaadditions.trip." + name().toLowerCase(Locale.ROOT);
    }
}
