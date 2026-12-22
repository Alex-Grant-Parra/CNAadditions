package com.cnaadditions.msr;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * What a block of Frozen Fuel Salt holds: its volume in mB and, in the salt pool's units, all of its makeup. Kept on the
 * block and on its item, so salt cleaned up after a leak can be melted back into the plant as it was.
 */
public record SaltContent(double mb, double u233, double u235, double u238, double thorium, double fissionProducts, double pa) {
    public static final Codec<SaltContent> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.DOUBLE.fieldOf("mb").forGetter(SaltContent::mb),
            Codec.DOUBLE.fieldOf("u233").forGetter(SaltContent::u233),
            Codec.DOUBLE.fieldOf("u235").forGetter(SaltContent::u235),
            Codec.DOUBLE.fieldOf("u238").forGetter(SaltContent::u238),
            Codec.DOUBLE.fieldOf("thorium").forGetter(SaltContent::thorium),
            Codec.DOUBLE.fieldOf("fission_products").forGetter(SaltContent::fissionProducts),
            Codec.DOUBLE.fieldOf("protactinium").forGetter(SaltContent::pa)
    ).apply(i, SaltContent::new));

    /** This salt shared out evenly over n blocks. */
    public SaltContent split(int n) {
        return new SaltContent(mb / n, u233 / n, u235 / n, u238 / n, thorium / n, fissionProducts / n, pa / n);
    }
}
