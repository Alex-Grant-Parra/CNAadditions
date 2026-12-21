package com.cnaadditions.reactor.physics;

/**
 * The coolant of a coolant-cooled core, worked out from its power and the flow through it. Independent of Minecraft.
 * <p>
 * Everything is per fuel channel and normalised: power 1 is 100%, and flow 1 is the channel's nominal circulation
 * ({@link Params#rbmkCirculation} or {@link Params#magnoxCirculation} mB/t). In an RBMK-style core one channel at 100%
 * makes heat enough to boil 1 mB/t of water, out of 7 mB/t circulating; the rest returns to the inlet as water.
 * <ul>
 *   <li><b>RBMK-style (boiling water).</b> Water enters a fixed {@link Params#inletSubcooling} below boiling, warms to
 *       boiling partway up the channel and then boils. The steam void follows from the steam quality along the channel
 *       (homogeneous model). With full flow at low power it never reaches boiling; when flow drops, the whole core
 *       starts boiling at once.</li>
 *   <li><b>Magnox-style (CO2).</b> The gas only gets hotter: its outlet temperature rises as flow falls.</li>
 *   <li><b>Pebble bed (neon or helium).</b> The same, much hotter: {@link Params#pebbleInlet} to {@link Params#pebbleOutlet}.</li>
 *   <li><b>CANDU-style (pressurised heavy water).</b> The coolant is kept under pressure, so at full flow it only gets
 *       hotter ({@link Params#canduInlet} to {@link Params#canduOutlet}). With too little flow for the power it reaches
 *       its boiling point inside the channel and starts to boil: the void that follows is what raises a CANDU's power
 *       when it loses coolant.</li>
 *   <li><b>PWR-style (pressurised light water).</b> The same, but its boiling point follows the loop's pressure
 *       ({@link PrimaryLoop}): losing pressure alone is enough to make it boil.</li>
 * </ul>
 * Fuel heat is driven toward the coolant's temperature plus a film rise that grows with the channel's power, both as
 * shares of the rods' meltdown heat.
 */
public final class CoolantLoop {
    private static final int AXIAL_STEPS = 16;

    /** One evaluation of the coolant. */
    public record State(
            /** Mean steam void of the core, 0 to 1 (0 for CO2). */
            double voidFraction,
            /** Steam quality at the channel exit, 0 to 1 (0 for CO2). */
            double exitQuality,
            /** Coolant outlet temperature, degrees C. */
            double outletTemp,
            /** Fuel heat the rods settle at with no power, as a share of the meltdown heat: the coolant's temperature. */
            double baseShare,
            /** Extra fuel heat per unit of channel power, share of the meltdown heat: the film rise (grows on dryout). */
            double filmShare,
            /** Fuel heat of the coolant coming in, share of the meltdown heat: colder rods are warmed up to it, never past it. */
            double inletShare) {}

    private CoolantLoop() {}

    /** Nominal circulation of one channel at 100% power, mB/t. */
    public static double nominalFlow(ReactorType type, Params p) {
        return switch (type) {
            case RBMK -> p.rbmkCirculation;
            case MAGNOX -> p.magnoxCirculation;
            case CANDU -> p.canduCirculation;
            case PWR -> p.pwrCirculation;
            case PEBBLE_BED -> p.pebbleCirculation;
            case MOLTEN_SALT -> p.msrCirculation;
            case UNCLASSIFIED -> 0;
        };
    }

    /** Flow the core needs at a given thermal power, mB/t: the low flow trip compares the measured flow with this. */
    public static double requiredFlow(ReactorType type, int channels, double thermalPower, Params p) {
        return channels * Math.max(0, thermalPower) * nominalFlow(type, p);
    }

    /** Fuel heat of a rod at 100% power with full flow, share of the meltdown heat: {@link Params#coolantRatedHeat}. */
    public static State evaluate(ReactorType type, double power, double flow, Params p) {
        return evaluate(type, power, flow, p.nominalPressure, p);
    }

    /** As above, with the loop's pressure in bar (PWR only). */
    public static State evaluate(ReactorType type, double power, double flow, double pressure, Params p) {
        power = Math.max(0, power);
        flow = Math.max(0, flow);
        return switch (type) {
            case RBMK -> boiling(power, flow, p);
            case MAGNOX -> gas(power, flow, p.magnoxInlet, p.magnoxOutlet, p);
            case CANDU -> pressurised(power, flow, new Channel(p.canduInlet, p.canduOutlet, p.canduSaturation, p.canduLatent, p.canduSteamDensityRatio), p);
            case PWR -> {
                // Off pressure, the loop runs cooler: its water always comes in below boiling.
                double boils = PrimaryLoop.saturation(pressure);
                double inlet = Math.min(p.pwrInlet, boils - p.pwrSubcooling);
                yield pressurised(power, flow, new Channel(inlet, inlet + p.pwrOutlet - p.pwrInlet, boils, p.pwrLatent, p.pwrSteamDensityRatio), p);
            }
            case PEBBLE_BED -> gas(power, flow, p.pebbleInlet, p.pebbleOutlet, p);
            case MOLTEN_SALT, UNCLASSIFIED -> new State(0, 0, 0, 0, 0, 0);
        };
    }

    /** A channel of pressurised coolant: temperatures in and out at full power and flow, boiling point, and heat to boil. */
    private record Channel(double inlet, double outlet, double saturation, double latent, double densityRatio) {
        double rise() {
            return Math.max(1e-6, outlet - inlet);
        }
    }

    private static State pressurised(double power, double flow, Channel c, Params p) {
        double base0 = c.outlet() / p.meltingTemp;
        double film = Math.max(0.01, p.coolantRatedHeat - base0);
        double quality = pressurisedQuality(power, flow, 1, c);
        double outlet = Math.min(c.inlet() + c.rise() * power / Math.max(flow, 1e-3), c.saturation());
        double sum = 0;
        for (int i = 0; i < AXIAL_STEPS; i++) {
            double x = pressurisedQuality(power, flow, (i + 0.5) / AXIAL_STEPS, c);
            sum += x <= 0 ? 0 : x / (x + (1 - x) * c.densityRatio());
        }
        double dry = Math.max(0, quality - p.dryoutQuality) / Math.max(1e-6, 1 - p.dryoutQuality);
        return new State(sum / AXIAL_STEPS, quality, outlet, outlet / p.meltingTemp, film * (1 + p.dryoutFilmGain * dry), c.inlet() / p.meltingTemp);
    }

    /** Steam quality at height z of a pressurised channel: the heat past what brings the coolant to its boiling point. */
    private static double pressurisedQuality(double power, double flow, double z, Channel c) {
        if (flow < 1e-6) return power > 1e-6 ? 1 : 0;
        double reached = c.inlet() + c.rise() * power * z / flow;
        return Math.clamp((reached - c.saturation()) / Math.max(1e-6, c.latent()), 0, 1);
    }

    private static State boiling(double power, double flow, Params p) {
        double base = p.rbmkSaturation / p.meltingTemp;
        double film = Math.max(0.01, p.coolantRatedHeat - base);
        double quality = exitQuality(power, flow, p);
        double voidFraction = Math.min(1, meanVoid(power, flow, p) * p.rbmkNominalVoid / Math.max(1e-9, meanVoid(1, 1, p)));
        // Past the dryout quality the fuel loses its water film and heats up fast.
        double dry = Math.max(0, quality - p.dryoutQuality) / Math.max(1e-6, 1 - p.dryoutQuality);
        return new State(voidFraction, quality, p.rbmkSaturation, base, film * (1 + p.dryoutFilmGain * dry), base);
    }

    /** A gas that only gets hotter, in at {@code inlet} and out at {@code outlet} degrees C at full power and flow. */
    private static State gas(double power, double flow, double inlet, double outlet, Params p) {
        double base0 = outlet / p.meltingTemp;
        double film = Math.max(0.01, p.coolantRatedHeat - base0);
        double rise = (outlet - inlet) * power / Math.max(flow, 1e-3);
        double out = Math.min(inlet + rise, p.meltingTemp);
        return new State(0, 0, out, out / p.meltingTemp, film, inlet / p.meltingTemp);
    }

    /** Steam quality leaving the channel. */
    public static double exitQuality(double power, double flow, Params p) {
        return quality(power, flow, 1, p);
    }

    /** Steam quality at height z (0 inlet, 1 outlet) with the channel's heat spread evenly along it. */
    private static double quality(double power, double flow, double z, Params p) {
        double circ = p.rbmkCirculation * flow; // mB/t; one mB of steam takes one unit of 100% heat
        if (circ < 1e-6) return power > 1e-6 ? 1 : 0;
        return Math.clamp((power * z - circ * p.inletSubcooling) / circ, 0, 1);
    }

    /** Mean void along the channel, homogeneous model. */
    private static double meanVoid(double power, double flow, Params p) {
        double sum = 0;
        for (int i = 0; i < AXIAL_STEPS; i++) {
            double x = quality(power, flow, (i + 0.5) / AXIAL_STEPS, p);
            sum += x <= 0 ? 0 : x / (x + (1 - x) * p.steamDensityRatio);
        }
        return sum / AXIAL_STEPS;
    }

    /**
     * Hot coolant leaving per tick, mB, for heat carried out of the core (in units of one channel's heat at 100%) and
     * the flow through it (mB/t): RBMK steam, one mB per unit of heat; Magnox hot CO2, CANDU hot heavy water and pebble
     * bed hot neon or helium for the heat-equivalent amount.
     * Never more than the flow.
     */
    public static double hotOut(ReactorType type, double heatUnits, double flowMb, Params p) {
        double perUnit = switch (type) {
            case RBMK -> 1;
            case MAGNOX -> p.magnoxCirculation;
            case CANDU -> p.canduCirculation;
            case PWR -> p.pwrCirculation;
            case PEBBLE_BED -> p.pebbleCirculation;
            case MOLTEN_SALT -> p.msrCirculation;
            case UNCLASSIFIED -> 0;
        };
        return Math.clamp(heatUnits * perUnit, 0, Math.max(0, flowMb));
    }

    /**
     * Heat the coolant would take from one rod this tick, before any limit from the flow: enough that a rod making
     * {@code perRodFull} heat per tick at 100% settles at the coolant's temperature plus its film rise.
     */
    public static double rodRemoval(double heat, double perRodFull, double meltdownHeat, State s) {
        if (s.filmShare() <= 0) return 0;
        double rate = perRodFull / (s.filmShare() * meltdownHeat);
        if (heat > s.baseShare() * meltdownHeat) return (heat - s.baseShare() * meltdownHeat) * rate;
        // Colder than the coolant coming in: the coolant warms it (a negative removal).
        return Math.min(0, heat - s.inletShare() * meltdownHeat) * rate;
    }

    /**
     * Heat a graphite core's rod loses by itself, through the graphite stack: {@link Params#passiveLoss} of its rated
     * heat at its rated fuel heat, in proportion to its heat. A shut-down core can sit without flow once decay heat is
     * this low.
     */
    public static double passiveRemoval(double heat, double perRodFull, double meltdownHeat, Params p) {
        return passiveRemoval(ReactorType.UNCLASSIFIED, heat, perRodFull, meltdownHeat, p);
    }

    /** As above for a core of the given type: a pebble bed sheds {@link Params#pebblePassiveLoss} instead. */
    public static double passiveRemoval(ReactorType type, double heat, double perRodFull, double meltdownHeat, Params p) {
        double loss = type == ReactorType.PEBBLE_BED ? p.pebblePassiveLoss : p.passiveLoss;
        return loss * perRodFull * Math.max(0, heat) / (p.coolantRatedHeat * meltdownHeat);
    }

    /**
     * Most heat the flow can carry away, in units of one channel's heat at 100%: all the water boiled off, the gas
     * heated to three times its design rise, or the heavy water brought to its boiling point and boiled off.
     */
    public static double capacity(ReactorType type, double flowMb, Params p) {
        return switch (type) {
            case RBMK -> flowMb * (1 + p.inletSubcooling);
            case MAGNOX -> 3 * flowMb / p.magnoxCirculation;
            case CANDU -> flowMb / p.canduCirculation * (p.canduSaturation - p.canduInlet + p.canduLatent) / Math.max(1e-6, p.canduOutlet - p.canduInlet);
            case PWR -> flowMb / p.pwrCirculation * (PrimaryLoop.saturation(p.nominalPressure) - p.pwrInlet + p.pwrLatent) / Math.max(1e-6, p.pwrOutlet - p.pwrInlet);
            case PEBBLE_BED -> 3 * flowMb / p.pebbleCirculation;
            case MOLTEN_SALT, UNCLASSIFIED -> 0;
        };
    }
}
