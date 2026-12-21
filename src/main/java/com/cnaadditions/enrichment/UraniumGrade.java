package com.cnaadditions.enrichment;

import com.cnaadditions.fuel.ProcessFluids;
import java.util.Locale;
import net.minecraft.world.level.material.Fluid;

/**
 * Enrichment grades. Uranium leaves the centrifuges only as one of these, each with its own UF6 fluid and its own
 * items further down the chain; inside a column the assay is continuous.
 */
public enum UraniumGrade {
    /** Tails: whatever is left below natural assay. */
    DEPLETED(0.003),
    NATURAL(Cascade.NATURAL),
    /** Low-enriched uranium for RBMK-style cores. */
    LEU_2(0.02),
    /** Low-enriched uranium for PWR-style cores. */
    LEU_45(0.045),
    /** Low-enriched uranium for pebble beds: their pebbles carry much of their own moderator, so they need more U-235. */
    LEU_12(0.12);

    /** U-235 fraction (for depleted, a typical tails assay). */
    public final double assay;

    UraniumGrade(double assay) {
        this.assay = assay;
    }

    public Fluid hexafluoride() {
        return switch (this) {
            case DEPLETED -> ProcessFluids.DEPLETED_UF6.get();
            case NATURAL -> ProcessFluids.UF6.get();
            case LEU_2 -> ProcessFluids.LEU2_UF6.get();
            case LEU_45 -> ProcessFluids.LEU45_UF6.get();
            case LEU_12 -> ProcessFluids.LEU12_UF6.get();
        };
    }

    public String key() {
        return "cnaadditions.grade." + name().toLowerCase(Locale.ROOT);
    }
}
