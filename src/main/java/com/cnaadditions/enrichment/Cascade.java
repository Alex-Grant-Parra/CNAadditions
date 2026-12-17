package com.cnaadditions.enrichment;

/**
 * An ideal countercurrent gas centrifuge cascade, the physics of a Gas Centrifuge column.
 * <p>
 * Each stage multiplies the U-235 abundance ratio R = x / (1 - x) of the gas it sends up by the stage separation
 * factor alpha, and divides that of the gas it sends down by the same. With the feed entering a stage that has
 * {@code above} stages over it and {@code below} under it, the product and tails assays are
 * <pre>
 *   R_product = R_feed * alpha^(above + 1/2)        R_tails = R_feed / alpha^(below + 1/2)
 * </pre>
 * (the feed stage counts half to each section). Uranium is conserved, which fixes the split: of F units of feed,
 * P = F (x_f - x_t) / (x_p - x_t) leave as product and the rest as tails.
 * <p>
 * Product richer than the grade being made is down-blended with feed, as real plants blend to specification:
 * B = P (x_p - x_g) / (x_g - x_f) units of feed per P of product. Nothing the column enriches is wasted.
 */
public final class Cascade {
    /** U-235 fraction of natural uranium. */
    public static final double NATURAL = 0.0071;

    private Cascade() {}

    public static double ratio(double assay) {
        return assay / (1 - assay);
    }

    public static double assay(double ratio) {
        return ratio / (1 + ratio);
    }

    /** Assay leaving the top of the column, capped at {@code max} (the upper limit of low-enriched uranium). */
    public static double productAssay(double feed, double alpha, int above, double max) {
        return Math.min(max, assay(ratio(feed) * Math.pow(alpha, above + 0.5)));
    }

    /** Assay leaving the bottom of the column. */
    public static double tailsAssay(double feed, double alpha, int below) {
        return assay(ratio(feed) / Math.pow(alpha, below + 0.5));
    }

    /** Share of the feed that leaves as product: P / F. */
    public static double productShare(double feed, double product, double tails) {
        return product - tails <= 1e-12 ? 0 : (feed - tails) / (product - tails);
    }

    /** Feed blended into each unit of product to bring it down to the grade: B / P. Zero when it is at the grade. */
    public static double blendPerProduct(double feed, double product, double grade) {
        return product <= grade || grade <= feed ? 0 : (product - grade) / (grade - feed);
    }

    /** Stages needed above the feed to reach the grade at this separation factor, or -1 if it never can. */
    public static int stagesAbove(double feed, double alpha, double grade) {
        if (alpha <= 1) return -1;
        double n = Math.log(ratio(grade) / ratio(feed)) / Math.log(alpha) - 0.5;
        return Math.max(0, (int) Math.ceil(n - 1e-9));
    }

    /**
     * One step of a column at its feed stage: the feed used (enriched plus blended) for up to {@code maxFeed} units,
     * and what comes out. Graded product is zero when the column cannot reach the grade.
     */
    public record Step(double feedUsed, double product, double tails) {
        public static final Step NONE = new Step(0, 0, 0);
    }

    /**
     * How much of {@code maxFeed} units of feed at assay {@code feed} the column can turn into product of the given
     * grade and tails, limited by room for {@code productRoom} product and {@code tailsRoom} tails.
     */
    public static Step step(double maxFeed, double feed, double productAssay, double tailsAssay, double grade,
                            double productRoom, double tailsRoom) {
        if (maxFeed <= 0 || productAssay < grade - 1e-9) return Step.NONE;
        double share = productShare(feed, productAssay, tailsAssay);       // P / F
        double blend = share * blendPerProduct(feed, productAssay, grade); // B / F
        double graded = share + blend;                                      // graded product / F
        double tails = 1 - share;                                           // W / F
        double f = maxFeed / (1 + blend);
        if (graded > 0) f = Math.min(f, productRoom / graded);
        if (tails > 0) f = Math.min(f, tailsRoom / tails);
        if (f <= 0) return Step.NONE;
        return new Step(f * (1 + blend), f * graded, f * tails);
    }
}
