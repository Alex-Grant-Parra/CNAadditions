package com.cnaadditions.reactor.physics;

/** One control rod as the model sees it. The controller copies insertion back into the block after each step. */
public final class ControlRod {
    public final RodType type;
    /** Reactivity of the fully inserted rod, already scaled by how many fuel rods it sits next to. */
    public final double worth;
    /** 0 = fully withdrawn, 1 = fully inserted. */
    public double insertion;
    /** Insertion asked for by the rod's own redstone input, or a negative value when the regulator drives the rod. */
    public double manualTarget = -1;

    public ControlRod(RodType type, double worth, double insertion) {
        this.type = type;
        this.worth = worth;
        this.insertion = insertion;
    }

    public boolean automatic() {
        return manualTarget < 0;
    }

    /** Share of the rod's worth inserted at x: an S curve, since the core centre matters most. */
    public static double integralWorth(double x) {
        x = Math.clamp(x, 0, 1);
        return x - Math.sin(2 * Math.PI * x) / (2 * Math.PI);
    }

    /** Graphite displacer effect: rises from 0 to 1 and back over the first part of the stroke. */
    public static double tipBump(double x, double tipLength) {
        return x > 0 && x < tipLength ? Math.sin(Math.PI * x / tipLength) : 0;
    }

    public static double reactivity(RodType type, double worth, double x, Params p) {
        double rho = -worth * integralWorth(x);
        if (type == RodType.GRAPHITE_TIPPED) rho += worth * p.graphiteTipFraction * tipBump(x, p.graphiteTipLength);
        return rho;
    }

    public double reactivity(Params p) {
        return reactivity(type, worth, insertion, p);
    }
}
