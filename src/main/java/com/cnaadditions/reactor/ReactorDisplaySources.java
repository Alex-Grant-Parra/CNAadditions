package com.cnaadditions.reactor;

import com.cnaadditions.CnaAdditions;
import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.api.registry.CreateRegistries;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registers the reactor display sources and offers them on all five CNA reactor blocks. */
public final class ReactorDisplaySources {
    /** CNA blocks a Display Link can read a reactor from. */
    public static final List<String> REACTOR_BLOCKS =
            List.of("reactor_casing", "reactor_glass", "reactor_rod", "reactor_fuel_acceptor", "reactor_heat_vent");

    private static final DeferredRegister<DisplaySource> SOURCES = DeferredRegister.create(CreateRegistries.DISPLAY_SOURCE, CnaAdditions.MOD_ID);

    public static final DeferredHolder<DisplaySource, ReactorMapDisplaySource> MAP = SOURCES.register("reactor_map", ReactorMapDisplaySource::new);
    public static final DeferredHolder<DisplaySource, ReactorStatusDisplaySource> STATUS = SOURCES.register("reactor_status", ReactorStatusDisplaySource::new);

    private ReactorDisplaySources() {}

    public static void register(IEventBus modBus) {
        SOURCES.register(modBus);
        modBus.addListener(FMLCommonSetupEvent.class, event -> event.enqueueWork(ReactorDisplaySources::attachToReactorBlocks));
    }

    // Casing and glass have no block entity, so the sources are attached by block rather than block entity.
    private static void attachToReactorBlocks() {
        for (String id : REACTOR_BLOCKS) {
            Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create_new_age", id));
            if (block == Blocks.AIR) continue;
            DisplaySource.BY_BLOCK.add(block, MAP.get());
            DisplaySource.BY_BLOCK.add(block, STATUS.get());
        }
    }
}
