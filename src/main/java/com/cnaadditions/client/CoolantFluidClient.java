package com.cnaadditions.client;

import com.cnaadditions.coolant.CoolantFluids;
import com.cnaadditions.fuel.FluidContainers;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/** Client looks of the mod's fluids (hot coolants, process liquids): the water texture, tinted (they only show inside pipes and tanks). */
public final class CoolantFluidClient {
    private static final ResourceLocation STILL = ResourceLocation.withDefaultNamespace("block/water_still");
    private static final ResourceLocation FLOW = ResourceLocation.withDefaultNamespace("block/water_flow");

    private CoolantFluidClient() {}

    public static void register(RegisterClientExtensionsEvent event) {
        event.registerFluidType(tinted(0xFFE6E9EC), CoolantFluids.STEAM_TYPE.get());
        event.registerFluidType(tinted(0xFFB08A78), CoolantFluids.HOT_CO2_TYPE.get());
        event.registerFluidType(tinted(0xFFC8E6A0), CoolantFluids.CONTAMINATED_STEAM_TYPE.get());
        event.registerFluidType(tinted(0xFF5C7FD6), CoolantFluids.HEAVY_WATER_TYPE.get());
        event.registerFluidType(tinted(0xFFB4BEE8), CoolantFluids.HOT_HEAVY_WATER_TYPE.get());
        event.registerFluidType(tinted(0xFF8FC4E8), CoolantFluids.PRESSURISED_WATER_TYPE.get());
        event.registerFluidType(tinted(0xFFFF8A5C), CoolantFluids.HOT_NEON_TYPE.get());
        event.registerFluidType(tinted(0xFFF4EEC8), CoolantFluids.HELIUM_TYPE.get());
        event.registerFluidType(tinted(0xFFF0B070), CoolantFluids.HOT_HELIUM_TYPE.get());
        event.registerFluidType(tinted(0xFFD8E4E0), CoolantFluids.COOLANT_SALT_TYPE.get());
        event.registerFluidType(tinted(0xFFFFB050), CoolantFluids.HOT_COOLANT_SALT_TYPE.get());
        for (com.cnaadditions.fuel.ProcessFluids.Entry e : com.cnaadditions.fuel.ProcessFluids.ALL)
            event.registerFluidType(tinted(e.tint), e.type.get());
    }

    /** Buckets and gas tanks show their fluid's colour on the second layer of their model. */
    public static void registerItemColors(RegisterColorHandlersEvent.Item event) {
        // Looked up when drawn: item colours are registered before the fluids' looks are.
        for (var item : FluidContainers.ALL)
            event.register((stack, layer) -> layer == 1 ? IClientFluidTypeExtensions.of(item.get().content).getTintColor() : -1, item.get());
    }

    private static IClientFluidTypeExtensions tinted(int argb) {
        return new IClientFluidTypeExtensions() {
            @Override
            public ResourceLocation getStillTexture() {
                return STILL;
            }

            @Override
            public ResourceLocation getFlowingTexture() {
                return FLOW;
            }

            @Override
            public int getTintColor() {
                return argb;
            }
        };
    }
}
