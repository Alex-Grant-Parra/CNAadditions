package com.cnaadditions.client.ponder;

import net.createmod.ponder.foundation.PonderIndex;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/** Client setup: hands the Ponder guides to Create's Ponder. */
public final class PonderSetup {
    private PonderSetup() {}

    public static void onClientSetup(FMLClientSetupEvent event) {
        PonderIndex.addPlugin(new CnaPonderPlugin());
    }
}
