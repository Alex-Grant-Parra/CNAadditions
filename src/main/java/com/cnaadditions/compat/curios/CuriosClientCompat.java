package com.cnaadditions.compat.curios;

import com.cnaadditions.radiation.RadiationContent;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import top.theillusivec4.curios.api.client.CuriosRendererRegistry;

/** Client side of the Curios support: the Geiger Counter shows on the belt. */
public final class CuriosClientCompat {
    private CuriosClientCompat() {}

    public static void onClientSetup(FMLClientSetupEvent event) {
        CuriosRendererRegistry.register(RadiationContent.GEIGER_COUNTER.get(), GeigerBeltRenderer::new);
    }
}
