package com.cnaadditions.reactor.physics;

import net.minecraft.nbt.CompoundTag;

/**
 * Pressure of a PWR-style core's primary loop, in bar. Independent of Minecraft's world, like {@link ReactorCore}.
 * <ul>
 *   <li>Heat under the Pressurisers raises the pressure to nominal and holds it there. With no heat it leaks away slowly, so
 *   a short gap in the heat is ridden out.</li>
 *   <li>Superheated Pressurisers push past nominal. The spray holds them back, but it needs coolant flow.</li>
 *   <li>Heat the loop cannot get rid of (hot water backing up at the Coolant Ports) makes the water swell: pressure surges,
 *   and the spray, fed with the same hot water, no longer helps.</li>
 *   <li>Relief Valves open above {@link Params#reliefOpen} and close below {@link Params#reliefClose}. With none, or too
 *   few, the vessel bursts at {@link Params#burstPressure}.</li>
 * </ul>
 */
public final class PrimaryLoop {
    public static final double ATMOSPHERIC = 1;
    /** Below this the vessel counts as open to the air: safe to refuel, break into or stand in. */
    public static final double SAFE = 2;

    /** What acts on the loop this tick. */
    public static final class Inputs {
        /** Pressurisers standing on a heated block, and on a superheated one. */
        public int heated, superheated;
        /** Fuel channels: a bigger loop needs more Pressurisers for the same speed, one per 16. */
        public int channels;
        /** Coolant flow through the core as a share of nominal. */
        public double flowShare;
        /** Heat the loop made but could not pass on, as a share of the core's full power. */
        public double stuckHeat;
        /** Relief Valves able to vent. */
        public int valves;
        /** The controller is taking the loop down to atmospheric pressure. */
        public boolean depressurise;
        /** The vessel has a hole in it. */
        public boolean breached;
    }

    private double pressure = ATMOSPHERIC;
    private double stuck;
    /** Soluble boron held in the water, and what the last dose still has to dissolve, both in dollars. */
    private double boron, reserve;
    private boolean relieving;
    private boolean burst;

    public void step(Inputs in, Params p) {
        double dt = ReactorCore.DT;
        burst = false;
        if (in.breached) {
            pressure += (ATMOSPHERIC - pressure) * Math.min(1, dt / p.blowdownTau);
            relieving = false;
            stuck = 0;
            return;
        }
        stuck += (Math.max(0, in.stuckHeat) - stuck) * Math.min(1, dt);
        double size = Math.max(1, in.channels / 16.0);
        double loss = p.pressureLoss * Math.max(0, pressure - ATMOSPHERIC) / p.nominalPressure;
        double change = p.pressureSurge * stuck - loss;
        if (in.depressurise) {
            change -= p.depressuriseRate;
        } else {
            double superheat = 2 * p.pressuriserRate * in.superheated / size;
            double heat = superheat + p.pressuriserRate * in.heated / size;
            if (pressure < p.nominalPressure) {
                // Gentle heat only brings the loop to nominal and holds it there.
                double room = (p.nominalPressure - pressure) / dt - change;
                change += in.superheated > 0 ? heat : Math.min(heat, Math.max(0, room));
            } else {
                change += superheat;
            }
            // The spray: cooler loop water condenses steam in the Pressuriser, down to nominal.
            if (pressure + change * dt > p.nominalPressure && stuck < 1e-3) {
                double over = (pressure - p.nominalPressure) / dt + change;
                change -= Math.min(over, p.sprayRate * Math.clamp(in.flowShare, 0, 1));
            }
        }
        if (in.valves <= 0 || pressure <= p.reliefClose) relieving = false;
        else if (pressure >= p.reliefOpen) relieving = true;
        if (relieving) change -= in.valves * p.reliefRate;
        pressure = Math.max(ATMOSPHERIC, pressure + change * dt);
        burst = pressure >= p.burstPressure;
    }

    /**
     * One tick of boron dosing. {@code held} is the reactivity the automatic rods are holding back, in dollars. Returns
     * true when it wants another dose of boric acid: the controller then takes one and calls {@link #addAcid}.
     */
    public boolean dose(double held, boolean mayAdd, boolean mayDilute, Params p) {
        double step = p.boronRate * ReactorCore.DT;
        if (mayAdd && held > p.boronHoldHigh && boron < p.boronMaxDollars) {
            if (reserve <= 1e-9) return true;
            double add = Math.min(Math.min(step, reserve), p.boronMaxDollars - boron);
            boron += add;
            reserve -= add;
        } else if (mayDilute && held < p.boronHoldLow) {
            boron = Math.max(0, boron - step);
        }
        return false;
    }

    /** One Boric Acid dissolved into a loop of this many channels. */
    public void addAcid(int channels, Params p) {
        reserve += p.boronPerItem * 16 / Math.max(16, channels);
    }

    /** The water is gone, and the boron with it. */
    public void flush() {
        boron = reserve = 0;
    }

    public double boron() {
        return boron;
    }

    /** Boiling point of water at a pressure, degrees C (a fit to the steam tables, good to about 2 degrees). */
    public static double saturation(double bar) {
        return 179.88 * Math.pow(Math.max(0.1, bar) / 10, 0.2391);
    }

    public double pressure() {
        return pressure;
    }

    public boolean relieving() {
        return relieving;
    }

    /** True on the tick the vessel burst; the controller acts on it and calls {@link #set}. */
    public boolean burst() {
        return burst;
    }

    public void set(double bar) {
        pressure = Math.max(ATMOSPHERIC, bar);
        stuck = 0;
        relieving = burst = false;
    }

    public void save(CompoundTag tag) {
        tag.putDouble("Pressure", pressure);
        tag.putDouble("Stuck", stuck);
        tag.putBoolean("Relieving", relieving);
        tag.putDouble("Boron", boron);
        tag.putDouble("BoronReserve", reserve);
    }

    public void load(CompoundTag tag) {
        pressure = tag.contains("Pressure") ? tag.getDouble("Pressure") : ATMOSPHERIC;
        stuck = tag.getDouble("Stuck");
        relieving = tag.getBoolean("Relieving");
        boron = tag.getDouble("Boron");
        reserve = tag.getDouble("BoronReserve");
    }
}
