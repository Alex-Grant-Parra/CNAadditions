package com.cnaadditions.reactor.physics;

import java.util.Locale;

/**
 * Operator override modes, each set by an Operator Override Panel against the Reactor Controller. Each one switches
 * off the trips that guard it, for a real gain. The manual SCRAM input and the high fuel temperature trip are never
 * switched off.
 */
public enum OverrideMode {
    /** High power trip off; the target power may go up to {@link Params#overpowerLimit}. */
    OVERPOWER,
    /** ORM interlock off: the regulator may pull every rod out, and a tripped core restarts without waiting for xenon. */
    XENON,
    /** Short period trip off; the regulator raises power with {@link Params#fastStartPeriod}. */
    FAST_START,
    /** Low flow and high coolant outlet temperature trips off. */
    LOW_FLOW;

    public String key() {
        return "cnaadditions.override." + name().toLowerCase(Locale.ROOT);
    }
}
