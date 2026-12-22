package com.cnaadditions.client.ponder;

import net.minecraft.world.item.Items;
import static com.cnaadditions.client.ponder.PonderLayouts.*;

import com.cnaadditions.Registration;
import com.cnaadditions.pressure.ReliefValveBlock;
import com.cnaadditions.siren.SirenBlock;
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

/** Ponder scenes of the pressurised-water (PWR-style) reactor, its steam generators, and the Siren. */
final class OldPwrScenes {
    private OldPwrScenes() {}

    // ------------------------------------------------------------------ building the core

    static void building(SceneBuilder scene, SceneBuildingUtil util) {
        begin(scene, "pwr_building", "Building a pressurised-water reactor", "pwr", 0.6f);
        Selection rods = util.select().fromTo(4, 2, 4, 4, 4, 4);

        scene.world().showSection(util.select().fromTo(2, 1, 2, 6, 1, 6), Direction.UP);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(6, 2, 2, 6, 4, 6).add(util.select().fromTo(2, 2, 6, 5, 4, 6)), Direction.DOWN);
        scene.idle(15);
        say(scene, "A PWR-style core sits in a sealed shell of Pressure Vessel blocks", util.vector().topOf(6, 4, 4), null, true);

        scene.world().showSection(fuel(util), Direction.DOWN);
        scene.world().showSection(rods, Direction.DOWN);
        scene.idle(15);
        say(scene, "Put the fuel channels and control rods inside. Water in the vessel is the moderator, so no graphite is needed",
                util.vector().topOf(4, 4, 3), null, true);
        scene.overlay().showControls(util.vector().topOf(3, 4, 4), Pointing.DOWN, 70).withItem(new ItemStack(Registration.LEU45_FUEL_ASSEMBLY.get()));
        say(scene, "It needs LEU (4.5 percent) fuel. Natural uranium never works in light water, and LEU (2 percent) barely does",
                util.vector().topOf(3, 4, 4), null, false);

        Selection west = util.select().fromTo(2, 2, 2, 2, 4, 5), north = util.select().fromTo(3, 2, 2, 5, 4, 2);
        Selection gap = util.select().position(PWR_GAP);
        scene.world().showSection(west, Direction.EAST);
        scene.world().showSection(north.substract(gap), Direction.SOUTH);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(2, 5, 2, 6, 5, 6), Direction.DOWN);
        scene.idle(20);
        scene.overlay().showOutline(PonderPalette.GREEN, "fittings", util.select().position(PWR_CONTROLLER).add(util.select().position(PWR_COOLANT)), 100);
        say(scene, "The controller, Coolant Ports, refuelling ports, control rods and detectors can be set into the shell in place of vessel blocks",
                util.vector().blockSurface(PWR_CONTROLLER, Direction.WEST), PonderPalette.GREEN, true);

        scene.overlay().showOutline(PonderPalette.RED, "gap", gap, 90);
        say(scene, "Every face must be closed. With a gap it is not a reactor vessel: the controller's goggle readout gives the gap's coordinates",
                util.vector().blockSurface(PWR_GAP, Direction.NORTH), PonderPalette.RED, true);
        scene.world().showSection(gap, Direction.SOUTH);
        scene.idle(15);

        scene.world().showSection(util.select().fromTo(PWR_PRESSURISER.below(), PWR_PRESSURISER), Direction.EAST);
        scene.idle(15);
        say(scene, "Add a Pressuriser in or against the vessel, with a fuelled Blaze Burner or a Heater under it",
                util.vector().topOf(PWR_PRESSURISER), null, true);
        scene.world().showSection(util.select().fromTo(PWR_COOLANT.north(2), PWR_COOLANT.north()), Direction.SOUTH);
        scene.idle(15);
        say(scene, "Pump water into the Coolant Ports, 8 mB a tick for each channel. The controller now reads PWR-style",
                util.vector().blockSurface(PWR_COOLANT.north(), Direction.WEST), null, true);
        scene.world().showSection(util.select().position(PWR_VALVE), Direction.DOWN);
        scene.idle(15);
        say(scene, "Always fit a Relief Valve. Without one, too much pressure bursts the vessel", util.vector().topOf(PWR_VALVE), PonderPalette.RED, true);
        say(scene, "It makes a third more heat per channel than an RBMK-style core, and losing its water shuts it down instead of running away",
                util.vector().topOf(4, 5, 4), PonderPalette.GREEN, false);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ pressure

    static void pressure(SceneBuilder scene, SceneBuildingUtil util) {
        begin(scene, "pwr_pressure", "Keeping the pressure", "pwr", 0.6f);
        wholeCore(scene, util);
        scene.world().showSection(util.select().fromTo(PWR_PRESSURISER.below(), PWR_PRESSURISER), Direction.EAST);
        scene.idle(15);
        say(scene, "The Pressuriser keeps the water at 155 bar with the heat below it, so it cannot boil",
                util.vector().topOf(PWR_PRESSURISER), null, true);
        say(scene, "One serves 16 channels and takes about 5 minutes. The controller waits for it before raising the power",
                util.vector().topOf(PWR_PRESSURISER), null, false);
        say(scene, "If its heat goes out the pressure leaks away over a few minutes, and the core trips",
                util.vector().topOf(PWR_PRESSURISER), PonderPalette.RED, false);
        say(scene, "A Heater fed by this reactor goes cold in an outage. Give one Pressuriser its own heat source",
                util.vector().topOf(PWR_PRESSURISER), null, true);
        say(scene, "Superheated it is twice as fast, but the pressure keeps climbing if the coolant stops",
                util.vector().topOf(PWR_PRESSURISER), null, false);

        scene.world().showSection(util.select().position(PWR_VALVE), Direction.DOWN);
        scene.idle(15);
        open(scene, util, PWR_VALVE, true);
        steam(scene, util.vector().topOf(PWR_VALVE), new Vec3(0, 0.35, 0), 90);
        say(scene, "Above 170 bar a Relief Valve opens by itself. The steam scalds anyone within 5 blocks of its outlet, so point it somewhere safe",
                util.vector().topOf(PWR_VALVE), PonderPalette.RED, true);
        open(scene, util, PWR_VALVE, false);
        say(scene, "The water it lets out is lost, so keep a water supply connected. Never block the outlet: a blocked valve cannot open",
                util.vector().topOf(PWR_VALVE), null, false);
        say(scene, "With no working valve the vessel bursts at 190 bar, wrecking what is around it. A containment building can hold the blast",
                util.vector().topOf(4, 5, 4), PonderPalette.RED, true);

        scene.world().hideSection(util.select().position(PWR_GAP), Direction.NORTH);
        scene.idle(15);
        steam(scene, util.vector().blockSurface(PWR_GAP, Direction.NORTH), new Vec3(0, 0, -0.4), 90);
        say(scene, "Breaking the shell under pressure lets the water blow out as steam. These parts only break while you sneak",
                util.vector().blockSurface(PWR_GAP, Direction.NORTH), PonderPalette.RED, true);
        say(scene, "The fuel still makes decay heat: close the hole and keep water coming, or it melts", util.vector().blockSurface(PWR_GAP, Direction.NORTH), null, false);
        say(scene, "Nothing survives inside a vessel under pressure, whatever armour it wears", util.vector().topOf(4, 5, 4), PonderPalette.RED, false);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ soluble boron

    static void boron(SceneBuilder scene, SceneBuildingUtil util) {
        begin(scene, "pwr_boron", "Soluble boron", "pwr", 0.6f);
        wholeCore(scene, util);
        scene.world().showSection(util.select().fromTo(PWR_PRESSURISER.below(), PWR_PRESSURISER), Direction.EAST);
        scene.idle(15);
        Vec3 pressuriser = util.vector().blockSurface(PWR_PRESSURISER, Direction.WEST);
        say(scene, "Fresh fuel has far more reactivity than the core needs, and the control rods have to hold all of it back",
                util.vector().topOf(4, 5, 4), null, true);
        scene.overlay().showControls(util.vector().topOf(PWR_PRESSURISER), Pointing.DOWN, 90).withItem(new ItemStack(Registration.BORIC_ACID.get()));
        say(scene, "Feed Boric Acid into a Pressuriser with a funnel or chute. The core dissolves it into its water, which takes over that job",
                pressuriser, PonderPalette.GREEN, true);
        say(scene, "At steady power the boron builds up until the rods hold back less than 1 dollar. Pulling every rod out by hand can then no longer run the core away",
                util.vector().topOf(4, 5, 4), PonderPalette.GREEN, true);
        say(scene, "As the fuel burns, or the power rises, the core dilutes boron out again by itself. A supply of Boric Acid keeps it all automatic",
                pressuriser, null, false);
        say(scene, "A full load for a small core takes about 20 Boric Acid. A leak or a burst vessel loses the boron with the water",
                pressuriser, null, false);
        say(scene, "Without Boric Acid nothing changes. Boron does not count toward the shutdown margin, so the core needs the same control rods",
                util.vector().topOf(4, 5, 4), null, true);
        scene.overlay().showControls(util.vector().topOf(PWR_PRESSURISER), Pointing.DOWN, 70).withItem(new ItemStack(Items.MAGMA_BLOCK));
        say(scene, "Boric Acid comes from mixing a Magma Block and water over a superheated Blaze Burner", pressuriser, null, true);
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
        say(scene, "The vessel is closed while it runs, so refuelling ports and hands cannot move its fuel", util.vector().topOf(PWR_REFUEL[0]), PonderPalette.RED, true);
        scene.world().showSection(util.select().position(PWR_HOPPER), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showControls(util.vector().topOf(PWR_HOPPER), Pointing.DOWN, 70).withItem(new ItemStack(Registration.LEU45_FUEL_ASSEMBLY.get()));
        say(scene, "Put a port in auto-swap mode over each column, and keep fresh assemblies in it", util.vector().topOf(PWR_HOPPER), null, true);
        say(scene, "When fuel runs short the controller starts an outage by itself: it shuts the core down and waits a few minutes for decay heat to fall",
                util.vector().blockSurface(PWR_CONTROLLER, Direction.WEST), null, true);
        say(scene, "Then it lets the pressure off, and the ports swap the most burnt assemblies", util.vector().topOf(PWR_REFUEL[1]), null, false);
        say(scene, "After that it builds up pressure and goes back to power, with no help. The whole outage takes about a quarter of an hour",
                util.vector().blockSurface(PWR_CONTROLLER, Direction.WEST), PonderPalette.GREEN, false);
        scene.overlay().showOutline(PonderPalette.INPUT, "setting", util.select().position(PWR_CONTROLLER), 90);
        say(scene, "The small setting low on the controller's front is how much of the fuel each outage replaces. A third makes the best use of it",
                util.vector().blockSurface(PWR_CONTROLLER, Direction.WEST), PonderPalette.INPUT, true);
        say(scene, "Take spent assemblies out of the ports, or the outage cannot finish", util.vector().topOf(PWR_REFUEL[0]), PonderPalette.RED, false);
        say(scene, "To change fuel by hand, set the target power to zero and wait until the controller says it is open for refuelling",
                util.vector().blockSurface(PWR_CONTROLLER, Direction.WEST), null, false);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ steam generators

    static void steamGenerator(SceneBuilder scene, SceneBuildingUtil util) {
        begin(scene, "steam_generator", "Steam generators", "steam_generator", 0.75f);
        scene.world().showSection(util.select().fromTo(8, 1, 3, 8, 3, 5), Direction.WEST);
        scene.idle(15);
        say(scene, "A PWR-style core's Coolant Port gives pressurised water. Heat Exchangers refuse it: it must stay in its own loop",
                util.vector().blockSurface(SG_PORT, Direction.WEST), null, true);
        scene.world().showSection(util.select().position(SG), Direction.DOWN);
        scene.idle(15);
        say(scene, "A Steam Generator passes its heat on to clean water. One serves 8 channels at full power", util.vector().topOf(SG), null, true);

        Selection hot = select(util, SG_HOT);
        scene.world().showSection(hot, Direction.DOWN);
        scene.idle(10);
        spin(scene, util, SG_HOT[1]);
        scene.overlay().showOutline(PonderPalette.RED, "hot", hot, 90);
        say(scene, "Pump the pressurised water into any side of it", util.vector().topOf(SG_HOT[1]), PonderPalette.RED, true);
        Selection back = select(util, SG_RETURN);
        scene.world().showSection(back, Direction.DOWN);
        scene.idle(10);
        spin(scene, util, SG_RETURN_PUMP);
        scene.overlay().showOutline(PonderPalette.BLUE, "back", back, 90);
        say(scene, "It leaves by the sides as water. Pump it back to the Coolant Port", util.vector().topOf(SG_RETURN_PUMP), PonderPalette.BLUE, false);

        Selection steam = select(util, SG_STEAM);
        scene.world().showSection(steam, Direction.DOWN);
        scene.world().showSection(util.select().position(SG_EXCHANGER), Direction.DOWN);
        scene.idle(10);
        spin(scene, util, SG_STEAM_PUMP);
        scene.overlay().showOutline(PonderPalette.OUTPUT, "steam", steam, 90);
        say(scene, "Steam comes out of the top. It never touched the fuel, and works in a Heat Exchanger like any other steam",
                util.vector().topOf(SG_STEAM_PUMP), null, true);
        Selection feed = select(util, SG_FEED);
        scene.world().showSection(feed, Direction.UP);
        scene.world().showSection(util.select().fromTo(0, 2, 4, 1, 2, 4), Direction.EAST);
        scene.idle(10);
        spin(scene, util, SG_FEED_PUMP);
        scene.overlay().showOutline(PonderPalette.BLUE, "feed", feed, 90);
        say(scene, "Water to boil goes in from below. Return it from the exchanger, so this loop closes too", util.vector().blockSurface(SG_FEED_PUMP, Direction.NORTH),
                PonderPalette.BLUE, true);
        say(scene, "If it runs dry it stops cooling, and hot water backs up into the reactor, which trips", util.vector().blockSurface(SG, Direction.WEST), PonderPalette.RED, false);

        scene.world().showSection(util.select().position(SG_VALVE), Direction.SOUTH);
        scene.idle(15);
        open(scene, util, SG_VALVE, true);
        steam(scene, util.vector().blockSurface(SG_VALVE, Direction.NORTH), new Vec3(0, 0, -0.35), 90);
        say(scene, "Steam that is not used builds up, and at 90 bar the Steam Generator bursts. A Relief Valve mounted on it opens at 70 bar",
                util.vector().topOf(SG_VALVE), PonderPalette.RED, true);
        open(scene, util, SG_VALVE, false);
        say(scene, "An Emergency Radiator also takes pressurised water, as a backup with nothing to use the heat", util.vector().topOf(SG), null, false);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ siren

    static void siren(SceneBuilder scene, SceneBuildingUtil util) {
        begin(scene, "siren", "Sounding the alarm with a Siren", "siren", 1);
        scene.world().showSection(util.select().position(SIREN_WALL), Direction.DOWN);
        scene.idle(10);
        scene.world().showSection(util.select().position(SIREN), Direction.EAST);
        scene.idle(15);
        say(scene, "Mount a Siren on any face of a block: wall, floor or ceiling", util.vector().centerOf(SIREN), null, true);
        scene.world().showSection(util.select().position(SIREN_LEVER), Direction.DOWN);
        scene.idle(15);
        scene.world().modifyBlock(SIREN_LEVER, s -> s.setValue(BlockStateProperties.POWERED, true), false);
        scene.effects().indicateRedstone(SIREN_LEVER);
        power(scene, 15);
        scene.overlay().showOutline(PonderPalette.RED, "behind", util.select().position(SIREN_WALL), 90);
        say(scene, "It wails while the block behind it has a redstone signal. Signals that only reach its sides do nothing",
                util.vector().topOf(SIREN_WALL), PonderPalette.RED, true);
        say(scene, "The stronger the signal, the farther it carries: 16 blocks at strength 1, 256 at strength 15", util.vector().centerOf(SIREN), null, false);
        scene.world().modifyBlock(SIREN_LEVER, s -> s.setValue(BlockStateProperties.POWERED, false), false);
        power(scene, 0);
        scene.world().hideSection(util.select().position(SIREN_LEVER), Direction.UP);
        scene.idle(20);

        scene.world().showSection(util.select().position(SIREN_GENERATOR).add(util.select().position(SIREN_VALVE)), Direction.DOWN);
        scene.idle(10);
        scene.world().showSection(util.select().position(SIREN_COMPARATOR), Direction.DOWN);
        scene.idle(15);
        open(scene, util, SIREN_VALVE, true);
        steam(scene, util.vector().blockSurface(SIREN_VALVE, Direction.NORTH), new Vec3(0, 0, -0.3), 100);
        scene.world().modifyBlock(SIREN_COMPARATOR, s -> s.setValue(BlockStateProperties.POWERED, true), false);
        scene.effects().indicateRedstone(SIREN_COMPARATOR);
        power(scene, 15);
        say(scene, "Comparators make it an alarm. A Relief Valve gives a full signal while it is open, so this one warns of too much pressure",
                util.vector().topOf(SIREN_COMPARATOR), null, true);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ helpers

    private static void begin(SceneBuilder scene, String id, String title, String layout, float scale) {
        scene.title("old_" + id, title);
        scene.configureBasePlate(0, 0, PLATES.get(layout));
        if (scale != 1) scene.scaleSceneView(scale);
        if (layout.equals("pwr")) scene.setSceneOffsetY(-2);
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

    private static void power(SceneBuilder scene, int strength) {
        scene.world().modifyBlock(SIREN, s -> s.setValue(SirenBlock.POWER, strength), false);
    }

    private static void steam(SceneBuilder scene, Vec3 at, Vec3 motion, int ticks) {
        scene.effects().emitParticles(at, scene.effects().particleEmitterWithinBlockSpace(ParticleTypes.CLOUD, motion), 1.5f, ticks);
    }
}
