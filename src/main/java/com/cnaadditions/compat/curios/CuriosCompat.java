package com.cnaadditions.compat.curios;

import com.cnaadditions.radiation.GeigerCounterItem;
import net.minecraft.world.entity.LivingEntity;
import top.theillusivec4.curios.api.CuriosApi;

/** Curios support. Only called once Curios is known to be loaded, so its classes are never touched without it. */
public final class CuriosCompat {
    private CuriosCompat() {}

    /** True when the entity wears a Geiger Counter in a real (not cosmetic) Curios slot, such as the belt. */
    public static boolean wearsGeigerCounter(LivingEntity entity) {
        return CuriosApi.getCuriosInventory(entity)
                .flatMap(h -> h.findFirstCurio(stack -> stack.getItem() instanceof GeigerCounterItem))
                .filter(r -> !r.slotContext().cosmetic())
                .isPresent();
    }
}
