package com.cnaadditions.coolant;

import com.cnaadditions.CnaAdditions;
import com.cnaadditions.reactor.physics.ReactorType.Coolant;
import com.cnaadditions.fuel.FluidContainerItem;
import com.cnaadditions.fuel.FluidContainers;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Reactor coolants. Cold coolant is water, carbon dioxide from TFMG (read through the {@code c:carbon_dioxide} tag), or
 * this mod's heavy water (made in the Electrolysis Cell; it is also the CANDU moderator in Calandria Tanks). The core
 * turns it into this mod's hot coolant, steam, hot CO2 or hot heavy water, which a Heat Exchanger turns back into cold
 * coolant while handing its heat to CNA heat pipes. These fluids have no block: they live in
 * pipes and tanks, and in the buckets and gas tanks of {@link FluidContainers}.
 */
public final class CoolantFluids {
    private static final DeferredRegister<FluidType> TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, CnaAdditions.MOD_ID);
    private static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, CnaAdditions.MOD_ID);

    public static final TagKey<Fluid> CARBON_DIOXIDE = FluidTags.create(ResourceLocation.fromNamespaceAndPath("c", "carbon_dioxide"));

    public static final DeferredHolder<FluidType, FluidType> STEAM_TYPE = TYPES.register("steam", () -> new FluidType(gas("steam", 373 + 200)));
    public static final DeferredHolder<FluidType, FluidType> HOT_CO2_TYPE = TYPES.register("hot_carbon_dioxide", () -> new FluidType(gas("hot_carbon_dioxide", 273 + 400)));
    public static final DeferredHolder<FluidType, FluidType> HEAVY_WATER_TYPE = TYPES.register("heavy_water", () -> new FluidType(liquid("heavy_water", 300)));
    public static final DeferredHolder<FluidType, FluidType> HOT_HEAVY_WATER_TYPE = TYPES.register("hot_heavy_water", () -> new FluidType(liquid("hot_heavy_water", 273 + 310)));
    /** A PWR's coolant on its way to the Steam Generators: water at 325 C, kept from boiling by the loop's pressure. */
    public static final DeferredHolder<FluidType, FluidType> PRESSURISED_WATER_TYPE = TYPES.register("pressurised_water", () -> new FluidType(liquid("pressurised_water", 273 + 325)));
    public static final DeferredHolder<FluidType, FluidType> CONTAMINATED_STEAM_TYPE = TYPES.register("contaminated_steam", () -> new FluidType(gas("contaminated_steam", 373 + 200)));

    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> STEAM = FLUIDS.register("steam", () -> new BaseFlowingFluid.Source(steamProps()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> FLOWING_STEAM = FLUIDS.register("flowing_steam", () -> new BaseFlowingFluid.Flowing(steamProps()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> HOT_CO2 = FLUIDS.register("hot_carbon_dioxide", () -> new BaseFlowingFluid.Source(hotCo2Props()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> FLOWING_HOT_CO2 = FLUIDS.register("flowing_hot_carbon_dioxide", () -> new BaseFlowingFluid.Flowing(hotCo2Props()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> HEAVY_WATER = FLUIDS.register("heavy_water", () -> new BaseFlowingFluid.Source(heavyWaterProps()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> FLOWING_HEAVY_WATER = FLUIDS.register("flowing_heavy_water", () -> new BaseFlowingFluid.Flowing(heavyWaterProps()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> HOT_HEAVY_WATER = FLUIDS.register("hot_heavy_water", () -> new BaseFlowingFluid.Source(hotHeavyWaterProps()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> FLOWING_HOT_HEAVY_WATER = FLUIDS.register("flowing_hot_heavy_water", () -> new BaseFlowingFluid.Flowing(hotHeavyWaterProps()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> PRESSURISED_WATER = FLUIDS.register("pressurised_water", () -> new BaseFlowingFluid.Source(pressurisedWaterProps()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> FLOWING_PRESSURISED_WATER = FLUIDS.register("flowing_pressurised_water", () -> new BaseFlowingFluid.Flowing(pressurisedWaterProps()));
    /** Steam from a core with a failed fuel assembly: it carries fission products, so steam lines and exchangers radiate. */
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> CONTAMINATED_STEAM = FLUIDS.register("contaminated_steam", () -> new BaseFlowingFluid.Source(contaminatedProps()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> FLOWING_CONTAMINATED_STEAM = FLUIDS.register("flowing_contaminated_steam", () -> new BaseFlowingFluid.Flowing(contaminatedProps()));

    public static final DeferredHolder<Item, FluidContainerItem> STEAM_BUCKET = FluidContainers.add("steam", STEAM);
    public static final DeferredHolder<Item, FluidContainerItem> HOT_CO2_BUCKET = FluidContainers.add("hot_carbon_dioxide", HOT_CO2);
    public static final DeferredHolder<Item, FluidContainerItem> HEAVY_WATER_BUCKET = FluidContainers.add("heavy_water", HEAVY_WATER);
    public static final DeferredHolder<Item, FluidContainerItem> HOT_HEAVY_WATER_BUCKET = FluidContainers.add("hot_heavy_water", HOT_HEAVY_WATER);
    public static final DeferredHolder<Item, FluidContainerItem> PRESSURISED_WATER_BUCKET = FluidContainers.add("pressurised_water", PRESSURISED_WATER);
    public static final DeferredHolder<Item, FluidContainerItem> CONTAMINATED_STEAM_BUCKET = FluidContainers.add("contaminated_steam", CONTAMINATED_STEAM);

    private CoolantFluids() {}

    private static FluidType.Properties gas(String name, int kelvin) {
        return FluidType.Properties.create().descriptionId("fluid." + CnaAdditions.MOD_ID + "." + name)
                .density(-100).viscosity(200).temperature(kelvin).canSwim(false).canDrown(false).canPushEntity(false);
    }

    private static FluidType.Properties liquid(String name, int kelvin) {
        return FluidType.Properties.create().descriptionId("fluid." + CnaAdditions.MOD_ID + "." + name)
                .density(1100).viscosity(1000).temperature(kelvin).canSwim(false).canDrown(false);
    }

    private static BaseFlowingFluid.Properties heavyWaterProps() {
        return new BaseFlowingFluid.Properties(HEAVY_WATER_TYPE, HEAVY_WATER, FLOWING_HEAVY_WATER).bucket(HEAVY_WATER_BUCKET);
    }

    private static BaseFlowingFluid.Properties hotHeavyWaterProps() {
        return new BaseFlowingFluid.Properties(HOT_HEAVY_WATER_TYPE, HOT_HEAVY_WATER, FLOWING_HOT_HEAVY_WATER).bucket(HOT_HEAVY_WATER_BUCKET);
    }

    private static BaseFlowingFluid.Properties pressurisedWaterProps() {
        return new BaseFlowingFluid.Properties(PRESSURISED_WATER_TYPE, PRESSURISED_WATER, FLOWING_PRESSURISED_WATER).bucket(PRESSURISED_WATER_BUCKET);
    }

    /** True for heavy water (cold): the CANDU coolant and moderator. */
    public static boolean isHeavyWater(FluidStack stack) {
        return !stack.isEmpty() && stack.getFluid().isSame(HEAVY_WATER.get());
    }

    private static BaseFlowingFluid.Properties steamProps() {
        return new BaseFlowingFluid.Properties(STEAM_TYPE, STEAM, FLOWING_STEAM).bucket(STEAM_BUCKET);
    }

    private static BaseFlowingFluid.Properties contaminatedProps() {
        return new BaseFlowingFluid.Properties(CONTAMINATED_STEAM_TYPE, CONTAMINATED_STEAM, FLOWING_CONTAMINATED_STEAM).bucket(CONTAMINATED_STEAM_BUCKET);
    }

    private static BaseFlowingFluid.Properties hotCo2Props() {
        return new BaseFlowingFluid.Properties(HOT_CO2_TYPE, HOT_CO2, FLOWING_HOT_CO2).bucket(HOT_CO2_BUCKET);
    }

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
        FLUIDS.register(modBus);
    }

    /** The coolant a cold fluid is, or NONE when it is no coolant. */
    public static Coolant coldKind(FluidStack stack) {
        if (stack.isEmpty()) return Coolant.NONE;
        if (isHeavyWater(stack)) return Coolant.HEAVY_WATER;
        if (stack.is(Tags.Fluids.WATER)) return Coolant.WATER;
        if (stack.is(CARBON_DIOXIDE)) return Coolant.CARBON_DIOXIDE;
        return Coolant.NONE;
    }

    /** The coolant a hot fluid came from, or NONE when it is no hot coolant. */
    public static Coolant hotKind(FluidStack stack) {
        if (stack.isEmpty()) return Coolant.NONE;
        if (stack.getFluid().isSame(STEAM.get())) return Coolant.WATER;
        if (stack.getFluid().isSame(CONTAMINATED_STEAM.get())) return Coolant.WATER;
        if (stack.getFluid().isSame(HOT_CO2.get())) return Coolant.CARBON_DIOXIDE;
        if (stack.getFluid().isSame(HOT_HEAVY_WATER.get())) return Coolant.HEAVY_WATER;
        if (stack.getFluid().isSame(PRESSURISED_WATER.get())) return Coolant.PRESSURISED_WATER;
        return Coolant.NONE;
    }

    /** Hot coolant made from the given coolant. */
    public static Fluid hot(Coolant coolant) {
        return switch (coolant) {
            case WATER -> STEAM.get();
            case CARBON_DIOXIDE -> HOT_CO2.get();
            case HEAVY_WATER -> HOT_HEAVY_WATER.get();
            case PRESSURISED_WATER -> PRESSURISED_WATER.get();
            case NONE -> Fluids.EMPTY;
        };
    }

    /** Cold coolant a Heat Exchanger gives back: water, heavy water, or the first carbon dioxide in the tag (TFMG's). */
    @Nullable
    public static Fluid cold(Coolant coolant) {
        return switch (coolant) {
            case WATER, PRESSURISED_WATER -> Fluids.WATER;
            case HEAVY_WATER -> HEAVY_WATER.get();
            case CARBON_DIOXIDE -> {
                Fluid first = null;
                for (Holder<Fluid> f : BuiltInRegistries.FLUID.getTagOrEmpty(CARBON_DIOXIDE)) {
                    if (f.value().isSource(f.value().defaultFluidState())) yield f.value();
                    if (first == null) first = f.value();
                }
                yield first;
            }
            case NONE -> null;
        };
    }
}
