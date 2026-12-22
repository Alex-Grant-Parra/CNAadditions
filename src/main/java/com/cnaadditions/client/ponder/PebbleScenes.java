package com.cnaadditions.client.ponder;

import static com.cnaadditions.client.ponder.PonderLayouts.*;

import com.cnaadditions.Registration;
import com.cnaadditions.fuel.FuelAssemblyItem;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Ponder scenes of the pebble bed: building one and how its fuel goes round. */
final class PebbleScenes {
    private PebbleScenes() {}

    // ------------------------------------------------------------------ building the core

    static void building(SceneBuilder scene, SceneBuildingUtil util) {
        begin(scene, "pebble_bed", "Building a pebble bed");
        Selection floor = util.select().position(4, 1, 4);
        for (BlockPos g : PEBBLE_GRAPHITE) floor = floor.add(util.select().position(g.atY(1)));
        scene.world().showSection(floor, Direction.UP);
        scene.idle(10);
        scene.world().showSection(graphite(util), Direction.DOWN);
        scene.idle(15);
        say(scene, "A pebble bed is a gas-cooled graphite core",
                util.vector().topOf(5, 5, 3), null, true);

        scene.world().showSection(columns(util), Direction.DOWN);
        scene.world().showSection(util.select().fromTo(4, 3, 4, 4, 5, 4), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showOutline(PonderPalette.GREEN, "columns", columns(util), 90);
        say(scene, "Stack upright fuel channels with graphite beside them",
                util.vector().blockSurface(new BlockPos(4, 4, 3), Direction.NORTH), PonderPalette.GREEN, true);

        Selection hoppers = select(util, PEBBLE_HOPPERS);
        scene.world().showSection(hoppers, Direction.DOWN);
        scene.idle(15);
        say(scene, "Put a Pebble Hopper on each column", util.vector().topOf(PEBBLE_HOPPERS[0]), null, true);
        Selection outlets = select(util, PEBBLE_OUTLETS);
        for (BlockPos o : PEBBLE_OUTLETS) outlets = outlets.add(util.select().position(o.below()));
        scene.world().showSection(outlets, Direction.UP);
        scene.idle(15);
        say(scene, "And a Pebble Outlet under it",
                util.vector().blockSurface(PEBBLE_OUTLETS[0], Direction.NORTH), null, false);

        scene.world().showSection(util.select().position(PEBBLE_CONTROLLER), Direction.WEST);
        scene.idle(10);
        scene.world().showSection(util.select().position(PEBBLE_COOLANT).add(util.select().fromTo(PEBBLE_COOLANT.north(2), PEBBLE_COOLANT.north())), Direction.NORTH);
        scene.idle(15);
        scene.overlay().showControls(util.vector().blockSurface(PEBBLE_COOLANT.north(2), Direction.NORTH), Pointing.DOWN, 70).withItem(new ItemStack(com.cnaadditions.coolant.CoolantFluids.HELIUM_TANK.get()));
        say(scene, "Pump neon or helium into a Coolant Port",
                util.vector().blockSurface(PEBBLE_COOLANT.north(), Direction.WEST), null, true);
        say(scene, "A Heat Exchanger uses the hot gas",
                util.vector().blockSurface(PEBBLE_COOLANT.north(2), Direction.NORTH), null, false);

        scene.overlay().showControls(util.vector().topOf(PEBBLE_HOPPERS[1]), Pointing.DOWN, 70).withItem(new ItemStack(Registration.LEU12_FUEL_PEBBLE.get()));
        say(scene, "Fill the hoppers with fuel pebbles",
                util.vector().topOf(PEBBLE_HOPPERS[1]), null, true);
        say(scene, "Never open a hot core: air sets the graphite alight", util.vector().blockSurface(PEBBLE_COOLANT, Direction.WEST), PonderPalette.RED, true);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ circulating the pebbles

    static void circulation(SceneBuilder scene, SceneBuildingUtil util) {
        begin(scene, "pebble_circulation", "Circulating fuel pebbles");
        wholeCore(scene, util);
        ItemStack fresh = new ItemStack(Registration.LEU12_FUEL_PEBBLE.get());
        BlockPos hopper = PEBBLE_HOPPERS[0], outlet = PEBBLE_OUTLETS[0];

        scene.overlay().showControls(util.vector().topOf(hopper), Pointing.DOWN, 70).withItem(fresh);
        say(scene, "Pebbles drop from the hopper and fill the column",
                util.vector().topOf(hopper), null, true);
        scene.overlay().showOutline(PonderPalette.GREEN, "column", util.select().fromTo(hopper.atY(3), hopper.atY(5)), 80);

        say(scene, "The outlet takes loads out of the bottom",
                util.vector().blockSurface(outlet, Direction.NORTH), null, true);

        ItemStack used = FuelAssemblyItem.withRemaining(fresh.copy(), FuelAssemblyItem.life(fresh) / 2);
        scene.world().createItemEntity(util.vector().blockSurface(outlet, Direction.NORTH), new Vec3(0, 0.15, -0.1), used);
        scene.idle(10);
        say(scene, "Carry usable pebbles back to the hopper",
                util.vector().blockSurface(outlet, Direction.NORTH), PonderPalette.GREEN, true);
        ItemStack spent = FuelAssemblyItem.withRemaining(fresh.copy(), 0);
        scene.world().createItemEntity(util.vector().centerOf(outlet.below()), new Vec3(0, -0.1, -0.05), spent);
        scene.idle(10);
        say(scene, "Spent ones leave hot. Cool them in a rack", util.vector().blockSurface(outlet.below(), Direction.NORTH),
                PonderPalette.RED, false);
        scene.overlay().showOutline(PonderPalette.INPUT, "setting", util.select().position(outlet), 90);

        say(scene, "Feed fresh and returned pebbles into the hopper",
                util.vector().topOf(hopper), null, true);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ helpers

    private static void begin(SceneBuilder scene, String id, String title) {
        scene.title(id, title);
        scene.configureBasePlate(0, 0, PLATES.get("pebble_bed"));
        scene.scaleSceneView(0.6f);
        scene.setSceneOffsetY(-2);
        scene.showBasePlate();
        scene.idle(10);
    }

    /** One line of text, shown long enough to read, and the wait for it. */
    private static void say(SceneBuilder scene, String text, Vec3 at, PonderPalette colour, boolean keyFrame) {
        int ticks = Math.max(60, 30 + text.length());
        var t = scene.overlay().showText(ticks).text(text).pointAt(at).placeNearTarget();
        if (colour != null) t.colored(colour);
        if (keyFrame) t.attachKeyFrame();
        scene.idle(ticks + 10);
    }

    private static Selection select(SceneBuildingUtil util, BlockPos[] positions) {
        Selection s = util.select().position(positions[0]);
        for (BlockPos p : positions) s = s.add(util.select().position(p));
        return s;
    }

    private static Selection graphite(SceneBuildingUtil util) {
        Selection s = util.select().position(4, 2, 4);
        for (BlockPos g : PEBBLE_GRAPHITE) s = s.add(util.select().fromTo(g.atY(2), g.atY(5)));
        return s;
    }

    private static Selection columns(SceneBuildingUtil util) {
        Selection s = util.select().fromTo(PEBBLE_HOPPERS[0].atY(3), PEBBLE_HOPPERS[0].atY(5));
        for (BlockPos h : PEBBLE_HOPPERS) s = s.add(util.select().fromTo(h.atY(3), h.atY(5)));
        return s;
    }

    private static void wholeCore(SceneBuilder scene, SceneBuildingUtil util) {
        scene.world().showSection(util.select().fromTo(1, 1, 0, 7, 7, 7), Direction.DOWN);
        scene.idle(20);
    }
}
