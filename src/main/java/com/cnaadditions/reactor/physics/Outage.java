package com.cnaadditions.reactor.physics;

import java.util.Locale;
import net.minecraft.nbt.CompoundTag;

/**
 * The refuelling outage of a PWR-style core, whose sealed vessel can only be opened cold and unpressurised. When fuel runs
 * short the controller shuts the core down, waits for the decay heat to fall, lets the pressure off, has the refuelling
 * ports swap the chosen assemblies, and then lets the loop pressurise and the core start again, all by itself.
 * <p>
 * A core told to make no power, or holding no fuel, goes through the same steps and waits open in {@link Phase#REFUEL}.
 */
public final class Outage {
    public enum Phase {
        /** Closed: at power, or pressurising on the way to it. */
        NONE,
        /** Fission stopped; waiting for decay heat to fall. */
        COOLDOWN,
        DEPRESSURISE,
        /** Open: ports and hands may move fuel. */
        REFUEL;

        public String key() {
            return "cnaadditions.outage." + name().toLowerCase(Locale.ROOT);
        }
    }

    /** What the controller sees this tick. */
    public static final class Inputs {
        /** Fuel is running short, and a port can replace some of it. */
        public boolean needsFuel;
        /** The target power is set to zero. */
        public boolean stopped;
        /** Channels holding usable fuel, and empty ones. */
        public int fuelled, empty;
        /** Assemblies chosen for this outage and not replaced yet. */
        public int pending;
        public double power, decayHeat, pressure;
    }

    // A new core starts open, waiting to be loaded.
    private Phase phase = Phase.REFUEL;
    private double idle;
    private int lastFuelled = -1, lastPending;

    /** Advances the outage. Returns true on the tick a refuelling outage begins, when the controller picks the assemblies. */
    public boolean step(Inputs in, Params p) {
        boolean keepOpen = in.stopped || in.fuelled == 0;
        switch (phase) {
            case NONE -> {
                if (in.needsFuel || keepOpen) {
                    phase = Phase.COOLDOWN;
                    return in.needsFuel;
                }
            }
            case COOLDOWN -> {
                if (in.pending == 0 && !keepOpen) phase = Phase.NONE;
                else if (in.power < 1e-3 && in.decayHeat < p.outageDecayHeat) phase = Phase.DEPRESSURISE;
            }
            case DEPRESSURISE -> {
                if (in.pending == 0 && !keepOpen) phase = Phase.NONE;
                else if (in.pressure < PrimaryLoop.SAFE) {
                    phase = Phase.REFUEL;
                    idle = 0;
                }
            }
            case REFUEL -> {
                if (in.fuelled != lastFuelled || in.pending != lastPending) idle = 0;
                else idle += ReactorCore.DT;
                // Chosen assemblies are waited for; other empty channels only while they are still being filled.
                if (in.pending == 0 && !keepOpen && (in.empty == 0 || idle > p.outageFillDelay)) phase = Phase.NONE;
            }
        }
        lastFuelled = in.fuelled;
        lastPending = in.pending;
        return false;
    }

    public Phase phase() {
        return phase;
    }

    /** True while the loop is being taken down to, or held at, atmospheric pressure. */
    public boolean depressurising() {
        return phase == Phase.DEPRESSURISE || phase == Phase.REFUEL;
    }

    /** How many of n assemblies an outage replaces at the given share. */
    public static int batch(int n, double share) {
        return Math.clamp((int) Math.ceil(n * share - 1e-9), Math.min(n, 1), n);
    }

    public void save(CompoundTag tag) {
        tag.putString("Phase", phase.name());
        tag.putDouble("Idle", idle);
    }

    public void load(CompoundTag tag) {
        try {
            phase = Phase.valueOf(tag.getString("Phase"));
        } catch (IllegalArgumentException e) {
            phase = Phase.REFUEL;
        }
        idle = tag.getDouble("Idle");
    }
}
