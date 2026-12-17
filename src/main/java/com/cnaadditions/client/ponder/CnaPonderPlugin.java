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
    private static final ResourceLocation FUEL_ACCEPTOR = ResourceLocation.fromNamespaceAndPath("create_new_age", "reactor_fuel_acceptor");

    @Override
    public String getModId() {
        return CnaAdditions.MOD_ID;
    }

    @Override
    public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        PonderSceneRegistrationHelper<ItemLike> h = helper.withKeyFunction(item -> BuiltInRegistries.ITEM.getKey(item.asItem()));
        h.forComponents(Registration.REACTOR_CONTROLLER.get())
                .addStoryBoard("reactor_controller", ReactorScenes::controller, TAG);
        h.forComponents(Registration.BORON_CARBIDE_CONTROL_ROD.get(), Registration.GRAPHITE_TIPPED_CONTROL_ROD.get())
                .addStoryBoard("control_rods", ReactorScenes::controlRods, TAG);
        h.forComponents(Registration.NEUTRON_DETECTOR.get())
                .addStoryBoard("neutron_detector", ReactorScenes::detector, TAG);
        helper.forComponents(BuiltInRegistries.ITEM.getKey(Registration.LEGACY_FUEL_ASSEMBLY.get()), FUEL_ACCEPTOR)
                .addStoryBoard("refuelling", ReactorScenes::refuelling, TAG);
        h.forComponents(Registration.GRAPHITE_BLOCK.get(), Registration.COOLANT_PORT.get())
                .addStoryBoard("graphite_core", ReactorScenes::graphiteCore, TAG);
        h.forComponents(Registration.COOLANT_PORT.get(), Registration.HEAT_EXCHANGER.get())
                .addStoryBoard("coolant_loop", ReactorScenes::coolantLoop, TAG);
        h.forComponents(Registration.HEAT_EXCHANGER.get(), Registration.COOLANT_PORT.get())
                .addStoryBoard("heat_exchanger", ReactorScenes::heatExchanger, TAG);
        h.forComponents(Registration.ELECTROLYSIS_CELL.get())
                .addStoryBoard("electrolysis_cell", ReactorScenes::electrolysisCell, TAG);
        h.forComponents(Registration.GAS_CENTRIFUGE.get())
                .addStoryBoard("gas_centrifuge", ReactorScenes::gasCentrifuge, TAG);
        h.forComponents(Registration.SPENT_FUEL_RACK.get())
                .addStoryBoard("spent_fuel_rack", ReactorScenes::spentFuelRack, TAG);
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
                .add(Registration.NEUTRON_DETECTOR.get())
                .add(Registration.LEGACY_FUEL_ASSEMBLY.get())
                .add(Registration.GRAPHITE_BLOCK.get())
                .add(Registration.COOLANT_PORT.get())
                .add(Registration.HEAT_EXCHANGER.get())
                .add(Registration.ELECTROLYSIS_CELL.get())
                .add(Registration.GAS_CENTRIFUGE.get())
                .add(Registration.SPENT_FUEL_RACK.get());
        helper.addToTag(TAG).add(FUEL_ACCEPTOR);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(CnaAdditions.MOD_ID, path);
    }
}
