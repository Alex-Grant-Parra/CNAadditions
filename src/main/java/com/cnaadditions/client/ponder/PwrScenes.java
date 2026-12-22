package com.cnaadditions.client.ponder;

import static com.cnaadditions.client.ponder.PonderLayouts.*;

import com.cnaadditions.Registration;
import com.cnaadditions.pressure.ReliefValveBlock;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/** Ponder scenes of the pressurised-water (PWR-style) reactor, its steam generators. */
final class PwrScenes {
    private PwrScenes() {}

    // ------------------------------------------------------------------ building the core

    static void building(SceneBuilder scene, SceneBuildingUtil util) {
        begin(scene, "pwr_building", "Building a pressurised-water reactor", "pwr", 0.6f);
        Selection rods = util.select().fromTo(4, 2, 4, 4, 4, 4);

        scene.world().showSection(util.select().fromTo(2, 1, 2, 6, 1, 6), Direction.UP);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(6, 2, 2, 6, 4, 6).add(util.select().fromTo(2, 2, 6, 5, 4, 6)), Direction.DOWN);
        scene.idle(15);
        say(scene, "Surround the core with Pressure Vessel blocks", util.vector().topOf(6, 4, 4), null, true);

        scene.world().showSection(fuel(util), Direction.DOWN);
        scene.world().showSection(rods, Direction.DOWN);
        scene.idle(15);
        say(scene, "Fuel and control rods go inside. No graphite needed",
                util.vector().topOf(4, 4, 3), null, true);
        scene.overlay().showControls(util.vector().topOf(3, 4, 4), Pointing.DOWN, 70).withItem(new ItemStack(Registration.LEU45_FUEL_ASSEMBLY.get()));
        say(scene, "Use LEU 4.5 percent fuel",
                util.vector().topOf(3, 4, 4), null, false);

        Selection west = util.select().fromTo(2, 2, 2, 2, 4, 5), north = util.select().fromTo(3, 2, 2, 5, 4, 2);
        Selection gap = util.select().position(PWR_GAP);
        scene.world().showSection(west, Direction.EAST);
        scene.world().showSection(north.substract(gap), Direction.SOUTH);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(2, 5, 2, 6, 5, 6), Direction.DOWN);
        scene.idle(20);
        scene.overlay().showOutline(PonderPalette.GREEN, "fittings", util.select().position(PWR_CONTROLLER).add(util.select().position(PWR_COOLANT)), 100);
        say(scene, "Controller, ports and control rods can sit in the walls",
                util.vector().blockSurface(PWR_CONTROLLER, Direction.WEST), PonderPalette.GREEN, true);

        scene.overlay().showOutline(PonderPalette.RED, "gap", gap, 90);
        say(scene, "Close every face. Goggles show any gap",
                util.vector().blockSurface(PWR_GAP, Direction.NORTH), PonderPalette.RED, true);
        scene.world().showSection(gap, Direction.SOUTH);
        scene.idle(15);

        scene.world().showSection(util.select().fromTo(PWR_PRESSURISER.below(), PWR_PRESSURISER), Direction.EAST);
        scene.idle(15);
        scene.world().showSection(util.select().fromTo(PWR_COOLANT.north(2), PWR_COOLANT.north()), Direction.SOUTH);
        scene.idle(15);
        say(scene, "Pump water into a Coolant Port",
                util.vector().blockSurface(PWR_COOLANT.north(), Direction.WEST), null, true);
        scene.world().showSection(util.select().position(PWR_VALVE), Direction.DOWN);
        scene.idle(15);
        say(scene, "Always fit a Relief Valve", util.vector().topOf(PWR_VALVE), PonderPalette.RED, true);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ pressure

    static void pressure(SceneBuilder scene, SceneBuildingUtil util) {
        begin(scene, "pwr_pressure", "Keeping the pressure", "pwr", 0.6f);
        wholeCore(scene, util);
        scene.world().showSection(util.select().fromTo(PWR_PRESSURISER.below(), PWR_PRESSURISER), Direction.EAST);
        scene.idle(15);
        say(scene, "A Pressuriser with heat below keeps water from boiling",
                util.vector().topOf(PWR_PRESSURISER), null, true);
        say(scene, "Without heat, the pressure drops and the core trips",
                util.vector().topOf(PWR_PRESSURISER), PonderPalette.RED, false);
        say(scene, "Give one Pressuriser its own heat source",
                util.vector().topOf(PWR_PRESSURISER), null, true);

        scene.world().showSection(util.select().position(PWR_VALVE), Direction.DOWN);
        scene.idle(15);
        open(scene, util, PWR_VALVE, true);
        steam(scene, util.vector().topOf(PWR_VALVE), new Vec3(0, 0.35, 0), 90);
        open(scene, util, PWR_VALVE, false);
        say(scene, "Without a Relief Valve, the vessel bursts",
                util.vector().topOf(4, 5, 4), PonderPalette.RED, true);

        scene.world().hideSection(util.select().position(PWR_GAP), Direction.NORTH);
        scene.idle(15);
        steam(scene, util.vector().blockSurface(PWR_GAP, Direction.NORTH), new Vec3(0, 0, -0.4), 90);
        say(scene, "Break the vessel only when depressurised",
                util.vector().blockSurface(PWR_GAP, Direction.NORTH), PonderPalette.RED, true);
        scene.overlay().showControls(util.vector().topOf(PWR_PRESSURISER), Pointing.DOWN, 70).withItem(new ItemStack(Registration.BORIC_ACID.get()));
        say(scene, "Optional: Boric Acid holds back fresh fuel's extra reactivity", util.vector().topOf(PWR_PRESSURISER), PonderPalette.GREEN, true);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ outages

    static void outage(SceneBuilder scene, SceneBuildingUtil util) {
        begin(scene, "pwr_outage", "Refuelling a pressurised-water reactor", "pwr", 0.6f);
        wholeCore(scene, util);
        scene.world().showSection(util.select().fromTo(PWR_PRESSURISER.below(), PWR_PRESSURISER).add(util.select().position(PWR_VALVE)), Direction.DOWN);
        scene.idle(15);
        Selection ports = util.select().position(PWR_REFUEL[0]);
        for (BlockPos p : PWR_REFUEL) ports = ports.add(util.select().position(p));
        scene.overlay().showOutline(PonderPalette.RED, "ports", ports, 90);
        scene.world().showSection(util.select().position(PWR_HOPPER), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showControls(util.vector().topOf(PWR_HOPPER), Pointing.DOWN, 70).withItem(new ItemStack(Registration.LEU45_FUEL_ASSEMBLY.get()));
        say(scene, "Put auto-swap Refuelling Ports over the fuel", util.vector().topOf(PWR_HOPPER), null, true);
        say(scene, "The controller shuts down, refuels and restarts by itself",
                util.vector().blockSurface(PWR_CONTROLLER, Direction.WEST), null, true);
        scene.overlay().showOutline(PonderPalette.INPUT, "setting", util.select().position(PWR_CONTROLLER), 90);
        say(scene, "This setting picks how much fuel to replace",
                util.vector().blockSurface(PWR_CONTROLLER, Direction.WEST), PonderPalette.INPUT, true);
        say(scene, "Take spent fuel out of the ports", util.vector().topOf(PWR_REFUEL[0]), PonderPalette.RED, false);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ steam generators

    static void steamGenerator(SceneBuilder scene, SceneBuildingUtil util) {
        begin(scene, "steam_generator", "Steam generators", "steam_generator", 0.75f);
        scene.world().showSection(util.select().fromTo(8, 1, 3, 8, 3, 5), Direction.WEST);
        scene.idle(15);
        say(scene, "Pressurised water must stay in its own loop",
                util.vector().blockSurface(SG_PORT, Direction.WEST), null, true);
        scene.world().showSection(util.select().position(SG), Direction.DOWN);
        scene.idle(15);
        say(scene, "A Steam Generator passes its heat to clean water", util.vector().topOf(SG), null, true);

        Selection hot = select(util, SG_HOT);
        scene.world().showSection(hot, Direction.DOWN);
        scene.idle(10);
        spin(scene, util, SG_HOT[1]);
        scene.overlay().showOutline(PonderPalette.RED, "hot", hot, 90);
        say(scene, "Pump pressurised water in through a side", util.vector().topOf(SG_HOT[1]), PonderPalette.RED, true);
        Selection back = select(util, SG_RETURN);
        scene.world().showSection(back, Direction.DOWN);
        scene.idle(10);
        spin(scene, util, SG_RETURN_PUMP);
        scene.overlay().showOutline(PonderPalette.BLUE, "back", back, 90);
        say(scene, "Pump it back to the Coolant Port", util.vector().topOf(SG_RETURN_PUMP), PonderPalette.BLUE, false);

        Selection steam = select(util, SG_STEAM);
        scene.world().showSection(steam, Direction.DOWN);
        scene.world().showSection(util.select().position(SG_EXCHANGER), Direction.DOWN);
        scene.idle(10);
        spin(scene, util, SG_STEAM_PUMP);
        scene.overlay().showOutline(PonderPalette.OUTPUT, "steam", steam, 90);
        say(scene, "Clean steam leaves the top",
                util.vector().topOf(SG_STEAM_PUMP), null, true);
        Selection feed = select(util, SG_FEED);
        scene.world().showSection(feed, Direction.UP);
        scene.world().showSection(util.select().fromTo(0, 2, 4, 1, 2, 4), Direction.EAST);
        scene.idle(10);
        spin(scene, util, SG_FEED_PUMP);
        scene.overlay().showOutline(PonderPalette.BLUE, "feed", feed, 90);
        say(scene, "Pump water to boil in from below", util.vector().blockSurface(SG_FEED_PUMP, Direction.NORTH),
                PonderPalette.BLUE, true);

        scene.world().showSection(util.select().position(SG_VALVE), Direction.SOUTH);
        scene.idle(15);
        open(scene, util, SG_VALVE, true);
        steam(scene, util.vector().blockSurface(SG_VALVE, Direction.NORTH), new Vec3(0, 0, -0.35), 90);
        say(scene, "Use the steam, or it bursts. Fit a Relief Valve",
                util.vector().topOf(SG_VALVE), PonderPalette.RED, true);
        open(scene, util, SG_VALVE, false);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ helpers

    private static void begin(SceneBuilder scene, String id, String title, String layout, float scale) {
        scene.title(id, title);
        scene.configureBasePlate(0, 0, PLATES.get(layout));
        if (scale != 1) scene.scaleSceneView(scale);
        if (layout.equals("pwr")) scene.setSceneOffsetY(-2);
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

    private static Selection fuel(SceneBuildingUtil util) {
        return util.select().fromTo(4, 2, 3, 4, 4, 3).add(util.select().fromTo(3, 2, 4, 3, 4, 4))
                .add(util.select().fromTo(5, 2, 4, 5, 4, 4)).add(util.select().fromTo(4, 2, 5, 4, 4, 5));
    }

    /** The closed vessel with everything set in it, and its water pipe. */
    private static void wholeCore(SceneBuilder scene, SceneBuildingUtil util) {
        scene.world().showSection(util.select().fromTo(2, 1, 2, 6, 5, 6), Direction.DOWN);
        scene.world().showSection(util.select().fromTo(PWR_COOLANT.north(2), PWR_COOLANT.north()), Direction.SOUTH);
        scene.idle(20);
    }

    private static void spin(SceneBuilder scene, SceneBuildingUtil util, BlockPos pump) {
        scene.world().modifyBlockEntityNBT(util.select().position(pump), com.simibubi.create.content.kinetics.base.KineticBlockEntity.class,
                nbt -> nbt.putFloat("Speed", 32));
    }

    private static void open(SceneBuilder scene, SceneBuildingUtil util, BlockPos valve, boolean open) {
        scene.world().modifyBlocks(util.select().position(valve), s -> s.setValue(ReliefValveBlock.OPEN, open), false);
    }

    private static void steam(SceneBuilder scene, Vec3 at, Vec3 motion, int ticks) {
        scene.effects().emitParticles(at, scene.effects().particleEmitterWithinBlockSpace(ParticleTypes.CLOUD, motion), 1.5f, ticks);
    }
}
