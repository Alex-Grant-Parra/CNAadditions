package com.cnaadditions.client;

import com.cnaadditions.coolant.CoolantFluids;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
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
        for (com.cnaadditions.fuel.ProcessFluids.Entry e : com.cnaadditions.fuel.ProcessFluids.ALL)
            event.registerFluidType(tinted(e.tint), e.type.get());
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
