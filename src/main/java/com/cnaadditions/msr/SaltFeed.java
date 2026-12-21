package com.cnaadditions.msr;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.Registration;
import com.cnaadditions.reactor.physics.Params;
import javax.annotation.Nullable;
import net.minecraft.world.item.ItemStack;

/**
 * What one item fed into a molten salt plant adds to its salt: frozen salt (one bucket each, with its makeup per bucket)
 * an enriching capsule (fissile with next to no volume, as the capsules of UF4 that topped up the real MSRE), or
 * thorium tetrafluoride to keep a breeder's salt in thorium.
 *
 * @param mb      salt volume, mB (0 for a capsule)
 * @param u233    U-233, units per bucket of salt, or in the capsule
 * @param u235    U-235, likewise
 * @param u238    U-238, likewise
 * @param thorium thorium, units per bucket
 */
public record SaltFeed(double mb, double u233, double u235, double u238, double thorium) {
    public boolean capsule() {
        return mb <= 0;
    }

    @Nullable
    public static SaltFeed of(ItemStack stack) {
        Params p = CnaConfig.params();
        if (stack.is(Registration.CARRIER_SALT.get())) return new SaltFeed(1000, 0, 0, 0, 0);
        if (stack.is(Registration.THORIUM_SALT.get())) return new SaltFeed(1000, 0, 0, 0, 1);
        if (stack.is(Registration.U233_FUEL_SALT.get())) return new SaltFeed(1000, 1, 0, 0, 1);
        // HEU 33%: one part U-235 to two of U-238, a little more uranium than U-233 salt as U-235 is worth less.
        if (stack.is(Registration.HEU33_FUEL_SALT.get())) return new SaltFeed(1000, 0, 1.2, 2.4, 1);
        if (stack.is(Registration.U233_ENRICHING_CAPSULE.get())) return new SaltFeed(0, p.msrCapsuleFissile, 0, 0, 0);
        if (stack.is(Registration.HEU33_ENRICHING_CAPSULE.get())) return new SaltFeed(0, 0, p.msrCapsuleFissile, 2 * p.msrCapsuleFissile, 0);
        if (stack.is(Registration.THORIUM_TETRAFLUORIDE.get())) return new SaltFeed(0, 0, 0, 0, 1);
        return null;
    }
}
