package com.cnaadditions.fuel;

import com.cnaadditions.CnaAdditions;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.capability.wrappers.FluidBucketWrapper;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The bucket (liquids) or tank (gases) of every fluid of the mod, registered as {@code <fluid>_bucket} like TFMG's. */
public final class FluidContainers {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, CnaAdditions.MOD_ID);
    public static final List<DeferredHolder<Item, FluidContainerItem>> ALL = new ArrayList<>();

    private FluidContainers() {}

    public static DeferredHolder<Item, FluidContainerItem> add(String fluidName, Supplier<? extends Fluid> fluid) {
        DeferredHolder<Item, FluidContainerItem> item = ITEMS.register(fluidName + "_bucket",
                () -> new FluidContainerItem(fluid.get(), new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1)));
        ALL.add(item);
        return item;
    }

    /** Call once the fluid classes are loaded, so that their containers are in the list. */
    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        modBus.addListener(FluidContainers::registerCapabilities);
    }

    // NeoForge gives this only to plain BucketItems by itself.
    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        for (var item : ALL) event.registerItem(Capabilities.FluidHandler.ITEM, (stack, ctx) -> new FluidBucketWrapper(stack), item.get());
    }
}
