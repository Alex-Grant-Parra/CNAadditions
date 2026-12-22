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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/** The Ponder scenes. Positions come from {@link PonderLayouts}, which also builds the schematics. */
final class OldReactorScenes {
    private OldReactorScenes() {}

    // ------------------------------------------------------------------ Reactor Controller

    static void controller(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("old_reactor_controller", "Running a reactor with the Reactor Controller");
        scene.configureBasePlate(0, 0, PLATES.get("reactor_controller"));
        scene.showBasePlate();
        scene.idle(10);

        Selection fuel = util.select().fromTo(CONTROLLER_FUEL_X[0], 1, 2, CONTROLLER_FUEL_X[0], 1, 4);
        for (int i = 1; i < CONTROLLER_FUEL_X.length; i++) fuel = fuel.add(util.select().fromTo(CONTROLLER_FUEL_X[i], 1, 2, CONTROLLER_FUEL_X[i], 1, 4));
        Selection vents = util.select().fromTo(1, 1, 1, 5, 1, 1);
        Selection rods = util.select().fromTo(2, 1, 2, 2, 1, 4).add(util.select().fromTo(4, 1, 2, 4, 1, 4));
        Selection reactor = fuel.copy().add(vents).add(rods);

        scene.world().showSection(fuel, Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(70)
                .text("Create: New Age reactor rods are the fuel channels. Each holds one fuel assembly")
                .pointAt(util.vector().topOf(3, 1, 3))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(80);

        scene.world().showSection(vents, Direction.DOWN);
        scene.idle(15);
        scene.overlay().showOutline(PonderPalette.OUTPUT, "line", util.select().fromTo(1, 1, 1, 1, 1, 4), 70);
        scene.overlay().showText(70)
                .text("Heat vents pull heat from the rods in a straight, unbroken line from their faces")
                .pointAt(util.vector().topOf(1, 1, 1))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(80);

        scene.world().showSection(rods, Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(80)
                .text("Put control rods beside the fuel rods, out of the vents' lines: any other block in a line cuts it off")
                .pointAt(util.vector().topOf(2, 1, 3))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);

        scene.world().showSection(util.select().position(CONTROLLER), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(70)
                .text("Place a Reactor Controller touching any part of the reactor")
                .pointAt(util.vector().centerOf(CONTROLLER))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(80);

        Vec3 panel = util.vector().blockSurface(CONTROLLER, Direction.WEST);
        scene.overlay().showControls(panel, Pointing.DOWN, 60).scroll();
        scene.overlay().showText(70)
                .text("The panel on its front sets the target power")
                .pointAt(panel)
                .placeNearTarget();
        scene.idle(80);

        scene.overlay().showText(90)
                .text("The controller raises the power slowly and moves the control rods by itself to hold the target")
                .pointAt(util.vector().topOf(4, 1, 3))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(40);
        lightRods(scene, fuel, true);
        scene.idle(60);
        scene.overlay().showText(80)
                .text("At full power each fuel rod makes the same heat as an uncontrolled Create: New Age reactor rod")
                .pointAt(util.vector().topOf(5, 1, 3))
                .placeNearTarget();
        scene.idle(90);

        BlockPos lever = CONTROLLER.above();
        scene.world().setBlock(lever, Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR)
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH), false);
        scene.world().showSection(util.select().position(lever), Direction.DOWN);
        scene.idle(15);
        scene.world().toggleRedstonePower(util.select().position(lever));
        scene.effects().indicateRedstone(lever);
        scene.overlay().showText(80)
                .text("A redstone signal on top sets the target power instead: strength 15 is full power")
                .pointAt(util.vector().centerOf(lever))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);
        scene.world().hideSection(util.select().position(lever), Direction.UP);
        scene.idle(15);

        BlockPos button = CONTROLLER.north();
        scene.world().setBlock(button, Blocks.STONE_BUTTON.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.WALL)
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH), false);
        scene.world().showSection(util.select().position(button), Direction.SOUTH);
        scene.idle(15);
        scene.overlay().showControls(util.vector().centerOf(button), Pointing.DOWN, 30).rightClick();
        scene.idle(10);
        scene.world().toggleRedstonePower(util.select().position(button));
        scene.effects().indicateRedstone(button);
        lightRods(scene, fuel, false);
        scene.overlay().showText(80)
                .colored(PonderPalette.RED)
                .text("A signal on any other side is a SCRAM: every control rod drops in and the power falls")
                .pointAt(util.vector().centerOf(button))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(30);
        scene.world().toggleRedstonePower(util.select().position(button));
        scene.idle(60);
        scene.world().hideSection(util.select().position(button), Direction.NORTH);
        scene.idle(15);

        scene.overlay().showControls(util.vector().topOf(CONTROLLER), Pointing.DOWN, 60).rightClick();
        scene.overlay().showText(90)
                .text("Right-click the controller to reset it after a SCRAM. Sneak-right-click turns automatic restart on or off")
                .pointAt(util.vector().topOf(CONTROLLER))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);

        scene.overlay().showControls(util.vector().topOf(CONTROLLER), Pointing.DOWN, 60).withItem(goggles());
        scene.overlay().showText(80)
                .text("Wear Engineer's Goggles to see the power, the reactivity and the reason for any SCRAM")
                .pointAt(util.vector().topOf(CONTROLLER))
                .placeNearTarget();
        scene.idle(90);

        scene.overlay().showOutline(PonderPalette.RED, "core", reactor, 90);
        scene.overlay().showText(90)
                .colored(PonderPalette.RED)
                .text("Shut the reactor down before adding or removing rods. Changing the core at power can trip it")
                .pointAt(util.vector().topOf(3, 1, 2))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ Control rods

    static void controlRods(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("old_control_rods", "Control rods");
        scene.configureBasePlate(0, 0, PLATES.get("control_rods"));
        scene.showBasePlate();
        scene.idle(10);
        Selection core = util.select().fromTo(1, 1, 1, 3, 1, 3);
        scene.world().showSection(core, Direction.DOWN);
        scene.idle(20);

        scene.overlay().showText(80)
                .text("Control rods soak up neutrons. The Reactor Controller moves them in and out to hold the power")
                .pointAt(util.vector().topOf(CENTRE_ROD))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);

        Selection touching = util.select().position(CENTRE_ROD.north()).add(util.select().position(CENTRE_ROD.south()))
                .add(util.select().position(CENTRE_ROD.east())).add(util.select().position(CENTRE_ROD.west()));
        scene.overlay().showOutline(PonderPalette.GREEN, "touching", touching, 80);
        scene.overlay().showText(80)
                .text("A control rod is worth more for every fuel rod touching it, up to four")
                .pointAt(util.vector().topOf(CENTRE_ROD.east()))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);

        scene.overlay().showText(80)
                .colored(PonderPalette.RED)
                .text("If all the control rods together cannot hold the core shut down, the controller will not start it")
                .pointAt(util.vector().topOf(CENTRE_ROD))
                .placeNearTarget();
        scene.idle(90);

        BlockPos lever = CENTRE_ROD.above();
        scene.world().setBlock(lever, Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR)
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH), false);
        scene.world().showSection(util.select().position(lever), Direction.DOWN);
        scene.idle(15);
        scene.world().toggleRedstonePower(util.select().position(lever));
        scene.effects().indicateRedstone(lever);
        scene.overlay().showText(100)
                .text("With no redstone signal the controller drives the rod. A signal of 1 to 15 sets it by hand: 1 is fully out, 15 is fully in")
                .pointAt(util.vector().centerOf(lever))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(110);
        scene.overlay().showText(70)
                .colored(PonderPalette.RED)
                .text("A SCRAM always drops every rod in, whatever its signal")
                .pointAt(util.vector().topOf(CENTRE_ROD))
                .placeNearTarget();
        scene.idle(80);
        scene.world().hideSection(util.select().position(lever), Direction.UP);
        scene.idle(15);

        scene.overlay().showText(80)
                .text("Boron Carbide Control Rods lower the power as soon as they start to go in, and drop fully in within 3 seconds")
                .pointAt(util.vector().topOf(CENTRE_ROD))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);

        scene.world().setBlock(CENTRE_ROD, Registration.GRAPHITE_TIPPED_CONTROL_ROD.get().defaultBlockState(), true);
        scene.idle(20);
        scene.overlay().showText(90)
                .text("Graphite-tipped Control Rods are cheaper but slower: a SCRAM takes them 15 seconds")
                .pointAt(util.vector().topOf(CENTRE_ROD))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);
        scene.overlay().showText(100)
                .colored(PonderPalette.RED)
                .text("Their graphite tip adds reactivity as a withdrawn rod starts to go in. Keep enough of them partly in (ORM): RBMK-style cores warn when it is low")
                .pointAt(util.vector().topOf(CENTRE_ROD))
                .placeNearTarget();
        scene.idle(110);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ Neutron detector

    static void detector(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("old_neutron_detector", "Reading the reactor with a Neutron Detector");
        scene.configureBasePlate(0, 0, PLATES.get("neutron_detector"));
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(3, 1, 1, 3, 1, 3), Direction.DOWN);
        scene.idle(15);
        scene.world().showSection(util.select().position(DETECTOR), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(70)
                .text("Place a Neutron Detector touching any part of the reactor")
                .pointAt(util.vector().topOf(DETECTOR))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(80);

        scene.world().showSection(util.select().fromTo(COMPARATOR, LAMP), Direction.DOWN);
        scene.idle(15);
        scene.world().modifyBlock(COMPARATOR, s -> s.setValue(BlockStateProperties.POWERED, true), false);
        scene.world().modifyBlock(LAMP, s -> s.setValue(BlockStateProperties.LIT, true), false);
        scene.overlay().showText(90)
                .text("Read it with a comparator. It never powers the blocks around it, so it cannot SCRAM the reactor by accident")
                .pointAt(util.vector().topOf(COMPARATOR))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);

        Vec3 panel = util.vector().topOf(DETECTOR);
        scene.overlay().showControls(panel, Pointing.DOWN, 60).scroll();
        scene.overlay().showText(70)
                .text("Use the panel to choose what it measures")
                .pointAt(panel)
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(80);
        scene.overlay().showText(90)
                .text("Power, on a straight scale (15 is full power) or a log scale that also shows a start-up from near zero")
                .pointAt(panel)
                .placeNearTarget();
        scene.idle(100);
        scene.overlay().showText(90)
                .text("Period: how fast the power is rising, with 15 at the trip limit. Alarm: 8 is a warning, 15 a SCRAM. Xenon: the neutron poison that builds up after power falls")
                .pointAt(panel)
                .placeNearTarget();
        scene.idle(100);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ Fuel and refuelling ports

    static void refuelling(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("old_refuelling", "Fuelling a reactor");
        scene.configureBasePlate(0, 0, PLATES.get("refuelling"));
        scene.showBasePlate();
        scene.idle(10);
        Selection line = util.select().fromTo(2, 1, 3, 4, 1, 3);
        scene.world().showSection(line, Direction.DOWN);
        scene.idle(15);

        ItemStack assembly = new ItemStack(Registration.LEGACY_FUEL_ASSEMBLY.get());
        BlockPos first = new BlockPos(2, 1, 3);
        scene.overlay().showControls(util.vector().topOf(first), Pointing.DOWN, 60).rightClick().withItem(assembly);
        scene.overlay().showText(80)
                .text("Each reactor rod holds one fuel assembly. Right-click a rod with one to load it")
                .pointAt(util.vector().topOf(first))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);
        scene.overlay().showControls(util.vector().topOf(first), Pointing.DOWN, 60).rightClick().whileSneaking();
        scene.overlay().showText(80)
                .text("Sneak-right-click with an empty hand to take it out. The rod must not be lit")
                .pointAt(util.vector().topOf(first))
                .placeNearTarget();
        scene.idle(90);

        scene.world().showSection(util.select().position(PORT_IN), Direction.EAST);
        scene.idle(15);
        scene.overlay().showOutline(PonderPalette.GREEN, "line", line, 80);
        scene.overlay().showText(80)
                .text("A Refuelling Port looks after the line of rods running straight out from it")
                .pointAt(util.vector().topOf(PORT_IN))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);

        scene.world().showSection(util.select().position(HOPPER), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(100)
                .text("Feed it fuel assemblies, or Nuclear Fuel which it packs 12 to an assembly. Take spent assemblies out with funnels, chutes or hoppers")
                .pointAt(util.vector().centerOf(HOPPER))
                .placeNearTarget();
        scene.idle(110);

        Vec3 panel = util.vector().blockSurface(PORT_IN, Direction.WEST);
        scene.overlay().showControls(panel, Pointing.DOWN, 60).scroll();
        scene.overlay().showText(70)
                .text("Its panel picks how it refuels")
                .pointAt(panel)
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(80);
        scene.overlay().showText(100)
                .text("Auto-swap replaces nearly spent assemblies one at a time, so the reactor never has to stop. A redstone signal pauses it")
                .pointAt(util.vector().topOf(3, 1, 3))
                .placeNearTarget();
        scene.idle(110);

        scene.world().showSection(util.select().position(PORT_OUT), Direction.WEST);
        scene.idle(15);
        scene.overlay().showText(100)
                .text("Push-through: each redstone pulse pushes a fresh assembly in and moves every assembly along one rod")
                .pointAt(util.vector().topOf(3, 1, 3))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(110);
        scene.overlay().showText(80)
                .text("The assembly at the far end leaves into the next port or any inventory")
                .pointAt(util.vector().topOf(PORT_OUT))
                .placeNearTarget();
        scene.idle(90);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ Graphite cores and coolant ports

    static void graphiteCore(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("old_graphite_core", "Graphite cores and coolant");
        scene.configureBasePlate(0, 0, PLATES.get("graphite_core"));
        scene.scaleSceneView(0.8f);
        scene.showBasePlate();
        scene.idle(10);
        Selection core = util.select().fromTo(2, 1, 3, 6, 1, 5);
        scene.world().showSection(core, Direction.DOWN);
        scene.idle(20);

        BlockPos channel = new BlockPos(3, 1, 3);
        scene.overlay().showOutline(PonderPalette.GREEN, "graphite", util.select().position(channel.west()).add(util.select().position(channel.east())), 80);
        scene.overlay().showText(80)
                .text("Graphite slows neutrons down. A fuel rod touching graphite on two faces is moderated")
                .pointAt(util.vector().topOf(channel))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);
        scene.overlay().showText(80)
                .text("When at least half of the fuel rods are moderated, the reactor is a graphite core")
                .pointAt(util.vector().topOf(4, 1, 4))
                .placeNearTarget();
        scene.idle(90);
        scene.overlay().showText(90)
                .colored(PonderPalette.RED)
                .text("Small cores lose too many neutrons: with fewer than six fuel rods a reactor never reaches power")
                .pointAt(util.vector().topOf(4, 1, 4))
                .placeNearTarget();
        scene.idle(100);

        scene.world().showSection(util.select().position(CORE_CONTROLLER), Direction.DOWN);
        scene.idle(10);
        scene.world().showSection(util.select().position(COOLANT_PORT), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(90)
                .text("A graphite core needs Coolant Ports. The coolant carries the heat away: heat vents do nothing here")
                .pointAt(util.vector().topOf(COOLANT_PORT))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);

        scene.overlay().showText(100)
                .text("With water it runs RBMK-style: more heat per rod, but if the water runs short, the steam adds reactivity")
                .pointAt(util.vector().topOf(COOLANT_PORT))
                .placeNearTarget();
        scene.idle(110);
        scene.overlay().showText(100)
                .text("With TFMG carbon dioxide it runs Magnox-style: less heat, longer-lasting fuel, very stable, and it can burn natural uranium")
                .pointAt(util.vector().topOf(COOLANT_PORT))
                .placeNearTarget();
        scene.idle(110);

        scene.world().showSection(util.select().position(COOLANT_PORT.north()), Direction.SOUTH);
        scene.world().showSection(util.select().fromTo(COOLANT_PORT.above(), COOLANT_PORT.above(2)), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(100)
                .text("Pump cold coolant into a port, and pump the hot coolant out: steam, or hot carbon dioxide")
                .pointAt(util.vector().centerOf(COOLANT_PORT.above()))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(110);
        scene.overlay().showText(90)
                .colored(PonderPalette.RED)
                .text("Use one coolant per reactor. If the ports run low, the reactor trips")
                .pointAt(util.vector().topOf(COOLANT_PORT))
                .placeNearTarget();
        scene.idle(100);
        scene.overlay().showText(80)
                .text("Send the hot coolant to a Heat Exchanger to use its heat")
                .pointAt(util.vector().centerOf(COOLANT_PORT.above(2)))
                .placeNearTarget();
        scene.idle(90);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ Heat exchanger

    static void heatExchanger(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("old_heat_exchanger", "Using the heat from a coolant loop");
        scene.configureBasePlate(0, 0, PLATES.get("heat_exchanger"));
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().position(EXCHANGER), Direction.DOWN);
        scene.idle(15);
        scene.world().showSection(util.select().fromTo(2, 1, 0, 2, 1, 1), Direction.SOUTH);
        scene.idle(15);
        scene.overlay().showText(80)
                .text("Pipe the reactor's hot coolant into a Heat Exchanger")
                .pointAt(util.vector().topOf(2, 1, 1))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);

        scene.world().showSection(util.select().fromTo(2, 1, 3, 2, 1, 4), Direction.NORTH);
        scene.idle(15);
        scene.overlay().showText(80)
                .text("It turns it back into cold coolant. Pump that back to the Coolant Ports")
                .pointAt(util.vector().topOf(2, 1, 3))
                .placeNearTarget();
        scene.idle(90);

        scene.world().showSection(util.select().fromTo(0, 1, 2, 1, 1, 2), Direction.EAST);
        scene.idle(15);
        scene.overlay().showText(80)
                .text("Heat pipes on any face take its heat. It keeps every CNA Heater on those pipes seething, so add heaters to use more")
                .pointAt(util.vector().topOf(1, 1, 2))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);
        scene.overlay().showText(100)
                .colored(PonderPalette.RED)
                .text("If nothing takes the heat away, the exchanger stops. Hot coolant backs up and the reactor trips")
                .pointAt(util.vector().topOf(EXCHANGER))
                .placeNearTarget();
        scene.idle(110);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ A whole coolant loop

    static void coolantLoop(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("old_coolant_loop", "Building a coolant loop");
        scene.configureBasePlate(0, 0, PLATES.get("coolant_loop"));
        scene.scaleSceneView(0.8f);
        scene.showBasePlate();
        scene.idle(10);
        Selection core = util.select().fromTo(4, 1, 5, 8, 1, 7).add(util.select().position(LOOP_CONTROLLER));
        Selection steam = line(util, STEAM_LINE);
        Selection water = line(util, WATER_LINE);
        Selection heatPipes = util.select().fromTo(0, 1, 1, 1, 1, 1);

        scene.world().showSection(core, Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(80)
                .text("This graphite core will be cooled by water, making it an RBMK-style reactor")
                .pointAt(util.vector().topOf(6, 1, 6))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);

        scene.world().showSection(util.select().position(LOOP_PORT), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(80)
                .text("One Coolant Port is enough: pipes can fill it with cold coolant and drain hot coolant from it")
                .pointAt(util.vector().topOf(LOOP_PORT))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);

        scene.world().showSection(steam, Direction.DOWN);
        scene.idle(10);
        scene.world().showSection(util.select().position(LOOP_EXCHANGER), Direction.DOWN);
        scene.idle(15);
        spin(scene, util, STEAM_PUMP);
        scene.overlay().showOutline(PonderPalette.RED, "steam", steam, 90);
        scene.overlay().showText(90)
                .text("A Mechanical Pump pointing away from the port pulls the steam out and sends it to a Heat Exchanger")
                .pointAt(util.vector().topOf(STEAM_PUMP))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);

        scene.world().showSection(heatPipes, Direction.EAST);
        scene.idle(15);
        scene.overlay().showText(80)
                .text("The exchanger turns the steam back into water and gives its heat to heat pipes")
                .pointAt(util.vector().topOf(LOOP_EXCHANGER))
                .placeNearTarget();
        scene.idle(90);

        scene.world().showSection(water, Direction.DOWN);
        scene.idle(15);
        spin(scene, util, WATER_PUMP);
        scene.overlay().showOutline(PonderPalette.BLUE, "water", water, 90);
        scene.overlay().showText(90)
                .text("A second pump, pointing towards the port, brings the water back to it")
                .pointAt(util.vector().topOf(WATER_PUMP))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);

        scene.overlay().showText(90)
                .colored(PonderPalette.RED)
                .text("Keep the two lines apart: pipes that touch join into one network, and the loop stops working")
                .pointAt(util.vector().topOf(4, 1, 1))
                .placeNearTarget();
        scene.idle(100);
        scene.overlay().showText(90)
                .text("Pumps need rotation: 64 RPM or more, or the steam backs up. Fill the loop with water before raising the power")
                .pointAt(util.vector().topOf(WATER_PUMP))
                .placeNearTarget();
        scene.idle(100);
        scene.overlay().showText(90)
                .colored(PonderPalette.RED)
                .text("If the heat is not used, the exchanger stops, steam backs up and the reactor trips")
                .pointAt(util.vector().topOf(LOOP_EXCHANGER))
                .placeNearTarget();
        scene.idle(100);
        scene.overlay().showText(100)
                .text("Fill the same build with TFMG carbon dioxide instead and it is a Magnox-style reactor: only the coolant decides")
                .pointAt(util.vector().topOf(LOOP_PORT))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(110);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ Electrolysis cell

    static void electrolysisCell(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("old_electrolysis_cell", "Making fluorine");
        scene.configureBasePlate(0, 0, PLATES.get("electrolysis_cell"));
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().position(CELL).add(util.select().position(F2_LINE[0])), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(80)
                .text("The Electrolysis Cell splits hydrogen fluoride into fluorine and hydrogen")
                .pointAt(util.vector().topOf(CELL))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);

        scene.world().showSection(line(util, HF_LINE), Direction.SOUTH);
        scene.idle(15);
        scene.overlay().showText(80)
                .text("Pipe hydrogen fluoride into any side. A heated mixer makes it from bone meal and sulfuric acid")
                .pointAt(util.vector().topOf(HF_LINE[0]))
                .placeNearTarget();
        scene.idle(90);

        scene.world().showSection(util.select().position(CELL_CONNECTOR), Direction.EAST);
        scene.idle(15);
        scene.overlay().showText(90)
                .text("It runs on electricity: wire a Create: New Age electrical connector on the cell to a generator, or feed it Forge Energy")
                .pointAt(util.vector().centerOf(CELL_CONNECTOR))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);

        scene.world().showSection(line(util, H2_LINE), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(80)
                .text("Hydrogen, lighter than air, leaves through the top. If nothing takes it, the cell flares it")
                .pointAt(util.vector().topOf(H2_LINE[1]))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);

        scene.world().showSection(util.select().fromTo(0, 1, 2, 1, 1, 2), Direction.EAST);
        scene.idle(15);
        scene.overlay().showText(80)
                .text("Fluorine, heavier, leaves through the bottom. When nothing takes it, the cell stops")
                .pointAt(util.vector().topOf(F2_LINE[2]))
                .placeNearTarget();
        scene.idle(90);
        scene.overlay().showText(90)
                .colored(PonderPalette.GREEN)
                .text("Fluorine turns UF₄ into uranium hexafluoride gas, ready for the Gas Centrifuges")
                .pointAt(util.vector().topOf(CELL))
                .placeNearTarget();
        scene.idle(100);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ Heavy water

    /** The Electrolysis Cell's other job, on the same layout as {@link #electrolysisCell}. */
    static void heavyWater(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("old_heavy_water", "Making heavy water");
        scene.configureBasePlate(0, 0, PLATES.get("electrolysis_cell"));
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().position(CELL).add(util.select().position(F2_LINE[0])), Direction.DOWN);
        scene.world().showSection(util.select().position(CELL_CONNECTOR), Direction.EAST);
        scene.idle(15);
        scene.overlay().showText(90)
                .text("One water molecule in a few thousand holds deuterium. Heavy water made of it is the moderator of heavy-water cores")
                .pointAt(util.vector().topOf(CELL))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);

        scene.world().showSection(line(util, HF_LINE), Direction.SOUTH);
        scene.idle(15);
        scene.overlay().showControls(util.vector().topOf(HF_LINE[0]), Pointing.DOWN, 60).withItem(new ItemStack(Items.WATER_BUCKET));
        scene.overlay().showText(90)
                .text("Pipe in plain water instead of hydrogen fluoride. Light water splits more easily, so the heavy water is left behind")
                .pointAt(util.vector().topOf(HF_LINE[0]))
                .placeNearTarget();
        scene.idle(100);

        scene.world().showSection(line(util, H2_LINE), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(80)
                .text("Hydrogen leaves through the top, as with hydrogen fluoride")
                .pointAt(util.vector().topOf(H2_LINE[1]))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);

        scene.world().showSection(util.select().fromTo(0, 1, 2, 1, 1, 2), Direction.EAST);
        scene.idle(15);
        scene.overlay().showText(90)
                .text("Heavy water collects in the bottom tank: 1 mB for every 100 mB of water split. Pipe it out of the bottom")
                .pointAt(util.vector().topOf(F2_LINE[2]))
                .placeNearTarget();
        scene.idle(100);
        scene.overlay().showText(90)
                .colored(PonderPalette.RED)
                .text("A cell makes one product at a time: it will not split hydrogen fluoride while heavy water waits in the bottom tank")
                .pointAt(util.vector().topOf(CELL))
                .placeNearTarget();
        scene.idle(100);
        scene.overlay().showText(90)
                .colored(PonderPalette.GREEN)
                .text("At full speed a cell makes 0.5 mB of heavy water a tick, so filling a calandria takes several cells or some patience")
                .pointAt(util.vector().topOf(CELL))
                .placeNearTarget();
        scene.idle(100);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ Heavy-water (CANDU-style) cores

    static void calandria(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("old_calandria", "Heavy-water cores");
        scene.configureBasePlate(0, 0, PLATES.get("calandria"));
        scene.scaleSceneView(0.8f);
        scene.showBasePlate();
        scene.idle(10);
        Selection bottom = util.select().fromTo(CANDU_X0, 1, 3, CANDU_X1, 1, 5);
        Selection channels = util.select().fromTo(CANDU_X0, 2, 3, CANDU_X1, 2, 3).add(util.select().fromTo(CANDU_X0, 2, 5, CANDU_X1, 2, 5));
        Selection rods = util.select().fromTo(CANDU_X0, 2, 4, CANDU_X1, 2, 4);
        Selection top = util.select().fromTo(CANDU_X0, 3, 3, CANDU_X1, 3, 5);

        scene.world().showSection(bottom, Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(90)
                .text("Calandria Tanks hold heavy water, a far better moderator than graphite. Each holds 1000 mB")
                .pointAt(util.vector().topOf(3, 1, 4))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);

        scene.world().showSection(channels, Direction.DOWN);
        scene.world().showSection(rods, Direction.DOWN);
        scene.idle(10);
        scene.world().showSection(top, Direction.DOWN);
        scene.idle(15);
        BlockPos channel = new BlockPos(3, 2, 3);
        scene.overlay().showOutline(PonderPalette.GREEN, "tubes", channels, 90);
        scene.overlay().showText(90)
                .text("Fuel channels lie flat, as pressure tubes, with a tank above and below each one")
                .pointAt(util.vector().blockSurface(channel, Direction.NORTH))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);
        scene.overlay().showText(90)
                .colored(PonderPalette.RED)
                .text("Channels standing upright in the tanks do not count: the controller names them in its goggle readout")
                .pointAt(util.vector().blockSurface(channel, Direction.NORTH))
                .placeNearTarget();
        scene.idle(100);

        scene.overlay().showControls(util.vector().topOf(3, 3, 4), Pointing.DOWN, 60)
                .withItem(new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("create", "fluid_pipe"))));
        scene.overlay().showText(90)
                .text("Pipe heavy water into any tank. It settles into the tanks below and spreads out between neighbours")
                .pointAt(util.vector().topOf(3, 3, 4))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);
        scene.overlay().showText(100)
                .colored(PonderPalette.RED)
                .text("Without heavy water the chain reaction stops. The controller trips on low moderator level and cannot be reset until the tanks are full again")
                .pointAt(util.vector().topOf(4, 3, 4))
                .placeNearTarget();
        scene.idle(110);

        scene.world().showSection(util.select().fromTo(1, 1, 3, 1, 1, 5).add(util.select().position(CANDU_CONTROLLER)), Direction.EAST);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(6, 1, 3, 6, 1, 5).add(util.select().position(CANDU_COOLANT)), Direction.WEST);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(CANDU_COOLANT.above(), CANDU_COOLANT.above(2))
                .add(util.select().fromTo(CANDU_COOLANT.east(), CANDU_COOLANT.east(2))), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(100)
                .text("Cool it with heavy water through Coolant Ports. Light water or carbon dioxide would waste neutrons: the controller reports the wrong coolant")
                .pointAt(util.vector().topOf(CANDU_COOLANT))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(110);
        scene.overlay().showText(100)
                .text("Kept under pressure, it does not boil at full flow. Hot heavy water leaves the port; a Heat Exchanger turns it back")
                .pointAt(util.vector().centerOf(CANDU_COOLANT.above(2)))
                .placeNearTarget();
        scene.idle(110);
        scene.overlay().showText(100)
                .colored(PonderPalette.RED)
                .text("If the coolant boils away, power rises: far more gently than in an RBMK, but it still needs the low-flow trip")
                .pointAt(util.vector().topOf(CANDU_CONTROLLER))
                .placeNearTarget();
        scene.idle(110);

        ItemStack bundle = new ItemStack(Registration.NATURAL_URANIUM_FUEL_BUNDLE.get());
        scene.world().showSection(util.select().position(CANDU_PUSH[0]).add(util.select().position(CANDU_PUSH[1])), Direction.EAST);
        scene.world().showSection(util.select().position(CANDU_CATCH[0]).add(util.select().position(CANDU_CATCH[1])), Direction.WEST);
        scene.idle(15);
        scene.overlay().showControls(util.vector().topOf(CANDU_PUSH[0]), Pointing.DOWN, 60).withItem(bundle);
        scene.overlay().showText(100)
                .text("Pressure tubes take short fuel bundles, never full-length assemblies. Ports beside Calandria Tanks accept only bundles")
                .pointAt(util.vector().topOf(CANDU_PUSH[0]))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(110);
        scene.overlay().showText(100)
                .text("Set the ports to push-through: each pulse pushes a fresh bundle in at one end and a burnt one out at the other, while the reactor runs")
                .pointAt(util.vector().topOf(CANDU_CATCH[0]))
                .placeNearTarget();
        scene.idle(110);
        scene.overlay().showText(90)
                .colored(PonderPalette.GREEN)
                .text("Natural uranium works with no enriching at all, and thorium + U-233 bundles last half as long again")
                .pointAt(util.vector().topOf(3, 3, 4))
                .placeNearTarget();
        scene.idle(100);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ CANDU moderator: heating, setback, tritium

    static void moderator(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("old_moderator", "Cooling the moderator");
        scene.configureBasePlate(0, 0, PLATES.get("calandria"));
        scene.scaleSceneView(0.8f);
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(1, 1, 3, 6, 3, 5).add(util.select().position(CANDU_CONTROLLER))
                .add(util.select().position(CANDU_COOLANT)), Direction.DOWN);
        scene.idle(20);
        Selection tanks = util.select().fromTo(CANDU_X0, 1, 3, CANDU_X1, 1, 5).add(util.select().fromTo(CANDU_X0, 3, 3, CANDU_X1, 3, 5));
        scene.overlay().showOutline(PonderPalette.RED, "warm", tanks, 90);
        scene.overlay().showText(90)
                .text("About a twentieth of a heavy-water core's heat goes into the moderator, warming the Calandria Tanks")
                .pointAt(util.vector().topOf(3, 3, 4))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);
        scene.overlay().showControls(util.vector().topOf(4, 3, 3), Pointing.DOWN, 70)
                .withItem(new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("create", "mechanical_pump"))));
        scene.overlay().showText(100)
                .text("From 60 °C the tanks give hot heavy water to pipes. Pump it through a Heat Exchanger or Emergency Radiator and back into the calandria")
                .pointAt(util.vector().topOf(4, 3, 3))
                .placeNearTarget();
        scene.idle(110);
        scene.overlay().showText(110)
                .colored(PonderPalette.GREEN)
                .text("Without cooling the controller sets power back above 75 °C, to where the tanks' own heat loss keeps up. It never trips: cool the moderator and full power comes back by itself")
                .pointAt(util.vector().topOf(CANDU_CONTROLLER))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(120);
        scene.overlay().showText(90)
                .colored(PonderPalette.RED)
                .text("Control rods driven by hand ignore the setback: at 101 °C the heavy water boils away")
                .pointAt(util.vector().topOf(2, 3, 5))
                .placeNearTarget();
        scene.idle(100);

        scene.overlay().showText(100)
                .text("Neutrons caught by the heavy water turn some of it into tritium. Sealed in, it is harmless; a broken tank or boiling moderator lets it out as fallout")
                .pointAt(util.vector().topOf(3, 3, 5))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(110);
        BlockPos unit = new BlockPos(3, 4, 4);
        scene.world().setBlock(unit, Registration.TRITIUM_REMOVAL_UNIT.get().defaultBlockState(), false);
        scene.world().showSection(util.select().position(unit), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(100)
                .text("A Tritium Removal Unit against any tank strips the tritium from the whole vessel. Turn it with a vertical shaft: full speed at 128 RPM")
                .pointAt(util.vector().blockSurface(unit, Direction.WEST))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(110);
        scene.overlay().showControls(util.vector().blockSurface(unit, Direction.NORTH), Pointing.LEFT, 70)
                .withItem(new ItemStack(Registration.TRITIUM_LAMP.get()));
        scene.overlay().showText(100)
                .text("Pipe the tritium gas out of it. A Spout fills Glass with it to make Tritium Lamps, which glow with no power")
                .pointAt(util.vector().blockSurface(unit, Direction.NORTH))
                .placeNearTarget();
        scene.idle(110);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ Gas centrifuge column

    static void gasCentrifuge(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("old_gas_centrifuge", "Enriching uranium");
        scene.configureBasePlate(0, 0, PLATES.get("gas_centrifuge"));
        scene.scaleSceneView(0.5f);
        scene.setSceneOffsetY(-4);
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().position(CENTRIFUGE_MOTOR), Direction.DOWN);
        scene.idle(10);
        for (int y = COLUMN_BOTTOM; y <= COLUMN_TOP; y++) {
            scene.world().showSection(util.select().position(2, y, 2), Direction.DOWN);
            scene.idle(4);
        }
        BlockPos top = new BlockPos(2, COLUMN_TOP, 2), bottom = new BlockPos(2, COLUMN_BOTTOM, 2), feed = new BlockPos(2, FEED_Y, 2);
        scene.idle(10);
        scene.overlay().showText(80)
                .text("Stack Gas Centrifuges into a column. One shaft runs through the whole stack")
                .pointAt(util.vector().blockSurface(new BlockPos(2, 6, 2), Direction.WEST))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);
        scene.overlay().showText(90)
                .text("The column needs at least 64 RPM to separate anything, works best at 256 RPM, and takes a lot of stress")
                .pointAt(util.vector().blockSurface(CENTRIFUGE_MOTOR, Direction.WEST))
                .placeNearTarget();
        scene.idle(100);

        scene.world().showSection(line(util, FEED_LINE), Direction.EAST);
        scene.idle(15);
        scene.overlay().showText(80)
                .text("Pipe natural UF₆ into one block: that block is the feed stage")
                .pointAt(util.vector().blockSurface(feed, Direction.WEST))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);
        scene.overlay().showOutline(PonderPalette.GREEN, "enrich", util.select().fromTo(2, FEED_Y + 1, 2, 2, COLUMN_TOP, 2), 90);
        scene.overlay().showOutline(PonderPalette.BLUE, "strip", util.select().fromTo(2, COLUMN_BOTTOM, 2, 2, FEED_Y - 1, 2), 90);
        scene.overlay().showText(90)
                .text("Each block sends slightly enriched gas up and slightly depleted gas down, with no pipes between them")
                .pointAt(util.vector().blockSurface(new BlockPos(2, FEED_Y + 1, 2), Direction.WEST))
                .placeNearTarget();
        scene.idle(100);

        scene.world().showSection(line(util, PRODUCT_LINE), Direction.EAST);
        scene.idle(15);
        scene.overlay().showText(90)
                .colored(PonderPalette.GREEN)
                .text("With about 4 blocks above the feed, the top block gives LEU (2 percent) UF₆. Goggles show how many more a short column needs")
                .pointAt(util.vector().blockSurface(top, Direction.WEST))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);

        scene.world().showSection(line(util, TAILS_LINE), Direction.EAST);
        scene.idle(15);
        scene.overlay().showText(90)
                .colored(PonderPalette.BLUE)
                .text("Blocks below the feed take more U-235 out of the tails. The bottom block gives depleted UF₆")
                .pointAt(util.vector().blockSurface(bottom, Direction.WEST))
                .placeNearTarget();
        scene.idle(100);
        scene.overlay().showText(110)
                .text("For PWR-style cores, set the product on the side of any block to 4.5 percent. That takes about 7 blocks above the feed at full speed")
                .pointAt(util.vector().blockSurface(feed.above(2), Direction.WEST))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(120);
        scene.overlay().showText(110)
                .text("Pebble beds need 12 percent. That takes about 11 blocks above the feed, so stand the column on its own and feed it low down")
                .pointAt(util.vector().blockSurface(feed.above(2), Direction.WEST))
                .placeNearTarget();
        scene.idle(120);
        scene.overlay().showText(80)
                .text("One column only handles so much. For more fuel, build more columns side by side")
                .pointAt(util.vector().blockSurface(feed, Direction.WEST))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);
        scene.overlay().showText(100)
                .text("A heated mixer turns LEU UF₆ and water back into oxide for fuel pellets. Depleted UF₆ ends up as Depleted Uranium Blocks")
                .pointAt(util.vector().blockSurface(top, Direction.WEST))
                .placeNearTarget();
        scene.idle(110);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ Spent fuel rack

    static void spentFuelRack(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("old_spent_fuel_rack", "Cooling spent fuel");
        scene.configureBasePlate(0, 0, PLATES.get("spent_fuel_rack"));
        scene.showBasePlate();
        scene.idle(10);
        Selection pool = util.select().fromTo(0, 1, 0, 4, 2, 4).substract(util.select().position(RACK));
        Selection water = util.select().fromTo(1, 1, 1, 3, 2, 3).substract(util.select().position(RACK));
        scene.world().showSection(util.select().position(RACK), Direction.DOWN);
        scene.idle(15);
        ItemStack spent = com.cnaadditions.fuel.FuelAssemblyItem.withRemaining(new ItemStack(Registration.LEU2_FUEL_ASSEMBLY.get()), 0);
        scene.overlay().showControls(util.vector().topOf(RACK), Pointing.DOWN, 60).rightClick().withItem(spent);
        scene.overlay().showText(90)
                .text("Fuel that has been used in a reactor is hot. It keeps making heat, and its radiation harms anyone carrying it")
                .pointAt(util.vector().topOf(RACK))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);

        scene.world().showSection(pool, Direction.UP);
        scene.idle(15);
        scene.world().modifyBlock(RACK, s -> s.setValue(com.cnaadditions.fuel.SpentFuelRackBlock.GLOWING, true), false);
        scene.overlay().showText(90)
                .colored(PonderPalette.BLUE)
                .text("A Spent Fuel Rack cools eight assemblies at once, but only with water on top and all sides, so build it into a pool")
                .pointAt(util.vector().topOf(RACK))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);
        scene.overlay().showText(90)
                .text("Fill it with funnels or chutes, or by hand. A refuelling port can also push spent fuel straight into it")
                .pointAt(util.vector().topOf(RACK))
                .placeNearTarget();
        scene.idle(100);
        scene.overlay().showText(90)
                .text("A fully burnt assembly takes an hour to cool. Funnels and chutes only take out assemblies that have cooled")
                .pointAt(util.vector().topOf(RACK))
                .placeNearTarget();
        scene.idle(100);

        scene.world().setBlocks(water, Blocks.AIR.defaultBlockState(), false);
        scene.world().modifyBlock(RACK, s -> s.setValue(com.cnaadditions.fuel.SpentFuelRackBlock.GLOWING, false)
                .setValue(BlockStateProperties.WATERLOGGED, false), false);
        scene.idle(15);
        scene.overlay().showText(90)
                .colored(PonderPalette.RED)
                .text("If the water is lost, the fuel stops cooling and heats the rack up. A comparator shows how hot it is")
                .pointAt(util.vector().topOf(RACK))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);
        scene.world().setBlock(RACK, BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create_new_age", "corium")).defaultBlockState(), true);
        scene.idle(10);
        scene.overlay().showText(80)
                .colored(PonderPalette.RED)
                .text("A full rack of hot fuel melts into corium within minutes")
                .pointAt(util.vector().topOf(RACK))
                .placeNearTarget();
        scene.idle(90);

        scene.world().setBlocks(water, Blocks.WATER.defaultBlockState(), false);
        scene.world().setBlock(RACK, Registration.SPENT_FUEL_RACK.get().defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true), false);
        scene.idle(10);
        scene.overlay().showControls(util.vector().topOf(RACK), Pointing.DOWN, 60).withItem(new ItemStack(Registration.COOLED_LEU2_FUEL_ASSEMBLY.get()));
        scene.overlay().showText(110)
                .colored(PonderPalette.GREEN)
                .text("Cut cooled assemblies with a Mechanical Saw, dissolve the pieces in sulfuric acid, then mix the solution to get uranium, thorium and U-233 back")
                .pointAt(util.vector().topOf(RACK))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(120);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ helpers

    private static Selection line(SceneBuildingUtil util, BlockPos[] positions) {
        Selection s = util.select().position(positions[0]);
        for (int i = 1; i < positions.length; i++) s = s.add(util.select().position(positions[i]));
        return s;
    }

    /** Shows a pump turning (Create reads a kinetic block's speed from its data). */
    private static void spin(SceneBuilder scene, SceneBuildingUtil util, BlockPos pump) {
        scene.world().modifyBlockEntityNBT(util.select().position(pump), com.simibubi.create.content.kinetics.base.KineticBlockEntity.class,
                nbt -> nbt.putFloat("Speed", 32));
    }

    private static void lightRods(SceneBuilder scene, Selection rods, boolean lit) {
        scene.world().modifyBlocks(rods, s -> s.hasProperty(BlockStateProperties.LIT) ? s.setValue(BlockStateProperties.LIT, lit) : s, false);
    }

    private static ItemStack goggles() {
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("create", "goggles"));
        return new ItemStack(item == Items.AIR ? Items.SPYGLASS : item);
    }
}
