package com.cnaadditions.reactor.physics;

/**
 * Shares a core's heat and burnup out over its channels. Each channel has a flux (1 in the open, less beside inserted
 * control rods, 0 when it takes no part) and a heat share: 1 for fuel, less for a thorium blanket, which mostly
 * absorbs neutrons and hardly fissions.
 */
public final class FluxSplit {
    /** Heat per channel, as a multiple of an average fuel channel's heat at the core's power. */
    public final double[] heat;
    /** Life used per channel, as a multiple of an average fuel channel's. */
    public final double[] burn;

    private FluxSplit(int n) {
        heat = new double[n];
        burn = new double[n];
    }

    /**
     * @param channels what the whole core's heat amounts to, in average fuel channels; heat adds up to this
     * @param burning  the burning channels' heat shares added up; burnup weighted by heat share adds up to this
     */
    public static FluxSplit of(double[] flux, double[] heatShare, double channels, double burning) {
        FluxSplit s = new FluxSplit(flux.length);
        double sum = 0;
        for (int i = 0; i < flux.length; i++) sum += flux[i] * heatShare[i];
        if (sum <= 0) return s;
        for (int i = 0; i < flux.length; i++) {
            s.heat[i] = channels * flux[i] * heatShare[i] / sum;
            s.burn[i] = burning * flux[i] / sum;
        }
        return s;
    }
}
