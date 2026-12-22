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
final class ReactorScenes {
    private ReactorScenes() {}

    // ------------------------------------------------------------------ Reactor Controller

    static void controller(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("reactor_controller", "Running a reactor with the Reactor Controller");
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
                .text("Each reactor rod holds one fuel assembly")
                .pointAt(util.vector().topOf(3, 1, 3))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(80);

        scene.world().showSection(vents, Direction.DOWN);
        scene.idle(15);
        scene.overlay().showOutline(PonderPalette.OUTPUT, "line", util.select().fromTo(1, 1, 1, 1, 1, 4), 70);
        scene.overlay().showText(70)
                .text("Heat vents pull heat from rods in a straight line")
                .pointAt(util.vector().topOf(1, 1, 1))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(80);

        scene.world().showSection(rods, Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(80)
                .text("Put control rods out of the vents' lines")
                .pointAt(util.vector().topOf(2, 1, 3))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);

        scene.world().showSection(util.select().position(CONTROLLER), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(70)
                .text("Place a Reactor Controller against the reactor")
                .pointAt(util.vector().centerOf(CONTROLLER))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(80);

        Vec3 panel = util.vector().blockSurface(CONTROLLER, Direction.WEST);
        scene.overlay().showControls(panel, Pointing.DOWN, 60).scroll();
        scene.overlay().showText(70)
                .text("Set the target power on its panel")
                .pointAt(panel)
                .placeNearTarget();
        scene.idle(80);

        scene.idle(40);
        lightRods(scene, fuel, true);
        scene.idle(60);

        BlockPos lever = CONTROLLER.above();
        scene.world().setBlock(lever, Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR)
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH), false);
        scene.world().showSection(util.select().position(lever), Direction.DOWN);
        scene.idle(15);
        scene.world().toggleRedstonePower(util.select().position(lever));
        scene.effects().indicateRedstone(lever);
        scene.overlay().showText(80)
                .text("Or set it with redstone on top")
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
                .text("Redstone on any other side is a SCRAM")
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
                .text("Right-click to reset after a SCRAM")
                .pointAt(util.vector().topOf(CONTROLLER))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);

        scene.overlay().showControls(util.vector().topOf(CONTROLLER), Pointing.DOWN, 60).withItem(goggles());

        scene.overlay().showOutline(PonderPalette.RED, "core", reactor, 90);
        scene.overlay().showText(90)
                .colored(PonderPalette.RED)
                .text("Shut down before changing the core")
                .pointAt(util.vector().topOf(3, 1, 2))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ Control rods

    static void controlRods(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("control_rods", "Control rods");
        scene.configureBasePlate(0, 0, PLATES.get("control_rods"));
        scene.showBasePlate();
        scene.idle(10);
        Selection core = util.select().fromTo(1, 1, 1, 3, 1, 3);
        scene.world().showSection(core, Direction.DOWN);
        scene.idle(20);

        scene.overlay().showText(80)
                .text("Control rods hold the power. The controller moves them")
                .pointAt(util.vector().topOf(CENTRE_ROD))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);

        Selection touching = util.select().position(CENTRE_ROD.north()).add(util.select().position(CENTRE_ROD.south()))
                .add(util.select().position(CENTRE_ROD.east())).add(util.select().position(CENTRE_ROD.west()));
        scene.overlay().showOutline(PonderPalette.GREEN, "touching", touching, 80);
        scene.overlay().showText(80)
                .text("Put them between fuel rods")
                .pointAt(util.vector().topOf(CENTRE_ROD.east()))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);


        BlockPos lever = CENTRE_ROD.above();
        scene.world().setBlock(lever, Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR)
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH), false);
        scene.world().showSection(util.select().position(lever), Direction.DOWN);
        scene.idle(15);
        scene.world().toggleRedstonePower(util.select().position(lever));
        scene.effects().indicateRedstone(lever);
        scene.overlay().showText(100)
                .text("Redstone sets a rod by hand: 1 out, 15 in")
                .pointAt(util.vector().centerOf(lever))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(110);
        scene.world().hideSection(util.select().position(lever), Direction.UP);
        scene.idle(15);


        scene.world().setBlock(CENTRE_ROD, Registration.GRAPHITE_TIPPED_CONTROL_ROD.get().defaultBlockState(), true);
        scene.idle(20);
        scene.overlay().showText(90)
                .text("Graphite-tipped rods are cheaper but slower")
                .pointAt(util.vector().topOf(CENTRE_ROD))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);
        scene.overlay().showText(100)
                .colored(PonderPalette.RED)
                .text("Keep several partly in, or power can jump")
                .pointAt(util.vector().topOf(CENTRE_ROD))
                .placeNearTarget();
        scene.idle(110);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ Fuel and refuelling ports

    static void refuelling(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("refuelling", "Fuelling a reactor");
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
                .text("Right-click a rod to load fuel")
                .pointAt(util.vector().topOf(first))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);
        scene.overlay().showControls(util.vector().topOf(first), Pointing.DOWN, 60).rightClick().whileSneaking();
        scene.overlay().showText(80)
                .text("Sneak-right-click with an empty hand to take it out")
                .pointAt(util.vector().topOf(first))
                .placeNearTarget();
        scene.idle(90);

        scene.world().showSection(util.select().position(PORT_IN), Direction.EAST);
        scene.idle(15);
        scene.overlay().showOutline(PonderPalette.GREEN, "line", line, 80);
        scene.overlay().showText(80)
                .text("A Refuelling Port serves its line of rods")
                .pointAt(util.vector().topOf(PORT_IN))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);

        scene.world().showSection(util.select().position(HOPPER), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(100)
                .text("Feed it fuel. Take spent fuel out")
                .pointAt(util.vector().centerOf(HOPPER))
                .placeNearTarget();
        scene.idle(110);

        Vec3 panel = util.vector().blockSurface(PORT_IN, Direction.WEST);
        scene.overlay().showControls(panel, Pointing.DOWN, 60).scroll();
        scene.overlay().showText(100)
                .text("Auto-swap replaces spent fuel while running")
                .pointAt(util.vector().topOf(3, 1, 3))
                .placeNearTarget();
        scene.idle(110);

        scene.world().showSection(util.select().position(PORT_OUT), Direction.WEST);
        scene.idle(15);
        scene.overlay().showText(100)
                .text("Push-through shifts the line on each redstone pulse")
                .pointAt(util.vector().topOf(3, 1, 3))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(110);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ A whole coolant loop

    static void coolantLoop(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("coolant_loop", "Building a coolant loop");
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
                .text("Graphite on two sides of the rods makes a graphite core")
                .pointAt(util.vector().topOf(6, 1, 6))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);

        scene.world().showSection(util.select().position(LOOP_PORT), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(80)
                .text("Add a Coolant Port")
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
                .text("Pump hot coolant out to a Heat Exchanger")
                .pointAt(util.vector().topOf(STEAM_PUMP))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);

        scene.world().showSection(heatPipes, Direction.EAST);
        scene.idle(15);
        scene.overlay().showText(80)
                .text("Its heat goes into heat pipes")
                .pointAt(util.vector().topOf(LOOP_EXCHANGER))
                .placeNearTarget();
        scene.idle(90);

        scene.world().showSection(water, Direction.DOWN);
        scene.idle(15);
        spin(scene, util, WATER_PUMP);
        scene.overlay().showOutline(PonderPalette.BLUE, "water", water, 90);
        scene.overlay().showText(90)
                .text("Pump the coolant back to the port")
                .pointAt(util.vector().topOf(WATER_PUMP))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);

        scene.overlay().showText(90)
                .colored(PonderPalette.RED)
                .text("Keep the two pipe lines apart")
                .pointAt(util.vector().topOf(4, 1, 1))
                .placeNearTarget();
        scene.idle(100);
        scene.overlay().showText(90)
                .colored(PonderPalette.RED)
                .text("Use the heat, or the reactor trips")
                .pointAt(util.vector().topOf(LOOP_EXCHANGER))
                .placeNearTarget();
        scene.idle(100);
        scene.overlay().showText(100)
                .text("Water is RBMK-style. Carbon dioxide is Magnox-style")
                .pointAt(util.vector().topOf(LOOP_PORT))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(110);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ Electrolysis cell

    static void electrolysisCell(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("electrolysis_cell", "Making fluorine");
        scene.configureBasePlate(0, 0, PLATES.get("electrolysis_cell"));
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().position(CELL).add(util.select().position(F2_LINE[0])), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(80)
                .text("The Electrolysis Cell splits hydrogen fluoride")
                .pointAt(util.vector().topOf(CELL))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);

        scene.world().showSection(line(util, HF_LINE), Direction.SOUTH);
        scene.idle(15);
        scene.overlay().showText(80)
                .text("Pipe it into any side")
                .pointAt(util.vector().topOf(HF_LINE[0]))
                .placeNearTarget();
        scene.idle(90);

        scene.world().showSection(util.select().position(CELL_CONNECTOR), Direction.EAST);
        scene.idle(15);
        scene.overlay().showText(90)
                .text("Give it power")
                .pointAt(util.vector().centerOf(CELL_CONNECTOR))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);

        scene.world().showSection(line(util, H2_LINE), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(80)
                .text("Hydrogen leaves the top")
                .pointAt(util.vector().topOf(H2_LINE[1]))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);

        scene.world().showSection(util.select().fromTo(0, 1, 2, 1, 1, 2), Direction.EAST);
        scene.idle(15);
        scene.overlay().showText(80)
                .text("Fluorine leaves the bottom")
                .pointAt(util.vector().topOf(F2_LINE[2]))
                .placeNearTarget();
        scene.idle(90);
        scene.overlay().showControls(util.vector().topOf(HF_LINE[0]), Pointing.DOWN, 60).withItem(new ItemStack(Items.WATER_BUCKET));
        scene.overlay().showText(80)
                .text("Pipe in water instead to get heavy water")
                .pointAt(util.vector().topOf(CELL))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ Heavy-water (CANDU-style) cores

    static void calandria(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("calandria", "Heavy-water cores");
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
                .text("Calandria Tanks hold heavy water")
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
                .text("Run fuel channels sideways between tanks")
                .pointAt(util.vector().blockSurface(channel, Direction.NORTH))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);

        scene.overlay().showControls(util.vector().topOf(3, 3, 4), Pointing.DOWN, 60)
                .withItem(new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("create", "fluid_pipe"))));
        scene.overlay().showText(90)
                .text("Pipe heavy water into the tanks")
                .pointAt(util.vector().topOf(3, 3, 4))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);

        scene.world().showSection(util.select().fromTo(1, 1, 3, 1, 1, 5).add(util.select().position(CANDU_CONTROLLER)), Direction.EAST);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(6, 1, 3, 6, 1, 5).add(util.select().position(CANDU_COOLANT)), Direction.WEST);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(CANDU_COOLANT.above(), CANDU_COOLANT.above(2))
                .add(util.select().fromTo(CANDU_COOLANT.east(), CANDU_COOLANT.east(2))), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(100)
                .text("Cool the channels with heavy water too")
                .pointAt(util.vector().topOf(CANDU_COOLANT))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(110);

        ItemStack bundle = new ItemStack(Registration.NATURAL_URANIUM_FUEL_BUNDLE.get());
        scene.world().showSection(util.select().position(CANDU_PUSH[0]).add(util.select().position(CANDU_PUSH[1])), Direction.EAST);
        scene.world().showSection(util.select().position(CANDU_CATCH[0]).add(util.select().position(CANDU_CATCH[1])), Direction.WEST);
        scene.idle(15);
        scene.overlay().showControls(util.vector().topOf(CANDU_PUSH[0]), Pointing.DOWN, 60).withItem(bundle);
        scene.overlay().showText(100)
                .text("Use fuel bundles, not assemblies")
                .pointAt(util.vector().topOf(CANDU_PUSH[0]))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(110);
        scene.overlay().showText(100)
                .text("Push-through ports refuel while running")
                .pointAt(util.vector().topOf(CANDU_CATCH[0]))
                .placeNearTarget();
        scene.idle(110);
        scene.overlay().showText(80)
                .text("Pipe warm tank water through a Heat Exchanger and back")
                .pointAt(util.vector().topOf(4, 3, 3))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);
        BlockPos unit = new BlockPos(3, 4, 4);
        scene.world().setBlock(unit, Registration.TRITIUM_REMOVAL_UNIT.get().defaultBlockState(), false);
        scene.world().showSection(util.select().position(unit), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(80)
                .text("Tritium builds up. A Tritium Removal Unit takes it out")
                .pointAt(util.vector().blockSurface(new BlockPos(3, 4, 4), Direction.WEST))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ Gas centrifuge column

    static void gasCentrifuge(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("gas_centrifuge", "Enriching uranium");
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
                .text("Stack centrifuges into a column on one shaft")
                .pointAt(util.vector().blockSurface(new BlockPos(2, 6, 2), Direction.WEST))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);
        scene.overlay().showText(90)
                .text("Faster is better. It needs at least 64 RPM")
                .pointAt(util.vector().blockSurface(CENTRIFUGE_MOTOR, Direction.WEST))
                .placeNearTarget();
        scene.idle(100);

        scene.world().showSection(line(util, FEED_LINE), Direction.EAST);
        scene.idle(15);
        scene.overlay().showText(80)
                .text("Pipe UF₆ into one block")
                .pointAt(util.vector().blockSurface(feed, Direction.WEST))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(90);
        scene.overlay().showOutline(PonderPalette.GREEN, "enrich", util.select().fromTo(2, FEED_Y + 1, 2, 2, COLUMN_TOP, 2), 90);
        scene.overlay().showOutline(PonderPalette.BLUE, "strip", util.select().fromTo(2, COLUMN_BOTTOM, 2, 2, FEED_Y - 1, 2), 90);

        scene.world().showSection(line(util, PRODUCT_LINE), Direction.EAST);
        scene.idle(15);
        scene.overlay().showText(90)
                .colored(PonderPalette.GREEN)
                .text("Enriched UF₆ comes out the top")
                .pointAt(util.vector().blockSurface(top, Direction.WEST))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);

        scene.world().showSection(line(util, TAILS_LINE), Direction.EAST);
        scene.idle(15);
        scene.overlay().showText(90)
                .colored(PonderPalette.BLUE)
                .text("Depleted UF₆ comes out the bottom")
                .pointAt(util.vector().blockSurface(bottom, Direction.WEST))
                .placeNearTarget();
        scene.idle(100);
        scene.overlay().showText(110)
                .text("Set the grade on the side. Higher needs a taller column")
                .pointAt(util.vector().blockSurface(feed.above(2), Direction.WEST))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(120);
        scene.overlay().showText(100)
                .text("Mix enriched UF₆ with water to get oxide back")
                .pointAt(util.vector().blockSurface(top, Direction.WEST))
                .placeNearTarget();
        scene.idle(110);
        scene.markAsFinished();
    }

    // ------------------------------------------------------------------ Spent fuel rack

    static void spentFuelRack(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("spent_fuel_rack", "Cooling spent fuel");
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
                .text("Spent fuel is hot and radioactive")
                .pointAt(util.vector().topOf(RACK))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);

        scene.world().showSection(pool, Direction.UP);
        scene.idle(15);
        scene.world().modifyBlock(RACK, s -> s.setValue(com.cnaadditions.fuel.SpentFuelRackBlock.GLOWING, true), false);
        scene.overlay().showText(90)
                .colored(PonderPalette.BLUE)
                .text("Surround a Spent Fuel Rack with water to cool it")
                .pointAt(util.vector().topOf(RACK))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);

        scene.world().setBlocks(water, Blocks.AIR.defaultBlockState(), false);
        scene.world().modifyBlock(RACK, s -> s.setValue(com.cnaadditions.fuel.SpentFuelRackBlock.GLOWING, false)
                .setValue(BlockStateProperties.WATERLOGGED, false), false);
        scene.idle(15);
        scene.overlay().showText(90)
                .colored(PonderPalette.RED)
                .text("Without water it heats up")
                .pointAt(util.vector().topOf(RACK))
                .placeNearTarget()
                .attachKeyFrame();
        scene.idle(100);
        scene.world().setBlock(RACK, BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create_new_age", "corium")).defaultBlockState(), true);
        scene.idle(10);
        scene.overlay().showText(80)
                .colored(PonderPalette.RED)
                .text("A full rack can melt into corium")
                .pointAt(util.vector().topOf(RACK))
                .placeNearTarget();
        scene.idle(90);

        scene.world().setBlocks(water, Blocks.WATER.defaultBlockState(), false);
        scene.world().setBlock(RACK, Registration.SPENT_FUEL_RACK.get().defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true), false);
        scene.idle(10);
        scene.overlay().showControls(util.vector().topOf(RACK), Pointing.DOWN, 60).withItem(new ItemStack(Registration.COOLED_LEU2_FUEL_ASSEMBLY.get()));
        scene.overlay().showText(110)
                .colored(PonderPalette.GREEN)
                .text("Saw cooled fuel to recycle it")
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
