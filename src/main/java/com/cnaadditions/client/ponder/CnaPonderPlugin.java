package com.cnaadditions.client.ponder;

import com.cnaadditions.CnaAdditions;
import com.cnaadditions.Registration;
import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.registration.PonderTagRegistrationHelper;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ItemLike;

/**
 * Ponder guides (hold W over an item in the inventory) for the reactor parts. Client only: registered from
 * {@link CnaAdditions} on client setup. Scene text lives in the language file; the schematics are written by the
 * self-test from the layouts in its PonderSchematics class.
 */
public final class CnaPonderPlugin implements PonderPlugin {
    public static final ResourceLocation TAG = id("reactor_control");
    public static final ResourceLocation FUEL_CYCLE = id("fuel_cycle");
    private static final ResourceLocation THORIUM = ResourceLocation.fromNamespaceAndPath("create_new_age", "thorium");
    private static final ResourceLocation FUEL_ACCEPTOR = ResourceLocation.fromNamespaceAndPath("create_new_age", "reactor_fuel_acceptor");

    /** The first, longer scenes (the {@code Old...Scenes} classes) are kept; true shows them instead of the short ones. */
    private static final boolean SHOW_OLD_SCENES = false;

    @Override
    public String getModId() {
        return CnaAdditions.MOD_ID;
    }

    @Override
    public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        if (SHOW_OLD_SCENES) {
            oldScenes(helper);
            return;
        }
        PonderSceneRegistrationHelper<ItemLike> h = helper.withKeyFunction(item -> BuiltInRegistries.ITEM.getKey(item.asItem()));
        h.forComponents(Registration.REACTOR_CONTROLLER.get())
                .addStoryBoard("reactor_controller", ReactorScenes::controller, TAG);
        h.forComponents(Registration.BORON_CARBIDE_CONTROL_ROD.get(), Registration.GRAPHITE_TIPPED_CONTROL_ROD.get())
                .addStoryBoard("control_rods", ReactorScenes::controlRods, TAG);
        helper.forComponents(BuiltInRegistries.ITEM.getKey(Registration.LEGACY_FUEL_ASSEMBLY.get()), FUEL_ACCEPTOR)
                .addStoryBoard("refuelling", ReactorScenes::refuelling, TAG);
        h.forComponents(Registration.COOLANT_PORT.get(), Registration.HEAT_EXCHANGER.get(), Registration.GRAPHITE_BLOCK.get())
                .addStoryBoard("coolant_loop", ReactorScenes::coolantLoop, TAG);
        h.forComponents(Registration.ELECTROLYSIS_CELL.get(), Registration.CALANDRIA_TANK.get())
                .addStoryBoard("electrolysis_cell", ReactorScenes::electrolysisCell, TAG);
        h.forComponents(Registration.GAS_CENTRIFUGE.get())
                .addStoryBoard("gas_centrifuge", ReactorScenes::gasCentrifuge, TAG);
        h.forComponents(Registration.SPENT_FUEL_RACK.get())
                .addStoryBoard("spent_fuel_rack", ReactorScenes::spentFuelRack, TAG);
        h.forComponents(Registration.CALANDRIA_TANK.get(), Registration.NATURAL_URANIUM_FUEL_BUNDLE.get(), Registration.THORIUM_FUEL_BUNDLE.get(),
                        Registration.THORIUM_BLANKET_BUNDLE.get(), Registration.TRITIUM_REMOVAL_UNIT.get(), Registration.TRITIUM_LAMP.get())
                .addStoryBoard("calandria", ReactorScenes::calandria, TAG);
        h.forComponents(Registration.PRESSURE_VESSEL.get(), Registration.PRESSURISER.get(), Registration.LEU45_FUEL_ASSEMBLY.get())
                .addStoryBoard("pwr", PwrScenes::building, TAG);
        h.forComponents(Registration.PRESSURISER.get(), Registration.RELIEF_VALVE.get(), Registration.PRESSURE_VESSEL.get(), Registration.BORIC_ACID.get())
                .addStoryBoard("pwr", PwrScenes::pressure, TAG);
        h.forComponents(Registration.PRESSURE_VESSEL.get(), Registration.LEU45_FUEL_ASSEMBLY.get())
                .addStoryBoard("pwr", PwrScenes::outage, TAG);
        h.forComponents(Registration.STEAM_GENERATOR.get(), Registration.RELIEF_VALVE.get())
                .addStoryBoard("steam_generator", PwrScenes::steamGenerator, TAG);
        h.forComponents(Registration.PEBBLE_HOPPER.get(), Registration.PEBBLE_OUTLET.get(), Registration.LEU12_FUEL_PEBBLE.get(), Registration.THORIUM_FUEL_PEBBLE.get())
                .addStoryBoard("pebble_bed", PebbleScenes::building, TAG)
                .addStoryBoard("pebble_bed", PebbleScenes::circulation, TAG);
        moltenSalt(h);
        fuelCycle(h);
        helper.forComponents(THORIUM).addStoryBoard("uranium_ore", FuelCycleScenes::uraniumOre, FUEL_CYCLE);
    }

    /** The molten salt reactor: the plant, what feeds it, and the Calutron. */
    private static void moltenSalt(PonderSceneRegistrationHelper<ItemLike> h) {
        h.forComponents(Registration.CORE_VESSEL_WALL.get(), Registration.SEALED_GRAPHITE_BLOCK.get(), Registration.SALT_PORT.get(), Registration.ROD_THIMBLE.get(),
                        Registration.SALT_PIPE.get(), Registration.SALT_PUMP.get(), Registration.PRIMARY_EXCHANGER.get())
                .addStoryBoard("msr", MsrScenes::building, TAG);
        h.forComponents(Registration.FREEZE_PLUG.get(), Registration.DRAIN_TANK.get(), Registration.SALT_HEATER.get(), Registration.OFF_GAS_TANK.get())
                .addStoryBoard("msr", MsrScenes::draining, TAG);
        h.forComponents(Registration.FEED_PORT.get(), Registration.SPARGER.get(), Registration.OFF_GAS_TANK.get(), Registration.U233_FUEL_SALT.get(),
                        Registration.HEU33_FUEL_SALT.get(), Registration.U233_ENRICHING_CAPSULE.get(), Registration.HEU33_ENRICHING_CAPSULE.get())
                .addStoryBoard("msr", MsrScenes::fuelling, TAG);
        h.forComponents(Registration.SALT_PROCESSOR.get(), Registration.DECAY_TANK.get(), Registration.THORIUM_TETRAFLUORIDE.get())
                .addStoryBoard("msr", MsrScenes::breeding, TAG);
        h.forComponents(Registration.CALUTRON.get(), Registration.LITHIUM_7.get(), Registration.LITHIUM_6.get(), Registration.LEU12_URANIUM_TETRAFLUORIDE.get(),
                        Registration.HEU33_URANIUM_TETRAFLUORIDE.get())
                .addStoryBoard("calutron", MsrScenes::calutron, FUEL_CYCLE);
        h.forComponents(Registration.BERYL_POWDER.get(), Registration.BERYLLIUM_FLUORIDE.get(), Registration.LITHIUM_7_FLUORIDE.get(),
                        Registration.THORIUM_TETRAFLUORIDE.get(), Registration.CARRIER_SALT.get(), Registration.THORIUM_SALT.get(), Registration.U233_FUEL_SALT.get(),
                        Registration.HEU33_FUEL_SALT.get(), Registration.NICKEL_ALLOY_INGOT.get(), Registration.NICKEL_ALLOY_SHEET.get())
                .addStoryBoard("salt_making", MsrScenes::saltMaking, FUEL_CYCLE);
    }

    /** The fuel cycle, from ore to waste. An item with several scenes shows them in this order. */
    private static void fuelCycle(PonderSceneRegistrationHelper<ItemLike> h) {
        h.forComponents(Registration.LEACHED_THORIUM.get(), Registration.YELLOWCAKE.get(), Registration.TRIURANIUM_OCTOXIDE.get(), Registration.URANIUM_DIOXIDE.get())
                .addStoryBoard("uranium_ore", FuelCycleScenes::uraniumOre, FUEL_CYCLE);
        h.forComponents(Registration.URANIUM_TETRAFLUORIDE.get())
                .addStoryBoard("electrolysis_cell", ReactorScenes::electrolysisCell, TAG);
        h.forComponents(Registration.URANIUM_TETRAFLUORIDE.get(), Registration.LEU2_URANIUM_DIOXIDE.get(), Registration.LEU45_URANIUM_DIOXIDE.get(),
                        Registration.LEU12_URANIUM_DIOXIDE.get())
                .addStoryBoard("gas_centrifuge", ReactorScenes::gasCentrifuge, TAG);
        h.forComponents(Registration.THORIUM_BLANKET_ASSEMBLY.get(), Registration.THORIUM_BLANKET_ROD.get())
                .addStoryBoard("thorium_blanket", FuelCycleScenes::thoriumBlanket, FUEL_CYCLE);
        h.forComponents(Registration.LEGACY_FUEL_ASSEMBLY.get(), Registration.NATURAL_URANIUM_FUEL_ASSEMBLY.get(), Registration.LEU2_FUEL_ASSEMBLY.get(),
                        Registration.THORIUM_FUEL_ASSEMBLY.get(), Registration.THORIUM_BLANKET_ASSEMBLY.get())
                .addStoryBoard("choosing_fuel", FuelCycleScenes::choosingFuel, FUEL_CYCLE);
        h.forComponents(Registration.NATURAL_URANIUM_FUEL_ASSEMBLY.get(), Registration.LEU2_FUEL_ASSEMBLY.get(), Registration.THORIUM_FUEL_ASSEMBLY.get(),
                        Registration.THORIUM_BLANKET_ASSEMBLY.get())
                .addStoryBoard("refuelling", ReactorScenes::refuelling, TAG);
        h.forComponents(Registration.COOLED_LEGACY_FUEL_ASSEMBLY.get(), Registration.COOLED_NATURAL_URANIUM_FUEL_ASSEMBLY.get(),
                        Registration.COOLED_LEU2_FUEL_ASSEMBLY.get(), Registration.COOLED_LEU45_FUEL_ASSEMBLY.get(), Registration.CHOPPED_LEU45_FUEL.get(), Registration.COOLED_THORIUM_FUEL_ASSEMBLY.get(), Registration.COOLED_THORIUM_BLANKET_ASSEMBLY.get(),
                        Registration.CHOPPED_NATURAL_URANIUM_FUEL.get(), Registration.CHOPPED_LEU2_FUEL.get(), Registration.CHOPPED_THORIUM_FUEL.get(),
                        Registration.CHOPPED_IRRADIATED_THORIUM.get(), Registration.CLADDING_HULL.get(), Registration.URANIUM_233_OXIDE.get(),
                        Registration.SPENT_FUEL_RACK.get())
                .addStoryBoard("reprocessing", FuelCycleScenes::reprocessing, FUEL_CYCLE);
        h.forComponents(Registration.CLADDING_HULL.get(), Registration.VITRIFIED_WASTE.get(), Registration.VITRIFIED_WASTE_BLOCK.get(),
                Registration.WASTE_CASK.get(), Registration.LOW_LEVEL_WASTE_BLOCK.get(),
                        Registration.CLADDING_SCRAP_BLOCK.get(), Registration.DEPLETED_URANIUM_OXIDE.get(), Registration.DEPLETED_URANIUM_BLOCK.get())
                .addStoryBoard("waste", FuelCycleScenes::waste, FUEL_CYCLE);
        h.forComponents(Registration.GREEN_FUEL_PELLET.get(), Registration.URANIUM_FUEL_PELLET.get(), Registration.CLADDING_TUBE.get(), Registration.URANIUM_FUEL_ROD.get(),
                        Registration.LEU45_GREEN_FUEL_PELLET.get(), Registration.LEU45_FUEL_PELLET.get(), Registration.LEU45_FUEL_ROD.get(),
                        Registration.LEU45_URANIUM_DIOXIDE.get(), Registration.LEU45_FUEL_ASSEMBLY.get(),
                        Registration.LEU2_GREEN_FUEL_PELLET.get(), Registration.LEU2_FUEL_PELLET.get(), Registration.LEU2_FUEL_ROD.get(),
                        Registration.THORIUM_FUEL_POWDER.get(), Registration.THORIUM_GREEN_FUEL_PELLET.get(), Registration.THORIUM_FUEL_PELLET.get(),
                        Registration.THORIUM_FUEL_ROD.get(), Registration.THORIUM_BLANKET_ROD.get(), Registration.URANIUM_DIOXIDE.get(),
                        Registration.LEU2_URANIUM_DIOXIDE.get(), Registration.URANIUM_233_OXIDE.get(), Registration.NATURAL_URANIUM_FUEL_ASSEMBLY.get(),
                        Registration.LEU2_FUEL_ASSEMBLY.get(), Registration.THORIUM_FUEL_ASSEMBLY.get())
                .addStoryBoard("fuel_making", FuelCycleScenes::fuelMaking, FUEL_CYCLE);
        h.forComponents(Registration.LEU12_URANIUM_DIOXIDE.get(), Registration.LEU12_COATED_PARTICLES.get(), Registration.LEU12_GREEN_FUEL_PEBBLE.get(),
                        Registration.LEU12_FUEL_PEBBLE.get(), Registration.THORIUM_COATED_PARTICLES.get(), Registration.THORIUM_GREEN_FUEL_PEBBLE.get(),
                        Registration.THORIUM_FUEL_PEBBLE.get(), Registration.COOLED_LEU12_FUEL_PEBBLE.get(), Registration.COOLED_THORIUM_FUEL_PEBBLE.get(),
                        Registration.CRUSHED_LEU12_FUEL.get())
                .addStoryBoard("pebble_making", FuelCycleScenes::pebbleMaking, FUEL_CYCLE);
    }

    // ------------------------------------------------------------------ the old, longer scenes (switched off)

    private static void oldScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        PonderSceneRegistrationHelper<ItemLike> h = helper.withKeyFunction(item -> BuiltInRegistries.ITEM.getKey(item.asItem()));
        h.forComponents(Registration.REACTOR_CONTROLLER.get())
                .addStoryBoard("reactor_controller", OldReactorScenes::controller, TAG);
        h.forComponents(Registration.BORON_CARBIDE_CONTROL_ROD.get(), Registration.GRAPHITE_TIPPED_CONTROL_ROD.get())
                .addStoryBoard("control_rods", OldReactorScenes::controlRods, TAG);
        h.forComponents(Registration.NEUTRON_DETECTOR.get())
                .addStoryBoard("neutron_detector", OldReactorScenes::detector, TAG);
        helper.forComponents(BuiltInRegistries.ITEM.getKey(Registration.LEGACY_FUEL_ASSEMBLY.get()), FUEL_ACCEPTOR)
                .addStoryBoard("refuelling", OldReactorScenes::refuelling, TAG);
        h.forComponents(Registration.GRAPHITE_BLOCK.get(), Registration.COOLANT_PORT.get())
                .addStoryBoard("graphite_core", OldReactorScenes::graphiteCore, TAG);
        h.forComponents(Registration.COOLANT_PORT.get(), Registration.HEAT_EXCHANGER.get())
                .addStoryBoard("coolant_loop", OldReactorScenes::coolantLoop, TAG);
        h.forComponents(Registration.HEAT_EXCHANGER.get(), Registration.COOLANT_PORT.get())
                .addStoryBoard("heat_exchanger", OldReactorScenes::heatExchanger, TAG);
        h.forComponents(Registration.ELECTROLYSIS_CELL.get())
                .addStoryBoard("electrolysis_cell", OldReactorScenes::electrolysisCell, TAG);
        h.forComponents(Registration.GAS_CENTRIFUGE.get())
                .addStoryBoard("gas_centrifuge", OldReactorScenes::gasCentrifuge, TAG);
        h.forComponents(Registration.SPENT_FUEL_RACK.get())
                .addStoryBoard("spent_fuel_rack", OldReactorScenes::spentFuelRack, TAG);
        h.forComponents(Registration.CALANDRIA_TANK.get(), Registration.NATURAL_URANIUM_FUEL_BUNDLE.get(), Registration.THORIUM_FUEL_BUNDLE.get(),
                        Registration.THORIUM_BLANKET_BUNDLE.get())
                .addStoryBoard("calandria", OldReactorScenes::calandria, TAG);
        h.forComponents(Registration.CALANDRIA_TANK.get(), Registration.TRITIUM_REMOVAL_UNIT.get(), Registration.TRITIUM_LAMP.get())
                .addStoryBoard("calandria", OldReactorScenes::moderator, TAG);
        h.forComponents(Registration.ELECTROLYSIS_CELL.get(), Registration.CALANDRIA_TANK.get())
                .addStoryBoard("electrolysis_cell", OldReactorScenes::heavyWater, TAG);
        h.forComponents(Registration.PRESSURE_VESSEL.get(), Registration.PRESSURISER.get(), Registration.LEU45_FUEL_ASSEMBLY.get())
                .addStoryBoard("pwr", OldPwrScenes::building, TAG);
        h.forComponents(Registration.PRESSURISER.get(), Registration.RELIEF_VALVE.get(), Registration.PRESSURE_VESSEL.get())
                .addStoryBoard("pwr", OldPwrScenes::pressure, TAG);
        h.forComponents(Registration.PRESSURE_VESSEL.get(), Registration.LEU45_FUEL_ASSEMBLY.get())
                .addStoryBoard("pwr", OldPwrScenes::outage, TAG);
        h.forComponents(Registration.PRESSURISER.get(), Registration.BORIC_ACID.get())
                .addStoryBoard("pwr", OldPwrScenes::boron, TAG);
        h.forComponents(Registration.STEAM_GENERATOR.get(), Registration.RELIEF_VALVE.get())
                .addStoryBoard("steam_generator", OldPwrScenes::steamGenerator, TAG);
        h.forComponents(Registration.SIREN.get())
                .addStoryBoard("siren", OldPwrScenes::siren, TAG);
        h.forComponents(Registration.PEBBLE_HOPPER.get(), Registration.PEBBLE_OUTLET.get(), Registration.LEU12_FUEL_PEBBLE.get(), Registration.THORIUM_FUEL_PEBBLE.get())
                .addStoryBoard("pebble_bed", OldPebbleScenes::building, TAG)
                .addStoryBoard("pebble_bed", OldPebbleScenes::circulation, TAG)
                .addStoryBoard("pebble_bed", OldPebbleScenes::cooling, TAG);
        oldMoltenSalt(h);
        oldFuelCycle(h);
        helper.forComponents(THORIUM).addStoryBoard("uranium_ore", OldFuelCycleScenes::uraniumOre, FUEL_CYCLE);
    }

    /** The molten salt reactor: the plant, what feeds it, and the Calutron. */
    private static void oldMoltenSalt(PonderSceneRegistrationHelper<ItemLike> h) {
        h.forComponents(Registration.CORE_VESSEL_WALL.get(), Registration.SEALED_GRAPHITE_BLOCK.get(), Registration.SALT_PORT.get(), Registration.ROD_THIMBLE.get(),
                        Registration.SALT_PIPE.get(), Registration.SALT_PUMP.get(), Registration.PRIMARY_EXCHANGER.get())
                .addStoryBoard("msr", OldMsrScenes::building, TAG);
        h.forComponents(Registration.FREEZE_PLUG.get(), Registration.DRAIN_TANK.get(), Registration.SALT_HEATER.get(), Registration.OFF_GAS_TANK.get())
                .addStoryBoard("msr", OldMsrScenes::draining, TAG);
        h.forComponents(Registration.FEED_PORT.get(), Registration.SPARGER.get(), Registration.OFF_GAS_TANK.get(), Registration.U233_FUEL_SALT.get(),
                        Registration.HEU33_FUEL_SALT.get(), Registration.U233_ENRICHING_CAPSULE.get(), Registration.HEU33_ENRICHING_CAPSULE.get())
                .addStoryBoard("msr", OldMsrScenes::fuelling, TAG);
        h.forComponents(Registration.SALT_PROCESSOR.get(), Registration.DECAY_TANK.get(), Registration.THORIUM_TETRAFLUORIDE.get())
                .addStoryBoard("msr", OldMsrScenes::breeding, TAG);
        h.forComponents(Registration.CALUTRON.get(), Registration.LITHIUM_7.get(), Registration.LITHIUM_6.get(), Registration.LEU12_URANIUM_TETRAFLUORIDE.get(),
                        Registration.HEU33_URANIUM_TETRAFLUORIDE.get())
                .addStoryBoard("calutron", OldMsrScenes::calutron, FUEL_CYCLE);
        h.forComponents(Registration.BERYL_POWDER.get(), Registration.BERYLLIUM_FLUORIDE.get(), Registration.LITHIUM_7_FLUORIDE.get(),
                        Registration.THORIUM_TETRAFLUORIDE.get(), Registration.CARRIER_SALT.get(), Registration.THORIUM_SALT.get(), Registration.U233_FUEL_SALT.get(),
                        Registration.HEU33_FUEL_SALT.get(), Registration.NICKEL_ALLOY_INGOT.get(), Registration.NICKEL_ALLOY_SHEET.get())
                .addStoryBoard("salt_making", OldMsrScenes::saltMaking, FUEL_CYCLE);
    }

    /** The fuel cycle, from ore to waste. An item with several scenes shows them in this order. */
    private static void oldFuelCycle(PonderSceneRegistrationHelper<ItemLike> h) {
        h.forComponents(Registration.LEACHED_THORIUM.get(), Registration.YELLOWCAKE.get(), Registration.TRIURANIUM_OCTOXIDE.get(), Registration.URANIUM_DIOXIDE.get())
                .addStoryBoard("uranium_ore", OldFuelCycleScenes::uraniumOre, FUEL_CYCLE);
        h.forComponents(Registration.URANIUM_TETRAFLUORIDE.get())
                .addStoryBoard("electrolysis_cell", OldReactorScenes::electrolysisCell, TAG);
        h.forComponents(Registration.URANIUM_TETRAFLUORIDE.get(), Registration.LEU2_URANIUM_DIOXIDE.get(), Registration.LEU45_URANIUM_DIOXIDE.get(),
                        Registration.LEU12_URANIUM_DIOXIDE.get())
                .addStoryBoard("gas_centrifuge", OldReactorScenes::gasCentrifuge, TAG);
        h.forComponents(Registration.THORIUM_BLANKET_ASSEMBLY.get(), Registration.THORIUM_BLANKET_ROD.get())
                .addStoryBoard("thorium_blanket", OldFuelCycleScenes::thoriumBlanket, FUEL_CYCLE);
        h.forComponents(Registration.LEGACY_FUEL_ASSEMBLY.get(), Registration.NATURAL_URANIUM_FUEL_ASSEMBLY.get(), Registration.LEU2_FUEL_ASSEMBLY.get(),
                        Registration.THORIUM_FUEL_ASSEMBLY.get(), Registration.THORIUM_BLANKET_ASSEMBLY.get())
                .addStoryBoard("choosing_fuel", OldFuelCycleScenes::choosingFuel, FUEL_CYCLE);
        h.forComponents(Registration.NATURAL_URANIUM_FUEL_ASSEMBLY.get(), Registration.LEU2_FUEL_ASSEMBLY.get(), Registration.THORIUM_FUEL_ASSEMBLY.get(),
                        Registration.THORIUM_BLANKET_ASSEMBLY.get())
                .addStoryBoard("refuelling", OldReactorScenes::refuelling, TAG);
        h.forComponents(Registration.COOLED_LEGACY_FUEL_ASSEMBLY.get(), Registration.COOLED_NATURAL_URANIUM_FUEL_ASSEMBLY.get(),
                        Registration.COOLED_LEU2_FUEL_ASSEMBLY.get(), Registration.COOLED_LEU45_FUEL_ASSEMBLY.get(), Registration.CHOPPED_LEU45_FUEL.get(), Registration.COOLED_THORIUM_FUEL_ASSEMBLY.get(), Registration.COOLED_THORIUM_BLANKET_ASSEMBLY.get(),
                        Registration.CHOPPED_NATURAL_URANIUM_FUEL.get(), Registration.CHOPPED_LEU2_FUEL.get(), Registration.CHOPPED_THORIUM_FUEL.get(),
                        Registration.CHOPPED_IRRADIATED_THORIUM.get(), Registration.CLADDING_HULL.get(), Registration.URANIUM_233_OXIDE.get(),
                        Registration.SPENT_FUEL_RACK.get())
                .addStoryBoard("reprocessing", OldFuelCycleScenes::reprocessing, FUEL_CYCLE);
        h.forComponents(Registration.CLADDING_HULL.get(), Registration.VITRIFIED_WASTE.get(), Registration.VITRIFIED_WASTE_BLOCK.get(),
                Registration.WASTE_CASK.get(), Registration.LOW_LEVEL_WASTE_BLOCK.get(),
                        Registration.CLADDING_SCRAP_BLOCK.get(), Registration.DEPLETED_URANIUM_OXIDE.get(), Registration.DEPLETED_URANIUM_BLOCK.get())
                .addStoryBoard("waste", OldFuelCycleScenes::waste, FUEL_CYCLE);
        h.forComponents(Registration.GREEN_FUEL_PELLET.get(), Registration.URANIUM_FUEL_PELLET.get(), Registration.CLADDING_TUBE.get(), Registration.URANIUM_FUEL_ROD.get(),
                        Registration.LEU45_GREEN_FUEL_PELLET.get(), Registration.LEU45_FUEL_PELLET.get(), Registration.LEU45_FUEL_ROD.get(),
                        Registration.LEU45_URANIUM_DIOXIDE.get(), Registration.LEU45_FUEL_ASSEMBLY.get(),
                        Registration.LEU2_GREEN_FUEL_PELLET.get(), Registration.LEU2_FUEL_PELLET.get(), Registration.LEU2_FUEL_ROD.get(),
                        Registration.THORIUM_FUEL_POWDER.get(), Registration.THORIUM_GREEN_FUEL_PELLET.get(), Registration.THORIUM_FUEL_PELLET.get(),
                        Registration.THORIUM_FUEL_ROD.get(), Registration.THORIUM_BLANKET_ROD.get(), Registration.URANIUM_DIOXIDE.get(),
                        Registration.LEU2_URANIUM_DIOXIDE.get(), Registration.URANIUM_233_OXIDE.get(), Registration.NATURAL_URANIUM_FUEL_ASSEMBLY.get(),
                        Registration.LEU2_FUEL_ASSEMBLY.get(), Registration.THORIUM_FUEL_ASSEMBLY.get())
                .addStoryBoard("fuel_making", OldFuelCycleScenes::fuelMaking, FUEL_CYCLE);
        h.forComponents(Registration.LEU12_URANIUM_DIOXIDE.get(), Registration.LEU12_COATED_PARTICLES.get(), Registration.LEU12_GREEN_FUEL_PEBBLE.get(),
                        Registration.LEU12_FUEL_PEBBLE.get(), Registration.THORIUM_COATED_PARTICLES.get(), Registration.THORIUM_GREEN_FUEL_PEBBLE.get(),
                        Registration.THORIUM_FUEL_PEBBLE.get(), Registration.COOLED_LEU12_FUEL_PEBBLE.get(), Registration.COOLED_THORIUM_FUEL_PEBBLE.get(),
                        Registration.CRUSHED_LEU12_FUEL.get())
                .addStoryBoard("pebble_making", OldFuelCycleScenes::pebbleMaking, FUEL_CYCLE);
    }

    @Override
    public void registerTags(PonderTagRegistrationHelper<ResourceLocation> helper) {
        helper.registerTag(TAG)
                .addToIndex()
                .item(Registration.REACTOR_CONTROLLER.get(), true, false)
                .title("Reactor Control")
                .description("Running Create: New Age reactors with controllers, control rods and coolant")
                .register();
        PonderTagRegistrationHelper<ItemLike> h = helper.withKeyFunction(item -> BuiltInRegistries.ITEM.getKey(item.asItem()));
        h.addToTag(TAG)
                .add(Registration.REACTOR_CONTROLLER.get())
                .add(Registration.BORON_CARBIDE_CONTROL_ROD.get())
                .add(Registration.GRAPHITE_TIPPED_CONTROL_ROD.get())
                .add(Registration.LEGACY_FUEL_ASSEMBLY.get())
                .add(Registration.GRAPHITE_BLOCK.get())
                .add(Registration.COOLANT_PORT.get())
                .add(Registration.HEAT_EXCHANGER.get())
                .add(Registration.EMERGENCY_RADIATOR.get())
                .add(Registration.ELECTROLYSIS_CELL.get())
                .add(Registration.GAS_CENTRIFUGE.get())
                .add(Registration.SPENT_FUEL_RACK.get())
                .add(Registration.CALANDRIA_TANK.get())
                .add(Registration.TRITIUM_REMOVAL_UNIT.get())
                .add(Registration.PRESSURE_VESSEL.get())
                .add(Registration.PRESSURISER.get())
                .add(Registration.RELIEF_VALVE.get())
                .add(Registration.STEAM_GENERATOR.get())
                .add(Registration.PEBBLE_HOPPER.get())
                .add(Registration.PEBBLE_OUTLET.get())
                .add(Registration.CORE_VESSEL_WALL.get())
                .add(Registration.SALT_PUMP.get())
                .add(Registration.FREEZE_PLUG.get())
                .add(Registration.FEED_PORT.get())
                .add(Registration.SALT_PROCESSOR.get());
        helper.addToTag(TAG).add(FUEL_ACCEPTOR);
        helper.registerTag(FUEL_CYCLE)
                .addToIndex()
                .item(Registration.LEU2_FUEL_ASSEMBLY.get(), true, false)
                .title("Nuclear Fuel Cycle")
                .description("Making reactor fuel, breeding U-233, recycling spent fuel and storing the waste")
                .register();
        h.addToTag(FUEL_CYCLE)
                .add(Registration.YELLOWCAKE.get())
                .add(Registration.URANIUM_FUEL_PELLET.get())
                .add(Registration.LEGACY_FUEL_ASSEMBLY.get())
                .add(Registration.NATURAL_URANIUM_FUEL_ASSEMBLY.get())
                .add(Registration.LEU2_FUEL_ASSEMBLY.get())
                .add(Registration.LEU45_FUEL_ASSEMBLY.get())
                .add(Registration.THORIUM_FUEL_ASSEMBLY.get())
                .add(Registration.THORIUM_BLANKET_ASSEMBLY.get())
                .add(Registration.NATURAL_URANIUM_FUEL_BUNDLE.get())
                .add(Registration.LEU12_FUEL_PEBBLE.get())
                .add(Registration.SPENT_FUEL_RACK.get())
                .add(Registration.COOLED_LEU2_FUEL_ASSEMBLY.get())
                .add(Registration.URANIUM_233_OXIDE.get())
                .add(Registration.VITRIFIED_WASTE_BLOCK.get())
                .add(Registration.WASTE_CASK.get())
                .add(Registration.CALUTRON.get())
                .add(Registration.U233_FUEL_SALT.get());
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(CnaAdditions.MOD_ID, path);
    }
}
