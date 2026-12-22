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
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Ponder scenes of the pebble bed: building one, how its fuel goes round, and how it rides out losing its gas. */
final class OldPebbleScenes {
    private OldPebbleScenes() {}

    // ------------------------------------------------------------------ building the core

    static void building(SceneBuilder scene, SceneBuildingUtil util) {
        begin(scene, "pebble_bed", "Building a pebble bed");
        Selection floor = util.select().position(4, 1, 4);
        for (BlockPos g : PEBBLE_GRAPHITE) floor = floor.add(util.select().position(g.atY(1)));
        scene.world().showSection(floor, Direction.UP);
        scene.idle(10);
        scene.world().showSection(graphite(util), Direction.DOWN);
        scene.idle(15);
        say(scene, "A pebble bed is a graphite core cooled by gas. Its fuel is not in assemblies: it is graphite pebbles that flow down through the core",
                util.vector().topOf(5, 5, 3), null, true);

        scene.world().showSection(columns(util), Direction.DOWN);
        scene.world().showSection(util.select().fromTo(4, 3, 4, 4, 5, 4), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showOutline(PonderPalette.GREEN, "columns", columns(util), 90);
        say(scene, "Stack fuel channels into upright columns, with graphite on at least two sides of each, and control rods beside them",
                util.vector().blockSurface(new BlockPos(4, 4, 3), Direction.NORTH), PonderPalette.GREEN, true);

        Selection hoppers = select(util, PEBBLE_HOPPERS);
        scene.world().showSection(hoppers, Direction.DOWN);
        scene.idle(15);
        say(scene, "Put a Pebble Hopper on top of each column", util.vector().topOf(PEBBLE_HOPPERS[0]), null, true);
        Selection outlets = select(util, PEBBLE_OUTLETS);
        for (BlockPos o : PEBBLE_OUTLETS) outlets = outlets.add(util.select().position(o.below()));
        scene.world().showSection(outlets, Direction.UP);
        scene.idle(15);
        say(scene, "...and a Pebble Outlet under it. A column without both gets no pebbles, and the controller names the channels left out",
                util.vector().blockSurface(PEBBLE_OUTLETS[0], Direction.NORTH), null, false);

        scene.world().showSection(util.select().position(PEBBLE_CONTROLLER), Direction.WEST);
        scene.idle(10);
        scene.world().showSection(util.select().position(PEBBLE_COOLANT).add(util.select().fromTo(PEBBLE_COOLANT.north(2), PEBBLE_COOLANT.north())), Direction.NORTH);
        scene.idle(15);
        scene.overlay().showControls(util.vector().blockSurface(PEBBLE_COOLANT.north(2), Direction.NORTH), Pointing.DOWN, 70).withItem(new ItemStack(com.cnaadditions.coolant.CoolantFluids.HELIUM_TANK.get()));
        say(scene, "Pump neon or helium into the Coolant Ports, 6 mB a tick for each channel. The controller then reads Pebble bed",
                util.vector().blockSurface(PEBBLE_COOLANT.north(), Direction.WEST), null, true);
        say(scene, "TFMG's centrifuge gets neon out of air. Helium carries heat far better: the same core makes 60 percent more power with it",
                util.vector().blockSurface(PEBBLE_COOLANT.north(), Direction.WEST), PonderPalette.GREEN, false);
        say(scene, "Hot gas comes back out of the port. A Heat Exchanger turns it back to cold gas, giving its heat to heat pipes",
                util.vector().blockSurface(PEBBLE_COOLANT.north(2), Direction.NORTH), null, false);

        scene.overlay().showControls(util.vector().topOf(PEBBLE_HOPPERS[1]), Pointing.DOWN, 70).withItem(new ItemStack(Registration.LEU12_FUEL_PEBBLE.get()));
        say(scene, "Its fuel is LEU 12 percent pebbles, or thorium pebbles driven by U-233. The pebbles carry most of their moderator with them",
                util.vector().topOf(PEBBLE_HOPPERS[1]), null, true);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ circulating the pebbles

    static void circulation(SceneBuilder scene, SceneBuildingUtil util) {
        begin(scene, "pebble_circulation", "Circulating fuel pebbles");
        wholeCore(scene, util);
        ItemStack fresh = new ItemStack(Registration.LEU12_FUEL_PEBBLE.get());
        BlockPos hopper = PEBBLE_HOPPERS[0], outlet = PEBBLE_OUTLETS[0];

        scene.overlay().showControls(util.vector().topOf(hopper), Pointing.DOWN, 70).withItem(fresh);
        say(scene, "Feed fuel pebbles into the hoppers. Each load drops into the empty channels below, a few seconds apart, until the column is full",
                util.vector().topOf(hopper), null, true);
        scene.overlay().showOutline(PonderPalette.GREEN, "column", util.select().fromTo(hopper.atY(3), hopper.atY(5)), 80);
        say(scene, "One pebble item is a whole channel's load of thousands of pebbles", util.vector().blockSurface(hopper.atY(4), Direction.NORTH), null, false);

        say(scene, "Every so often the Pebble Outlet takes the bottom load out. The column moves down one channel while the hopper puts the next load in at the top",
                util.vector().blockSurface(outlet, Direction.NORTH), null, true);
        say(scene, "The pace is set so each pebble passes through about 10 times in its life. A redstone pulse takes one out at once; a steady signal holds the column",
                util.vector().blockSurface(outlet, Direction.NORTH), null, false);

        ItemStack used = FuelAssemblyItem.withRemaining(fresh.copy(), FuelAssemblyItem.life(fresh) / 2);
        scene.world().createItemEntity(util.vector().blockSurface(outlet, Direction.NORTH), new Vec3(0, 0.15, -0.1), used);
        scene.idle(10);
        say(scene, "Its burnup sensor sorts them. Loads with fuel left come out of its sides: carry them back up to the hopper with belts, an elevator or a Mechanical Arm",
                util.vector().blockSurface(outlet, Direction.NORTH), PonderPalette.GREEN, true);
        ItemStack spent = FuelAssemblyItem.withRemaining(fresh.copy(), 0);
        scene.world().createItemEntity(util.vector().centerOf(outlet.below()), new Vec3(0, -0.1, -0.05), spent);
        scene.idle(10);
        say(scene, "Spent loads drop out of the bottom, still hot. Send them on to a Spent Fuel Rack", util.vector().blockSurface(outlet.below(), Direction.NORTH),
                PonderPalette.RED, false);
        scene.overlay().showOutline(PonderPalette.INPUT, "setting", util.select().position(outlet), 90);
        say(scene, "The setting on the outlet's side is the burnup from which a load counts as spent: 90 percent unless you change it",
                util.vector().blockSurface(outlet, Direction.WEST), PonderPalette.INPUT, true);

        say(scene, "The hopper always takes loads coming round again, but fresh ones only when it is empty. Feed both into it: fresh fuel then goes in just as fast as spent fuel leaves",
                util.vector().topOf(hopper), null, true);
        say(scene, "With pebbles of every burnup mixed in it, the core needs no refuelling outage and holds little spare reactivity",
                util.vector().topOf(4, 6, 4), PonderPalette.GREEN, false);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ losing the gas

    static void cooling(SceneBuilder scene, SceneBuildingUtil util) {
        begin(scene, "pebble_cooling", "Cooling a pebble bed");
        wholeCore(scene, util);
        Vec3 port = util.vector().blockSurface(PEBBLE_COOLANT.north(), Direction.WEST);
        say(scene, "Gas cannot boil, so a pebble bed has no void effect and no steam to explode", port, null, true);
        say(scene, "If its gas flow falls, its power follows the flow down by itself. There is no SCRAM, so nothing has to restart it",
                port, PonderPalette.GREEN, true);
        scene.effects().emitParticles(util.vector().topOf(5, 5, 3), scene.effects().particleEmitterWithinBlockSpace(ParticleTypes.SMOKE, new Vec3(0, 0.05, 0)), 1f, 60);
        say(scene, "With no flow at all it shuts itself down. Its graphite sheds the decay heat on its own: the fuel gets hot, but nowhere near melting",
                util.vector().topOf(4, 6, 4), null, false);
        say(scene, "When the gas comes back, the power climbs back to its target with no help", port, PonderPalette.GREEN, false);
        say(scene, "Hot gas backing up, because the Heat Exchangers stop taking it, sets the power back the same way", util.vector().blockSurface(PEBBLE_COOLANT.north(2), Direction.NORTH),
                null, true);
        scene.overlay().showControls(util.vector().blockSurface(PEBBLE_CONTROLLER, Direction.WEST), Pointing.LEFT, 70)
                .withItem(new ItemStack(Registration.LEACHED_THORIUM.get()));
        say(scene, "Helium comes from roasting Leached Thorium in a heated mixer: the thorium's decay trapped it there", util.vector().blockSurface(PEBBLE_CONTROLLER, Direction.WEST),
                null, true);
        say(scene, "The Low-flow running override turns the setback off. Then only the fuel temperature trip stands between the core and damage",
                util.vector().blockSurface(PEBBLE_CONTROLLER, Direction.WEST), PonderPalette.RED, false);

        Vec3 hole = util.vector().centerOf(PEBBLE_COOLANT);
        scene.world().hideSection(util.select().position(PEBBLE_COOLANT), Direction.NORTH);
        scene.idle(15);
        scene.effects().emitParticles(hole, scene.effects().particleEmitterWithinBlockSpace(ParticleTypes.FLAME, new Vec3(0, 0.03, -0.02)), 3f, 170);
        scene.effects().emitParticles(hole, scene.effects().particleEmitterWithinBlockSpace(ParticleTypes.LARGE_SMOKE, new Vec3(0, 0.08, -0.03)), 1f, 170);
        say(scene, "Take a Coolant Port, Pebble Hopper or Pebble Outlet out of a hot core and air gets in: the graphite catches fire", hole,
                PonderPalette.RED, true);
        say(scene, "The core trips, graphite burns away and fallout spreads until you put a block back in the hole, or the core cools", hole,
                PonderPalette.RED, false);
        scene.world().showSection(util.select().position(PEBBLE_COOLANT), Direction.SOUTH);
        scene.idle(15);
        say(scene, "Before any maintenance, shut down and let the decay heat die away. Losing the gas flow alone never starts a fire", hole, null, true);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ helpers

    private static void begin(SceneBuilder scene, String id, String title) {
        scene.title("old_" + id, title);
        scene.configureBasePlate(0, 0, PLATES.get("pebble_bed"));
        scene.scaleSceneView(0.6f);
        scene.setSceneOffsetY(-2);
        scene.showBasePlate();
        scene.idle(10);
    }

    /** One line of text, shown long enough to read, and the wait for it. */
    private static void say(SceneBuilder scene, String text, Vec3 at, PonderPalette colour, boolean keyFrame) {
        int ticks = Math.max(80, 30 + text.length() * 3 / 4);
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
