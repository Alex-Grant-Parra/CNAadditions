package com.cnaadditions;

import com.cnaadditions.fuel.FuelEvents;
import com.cnaadditions.fuel.HotFuelRadiation;
import com.cnaadditions.reactor.ReactorDisplaySources;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;

@Mod(CnaAdditions.MOD_ID)
public final class CnaAdditions {
    public static final String MOD_ID = "cnaadditions";

    public CnaAdditions(IEventBus modBus, ModContainer container) {
        Registration.register(modBus);
        ReactorDisplaySources.register(modBus);
        container.registerConfig(ModConfig.Type.SERVER, CnaConfig.SPEC);
        CnaConfig.register(modBus);
        NeoForge.EVENT_BUS.addListener(FuelEvents::onRightClick);
        NeoForge.EVENT_BUS.addListener(HotFuelRadiation::onPlayerTick);
        if (FMLEnvironment.dist == Dist.CLIENT) {
            modBus.addListener(com.cnaadditions.client.CoolantFluidClient::register);
            modBus.addListener(com.cnaadditions.client.ponder.PonderSetup::onClientSetup);
        }
    }
}
