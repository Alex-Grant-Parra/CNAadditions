package com.cnaadditions.client.ponder;

import static com.cnaadditions.client.ponder.PonderLayouts.*;

import com.cnaadditions.Registration;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.phys.Vec3;

/** Ponder scenes of the molten salt reactor: building it, its drain system, fuelling it, and making its salt. */
final class MsrScenes {
    private MsrScenes() {}

    // ------------------------------------------------------------------ building

    static void building(SceneBuilder scene, SceneBuildingUtil util) {
        beginPlant(scene, "msr", "Building a molten salt reactor");
        Selection graphite = util.select().fromTo(4, 6, 3, 8, 10, 7);
        scene.world().showSection(graphite, Direction.DOWN);
        scene.idle(15);
        say(scene, "The core is a block of Sealed Graphite",
                util.vector().topOf(6, 10, 5), null, true);

        Selection shell = util.select().fromTo(3, 5, 2, 9, 11, 8).substract(graphite);
        scene.world().showSection(shell, Direction.DOWN);
        scene.idle(20);
        say(scene, "Surround it with Core Vessel Walls",
                util.vector().blockSurface(new BlockPos(5, 8, 2), Direction.NORTH), null, true);

        for (BlockPos t : MSR_THIMBLES) scene.world().showSection(util.select().position(t.above()), Direction.DOWN);
        scene.world().showSection(util.select().position(MSR_CONTROLLER), Direction.SOUTH);
        scene.idle(15);
        say(scene, "Add control rods and a Reactor Controller",
                util.vector().topOf(MSR_THIMBLES[0].above()), null, true);

        scene.world().showSection(loop(util), Direction.EAST);
        scene.idle(20);
        say(scene, "Pipe the bottom Salt Port round to the top one",
                util.vector().blockSurface(new BlockPos(1, 12, 5), Direction.WEST), PonderPalette.GREEN, true);
        scene.world().showSection(util.select().fromTo(MSR_PUMP.south(), MSR_PUMP.south().east()), Direction.NORTH);
        scene.overlay().showOutline(PonderPalette.GREEN, "pump", util.select().position(MSR_PUMP), 80);
        say(scene, "A High-Temperature Pump moves the salt",
                util.vector().blockSurface(MSR_PUMP, Direction.NORTH), PonderPalette.GREEN, false);

        scene.world().showSection(util.select().fromTo(MSR_EXCHANGER.north(2), MSR_EXCHANGER.north()), Direction.SOUTH);
        scene.idle(10);
        say(scene, "A Primary Heat Exchanger takes the heat out",
                util.vector().blockSurface(MSR_EXCHANGER, Direction.WEST), null, true);
        say(scene, "Add a Freeze Plug and Drain Tanks", util.vector().blockSurface(MSR_PLUG, Direction.NORTH), null, false);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ drain system

    static void draining(SceneBuilder scene, SceneBuildingUtil util) {
        beginPlant(scene, "msr_drain", "The Freeze Plug and Drain Tanks");
        wholePlant(scene, util);
        Vec3 plug = util.vector().blockSurface(MSR_PLUG, Direction.WEST);
        scene.overlay().showOutline(PonderPalette.GREEN, "plug", util.select().position(MSR_PLUG), 80);
        say(scene, "A fan keeps the Freeze Plug frozen",
                plug, PonderPalette.GREEN, true);
        Selection drains = select(util, MSR_DRAINS);
        scene.overlay().showOutline(PonderPalette.INPUT, "drains", drains, 80);
        say(scene, "Drain Tanks below must hold all the salt",
                util.vector().blockSurface(MSR_DRAINS[1], Direction.NORTH), PonderPalette.INPUT, true);

        say(scene, "Superheated Salt Heaters melt the salt",
                util.vector().blockSurface(MSR_DRAIN_HEATER, Direction.WEST), null, true);
        scene.overlay().showControls(util.vector().topOf(MSR_OFF_GAS), Pointing.DOWN, 70)
                .withItem(new ItemStack(com.cnaadditions.coolant.CoolantFluids.HELIUM_TANK.get()));
        say(scene, "Helium from an Off-gas Tank fills the loop",
                util.vector().blockSurface(MSR_OFF_GAS, Direction.WEST), null, true);

        say(scene, "If the fan stops, the salt drains safely",
                util.vector().blockSurface(MSR_FAN, Direction.NORTH), PonderPalette.RED, true);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ fuelling and running

    static void fuelling(SceneBuilder scene, SceneBuildingUtil util) {
        beginPlant(scene, "msr_fuel", "Fuelling a molten salt reactor");
        wholePlant(scene, util);
        Vec3 feed = util.vector().blockSurface(MSR_FEED, Direction.WEST);
        scene.overlay().showControls(util.vector().topOf(MSR_HOPPER), Pointing.DOWN, 70).withItem(new ItemStack(Registration.U233_FUEL_SALT.get()));
        say(scene, "Feed Fuel Salt into a Salt Feed Port",
                feed, null, true);
        scene.overlay().showControls(util.vector().topOf(MSR_HOPPER), Pointing.DOWN, 70).withItem(new ItemStack(Registration.HEU33_FUEL_SALT.get()));
        say(scene, "Start with U-233 or HEU 33 percent salt", feed, null, false);
        scene.overlay().showControls(util.vector().topOf(MSR_HOPPER), Pointing.DOWN, 70).withItem(new ItemStack(Registration.U233_ENRICHING_CAPSULE.get()));
        say(scene, "Keep it fed with Enriching Capsules",
                feed, PonderPalette.GREEN, true);
        scene.overlay().showOutline(PonderPalette.GREEN, "sparger", util.select().position(MSR_SPARGER).add(util.select().position(MSR_OFF_GAS)), 80);
        say(scene, "A Sparger removes xenon",
                util.vector().blockSurface(MSR_SPARGER, Direction.WEST), PonderPalette.GREEN, true);
        say(scene, "Leaked salt is highly radioactive. Shield the loop",
                util.vector().blockSurface(new BlockPos(1, 12, 5), Direction.WEST), PonderPalette.RED, false);
        say(scene, "Feed frozen salt back after repairs", feed,
                PonderPalette.GREEN, true);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ breeding

    static void breeding(SceneBuilder scene, SceneBuildingUtil util) {
        beginPlant(scene, "msr_breed", "Breeding fuel from thorium");
        wholePlant(scene, util);
        say(scene, "A core can breed U-233 from thorium",
                util.vector().blockSurface(MSR_MIN.offset(0, 3, 3), Direction.WEST), null, true);
        Selection unit = util.select().position(MSR_PROCESSOR);
        scene.overlay().showOutline(PonderPalette.GREEN, "unit", unit, 80);
        say(scene, "A Salt Processing Unit cleans the salt. Feed it fluorine",
                util.vector().blockSurface(MSR_PROCESSOR, Direction.WEST), PonderPalette.GREEN, true);
        Selection tanks = select(util, MSR_DECAY_TANKS);
        scene.overlay().showOutline(PonderPalette.INPUT, "tanks", tanks, 80);
        say(scene, "Decay Tanks turn protactinium into U-233",
                util.vector().blockSurface(MSR_DECAY_TANKS[1], Direction.WEST), PonderPalette.INPUT, true);
        say(scene, "Breeding needs a large core and a Sparger",
                util.vector().blockSurface(MSR_CONTROLLER, Direction.NORTH), null, false);
        scene.overlay().showControls(util.vector().topOf(MSR_HOPPER), Pointing.DOWN, 70).withItem(new ItemStack(Registration.THORIUM_TETRAFLUORIDE.get()));
        say(scene, "Keep feeding Thorium Tetrafluoride",
                util.vector().blockSurface(MSR_FEED, Direction.WEST), null, true);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ calutron

    static void calutron(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("calutron", "The Calutron");
        scene.configureBasePlate(0, 0, PLATES.get("calutron"));
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(CALUTRON.below(), CALUTRON), Direction.DOWN);
        scene.world().showSection(util.select().position(CALUTRON.north()), Direction.SOUTH);
        scene.idle(20);
        Vec3 side = util.vector().blockSurface(CALUTRON, Direction.WEST);
        say(scene, "Turn the Calutron at exactly 256 RPM",
                util.vector().centerOf(CALUTRON.below()), PonderPalette.RED, true);
        scene.overlay().showControls(util.vector().topOf(CALUTRON), Pointing.DOWN, 70).withItem(new ItemStack(Registration.LITHIUM_7.get()));
        say(scene, "Lithium ingots give Lithium-7", side, PonderPalette.GREEN, true);
        scene.overlay().showControls(util.vector().topOf(CALUTRON), Pointing.DOWN, 70).withItem(new ItemStack(Registration.HEU33_URANIUM_TETRAFLUORIDE.get()));
        say(scene, "LEU 12 percent gives HEU 33 percent", side, PonderPalette.GREEN, false);
        say(scene, "Funnels load and empty it", util.vector().blockSurface(CALUTRON.north(), Direction.NORTH), PonderPalette.INPUT, false);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ making the salt

    static void saltMaking(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("salt_making", "Making fuel salt");
        scene.configureBasePlate(0, 0, PLATES.get("salt_making"));
        scene.scaleSceneView(0.8f);
        scene.showBasePlate();
        scene.idle(10);
        station(scene, util, DISSOLVE);
        Vec3 dissolve = util.vector().blockSurface(DISSOLVE, Direction.NORTH);
        item(scene, util, DISSOLVE, Items.EMERALD);
        say(scene, "Crush emeralds into Beryl Powder", dissolve, null, true);
        say(scene, "A superheated mixer turns it into Beryllium Fluoride",
                dissolve, null, false);

        station(scene, util, FLUORIDES);
        Vec3 fluorides = util.vector().blockSurface(FLUORIDES, Direction.NORTH);
        item(scene, util, FLUORIDES, Registration.LITHIUM_7.get());
        say(scene, "Mix Lithium-7 with hydrogen fluoride", fluorides, null, true);
        item(scene, util, FLUORIDES, Registration.THORIUM_TETRAFLUORIDE.get());
        say(scene, "Do the same with Radioactive Thorium", fluorides, null, false);

        station(scene, util, BLEND);
        Vec3 blend = util.vector().blockSurface(BLEND, Direction.NORTH);
        item(scene, util, BLEND, Registration.CARRIER_SALT.get());
        say(scene, "Blend the fluorides into Carrier Salt", blend, null, true);
        item(scene, util, BLEND, Registration.THORIUM_SALT.get());
        say(scene, "Add thorium for Thorium Salt", blend, null, false);
        item(scene, util, BLEND, Registration.U233_FUEL_SALT.get());
        say(scene, "Add U-233 or HEU for Fuel Salt", blend, PonderPalette.GREEN, true);
        item(scene, util, BLEND, Registration.NICKEL_ALLOY_SHEET.get());
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ helpers

    private static void beginPlant(SceneBuilder scene, String id, String title) {
        scene.title(id, title);
        scene.configureBasePlate(0, 0, PLATES.get("msr"));
        scene.scaleSceneView(0.45f);
        scene.setSceneOffsetY(-4);
        scene.showBasePlate();
        scene.idle(10);
    }

    private static void wholePlant(SceneBuilder scene, SceneBuildingUtil util) {
        scene.world().showSection(util.select().fromTo(0, 1, 0, 10, 14, 10), Direction.DOWN);
        scene.idle(20);
    }

    /** The salt loop outside the vessel, down to its bottom run (not the plug or the tanks). */
    private static Selection loop(SceneBuildingUtil util) {
        return util.select().fromTo(1, 4, 5, 2, 13, 5)
                .add(util.select().fromTo(3, 13, 5, 6, 13, 5))
                .add(util.select().position(6, 12, 5))
                .add(util.select().fromTo(3, 4, 5, 6, 4, 5))
                .add(util.select().position(MSR_HOPPER))
                .add(util.select().position(MSR_OFF_GAS));
    }

    private static Selection select(SceneBuildingUtil util, BlockPos[] positions) {
        Selection s = util.select().position(positions[0]);
        for (BlockPos p : positions) s = s.add(util.select().position(p));
        return s;
    }

    private static void station(SceneBuilder scene, SceneBuildingUtil util, BlockPos basin) {
        scene.world().showSection(util.select().fromTo(basin.getX(), 1, basin.getZ() - 2, basin.getX(), 4, basin.getZ() + 1), Direction.DOWN);
        scene.idle(15);
    }

    private static void item(SceneBuilder scene, SceneBuildingUtil util, BlockPos basin, ItemLike item) {
        scene.overlay().showControls(util.vector().topOf(basin.above(2)), Pointing.DOWN, 70).withItem(new ItemStack(item));
    }

    /** One line of text, shown long enough to read, and the wait for it. */
    private static void say(SceneBuilder scene, String text, Vec3 at, PonderPalette colour, boolean keyFrame) {
        int ticks = Math.max(60, 30 + text.length());
        var t = scene.overlay().showText(ticks).text(text).pointAt(at).placeNearTarget();
        if (colour != null) t.colored(colour);
        if (keyFrame) t.attachKeyFrame();
        scene.idle(ticks + 10);
    }
}
