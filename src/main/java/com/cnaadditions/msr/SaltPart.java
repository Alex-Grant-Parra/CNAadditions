package com.cnaadditions.msr;

import java.util.Locale;

/**
 * A block of a molten salt reactor plant. The reactor's flood fill takes in every one of them, and the controller sorts
 * them by kind: the Core Vessel, its salt loop, the drain system and what serves them.
 */
public interface SaltPart {
    enum Kind {
        VESSEL_WALL, SEALED_GRAPHITE, SALT_PORT, ROD_THIMBLE,
        SALT_PIPE, SALT_PUMP, PRIMARY_EXCHANGER, FREEZE_PLUG, SPARGER, FEED_PORT,
        DRAIN_TANK, SALT_HEATER, OFF_GAS_TANK, PROCESSOR, DECAY_TANK;

        /** Part of the Core Vessel's shell. */
        public boolean shell() {
            return this == VESSEL_WALL || this == SALT_PORT || this == ROD_THIMBLE;
        }

        /** Part of the loop the fuel salt flows round outside the vessel. */
        public boolean loop() {
            return this == SALT_PIPE || this == SALT_PUMP || this == PRIMARY_EXCHANGER || this == FREEZE_PLUG || this == SPARGER || this == FEED_PORT;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    Kind saltKind();
}
