package com.cnaadditions.fuel;

import com.cnaadditions.CnaAdditions;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Fluids of the fuel chain. Like the hot coolants they have no block: they move through Create pipes,
 * basins and tanks, or in the buckets and gas tanks of {@link FluidContainers}.
 * <ul>
 *   <li>Uranyl sulfate solution: the uranium leached out of raw thorium by sulfuric acid, as uranium is recovered from
 *   monazite when its thorium is processed.</li>
 *   <li>Hydrogen fluoride and fluorine: HF from bone meal and sulfuric acid (as fluorine is won from phosphate rock),
 *   F2 from HF in the Electrolysis Cell.</li>
 *   <li>Dissolved fuel: cooled spent fuel in acid, one fluid per kind of fuel because each gives back something else;
 *   and the fission product waste left when its uranium and thorium are taken out.</li>
 *   <li>Uranium hexafluoride, one fluid per enrichment grade: natural feed, LEU product and depleted tails.</li>
 * </ul>
 */
public final class ProcessFluids {
    private static final DeferredRegister<FluidType> TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, CnaAdditions.MOD_ID);
    private static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, CnaAdditions.MOD_ID);
    /** Every fluid here with its tint, for the client. */
    public static final List<Entry> ALL = new ArrayList<>();

    public static final Entry URANYL_SULFATE = liquid("uranyl_sulfate_solution", 1100, 300, 0xFFD6C83A);
    public static final Entry HYDROGEN_FLUORIDE = liquid("hydrogen_fluoride", 1000, 290, 0xFFD8E8EC);
    public static final Entry FLUORINE = gas("fluorine", 300, 0xFFE2E07A);
    public static final Entry UF6 = gas("uranium_hexafluoride", 340, 0xFFE8E4D0);
    public static final Entry LEU2_UF6 = gas("leu2_uranium_hexafluoride", 340, 0xFFD0E6C8);
    public static final Entry LEU45_UF6 = gas("leu45_uranium_hexafluoride", 340, 0xFFA8DCC0);
    public static final Entry LEU12_UF6 = gas("leu12_uranium_hexafluoride", 340, 0xFF7CCFB8);
    public static final Entry DEPLETED_UF6 = gas("depleted_uranium_hexafluoride", 340, 0xFFA8A8A0);
    public static final Entry DISSOLVED_NATURAL = liquid("dissolved_natural_uranium_fuel", 1300, 320, 0xFFB7B23C);
    public static final Entry DISSOLVED_LEU2 = liquid("dissolved_leu2_fuel", 1300, 320, 0xFF9DBB45);
    public static final Entry DISSOLVED_LEU45 = liquid("dissolved_leu45_fuel", 1300, 320, 0xFF6FB85A);
    public static final Entry DISSOLVED_LEU12 = liquid("dissolved_leu12_fuel", 1300, 320, 0xFF3FA88A);
    public static final Entry DISSOLVED_THORIUM = liquid("dissolved_thorium_fuel", 1300, 320, 0xFF7FA6A0);
    public static final Entry DISSOLVED_IRRADIATED_THORIUM = liquid("dissolved_irradiated_thorium", 1300, 320, 0xFF8E9AA8);
    public static final Entry FISSION_PRODUCT_WASTE = liquid("fission_product_waste", 1400, 350, 0xFF6B4A1E);
    /** Tritium taken out of CANDU heavy water by a Tritium Removal Unit. */
    public static final Entry TRITIUM = gas("tritium", 290, 0xFFC8F5B4);
    /** Beryl powder dissolved by hydrogen fluoride: beryllium fluoride in solution, dried to BeF2 in a heated basin. */
    public static final Entry BERYLLIUM_FLUORIDE_SOLUTION = liquid("beryllium_fluoride_solution", 1200, 320, 0xFFB8E6D0);

    /** A registered fluid: its type and its source and flowing forms. */
    public static final class Entry {
        public final DeferredHolder<FluidType, FluidType> type;
        public final DeferredHolder<Fluid, BaseFlowingFluid.Source> source;
        public final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> flowing;
        /** Its bucket, or its tank when it is a gas. */
        public final DeferredHolder<Item, FluidContainerItem> bucket;
        public final int tint;

        private Entry(String name, FluidType.Properties props, int tint) {
            this.tint = tint;
            type = TYPES.register(name, () -> new FluidType(props.descriptionId("fluid." + CnaAdditions.MOD_ID + "." + name)));
            source = FLUIDS.register(name, () -> new BaseFlowingFluid.Source(props()));
            flowing = FLUIDS.register("flowing_" + name, () -> new BaseFlowingFluid.Flowing(props()));
            bucket = FluidContainers.add(name, this::get);
            ALL.add(this);
        }

        private BaseFlowingFluid.Properties props() {
            return new BaseFlowingFluid.Properties(type, source, flowing).bucket(bucket);
        }

        public Fluid get() {
            return source.get();
        }
    }

    private ProcessFluids() {}

    private static Entry liquid(String name, int density, int kelvin, int tint) {
        return new Entry(name, FluidType.Properties.create().density(density).viscosity(1200).temperature(kelvin)
                .canSwim(false).canDrown(false), tint);
    }

    private static Entry gas(String name, int kelvin, int tint) {
        return new Entry(name, FluidType.Properties.create().density(-100).viscosity(200).temperature(kelvin)
                .canSwim(false).canDrown(false).canPushEntity(false), tint);
    }

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
        FLUIDS.register(modBus);
    }
}
