package com.cnaadditions.reactor;

import com.cnaadditions.CnaAdditions;
import com.cnaadditions.enrichment.CentrifugeDisplaySource;
import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.api.registry.CreateRegistries;
import com.cnaadditions.Registration;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registers the reactor display sources and offers them on every CNA reactor block and this mod's reactor blocks. */
public final class ReactorDisplaySources {
    /** CNA blocks a Display Link can read a reactor from. */
    public static final List<String> REACTOR_BLOCKS =
            List.of("reactor_casing", "reactor_glass", "reactor_rod", "reactor_fuel_acceptor", "reactor_heat_vent");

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
    private static void attachToReactorBlocks() {
        List<Block> blocks = new ArrayList<>();
        for (String id : REACTOR_BLOCKS) {
            Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create_new_age", id));
            if (block != Blocks.AIR) blocks.add(block);
        }
        blocks.add(Registration.REACTOR_CONTROLLER.get());
        blocks.add(Registration.GRAPHITE_TIPPED_CONTROL_ROD.get());
        blocks.add(Registration.BORON_CARBIDE_CONTROL_ROD.get());
        blocks.add(Registration.NEUTRON_DETECTOR.get());
        for (Block block : blocks) {
            DisplaySource.BY_BLOCK.add(block, MAP.get());
            DisplaySource.BY_BLOCK.add(block, STATUS.get());
            DisplaySource.BY_BLOCK.add(block, CONTROL.get());
        }
        DisplaySource.BY_BLOCK.add(Registration.GAS_CENTRIFUGE.get(), CENTRIFUGE.get());
    }
}
