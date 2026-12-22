package com.cnaadditions.client.ponder;

import com.cnaadditions.CnaAdditions;
import com.simibubi.create.foundation.item.ItemDescription;
import com.simibubi.create.foundation.item.TooltipModifier;
import net.createmod.catnip.lang.FontHelper;
import net.createmod.ponder.foundation.PonderIndex;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/** Client setup: hands the Ponder guides to Create's Ponder, and the "Hold Shift" item descriptions to Create. */
public final class PonderSetup {
    private PonderSetup() {}

    public static void onClientSetup(FMLClientSetupEvent event) {
        PonderIndex.addPlugin(new CnaPonderPlugin());
        event.enqueueWork(PonderSetup::registerDescriptions);
    }

    /** An item gets a description when the language file has {@code <description id>.tooltip.summary}. */
    private static void registerDescriptions() {
        BuiltInRegistries.ITEM.forEach(item -> {
            if (BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(CnaAdditions.MOD_ID))
                TooltipModifier.REGISTRY.register(item, new ItemDescription.Modifier(item, FontHelper.Palette.STANDARD_CREATE));
        });
    }
}
