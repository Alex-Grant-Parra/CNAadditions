package com.cnaadditions.fuel;

import com.cnaadditions.CnaAdditions;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Fluids of the fuel chain. Like the hot coolants they have no block or bucket: they move through Create pipes,
 * basins and tanks.
 * <ul>
 *   <li>Uranyl sulfate solution: the uranium leached out of raw thorium by sulfuric acid, as uranium is recovered from
 *   monazite when its thorium is processed.</li>
 * </ul>
 */
public final class ProcessFluids {
    private static final DeferredRegister<FluidType> TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, CnaAdditions.MOD_ID);
    private static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, CnaAdditions.MOD_ID);

    public static final DeferredHolder<FluidType, FluidType> URANYL_SULFATE_TYPE = TYPES.register("uranyl_sulfate_solution",
            () -> new FluidType(FluidType.Properties.create().descriptionId("fluid." + CnaAdditions.MOD_ID + ".uranyl_sulfate_solution")
                    .density(1100).viscosity(1200).temperature(300).canSwim(false).canDrown(false)));

    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> URANYL_SULFATE =
            FLUIDS.register("uranyl_sulfate_solution", () -> new BaseFlowingFluid.Source(uranylProps()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> FLOWING_URANYL_SULFATE =
            FLUIDS.register("flowing_uranyl_sulfate_solution", () -> new BaseFlowingFluid.Flowing(uranylProps()));

    private ProcessFluids() {}

    private static BaseFlowingFluid.Properties uranylProps() {
        return new BaseFlowingFluid.Properties(URANYL_SULFATE_TYPE, URANYL_SULFATE, FLOWING_URANYL_SULFATE);
    }

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
        FLUIDS.register(modBus);
    }
}
