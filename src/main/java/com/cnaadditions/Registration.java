package com.cnaadditions;

import com.cnaadditions.coolant.CalandriaBlock;
import com.cnaadditions.coolant.CalandriaBlockEntity;
import com.cnaadditions.coolant.CoolantFluids;
import com.cnaadditions.coolant.CoolantPortBlock;
import com.cnaadditions.coolant.CoolantPortBlockEntity;
import com.cnaadditions.coolant.EmergencyRadiatorBlock;
import com.cnaadditions.coolant.EmergencyRadiatorBlockEntity;
import com.cnaadditions.coolant.HeatExchangerBlock;
import com.cnaadditions.coolant.HeatExchangerBlockEntity;
import com.cnaadditions.enrichment.ElectrolysisCellBlock;
import com.cnaadditions.enrichment.ElectrolysisCellBlockEntity;
import com.cnaadditions.enrichment.GasCentrifugeBlock;
import com.cnaadditions.enrichment.GasCentrifugeBlockEntity;
import com.cnaadditions.fuel.FuelAssemblyItem;
import com.simibubi.create.api.stress.BlockStressValues;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import com.cnaadditions.fuel.FluidContainers;
import com.cnaadditions.fuel.SpentFuelRackBlock;
import com.cnaadditions.fuel.SpentFuelRackBlockEntity;
import com.cnaadditions.fuel.ProcessFluids;
import com.cnaadditions.pressure.PressureVesselBlock;
import com.cnaadditions.pressure.PressuriserBlock;
import com.cnaadditions.pressure.PressuriserBlockEntity;
import com.cnaadditions.pressure.ReliefValveBlock;
import com.cnaadditions.pressure.ReliefValveBlockEntity;
import com.cnaadditions.pressure.SteamGeneratorBlock;
import com.cnaadditions.pressure.SteamGeneratorBlockEntity;
import com.cnaadditions.reactor.physics.FuelKind;
import com.cnaadditions.pebble.PebbleHopperBlock;
import com.cnaadditions.pebble.PebbleHopperBlockEntity;
import com.cnaadditions.pebble.PebbleOutletBlock;
import com.cnaadditions.pebble.PebbleOutletBlockEntity;
import com.cnaadditions.msr.FrozenSaltBlock;
import com.cnaadditions.msr.FrozenSaltBlockEntity;
import com.cnaadditions.msr.SaltContent;
import com.cnaadditions.msr.CalutronBlock;
import com.cnaadditions.msr.CalutronBlockEntity;
import com.cnaadditions.msr.FreezePlugBlock;
import com.cnaadditions.msr.OffGasTankBlock;
import com.cnaadditions.msr.OffGasTankBlockEntity;
import com.cnaadditions.msr.PrimaryExchangerBlock;
import com.cnaadditions.msr.PrimaryExchangerBlockEntity;
import com.cnaadditions.msr.SaltFeedPortBlock;
import com.cnaadditions.msr.SaltFeedPortBlockEntity;
import com.cnaadditions.msr.SaltPart;
import com.cnaadditions.msr.SaltPartBlock;
import com.cnaadditions.msr.SaltPipeBlock;
import com.cnaadditions.msr.SaltProcessorBlock;
import com.cnaadditions.msr.SaltProcessorBlockEntity;
import com.cnaadditions.msr.SaltPumpBlock;
import com.cnaadditions.msr.SaltPumpBlockEntity;
import com.simibubi.create.content.processing.sequenced.SequencedAssemblyItem;
import com.cnaadditions.reactor.control.ControlRodBlock;
import com.cnaadditions.reactor.control.ControlRodBlockEntity;
import com.cnaadditions.reactor.control.GraphiteBlock;
import com.cnaadditions.reactor.control.NeutronDetectorBlock;
import com.cnaadditions.reactor.control.NeutronDetectorBlockEntity;
import com.cnaadditions.reactor.control.OverridePanelBlock;
import com.cnaadditions.reactor.control.OverridePanelBlockEntity;
import com.cnaadditions.reactor.control.ReactorControllerBlock;
import com.cnaadditions.reactor.control.ReactorControllerBlockEntity;
import com.cnaadditions.reactor.physics.RodType;
import com.cnaadditions.siren.SirenBlock;
import com.cnaadditions.siren.SirenBlockEntity;
import com.cnaadditions.tritium.TritiumRemovalUnitBlock;
import com.cnaadditions.tritium.TritiumRemovalUnitBlockEntity;
import com.cnaadditions.waste.WasteCaskBlock;
import com.cnaadditions.waste.WasteCaskBlockEntity;
import com.mojang.serialization.Codec;
import java.util.function.Function;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class Registration {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CnaAdditions.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CnaAdditions.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CnaAdditions.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CnaAdditions.MOD_ID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, CnaAdditions.MOD_ID);
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, CnaAdditions.MOD_ID);

    /** Ticks of full-power life left in a fuel assembly. Absent means fresh. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> FUEL_REMAINING =
            COMPONENTS.registerComponentType("fuel_remaining", b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    /** Ticks under water until a used assembly has cooled. Absent means it has not started to (or is fresh). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> COOLING_LEFT =
            COMPONENTS.registerComponentType("cooling_left", b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    /** Fuel damage taken under the Overpower override, in ticks weighted by how far above 100% (1 at 150%). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> FUEL_DAMAGE =
            COMPONENTS.registerComponentType("fuel_damage", b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    /** Nickel alloy (the stand-in for Hastelloy-N) every part of a molten salt loop is made of. */
    /** What a Frozen Fuel Salt block holds. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<SaltContent>> SALT_CONTENT =
            COMPONENTS.registerComponentType("salt_content", b -> b.persistent(SaltContent.CODEC)
                    .networkSynchronized(ByteBufCodecs.fromCodec(SaltContent.CODEC)));

    private static BlockBehaviour.Properties nickelAlloy() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_WHITE).strength(6f, 8f).requiresCorrectToolForDrops().sound(SoundType.NETHERITE_BLOCK);
    }

    private static BlockBehaviour.Properties metal() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(5f, 6f).requiresCorrectToolForDrops().sound(SoundType.NETHERITE_BLOCK);
    }

    public static final DeferredBlock<ReactorControllerBlock> REACTOR_CONTROLLER =
            block("reactor_controller", p -> new ReactorControllerBlock(p.lightLevel(s -> 4)));
    public static final DeferredBlock<ControlRodBlock> GRAPHITE_TIPPED_CONTROL_ROD =
            block("graphite_tipped_control_rod", p -> new ControlRodBlock(RodType.GRAPHITE_TIPPED, p));
    public static final DeferredBlock<ControlRodBlock> BORON_CARBIDE_CONTROL_ROD =
            block("boron_carbide_control_rod", p -> new ControlRodBlock(RodType.BORON_CARBIDE, p));
    public static final DeferredBlock<NeutronDetectorBlock> NEUTRON_DETECTOR =
            block("neutron_detector", NeutronDetectorBlock::new);

    public static final DeferredBlock<OverridePanelBlock> OPERATOR_OVERRIDE_PANEL = block("operator_override_panel", OverridePanelBlock::new,
            metal().isRedstoneConductor((s, l, pos) -> false));
    public static final DeferredBlock<Block> HYDROGEN_RECOMBINER = block("hydrogen_recombiner", Block::new, metal().noOcclusion());
    public static final DeferredBlock<Block> RADIOACTIVE_GRAPHITE_DEBRIS = block("radioactive_graphite_debris", Block::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(2f, 6f).requiresCorrectToolForDrops().sound(SoundType.STONE));
    public static final DeferredBlock<Block> FUEL_DEBRIS = block("fuel_debris", Block::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_GREEN).strength(4f, 6f).requiresCorrectToolForDrops().sound(SoundType.NETHERITE_BLOCK));

    public static final DeferredBlock<GraphiteBlock> GRAPHITE_BLOCK = block("graphite_block", GraphiteBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(3f, 6f).requiresCorrectToolForDrops().sound(SoundType.STONE));
    public static final DeferredBlock<CoolantPortBlock> COOLANT_PORT = block("coolant_port", CoolantPortBlock::new);
    public static final DeferredBlock<CalandriaBlock> CALANDRIA_TANK = block("calandria_tank", CalandriaBlock::new);
    public static final DeferredBlock<HeatExchangerBlock> HEAT_EXCHANGER = block("heat_exchanger", HeatExchangerBlock::new);
    public static final DeferredBlock<EmergencyRadiatorBlock> EMERGENCY_RADIATOR = block("emergency_radiator", EmergencyRadiatorBlock::new);
    public static final DeferredBlock<TritiumRemovalUnitBlock> TRITIUM_REMOVAL_UNIT = block("tritium_removal_unit", TritiumRemovalUnitBlock::new,
            metal().noOcclusion());
    /** Glass filled with a little tritium gas: its beta particles make the phosphor glow, with no power, for years. */
    public static final DeferredBlock<Block> TRITIUM_LAMP = block("tritium_lamp", Block::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GREEN).strength(0.3f).sound(SoundType.GLASS).lightLevel(s -> 10).noOcclusion());

    // PWR: the sealed vessel and what keeps, relieves and uses its pressure.
    public static final DeferredBlock<PressureVesselBlock> PRESSURE_VESSEL = block("pressure_vessel", PressureVesselBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(8f, 12f).requiresCorrectToolForDrops().sound(SoundType.NETHERITE_BLOCK));
    public static final DeferredBlock<PressuriserBlock> PRESSURISER = block("pressuriser", PressuriserBlock::new);
    public static final DeferredBlock<ReliefValveBlock> RELIEF_VALVE = block("relief_valve", ReliefValveBlock::new);
    public static final DeferredBlock<SteamGeneratorBlock> STEAM_GENERATOR = block("steam_generator", SteamGeneratorBlock::new);
    // Pebble bed: fuel pebbles go in at the top of each column of channels and leave at the bottom.
    public static final DeferredBlock<PebbleHopperBlock> PEBBLE_HOPPER = block("pebble_hopper", PebbleHopperBlock::new);
    public static final DeferredBlock<PebbleOutletBlock> PEBBLE_OUTLET = block("pebble_outlet", PebbleOutletBlock::new);

    // Molten salt reactor: the Core Vessel, its salt loop, the drain system, and the Calutron.
    public static final DeferredBlock<SaltPartBlock> CORE_VESSEL_WALL = block("core_vessel_wall", p -> new SaltPartBlock(SaltPart.Kind.VESSEL_WALL, p),
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GRAY).strength(8f, 12f).requiresCorrectToolForDrops().sound(SoundType.NETHERITE_BLOCK));
    public static final DeferredBlock<SaltPartBlock> SEALED_GRAPHITE_BLOCK = block("sealed_graphite_block", p -> new SaltPartBlock(SaltPart.Kind.SEALED_GRAPHITE, p),
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(3f, 6f).requiresCorrectToolForDrops().sound(SoundType.STONE));
    public static final DeferredBlock<SaltPartBlock> SALT_PORT = block("salt_port", p -> new SaltPartBlock(SaltPart.Kind.SALT_PORT, p), nickelAlloy());
    public static final DeferredBlock<SaltPartBlock> ROD_THIMBLE = block("rod_thimble", p -> new SaltPartBlock(SaltPart.Kind.ROD_THIMBLE, p), nickelAlloy());
    public static final DeferredBlock<SaltPipeBlock> SALT_PIPE = block("salt_pipe", SaltPipeBlock::new, nickelAlloy().noOcclusion());
    public static final DeferredBlock<SaltPumpBlock> SALT_PUMP = block("salt_pump", SaltPumpBlock::new, nickelAlloy().noOcclusion());
    public static final DeferredBlock<PrimaryExchangerBlock> PRIMARY_EXCHANGER = block("primary_exchanger", PrimaryExchangerBlock::new, nickelAlloy());
    public static final DeferredBlock<FreezePlugBlock> FREEZE_PLUG = block("freeze_plug", FreezePlugBlock::new, nickelAlloy());
    public static final DeferredBlock<SaltPartBlock> DRAIN_TANK = block("drain_tank", p -> new SaltPartBlock(SaltPart.Kind.DRAIN_TANK, p), nickelAlloy());
    public static final DeferredBlock<SaltPartBlock> SALT_HEATER = block("salt_heater", p -> new SaltPartBlock(SaltPart.Kind.SALT_HEATER, p), nickelAlloy());
    public static final DeferredBlock<SaltPartBlock> SPARGER = block("sparger", p -> new SaltPartBlock(SaltPart.Kind.SPARGER, p), nickelAlloy());
    public static final DeferredBlock<OffGasTankBlock> OFF_GAS_TANK = block("off_gas_tank", OffGasTankBlock::new, nickelAlloy());
    public static final DeferredBlock<SaltFeedPortBlock> FEED_PORT = block("feed_port", SaltFeedPortBlock::new, nickelAlloy());
    /** Breeding: the unit that treats a side stream of the salt, and the tanks protactinium decays in. */
    public static final DeferredBlock<SaltProcessorBlock> SALT_PROCESSOR = block("salt_processor", SaltProcessorBlock::new, nickelAlloy());
    public static final DeferredBlock<SaltPartBlock> DECAY_TANK = block("decay_tank", p -> new SaltPartBlock(SaltPart.Kind.DECAY_TANK, p), nickelAlloy());
    /** Fuel salt spilled from a broken loop, frozen solid: as radioactive as corium. */
    public static final DeferredBlock<FrozenSaltBlock> FROZEN_FUEL_SALT = block("frozen_fuel_salt", FrozenSaltBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GREEN).strength(3f, 6f).requiresCorrectToolForDrops().sound(SoundType.GLASS).lightLevel(s -> 3));
    public static final DeferredBlock<CalutronBlock> CALUTRON = block("calutron", CalutronBlock::new, nickelAlloy().noOcclusion());

    public static final DeferredBlock<SirenBlock> SIREN = block("siren", SirenBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).strength(2f, 6f).sound(SoundType.METAL));
    public static final DeferredHolder<SoundEvent, SoundEvent> SIREN_SOUND = SOUNDS.register("block.siren",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(CnaAdditions.MOD_ID, "block.siren")));

    public static final DeferredBlock<ElectrolysisCellBlock> ELECTROLYSIS_CELL = block("electrolysis_cell", ElectrolysisCellBlock::new);
    public static final DeferredBlock<GasCentrifugeBlock> GAS_CENTRIFUGE = block("gas_centrifuge", GasCentrifugeBlock::new,
            metal().noOcclusion());
    public static final DeferredBlock<Block> DEPLETED_URANIUM_BLOCK = block("depleted_uranium_block", Block::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(10f, 1200f).requiresCorrectToolForDrops().sound(SoundType.NETHERITE_BLOCK));

    public static final DeferredBlock<SpentFuelRackBlock> SPENT_FUEL_RACK = block("spent_fuel_rack", SpentFuelRackBlock::new, metal().noOcclusion());
    public static final DeferredBlock<Block> VITRIFIED_WASTE_BLOCK = block("vitrified_waste_block", Block::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(5f, 1200f).requiresCorrectToolForDrops().sound(SoundType.GLASS));
    public static final DeferredBlock<Block> CLADDING_SCRAP_BLOCK = block("cladding_scrap_block", Block::new);

    /** Waste grades: the Vitrified Waste Block is High, Cladding Scrap is Intermediate, this is Low, Dark Glass is inert. */
    public static final DeferredBlock<Block> LOW_LEVEL_WASTE_BLOCK = block("low_level_waste_block", Block::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).strength(3f, 6f).requiresCorrectToolForDrops().sound(SoundType.STONE));
    public static final DeferredBlock<Block> DARK_GLASS = block("dark_glass", Block::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(0.3f).sound(SoundType.GLASS));
    public static final DeferredBlock<WasteCaskBlock> WASTE_CASK = block("waste_cask", WasteCaskBlock::new);

    // Boron, from volcanic rock, for the Boron Carbide Control Rod.
    public static final DeferredHolder<Item, Item> BORIC_ACID = item("boric_acid");
    public static final DeferredHolder<Item, Item> BORON_OXIDE = item("boron_oxide");
    public static final DeferredHolder<Item, Item> BORON_CARBIDE = item("boron_carbide");

    public static final DeferredHolder<Item, Item> GRAPHITE = ITEMS.register("graphite", () -> new Item(new Item.Properties()));

    // Molten salt chemistry: beryllium from emeralds, lithium-7 from the Calutron, FLiBe salts, nickel alloy.
    public static final DeferredHolder<Item, Item> BERYL_POWDER = item("beryl_powder");
    public static final DeferredHolder<Item, Item> BERYLLIUM_FLUORIDE = item("beryllium_fluoride");
    public static final DeferredHolder<Item, Item> LITHIUM_7 = item("lithium_7");
    public static final DeferredHolder<Item, Item> LITHIUM_6 = item("lithium_6");
    public static final DeferredHolder<Item, Item> LITHIUM_7_FLUORIDE = item("lithium_7_fluoride");
    public static final DeferredHolder<Item, Item> LITHIUM_FLUORIDE = item("lithium_fluoride");
    public static final DeferredHolder<Item, Item> THORIUM_TETRAFLUORIDE = item("thorium_tetrafluoride");
    public static final DeferredHolder<Item, Item> LEU12_URANIUM_TETRAFLUORIDE = item("leu12_uranium_tetrafluoride");
    public static final DeferredHolder<Item, Item> HEU33_URANIUM_TETRAFLUORIDE = item("heu33_uranium_tetrafluoride");
    public static final DeferredHolder<Item, Item> NICKEL_ALLOY_INGOT = item("nickel_alloy_ingot");
    public static final DeferredHolder<Item, Item> NICKEL_ALLOY_SHEET = item("nickel_alloy_sheet");
    public static final DeferredHolder<Item, Item> CARRIER_SALT = item("carrier_salt");
    public static final DeferredHolder<Item, Item> THORIUM_SALT = item("thorium_salt");
    public static final DeferredHolder<Item, Item> U233_FUEL_SALT = item("u233_fuel_salt");
    public static final DeferredHolder<Item, Item> HEU33_FUEL_SALT = item("heu33_fuel_salt");
    public static final DeferredHolder<Item, Item> U233_ENRICHING_CAPSULE = item("u233_enriching_capsule");
    public static final DeferredHolder<Item, Item> HEU33_ENRICHING_CAPSULE = item("heu33_enriching_capsule");

    public static final DeferredHolder<Item, FuelAssemblyItem> LEGACY_FUEL_ASSEMBLY =
            ITEMS.register("legacy_fuel_assembly", () -> new FuelAssemblyItem(FuelKind.LEGACY, new Item.Properties()));

    // Mined uranium: ore -> Create's Crushed Raw Uranium -> leach -> uranyl sulfate, where the thorium chain joins.
    public static final DeferredBlock<Block> URANIUM_ORE = block("uranium_ore", Block::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(3f, 3f).requiresCorrectToolForDrops().sound(SoundType.STONE));
    public static final DeferredBlock<Block> DEEPSLATE_URANIUM_ORE = block("deepslate_uranium_ore", Block::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE).strength(4.5f, 3f).requiresCorrectToolForDrops().sound(SoundType.DEEPSLATE));
    public static final DeferredBlock<Block> RAW_URANIUM_BLOCK = block("raw_uranium_block", Block::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).strength(5f, 6f).requiresCorrectToolForDrops().sound(SoundType.STONE));
    public static final DeferredHolder<Item, Item> RAW_URANIUM = item("raw_uranium");
    public static final DeferredHolder<Item, Item> URANIUM_INGOT = item("uranium_ingot");

    // Uranium chain: raw thorium -> leach -> uranyl sulfate -> yellowcake -> U3O8 -> UO2 -> pellets -> rods -> assembly.
    public static final DeferredHolder<Item, Item> LEACHED_THORIUM = item("leached_thorium");
    public static final DeferredHolder<Item, Item> YELLOWCAKE = item("yellowcake");
    public static final DeferredHolder<Item, Item> TRIURANIUM_OCTOXIDE = item("triuranium_octoxide");
    public static final DeferredHolder<Item, Item> URANIUM_DIOXIDE = item("uranium_dioxide");
    public static final DeferredHolder<Item, Item> GREEN_FUEL_PELLET = item("green_fuel_pellet");
    public static final DeferredHolder<Item, Item> URANIUM_FUEL_PELLET = item("uranium_fuel_pellet");
    public static final DeferredHolder<Item, Item> CLADDING_TUBE = item("cladding_tube");
    public static final DeferredHolder<Item, SequencedAssemblyItem> INCOMPLETE_URANIUM_FUEL_ROD =
            ITEMS.register("incomplete_uranium_fuel_rod", () -> new SequencedAssemblyItem(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> URANIUM_FUEL_ROD = item("uranium_fuel_rod");
    public static final DeferredHolder<Item, FuelAssemblyItem> NATURAL_URANIUM_FUEL_ASSEMBLY =
            ITEMS.register("natural_uranium_fuel_assembly", () -> new FuelAssemblyItem(FuelKind.NATURAL_URANIUM, new Item.Properties()));

    // Conversion and enrichment: UO2 -> UF4 -> UF6 -> centrifuges -> LEU UF6 -> LEU UO2 -> pellets -> rods -> assembly.
    public static final DeferredHolder<Item, Item> URANIUM_TETRAFLUORIDE = item("uranium_tetrafluoride");
    public static final DeferredHolder<Item, Item> DEPLETED_URANIUM_OXIDE = item("depleted_uranium_oxide");
    public static final DeferredHolder<Item, Item> LEU2_URANIUM_DIOXIDE = item("leu2_uranium_dioxide");
    public static final DeferredHolder<Item, Item> LEU2_GREEN_FUEL_PELLET = item("leu2_green_fuel_pellet");
    public static final DeferredHolder<Item, Item> LEU2_FUEL_PELLET = item("leu2_fuel_pellet");
    public static final DeferredHolder<Item, SequencedAssemblyItem> INCOMPLETE_LEU2_FUEL_ROD =
            ITEMS.register("incomplete_leu2_fuel_rod", () -> new SequencedAssemblyItem(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> LEU2_FUEL_ROD = item("leu2_fuel_rod");
    public static final DeferredHolder<Item, FuelAssemblyItem> LEU2_FUEL_ASSEMBLY =
            ITEMS.register("leu2_fuel_assembly", () -> new FuelAssemblyItem(FuelKind.LEU_2, new Item.Properties()));

    public static final DeferredHolder<Item, Item> LEU45_URANIUM_DIOXIDE = item("leu45_uranium_dioxide");
    public static final DeferredHolder<Item, Item> LEU45_GREEN_FUEL_PELLET = item("leu45_green_fuel_pellet");
    public static final DeferredHolder<Item, Item> LEU45_FUEL_PELLET = item("leu45_fuel_pellet");
    public static final DeferredHolder<Item, SequencedAssemblyItem> INCOMPLETE_LEU45_FUEL_ROD =
            ITEMS.register("incomplete_leu45_fuel_rod", () -> new SequencedAssemblyItem(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> LEU45_FUEL_ROD = item("leu45_fuel_rod");
    public static final DeferredHolder<Item, FuelAssemblyItem> LEU45_FUEL_ASSEMBLY =
            ITEMS.register("leu45_fuel_assembly", () -> new FuelAssemblyItem(FuelKind.LEU_45, new Item.Properties()));

    // Thorium cycle: Radioactive Thorium -> blanket -> U-233 -> thorium fuel -> U-233 again.
    public static final DeferredHolder<Item, SequencedAssemblyItem> INCOMPLETE_THORIUM_BLANKET_ROD =
            ITEMS.register("incomplete_thorium_blanket_rod", () -> new SequencedAssemblyItem(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> THORIUM_BLANKET_ROD = item("thorium_blanket_rod");
    public static final DeferredHolder<Item, FuelAssemblyItem> THORIUM_BLANKET_ASSEMBLY =
            ITEMS.register("thorium_blanket_assembly", () -> new FuelAssemblyItem(FuelKind.THORIUM_BLANKET, new Item.Properties()));
    public static final DeferredHolder<Item, Item> URANIUM_233_OXIDE = item("uranium_233_oxide");
    public static final DeferredHolder<Item, Item> THORIUM_FUEL_POWDER = item("thorium_fuel_powder");
    public static final DeferredHolder<Item, Item> THORIUM_GREEN_FUEL_PELLET = item("thorium_green_fuel_pellet");
    public static final DeferredHolder<Item, Item> THORIUM_FUEL_PELLET = item("thorium_fuel_pellet");
    public static final DeferredHolder<Item, SequencedAssemblyItem> INCOMPLETE_THORIUM_FUEL_ROD =
            ITEMS.register("incomplete_thorium_fuel_rod", () -> new SequencedAssemblyItem(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> THORIUM_FUEL_ROD = item("thorium_fuel_rod");
    public static final DeferredHolder<Item, FuelAssemblyItem> THORIUM_FUEL_ASSEMBLY =
            ITEMS.register("thorium_fuel_assembly", () -> new FuelAssemblyItem(FuelKind.THORIUM_U233, new Item.Properties()));

    // CANDU bundles: two fuel rods each, pushed end to end through a heavy-water core's pressure tubes.
    public static final DeferredHolder<Item, FuelAssemblyItem> NATURAL_URANIUM_FUEL_BUNDLE =
            ITEMS.register("natural_uranium_fuel_bundle", () -> new FuelAssemblyItem(FuelKind.CANDU_NATURAL, new Item.Properties()));
    public static final DeferredHolder<Item, FuelAssemblyItem> THORIUM_FUEL_BUNDLE =
            ITEMS.register("thorium_fuel_bundle", () -> new FuelAssemblyItem(FuelKind.CANDU_THORIUM, new Item.Properties()));
    public static final DeferredHolder<Item, FuelAssemblyItem> THORIUM_BLANKET_BUNDLE =
            ITEMS.register("thorium_blanket_bundle", () -> new FuelAssemblyItem(FuelKind.CANDU_BLANKET, new Item.Properties()));

    // Pebble-bed fuel: fuel kernels coated into particles, the particles pressed into graphite spheres and fired.
    public static final DeferredHolder<Item, Item> LEU12_URANIUM_DIOXIDE = item("leu12_uranium_dioxide");
    public static final DeferredHolder<Item, Item> LEU12_COATED_PARTICLES = item("leu12_coated_particles");
    public static final DeferredHolder<Item, Item> LEU12_GREEN_FUEL_PEBBLE = item("leu12_green_fuel_pebble");
    public static final DeferredHolder<Item, FuelAssemblyItem> LEU12_FUEL_PEBBLE =
            ITEMS.register("leu12_fuel_pebble", () -> new FuelAssemblyItem(FuelKind.PEBBLE_LEU, new Item.Properties()));
    public static final DeferredHolder<Item, Item> THORIUM_COATED_PARTICLES = item("thorium_coated_particles");
    public static final DeferredHolder<Item, Item> THORIUM_GREEN_FUEL_PEBBLE = item("thorium_green_fuel_pebble");
    public static final DeferredHolder<Item, FuelAssemblyItem> THORIUM_FUEL_PEBBLE =
            ITEMS.register("thorium_fuel_pebble", () -> new FuelAssemblyItem(FuelKind.PEBBLE_THORIUM, new Item.Properties()));

    // Reprocessing: cooled assembly -> chopped fuel + hulls -> dissolved fuel -> recovered material + waste -> glass.
    public static final DeferredHolder<Item, Item> COOLED_LEGACY_FUEL_ASSEMBLY = cooled("cooled_legacy_fuel_assembly");
    public static final DeferredHolder<Item, Item> COOLED_NATURAL_URANIUM_FUEL_ASSEMBLY = cooled("cooled_natural_uranium_fuel_assembly");
    public static final DeferredHolder<Item, Item> COOLED_LEU2_FUEL_ASSEMBLY = cooled("cooled_leu2_fuel_assembly");
    public static final DeferredHolder<Item, Item> COOLED_LEU45_FUEL_ASSEMBLY = cooled("cooled_leu45_fuel_assembly");
    public static final DeferredHolder<Item, Item> COOLED_THORIUM_FUEL_ASSEMBLY = cooled("cooled_thorium_fuel_assembly");
    public static final DeferredHolder<Item, Item> COOLED_THORIUM_BLANKET_ASSEMBLY = cooled("cooled_thorium_blanket_assembly");
    public static final DeferredHolder<Item, Item> COOLED_NATURAL_URANIUM_FUEL_BUNDLE = cooled("cooled_natural_uranium_fuel_bundle");
    public static final DeferredHolder<Item, Item> COOLED_THORIUM_FUEL_BUNDLE = cooled("cooled_thorium_fuel_bundle");
    public static final DeferredHolder<Item, Item> COOLED_THORIUM_BLANKET_BUNDLE = cooled("cooled_thorium_blanket_bundle");
    public static final DeferredHolder<Item, Item> COOLED_LEU12_FUEL_PEBBLE = cooled("cooled_leu12_fuel_pebble");
    public static final DeferredHolder<Item, Item> COOLED_THORIUM_FUEL_PEBBLE = cooled("cooled_thorium_fuel_pebble");
    public static final DeferredHolder<Item, Item> CHOPPED_NATURAL_URANIUM_FUEL = item("chopped_natural_uranium_fuel");
    public static final DeferredHolder<Item, Item> CHOPPED_LEU2_FUEL = item("chopped_leu2_fuel");
    public static final DeferredHolder<Item, Item> CHOPPED_LEU45_FUEL = item("chopped_leu45_fuel");
    public static final DeferredHolder<Item, Item> CRUSHED_LEU12_FUEL = item("crushed_leu12_fuel");
    public static final DeferredHolder<Item, Item> CHOPPED_THORIUM_FUEL = item("chopped_thorium_fuel");
    public static final DeferredHolder<Item, Item> CHOPPED_IRRADIATED_THORIUM = item("chopped_irradiated_thorium");
    public static final DeferredHolder<Item, Item> CLADDING_HULL = item("cladding_hull");
    public static final DeferredHolder<Item, Item> VITRIFIED_WASTE = item("vitrified_waste");

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SpentFuelRackBlockEntity>> SPENT_FUEL_RACK_BE =
            BLOCK_ENTITIES.register("spent_fuel_rack", () -> BlockEntityType.Builder
                    .of((pos, state) -> new SpentFuelRackBlockEntity(Registration.SPENT_FUEL_RACK_BE.get(), pos, state), SPENT_FUEL_RACK.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ReactorControllerBlockEntity>> REACTOR_CONTROLLER_BE =
            BLOCK_ENTITIES.register("reactor_controller", () -> BlockEntityType.Builder
                    .of((pos, state) -> new ReactorControllerBlockEntity(Registration.REACTOR_CONTROLLER_BE.get(), pos, state), REACTOR_CONTROLLER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ControlRodBlockEntity>> CONTROL_ROD_BE =
            BLOCK_ENTITIES.register("control_rod", () -> BlockEntityType.Builder
                    .of((pos, state) -> new ControlRodBlockEntity(Registration.CONTROL_ROD_BE.get(), pos, state), GRAPHITE_TIPPED_CONTROL_ROD.get(), BORON_CARBIDE_CONTROL_ROD.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<NeutronDetectorBlockEntity>> NEUTRON_DETECTOR_BE =
            BLOCK_ENTITIES.register("neutron_detector", () -> BlockEntityType.Builder
                    .of((pos, state) -> new NeutronDetectorBlockEntity(Registration.NEUTRON_DETECTOR_BE.get(), pos, state), NEUTRON_DETECTOR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<OverridePanelBlockEntity>> OVERRIDE_PANEL_BE =
            BLOCK_ENTITIES.register("operator_override_panel", () -> BlockEntityType.Builder
                    .of((pos, state) -> new OverridePanelBlockEntity(Registration.OVERRIDE_PANEL_BE.get(), pos, state), OPERATOR_OVERRIDE_PANEL.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CoolantPortBlockEntity>> COOLANT_PORT_BE =
            BLOCK_ENTITIES.register("coolant_port", () -> BlockEntityType.Builder
                    .of((pos, state) -> new CoolantPortBlockEntity(Registration.COOLANT_PORT_BE.get(), pos, state), COOLANT_PORT.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CalandriaBlockEntity>> CALANDRIA_TANK_BE =
            BLOCK_ENTITIES.register("calandria_tank", () -> BlockEntityType.Builder
                    .of((pos, state) -> new CalandriaBlockEntity(Registration.CALANDRIA_TANK_BE.get(), pos, state), CALANDRIA_TANK.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HeatExchangerBlockEntity>> HEAT_EXCHANGER_BE =
            BLOCK_ENTITIES.register("heat_exchanger", () -> BlockEntityType.Builder
                    .of((pos, state) -> new HeatExchangerBlockEntity(Registration.HEAT_EXCHANGER_BE.get(), pos, state), HEAT_EXCHANGER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EmergencyRadiatorBlockEntity>> EMERGENCY_RADIATOR_BE =
            BLOCK_ENTITIES.register("emergency_radiator", () -> BlockEntityType.Builder
                    .of((pos, state) -> new EmergencyRadiatorBlockEntity(Registration.EMERGENCY_RADIATOR_BE.get(), pos, state), EMERGENCY_RADIATOR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TritiumRemovalUnitBlockEntity>> TRITIUM_REMOVAL_UNIT_BE =
            BLOCK_ENTITIES.register("tritium_removal_unit", () -> BlockEntityType.Builder
                    .of((pos, state) -> new TritiumRemovalUnitBlockEntity(Registration.TRITIUM_REMOVAL_UNIT_BE.get(), pos, state), TRITIUM_REMOVAL_UNIT.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PressuriserBlockEntity>> PRESSURISER_BE =
            BLOCK_ENTITIES.register("pressuriser", () -> BlockEntityType.Builder
                    .of((pos, state) -> new PressuriserBlockEntity(Registration.PRESSURISER_BE.get(), pos, state), PRESSURISER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ReliefValveBlockEntity>> RELIEF_VALVE_BE =
            BLOCK_ENTITIES.register("relief_valve", () -> BlockEntityType.Builder
                    .of((pos, state) -> new ReliefValveBlockEntity(Registration.RELIEF_VALVE_BE.get(), pos, state), RELIEF_VALVE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SteamGeneratorBlockEntity>> STEAM_GENERATOR_BE =
            BLOCK_ENTITIES.register("steam_generator", () -> BlockEntityType.Builder
                    .of((pos, state) -> new SteamGeneratorBlockEntity(Registration.STEAM_GENERATOR_BE.get(), pos, state), STEAM_GENERATOR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PebbleHopperBlockEntity>> PEBBLE_HOPPER_BE =
            BLOCK_ENTITIES.register("pebble_hopper", () -> BlockEntityType.Builder
                    .of((pos, state) -> new PebbleHopperBlockEntity(Registration.PEBBLE_HOPPER_BE.get(), pos, state), PEBBLE_HOPPER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PebbleOutletBlockEntity>> PEBBLE_OUTLET_BE =
            BLOCK_ENTITIES.register("pebble_outlet", () -> BlockEntityType.Builder
                    .of((pos, state) -> new PebbleOutletBlockEntity(Registration.PEBBLE_OUTLET_BE.get(), pos, state), PEBBLE_OUTLET.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SaltPumpBlockEntity>> SALT_PUMP_BE =
            BLOCK_ENTITIES.register("salt_pump", () -> BlockEntityType.Builder
                    .of((pos, state) -> new SaltPumpBlockEntity(Registration.SALT_PUMP_BE.get(), pos, state), SALT_PUMP.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PrimaryExchangerBlockEntity>> PRIMARY_EXCHANGER_BE =
            BLOCK_ENTITIES.register("primary_exchanger", () -> BlockEntityType.Builder
                    .of((pos, state) -> new PrimaryExchangerBlockEntity(Registration.PRIMARY_EXCHANGER_BE.get(), pos, state), PRIMARY_EXCHANGER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SaltProcessorBlockEntity>> SALT_PROCESSOR_BE =
            BLOCK_ENTITIES.register("salt_processor", () -> BlockEntityType.Builder
                    .of((pos, state) -> new SaltProcessorBlockEntity(Registration.SALT_PROCESSOR_BE.get(), pos, state), SALT_PROCESSOR.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<OffGasTankBlockEntity>> OFF_GAS_TANK_BE =
            BLOCK_ENTITIES.register("off_gas_tank", () -> BlockEntityType.Builder
                    .of((pos, state) -> new OffGasTankBlockEntity(Registration.OFF_GAS_TANK_BE.get(), pos, state), OFF_GAS_TANK.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FrozenSaltBlockEntity>> FROZEN_SALT_BE =
            BLOCK_ENTITIES.register("frozen_fuel_salt", () -> BlockEntityType.Builder
                    .of(FrozenSaltBlockEntity::new, FROZEN_FUEL_SALT.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SaltFeedPortBlockEntity>> SALT_FEED_PORT_BE =
            BLOCK_ENTITIES.register("feed_port", () -> BlockEntityType.Builder
                    .of((pos, state) -> new SaltFeedPortBlockEntity(Registration.SALT_FEED_PORT_BE.get(), pos, state), FEED_PORT.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CalutronBlockEntity>> CALUTRON_BE =
            BLOCK_ENTITIES.register("calutron", () -> BlockEntityType.Builder
                    .of((pos, state) -> new CalutronBlockEntity(Registration.CALUTRON_BE.get(), pos, state), CALUTRON.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SirenBlockEntity>> SIREN_BE =
            BLOCK_ENTITIES.register("siren", () -> BlockEntityType.Builder
                    .of((pos, state) -> new SirenBlockEntity(Registration.SIREN_BE.get(), pos, state), SIREN.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ElectrolysisCellBlockEntity>> ELECTROLYSIS_CELL_BE =
            BLOCK_ENTITIES.register("electrolysis_cell", () -> BlockEntityType.Builder
                    .of((pos, state) -> new ElectrolysisCellBlockEntity(Registration.ELECTROLYSIS_CELL_BE.get(), pos, state), ELECTROLYSIS_CELL.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GasCentrifugeBlockEntity>> GAS_CENTRIFUGE_BE =
            BLOCK_ENTITIES.register("gas_centrifuge", () -> BlockEntityType.Builder
                    .of((pos, state) -> new GasCentrifugeBlockEntity(Registration.GAS_CENTRIFUGE_BE.get(), pos, state), GAS_CENTRIFUGE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WasteCaskBlockEntity>> WASTE_CASK_BE =
            BLOCK_ENTITIES.register("waste_cask", () -> BlockEntityType.Builder
                    .of((pos, state) -> new WasteCaskBlockEntity(Registration.WASTE_CASK_BE.get(), pos, state), WASTE_CASK.get()).build(null));

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.cnaadditions"))
            .icon(() -> REACTOR_CONTROLLER.get().asItem().getDefaultInstance())
            .displayItems((params, output) -> {
                output.accept(REACTOR_CONTROLLER.get());
                output.accept(GRAPHITE_TIPPED_CONTROL_ROD.get());
                output.accept(BORON_CARBIDE_CONTROL_ROD.get());
                output.accept(NEUTRON_DETECTOR.get());
                output.accept(OPERATOR_OVERRIDE_PANEL.get());
                output.accept(SIREN.get());
                output.accept(HYDROGEN_RECOMBINER.get());
                output.accept(GRAPHITE_BLOCK.get());
                output.accept(COOLANT_PORT.get());
                output.accept(CALANDRIA_TANK.get());
                output.accept(HEAT_EXCHANGER.get());
                output.accept(EMERGENCY_RADIATOR.get());
                output.accept(TRITIUM_REMOVAL_UNIT.get());
                output.accept(PRESSURE_VESSEL.get());
                output.accept(PRESSURISER.get());
                output.accept(RELIEF_VALVE.get());
                output.accept(STEAM_GENERATOR.get());
                output.accept(PEBBLE_HOPPER.get());
                output.accept(PEBBLE_OUTLET.get());
                output.accept(TRITIUM_LAMP.get());
                output.accept(CORE_VESSEL_WALL.get());
                output.accept(SEALED_GRAPHITE_BLOCK.get());
                output.accept(SALT_PORT.get());
                output.accept(ROD_THIMBLE.get());
                output.accept(SALT_PIPE.get());
                output.accept(SALT_PUMP.get());
                output.accept(PRIMARY_EXCHANGER.get());
                output.accept(FREEZE_PLUG.get());
                output.accept(DRAIN_TANK.get());
                output.accept(SALT_HEATER.get());
                output.accept(SPARGER.get());
                output.accept(OFF_GAS_TANK.get());
                output.accept(SALT_PROCESSOR.get());
                output.accept(DECAY_TANK.get());
                output.accept(FEED_PORT.get());
                output.accept(CALUTRON.get());
                output.accept(FROZEN_FUEL_SALT.get());
                output.accept(GRAPHITE.get());
                output.accept(LEGACY_FUEL_ASSEMBLY.get());
                output.accept(URANIUM_ORE.get());
                output.accept(DEEPSLATE_URANIUM_ORE.get());
                output.accept(RAW_URANIUM.get());
                output.accept(URANIUM_INGOT.get());
                output.accept(RAW_URANIUM_BLOCK.get());
                output.accept(LEACHED_THORIUM.get());
                output.accept(YELLOWCAKE.get());
                output.accept(TRIURANIUM_OCTOXIDE.get());
                output.accept(URANIUM_DIOXIDE.get());
                output.accept(GREEN_FUEL_PELLET.get());
                output.accept(URANIUM_FUEL_PELLET.get());
                output.accept(CLADDING_TUBE.get());
                output.accept(URANIUM_FUEL_ROD.get());
                output.accept(NATURAL_URANIUM_FUEL_ASSEMBLY.get());
                output.accept(ELECTROLYSIS_CELL.get());
                output.accept(GAS_CENTRIFUGE.get());
                output.accept(URANIUM_TETRAFLUORIDE.get());
                output.accept(LEU2_URANIUM_DIOXIDE.get());
                output.accept(LEU2_GREEN_FUEL_PELLET.get());
                output.accept(LEU2_FUEL_PELLET.get());
                output.accept(LEU2_FUEL_ROD.get());
                output.accept(LEU2_FUEL_ASSEMBLY.get());
                output.accept(LEU45_URANIUM_DIOXIDE.get());
                output.accept(LEU45_GREEN_FUEL_PELLET.get());
                output.accept(LEU45_FUEL_PELLET.get());
                output.accept(LEU45_FUEL_ROD.get());
                output.accept(LEU45_FUEL_ASSEMBLY.get());
                output.accept(DEPLETED_URANIUM_OXIDE.get());
                output.accept(DEPLETED_URANIUM_BLOCK.get());
                output.accept(THORIUM_BLANKET_ROD.get());
                output.accept(THORIUM_BLANKET_ASSEMBLY.get());
                output.accept(URANIUM_233_OXIDE.get());
                output.accept(THORIUM_FUEL_POWDER.get());
                output.accept(THORIUM_GREEN_FUEL_PELLET.get());
                output.accept(THORIUM_FUEL_PELLET.get());
                output.accept(THORIUM_FUEL_ROD.get());
                output.accept(THORIUM_FUEL_ASSEMBLY.get());
                output.accept(NATURAL_URANIUM_FUEL_BUNDLE.get());
                output.accept(THORIUM_FUEL_BUNDLE.get());
                output.accept(THORIUM_BLANKET_BUNDLE.get());
                output.accept(LEU12_URANIUM_DIOXIDE.get());
                output.accept(LEU12_COATED_PARTICLES.get());
                output.accept(LEU12_GREEN_FUEL_PEBBLE.get());
                output.accept(LEU12_FUEL_PEBBLE.get());
                output.accept(THORIUM_COATED_PARTICLES.get());
                output.accept(THORIUM_GREEN_FUEL_PEBBLE.get());
                output.accept(THORIUM_FUEL_PEBBLE.get());
                output.accept(BERYL_POWDER.get());
                output.accept(BERYLLIUM_FLUORIDE.get());
                output.accept(LITHIUM_7.get());
                output.accept(LITHIUM_6.get());
                output.accept(LITHIUM_7_FLUORIDE.get());
                output.accept(LITHIUM_FLUORIDE.get());
                output.accept(THORIUM_TETRAFLUORIDE.get());
                output.accept(LEU12_URANIUM_TETRAFLUORIDE.get());
                output.accept(HEU33_URANIUM_TETRAFLUORIDE.get());
                output.accept(NICKEL_ALLOY_INGOT.get());
                output.accept(NICKEL_ALLOY_SHEET.get());
                output.accept(CARRIER_SALT.get());
                output.accept(THORIUM_SALT.get());
                output.accept(U233_FUEL_SALT.get());
                output.accept(HEU33_FUEL_SALT.get());
                output.accept(U233_ENRICHING_CAPSULE.get());
                output.accept(HEU33_ENRICHING_CAPSULE.get());
                output.accept(SPENT_FUEL_RACK.get());
                output.accept(COOLED_LEGACY_FUEL_ASSEMBLY.get());
                output.accept(COOLED_NATURAL_URANIUM_FUEL_ASSEMBLY.get());
                output.accept(COOLED_LEU2_FUEL_ASSEMBLY.get());
                output.accept(COOLED_LEU45_FUEL_ASSEMBLY.get());
                output.accept(COOLED_THORIUM_FUEL_ASSEMBLY.get());
                output.accept(COOLED_THORIUM_BLANKET_ASSEMBLY.get());
                output.accept(COOLED_NATURAL_URANIUM_FUEL_BUNDLE.get());
                output.accept(COOLED_THORIUM_FUEL_BUNDLE.get());
                output.accept(COOLED_THORIUM_BLANKET_BUNDLE.get());
                output.accept(COOLED_LEU12_FUEL_PEBBLE.get());
                output.accept(COOLED_THORIUM_FUEL_PEBBLE.get());
                output.accept(CHOPPED_NATURAL_URANIUM_FUEL.get());
                output.accept(CHOPPED_LEU2_FUEL.get());
                output.accept(CHOPPED_LEU45_FUEL.get());
                output.accept(CRUSHED_LEU12_FUEL.get());
                output.accept(CHOPPED_THORIUM_FUEL.get());
                output.accept(CHOPPED_IRRADIATED_THORIUM.get());
                output.accept(CLADDING_HULL.get());
                output.accept(CLADDING_SCRAP_BLOCK.get());
                output.accept(VITRIFIED_WASTE.get());
                output.accept(VITRIFIED_WASTE_BLOCK.get());
                output.accept(LOW_LEVEL_WASTE_BLOCK.get());
                output.accept(DARK_GLASS.get());
                output.accept(WASTE_CASK.get());
                output.accept(BORIC_ACID.get());
                output.accept(BORON_OXIDE.get());
                output.accept(BORON_CARBIDE.get());
                output.accept(RADIOACTIVE_GRAPHITE_DEBRIS.get());
                output.accept(FUEL_DEBRIS.get());
                output.accept(com.cnaadditions.radiation.RadiationContent.GEIGER_COUNTER.get());
                output.accept(com.cnaadditions.radiation.RadiationContent.HAZMAT_HELMET.get());
                output.accept(com.cnaadditions.radiation.RadiationContent.HAZMAT_CHESTPLATE.get());
                output.accept(com.cnaadditions.radiation.RadiationContent.HAZMAT_LEGGINGS.get());
                output.accept(com.cnaadditions.radiation.RadiationContent.HAZMAT_BOOTS.get());
                FluidContainers.ALL.forEach(c -> output.accept(c.get()));
            })
            .build());

    private Registration() {}

    private static DeferredHolder<Item, Item> item(String name) {
        return ITEMS.register(name, () -> new Item(new Item.Properties()));
    }

    /** A cooled spent assembly: bulky like the assembly it was, so one to a stack. */
    private static DeferredHolder<Item, Item> cooled(String name) {
        return ITEMS.register(name, () -> new Item(new Item.Properties().stacksTo(1)));
    }

    private static <B extends Block> DeferredBlock<B> block(String name, Function<BlockBehaviour.Properties, B> factory) {
        return block(name, factory, null);
    }

    private static <B extends Block> DeferredBlock<B> block(String name, Function<BlockBehaviour.Properties, B> factory, BlockBehaviour.Properties props) {
        DeferredBlock<B> block = BLOCKS.register(name, () -> factory.apply(props == null ? metal() : props));
        ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties()));
        return block;
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        TABS.register(modBus);
        COMPONENTS.register(modBus);
        SOUNDS.register(modBus);
        CoolantFluids.register(modBus);
        ProcessFluids.register(modBus);
        FluidContainers.register(modBus);
        modBus.addListener(Registration::registerCapabilities);
        modBus.addListener(FMLCommonSetupEvent.class, e -> e.enqueueWork(() -> {
            BlockStressValues.IMPACTS.register(GAS_CENTRIFUGE.get(), () -> CnaConfig.params().centrifugeStress);
            BlockStressValues.IMPACTS.register(TRITIUM_REMOVAL_UNIT.get(), () -> CnaConfig.params().tritiumRemovalStress);
            BlockStressValues.IMPACTS.register(SALT_PUMP.get(), () -> 4.0);
            BlockStressValues.IMPACTS.register(CALUTRON.get(), () -> CnaConfig.params().calutronStress);
            BlockStressValues.IMPACTS.register(SALT_PROCESSOR.get(), () -> CnaConfig.params().msrProcessorStress);
        }));
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, COOLANT_PORT_BE.get(), (be, side) -> be.fluidHandler(side));
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, HEAT_EXCHANGER_BE.get(), (be, side) -> be.fluidHandler());
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, CALANDRIA_TANK_BE.get(), (be, side) -> be.fluidHandler());
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, EMERGENCY_RADIATOR_BE.get(), (be, side) -> be.fluidHandler());
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ELECTROLYSIS_CELL_BE.get(), (be, side) -> be.fluidHandler(side));
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, STEAM_GENERATOR_BE.get(), (be, side) -> be.fluidHandler(side));
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ELECTROLYSIS_CELL_BE.get(), (be, side) -> be.energy());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, SPENT_FUEL_RACK_BE.get(), (be, side) -> be.itemHandler());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, PRESSURISER_BE.get(), (be, side) -> be.acid());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, WASTE_CASK_BE.get(), (be, side) -> be.itemHandler());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, PEBBLE_HOPPER_BE.get(), (be, side) -> be.itemHandler());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, PEBBLE_OUTLET_BE.get(), (be, side) -> be.itemHandler(side));
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, GAS_CENTRIFUGE_BE.get(), (be, side) -> be.fluidHandler());
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, TRITIUM_REMOVAL_UNIT_BE.get(), (be, side) -> be.fluidHandler());
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, PRIMARY_EXCHANGER_BE.get(), (be, side) -> be.fluidHandler());
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, OFF_GAS_TANK_BE.get(), (be, side) -> be.fluidHandler());
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, SALT_PROCESSOR_BE.get(), (be, side) -> be.fluidHandler(side));
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, SALT_PROCESSOR_BE.get(), (be, side) -> be.itemHandler());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, SALT_FEED_PORT_BE.get(), (be, side) -> be.itemHandler());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, CALUTRON_BE.get(), (be, side) -> be.itemHandler());
    }
}
