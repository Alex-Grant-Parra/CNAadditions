package com.cnaadditions;

import com.cnaadditions.reactor.ReactorDisplaySources;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

/**
 * Entry point. Waterlogging is applied by the mixins in {@link com.cnaadditions.mixin};
 * the reactor Display Link sources live in {@link com.cnaadditions.reactor}.
 */
@Mod(CnaAdditions.MOD_ID)
public final class CnaAdditions {
    public static final String MOD_ID = "cnaadditions";

    public CnaAdditions(IEventBus modBus) {
        ReactorDisplaySources.register(modBus);
    }
}
