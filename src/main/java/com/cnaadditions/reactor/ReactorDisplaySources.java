package com.cnaadditions.reactor;

import com.cnaadditions.CnaAdditions;
import com.cnaadditions.enrichment.CentrifugeDisplaySource;
import com.cnaadditions.reactor.control.ReactorStructure;
import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.api.registry.CreateRegistries;
import com.cnaadditions.Registration;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registers the reactor display sources and offers them on every block that can be part of a reactor. */
public final class ReactorDisplaySources {

    private static final DeferredRegister<DisplaySource> SOURCES = DeferredRegister.create(CreateRegistries.DISPLAY_SOURCE, CnaAdditions.MOD_ID);

    public static final DeferredHolder<DisplaySource, ReactorMapDisplaySource> MAP = SOURCES.register("reactor_map", ReactorMapDisplaySource::new);
    public static final DeferredHolder<DisplaySource, ReactorStatusDisplaySource> STATUS = SOURCES.register("reactor_status", ReactorStatusDisplaySource::new);
    public static final DeferredHolder<DisplaySource, ReactorControlDisplaySource> CONTROL = SOURCES.register("reactor_control", ReactorControlDisplaySource::new);
    public static final DeferredHolder<DisplaySource, CentrifugeDisplaySource> CENTRIFUGE = SOURCES.register("centrifuge", CentrifugeDisplaySource::new);

    private ReactorDisplaySources() {}

    public static void register(IEventBus modBus) {
        SOURCES.register(modBus);
        modBus.addListener(FMLCommonSetupEvent.class, event -> event.enqueueWork(ReactorDisplaySources::attachToReactorBlocks));
    }

    // Casing and glass have no block entity, so the sources are attached by block rather than block entity.
    // Every block the reactor scan counts as a part gets them, so a new part never needs listing here.
    private static void attachToReactorBlocks() {
        for (Block block : BuiltInRegistries.BLOCK) {
            if (!ReactorStructure.isPart(block)) continue;
            DisplaySource.BY_BLOCK.add(block, MAP.get());
            DisplaySource.BY_BLOCK.add(block, STATUS.get());
            DisplaySource.BY_BLOCK.add(block, CONTROL.get());
        }
        DisplaySource.BY_BLOCK.add(Registration.GAS_CENTRIFUGE.get(), CENTRIFUGE.get());
    }
}
