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
final class OldMsrScenes {
    private OldMsrScenes() {}

    // ------------------------------------------------------------------ building

    static void building(SceneBuilder scene, SceneBuildingUtil util) {
        beginPlant(scene, "msr", "Building a molten salt reactor");
        Selection graphite = util.select().fromTo(4, 6, 3, 8, 10, 7);
        scene.world().showSection(graphite, Direction.DOWN);
        scene.idle(15);
        say(scene, "A molten salt reactor has no fuel rods: its fuel is dissolved in the salt that cools it. Its core is a block of Sealed Graphite",
                util.vector().topOf(6, 10, 5), null, true);

        Selection shell = util.select().fromTo(3, 5, 2, 9, 11, 8).substract(graphite);
        scene.world().showSection(shell, Direction.DOWN);
        scene.idle(20);
        say(scene, "Close it in a Core Vessel: a hollow box of Core Vessel Walls, 5 to 9 blocks inside each way. Every 4 graphite blocks count as one channel",
                util.vector().blockSurface(new BlockPos(5, 8, 2), Direction.NORTH), null, true);

        for (BlockPos t : MSR_THIMBLES) scene.world().showSection(util.select().position(t.above()), Direction.DOWN);
        scene.world().showSection(util.select().position(MSR_CONTROLLER), Direction.SOUTH);
        scene.idle(15);
        say(scene, "Control rods stand on Control Rod Thimbles in its top face, and a Reactor Controller goes against it",
                util.vector().topOf(MSR_THIMBLES[0].above()), null, true);

        scene.world().showSection(loop(util), Direction.EAST);
        scene.idle(20);
        say(scene, "High-Temperature Pipes join a Salt Port in the bottom face to one in the top face. That loop carries the fuel salt round",
                util.vector().blockSurface(new BlockPos(1, 12, 5), Direction.WEST), PonderPalette.GREEN, true);
        scene.world().showSection(util.select().fromTo(MSR_PUMP.south(), MSR_PUMP.south().east()), Direction.NORTH);
        scene.overlay().showOutline(PonderPalette.GREEN, "pump", util.select().position(MSR_PUMP), 80);
        say(scene, "A High-Temperature Pump, set in line with the pipe and turned by a cogwheel, moves it: a core needs 2 mB a tick for each channel",
                util.vector().blockSurface(MSR_PUMP, Direction.NORTH), PonderPalette.GREEN, false);

        scene.world().showSection(util.select().fromTo(MSR_EXCHANGER.north(2), MSR_EXCHANGER.north()), Direction.SOUTH);
        scene.idle(10);
        say(scene, "In the Primary Heat Exchanger the heat passes to clean coolant salt, so no fuel leaves the loop. A Heat Exchanger turns the hot coolant salt into heat",
                util.vector().blockSurface(MSR_EXCHANGER, Direction.WEST), null, true);
        say(scene, "It holds the salt going into the core at 565 C, and it comes out at 700 C. This core gives 2.5 times the heat of the same number of CNA rods",
                util.vector().blockSurface(new BlockPos(3, 8, 5), Direction.WEST), PonderPalette.GREEN, false);
        say(scene, "Under the loop go the Freeze Plug and Drain Tanks, which every plant needs", util.vector().blockSurface(MSR_PLUG, Direction.NORTH), null, false);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ drain system

    static void draining(SceneBuilder scene, SceneBuildingUtil util) {
        beginPlant(scene, "msr_drain", "The Freeze Plug and Drain Tanks");
        wholePlant(scene, util);
        Vec3 plug = util.vector().blockSurface(MSR_PLUG, Direction.WEST);
        scene.overlay().showOutline(PonderPalette.GREEN, "plug", util.select().position(MSR_PLUG), 80);
        say(scene, "The Freeze Plug is the lowest point of the loop. An Encased Fan blowing on it keeps a plug of salt frozen, which holds the salt up",
                plug, PonderPalette.GREEN, true);
        Selection drains = select(util, MSR_DRAINS);
        scene.overlay().showOutline(PonderPalette.INPUT, "drains", drains, 80);
        say(scene, "Under it are Drain Tanks, touching each other. Together they must hold all the plant's salt: 8 buckets each",
                util.vector().blockSurface(MSR_DRAINS[1], Direction.NORTH), PonderPalette.INPUT, true);

        say(scene, "Fuel salt freezes at 500 C. Salt Heaters on superheated blaze burners, beside the tanks and pipes, melt it and hold it at 560 C",
                util.vector().blockSurface(MSR_DRAIN_HEATER, Direction.WEST), null, true);
        say(scene, "A merely heated burner only keeps a Salt Heater at 480 C: warm, but not molten",
                util.vector().blockSurface(MSR_LOOP_HEATER, Direction.WEST), null, false);
        scene.overlay().showControls(util.vector().topOf(MSR_OFF_GAS), Pointing.DOWN, 70)
                .withItem(new ItemStack(com.cnaadditions.coolant.CoolantFluids.HELIUM_TANK.get()));
        say(scene, "Once everything is above 520 C, the fan is running and the core is wanted, helium from an Off-gas Tank pushes the salt up into the loop",
                util.vector().blockSurface(MSR_OFF_GAS, Direction.WEST), null, true);

        say(scene, "If the fan stops, the plug melts in about 30 seconds and the salt falls into the tanks, where it cannot go critical. A power cut drains the core by itself",
                util.vector().blockSurface(MSR_FAN, Direction.NORTH), PonderPalette.RED, true);
        say(scene, "The tanks shed the decay heat without help. Drained salt may freeze in them: that is safe",
                util.vector().blockSurface(MSR_DRAINS[1], Direction.NORTH), null, false);
        say(scene, "If the salt stays too hot, the Freeze Plug gives a redstone signal. Wire it to a clutch on the fan to drain the core automatically",
                plug, PonderPalette.OUTPUT, true);
        say(scene, "With the controller set to restart by itself, the plant refills and runs again once the fan is back",
                util.vector().blockSurface(MSR_CONTROLLER, Direction.NORTH), PonderPalette.GREEN, false);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ fuelling and running

    static void fuelling(SceneBuilder scene, SceneBuildingUtil util) {
        beginPlant(scene, "msr_fuel", "Fuelling a molten salt reactor");
        wholePlant(scene, util);
        Vec3 feed = util.vector().blockSurface(MSR_FEED, Direction.WEST);
        scene.overlay().showControls(util.vector().topOf(MSR_HOPPER), Pointing.DOWN, 70).withItem(new ItemStack(Registration.U233_FUEL_SALT.get()));
        say(scene, "Feed frozen Fuel Salt into a Salt Feed Port. It melts into the Drain Tanks, as long as they have room",
                feed, null, true);
        scene.overlay().showControls(util.vector().topOf(MSR_HOPPER), Pointing.DOWN, 70).withItem(new ItemStack(Registration.HEU33_FUEL_SALT.get()));
        say(scene, "A core starts on U-233 Fuel Salt, or on HEU 33 percent Fuel Salt. Carrier Salt and Thorium Salt dilute it", feed, null, false);
        say(scene, "A 5 by 5 by 5 core and its loop hold about 35 buckets. The controller's goggles say how much is still missing",
                util.vector().blockSurface(MSR_CONTROLLER, Direction.NORTH), null, false);
        scene.overlay().showControls(util.vector().topOf(MSR_HOPPER), Pointing.DOWN, 70).withItem(new ItemStack(Registration.U233_ENRICHING_CAPSULE.get()));
        say(scene, "As the fuel burns, the port asks for more (comparator 15) and takes one Enriching Capsule every 10 seconds. A hopper of them runs the core for hours",
                feed, PonderPalette.GREEN, true);
        scene.overlay().showOutline(PonderPalette.GREEN, "sparger", util.select().position(MSR_SPARGER).add(util.select().position(MSR_OFF_GAS)), 80);
        say(scene, "A Sparger bubbles helium from the Off-gas Tank through the salt and carries the xenon off. With it there is no restart pit",
                util.vector().blockSurface(MSR_SPARGER, Direction.WEST), PonderPalette.GREEN, true);
        say(scene, "Breaking a full Off-gas Tank lets the fission gas out as fallout", util.vector().blockSurface(MSR_OFF_GAS, Direction.NORTH), PonderPalette.RED, false);
        say(scene, "When the pumps stop, delayed neutrons the salt carried outside come back into the core, so the controller trips it",
                util.vector().blockSurface(MSR_PUMP, Direction.NORTH), null, true);
        say(scene, "A broken pipe spills the salt as Frozen Fuel Salt, as radioactive as corium. Shield the whole loop, not only the core",
                util.vector().blockSurface(new BlockPos(1, 12, 5), Direction.WEST), PonderPalette.RED, false);
        say(scene, "Mine the frozen blocks and feed them back into a Salt Feed Port: each returns what it held, once the loop is repaired", feed,
                PonderPalette.GREEN, true);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ breeding

    static void breeding(SceneBuilder scene, SceneBuildingUtil util) {
        beginPlant(scene, "msr_breed", "Breeding fuel from thorium");
        wholePlant(scene, util);
        say(scene, "Neutrons the fuel does not need turn the salt's thorium into protactinium, which decays into U-233. A plant left alone burns more than it makes",
                util.vector().blockSurface(MSR_MIN.offset(0, 3, 3), Direction.WEST), null, true);
        Selection unit = util.select().position(MSR_PROCESSOR);
        scene.overlay().showOutline(PonderPalette.GREEN, "unit", unit, 80);
        say(scene, "A Salt Processing Unit beside the loop, turned from below and fed with fluorine, takes the fission products out as liquid waste",
                util.vector().blockSurface(MSR_PROCESSOR, Direction.WEST), PonderPalette.GREEN, true);
        Selection tanks = select(util, MSR_DECAY_TANKS);
        scene.overlay().showOutline(PonderPalette.INPUT, "tanks", tanks, 80);
        say(scene, "It moves protactinium into Decay Tanks, out of the neutrons' way. It takes about 11 hours for half to become U-233, so a new breeder needs make-up at first",
                util.vector().blockSurface(MSR_DECAY_TANKS[1], Direction.WEST), PonderPalette.INPUT, true);
        say(scene, "Only a core at least 7 blocks inside, with a Sparger, processing and enough tanks, makes more than it burns. About 40 units of protactinium go in each tank",
                util.vector().blockSurface(MSR_CONTROLLER, Direction.NORTH), null, false);
        scene.overlay().showControls(util.vector().topOf(MSR_PROCESSOR), Pointing.DOWN, 70).withItem(new ItemStack(Registration.URANIUM_233_OXIDE.get()));
        say(scene, "Spare fissile is skimmed off: the seed charge's uranium as LEU 12 percent hexafluoride from the top, then bred U-233 as oxide",
                util.vector().topOf(MSR_PROCESSOR), PonderPalette.OUTPUT, true);
        scene.overlay().showControls(util.vector().topOf(MSR_HOPPER), Pointing.DOWN, 70).withItem(new ItemStack(Registration.THORIUM_TETRAFLUORIDE.get()));
        say(scene, "Keep a hopper of Thorium Tetrafluoride on the Salt Feed Port: thorium is all a running breeder uses up",
                util.vector().blockSurface(MSR_FEED, Direction.WEST), null, true);
        say(scene, "A Tritium Removal Unit on the Off-gas Tank takes out the tritium the Sparger carries there",
                util.vector().blockSurface(MSR_TRITIUM, Direction.WEST), null, true);
        say(scene, "A Processing Unit can salvage Frozen Fuel Salt instead, but gets at most one U-233 Oxide a block. A Salt Feed Port returns all of it",
                util.vector().blockSurface(MSR_PROCESSOR, Direction.WEST), null, false);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ calutron

    static void calutron(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("old_calutron", "The Calutron");
        scene.configureBasePlate(0, 0, PLATES.get("calutron"));
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(CALUTRON.below(), CALUTRON), Direction.DOWN);
        scene.world().showSection(util.select().position(CALUTRON.north()), Direction.SOUTH);
        scene.idle(20);
        Vec3 side = util.vector().blockSurface(CALUTRON, Direction.WEST);
        say(scene, "A Calutron separates isotopes with magnets. A molten salt reactor needs two things only it can make", side, null, true);
        say(scene, "It runs only at 256 RPM, where it draws 2,949,120 SU: ten of the largest boilers. In practice only a fission reactor can drive it",
                util.vector().centerOf(CALUTRON.below()), PonderPalette.RED, true);
        scene.overlay().showControls(util.vector().topOf(CALUTRON), Pointing.DOWN, 70).withItem(new ItemStack(Registration.LITHIUM_7.get()));
        say(scene, "Lithium ingots give Lithium-7 for the fuel salt, 2 minutes each, and now and then a Lithium-6", side, PonderPalette.GREEN, true);
        scene.overlay().showControls(util.vector().topOf(CALUTRON), Pointing.DOWN, 70).withItem(new ItemStack(Registration.HEU33_URANIUM_TETRAFLUORIDE.get()));
        say(scene, "Three LEU 12 percent Uranium Tetrafluoride give one HEU 33 percent, 5 minutes each, the other way to start a core", side, PonderPalette.GREEN, false);
        say(scene, "Funnels put the feed in and take the products out, from any face", util.vector().blockSurface(CALUTRON.north(), Direction.NORTH), PonderPalette.INPUT, false);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ making the salt

    static void saltMaking(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("old_salt_making", "Making fuel salt");
        scene.configureBasePlate(0, 0, PLATES.get("salt_making"));
        scene.scaleSceneView(0.8f);
        scene.showBasePlate();
        scene.idle(10);
        station(scene, util, DISSOLVE);
        Vec3 dissolve = util.vector().blockSurface(DISSOLVE, Direction.NORTH);
        item(scene, util, DISSOLVE, Items.EMERALD);
        say(scene, "Beryllium comes from emeralds. Crush them to Beryl Powder", dissolve, null, true);
        say(scene, "A superheated mixer dissolves 8 of them with hydrogen fluoride. Four lots of that solution, boiled down, give one Beryllium Fluoride: 32 emeralds",
                dissolve, null, false);

        station(scene, util, FLUORIDES);
        Vec3 fluorides = util.vector().blockSurface(FLUORIDES, Direction.NORTH);
        item(scene, util, FLUORIDES, Registration.LITHIUM_7.get());
        say(scene, "Two Lithium-7 from a Calutron, with hydrogen fluoride, make Lithium-7 Fluoride", fluorides, null, true);
        item(scene, util, FLUORIDES, Registration.THORIUM_TETRAFLUORIDE.get());
        say(scene, "Radioactive Thorium with hydrogen fluoride makes Thorium Tetrafluoride", fluorides, null, false);

        station(scene, util, BLEND);
        Vec3 blend = util.vector().blockSurface(BLEND, Direction.NORTH);
        item(scene, util, BLEND, Registration.CARRIER_SALT.get());
        say(scene, "Two Lithium-7 Fluoride and one Beryllium Fluoride, cleaned with hydrogen fluoride and hydrogen, make Carrier Salt", blend, null, true);
        item(scene, util, BLEND, Registration.THORIUM_SALT.get());
        say(scene, "Carrier Salt and Thorium Tetrafluoride make Thorium Salt", blend, null, false);
        item(scene, util, BLEND, Registration.U233_FUEL_SALT.get());
        say(scene, "Thorium Salt with Uranium-233 Oxide, or with HEU 33 percent, makes Fuel Salt", blend, PonderPalette.GREEN, true);
        item(scene, util, BLEND, Registration.NICKEL_ALLOY_SHEET.get());
        say(scene, "The plant itself is nickel alloy: two nickel and one steel ingot, mixed superheated, then pressed into sheets", blend, null, false);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ helpers

    private static void beginPlant(SceneBuilder scene, String id, String title) {
        scene.title("old_" + id, title);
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
        int ticks = Math.max(80, 30 + text.length() * 3 / 4);
        var t = scene.overlay().showText(ticks).text(text).pointAt(at).placeNearTarget();
        if (colour != null) t.colored(colour);
        if (keyFrame) t.attachKeyFrame();
        scene.idle(ticks + 10);
    }
}
