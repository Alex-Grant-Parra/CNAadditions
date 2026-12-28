package com.cnaadditions;

import com.cnaadditions.fuel.FuelEvents;
import com.cnaadditions.radiation.RadiationContent;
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
        NeoForge.EVENT_BUS.addListener(com.cnaadditions.reactor.control.Blast::onLevelTick);
        NeoForge.EVENT_BUS.addListener(com.cnaadditions.reactor.control.Blast::onServerStopped);
        NeoForge.EVENT_BUS.addListener(com.cnaadditions.reactor.control.AccidentCommands::register);
        NeoForge.EVENT_BUS.addListener(com.cnaadditions.plant.BuildCommands::register);
        NeoForge.EVENT_BUS.addListener(com.cnaadditions.plant.ReactorBuilder::onServerTick);
        NeoForge.EVENT_BUS.addListener(com.cnaadditions.plant.ReactorBuilder::onServerStopped);
        NeoForge.EVENT_BUS.addListener(com.cnaadditions.pressure.SteamJet::onLevelTick);
        NeoForge.EVENT_BUS.addListener(com.cnaadditions.pressure.SteamJet::onServerStopped);
        NeoForge.EVENT_BUS.addListener(com.cnaadditions.pressure.PressureEvents::onBreak);
        RadiationContent.register(modBus);
        if (FMLEnvironment.dist == Dist.CLIENT) {
            modBus.addListener(com.cnaadditions.client.CoolantFluidClient::register);
            modBus.addListener(com.cnaadditions.client.CoolantFluidClient::registerItemColors);
            modBus.addListener(com.cnaadditions.client.ponder.PonderSetup::onClientSetup);
            modBus.addListener(com.cnaadditions.client.GeigerKeys::register);
            com.cnaadditions.client.SaltPumpClient.register(modBus);
            com.cnaadditions.client.ControlRodRenderer.register(modBus);
            NeoForge.EVENT_BUS.addListener(com.cnaadditions.client.GeigerKeys::onClientTick);
            if (net.neoforged.fml.ModList.get().isLoaded("curios"))
                modBus.addListener(com.cnaadditions.compat.curios.CuriosClientCompat::onClientSetup);
        }
    }
}
