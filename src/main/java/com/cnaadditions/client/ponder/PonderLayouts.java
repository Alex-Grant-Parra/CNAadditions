package com.cnaadditions.client.ponder;

import com.cnaadditions.msr.SaltPipeBlock;
import com.cnaadditions.Registration;
import com.cnaadditions.reactor.control.ReactorControllerBlock;
import com.simibubi.create.content.kinetics.base.DirectionalAxisKineticBlock;
import com.simibubi.create.content.kinetics.crafter.MechanicalCrafterBlock;
import com.simibubi.create.content.processing.basin.BasinBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import net.createmod.catnip.math.Pointing;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * The blocks of each Ponder scene, in scene coordinates (y 0 is the base plate). Ponder's camera looks at the north
 * and west faces, so panels and other faces that matter point north or west. The self-test builds these in its
 * world and saves them as the scene schematics; {@link ReactorScenes} refers to the same positions. No client code
 * here, so the server-side self-test can use it.
 */
public final class PonderLayouts {
    /** Base plate size (square) of each scene, in the order the self-test builds them. */
    public static final Map<String, Integer> PLATES = new LinkedHashMap<>();

    static {
        PLATES.put("reactor_controller", 7);
        PLATES.put("control_rods", 5);
        PLATES.put("neutron_detector", 5);
        PLATES.put("refuelling", 7);
        PLATES.put("graphite_core", 9);
        PLATES.put("heat_exchanger", 5);
        PLATES.put("coolant_loop", 9);
        PLATES.put("electrolysis_cell", 5);
        PLATES.put("gas_centrifuge", 5);
        PLATES.put("spent_fuel_rack", 5);
        PLATES.put("uranium_ore", 7);
        PLATES.put("fuel_making", 9);
        PLATES.put("choosing_fuel", 9);
        PLATES.put("thorium_blanket", 9);
        PLATES.put("reprocessing", 9);
        PLATES.put("waste", 7);
        PLATES.put("calandria", 9);
        PLATES.put("pwr", 9);
        PLATES.put("steam_generator", 9);
        PLATES.put("siren", 5);
        PLATES.put("pebble_bed", 9);
        PLATES.put("pebble_making", 9);
        PLATES.put("msr", 11);
        PLATES.put("calutron", 5);
        PLATES.put("salt_making", 9);
    }

    /** Height of a scene's schematic (plate plus room above it): 4 unless a scene needs more. */
    public static int height(String scene) {
        return switch (scene) {
            case "electrolysis_cell" -> 5;
            case "gas_centrifuge" -> 11;
            case "uranium_ore", "fuel_making", "reprocessing", "waste" -> 6;
            case "calandria", "steam_generator" -> 5;
            case "pwr", "pebble_bed" -> 8;
            case "pebble_making", "salt_making" -> 6;
            case "msr" -> 15;
            default -> 4;
        };
    }

    // reactor_controller: fuel columns at x 1, 3, 5 (z 2..4), control rods at x 2, 4, vents at z 1, controller west of the middle.
    public static final int[] CONTROLLER_FUEL_X = {1, 3, 5}, CONTROLLER_ROD_X = {2, 4};
    public static final BlockPos CONTROLLER = new BlockPos(0, 1, 3);
    // control_rods: a 3x3 of fuel (x, z 1..3) with the control rod in the middle.
    public static final BlockPos CENTRE_ROD = new BlockPos(2, 1, 2);
    // neutron_detector: fuel, control rod, fuel along z at x 3; detector, comparator and lamp west of the control rod.
    public static final BlockPos DETECTOR = new BlockPos(2, 1, 2), COMPARATOR = new BlockPos(1, 1, 2), LAMP = new BlockPos(0, 1, 2);
    // refuelling: port (1, 1, 3) facing west, fuel along x 2..4, second port (5, 1, 3), hopper on the first port.
    public static final BlockPos PORT_IN = new BlockPos(1, 1, 3), PORT_OUT = new BlockPos(5, 1, 3), HOPPER = new BlockPos(1, 2, 3);
    // graphite_core: fuel and graphite checker at x 2..6, z 3..5, control rods in the middle row, port north, controller west.
    public static final BlockPos COOLANT_PORT = new BlockPos(3, 1, 2), CORE_CONTROLLER = new BlockPos(1, 1, 4);
    // heat_exchanger: exchanger in the middle, steam pipe from the north, water pipe to the south, heat pipes west.
    public static final BlockPos EXCHANGER = new BlockPos(2, 1, 2);

    /*
     * coolant_loop: the graphite_core checker again (x 4..8, z 5..7: 7 fuel rods, control rods in the middle row), with
     * its controller west. One port (5, 1, 4) north of it: steam leaves north through a pump to the exchanger (2, 1, 1); water returns
     * from the exchanger south and east through a second pump into the port's west face. The two lines never touch, so
     * they stay separate pipe networks. Heat pipes leave the exchanger west.
     */
    public static final BlockPos LOOP_PORT = new BlockPos(5, 1, 4), LOOP_EXCHANGER = new BlockPos(2, 1, 1), LOOP_CONTROLLER = new BlockPos(3, 1, 6);
    public static final BlockPos STEAM_PUMP = new BlockPos(5, 1, 2), WATER_PUMP = new BlockPos(3, 1, 4);
    public static final BlockPos[] STEAM_LINE = {new BlockPos(5, 1, 3), STEAM_PUMP, new BlockPos(5, 1, 1), new BlockPos(4, 1, 1), new BlockPos(3, 1, 1)};
    public static final BlockPos[] WATER_LINE = {new BlockPos(2, 1, 2), new BlockPos(2, 1, 3), new BlockPos(2, 1, 4), WATER_PUMP, new BlockPos(4, 1, 4)};

    // electrolysis_cell: the cell raised on a pipe; HF from the north, hydrogen up, fluorine down and west, a CNA connector west.
    public static final BlockPos CELL = new BlockPos(2, 2, 2), CELL_CONNECTOR = new BlockPos(1, 2, 2);
    public static final BlockPos[] HF_LINE = {new BlockPos(2, 2, 1), new BlockPos(2, 2, 0)};
    public static final BlockPos[] H2_LINE = {new BlockPos(2, 3, 2), new BlockPos(2, 4, 2)};
    public static final BlockPos[] F2_LINE = {new BlockPos(2, 1, 2), new BlockPos(1, 1, 2), new BlockPos(0, 1, 2)};

    // gas_centrifuge: a creative motor (2, 1, 2) under an 8-block column (y 2..9); feed into stage 4 (y 5) from the west,
    // product out of the top block west, tails out of the bottom block west.
    public static final int COLUMN_BOTTOM = 2, COLUMN_TOP = 9, FEED_Y = 5;
    public static final BlockPos CENTRIFUGE_MOTOR = new BlockPos(2, 1, 2);
    public static final BlockPos[] FEED_LINE = {new BlockPos(1, FEED_Y, 2), new BlockPos(0, FEED_Y, 2)};
    public static final BlockPos[] PRODUCT_LINE = {new BlockPos(1, COLUMN_TOP, 2), new BlockPos(0, COLUMN_TOP, 2)};
    public static final BlockPos[] TAILS_LINE = {new BlockPos(1, COLUMN_BOTTOM, 2), new BlockPos(0, COLUMN_BOTTOM, 2)};

    // spent_fuel_rack: a glass pool two blocks deep (x, z 0..4) with the rack on its floor in the middle.
    public static final BlockPos RACK = new BlockPos(2, 1, 2);

    /*
     * Processing lines: Create machines in a row along x, flowing west, their motors behind (south). A mixer's basin
     * pours its finished products into a basin one block lower on its west side and keeps unused ingredients. A pump on
     * a mixer's own basin would take the ingredients too, so pumps draw only from the lower, empty basins.
     */
    // uranium_ore: leaching (x 6) pours into a collecting basin (x 5); a pump to the yellowcake mixer (x 3); the hydrogen mixer (x 1).
    public static final BlockPos LEACH = new BlockPos(6, 2, 3), ORE_COLLECTOR = new BlockPos(5, 1, 3), ORE_PUMP = new BlockPos(4, 1, 3);
    public static final BlockPos PRECIPITATE = new BlockPos(3, 1, 3), REDUCE = new BlockPos(1, 2, 3);
    // fuel_making: press (x 7), fan blowing through lava (x 5), deployer (x 3), a column of four crafters (x 1) over a depot.
    public static final BlockPos PRESS_DEPOT = new BlockPos(7, 1, 4), FAN_DEPOT = new BlockPos(5, 1, 4), DEPLOYER_DEPOT = new BlockPos(3, 1, 4);
    public static final BlockPos CRAFTER_DEPOT = new BlockPos(1, 1, 4), CRAFTER_COG = new BlockPos(0, 2, 4);
    // choosing_fuel: a plain reactor (x 1) beside a graphite core (x 4..8) with its controller and coolant port.
    public static final BlockPos PLAIN_ROD = new BlockPos(1, 1, 4), FUEL_CONTROLLER = new BlockPos(3, 1, 4), FUEL_PORT = new BlockPos(5, 1, 2);
    // thorium_blanket: a 17-channel graphite core (x 1..7, z 2..6); one channel holds the blanket, with a port and hopper on top.
    public static final BlockPos BLANKET = new BlockPos(5, 1, 3), BLANKET_CONTROLLER = new BlockPos(0, 1, 3), BLANKET_COOLANT = new BlockPos(0, 1, 5);
    // reprocessing: saw (x 7) and its output depot; dissolver (x 5), separator (x 4) and collecting basin (x 3) step down; waste pumped to a tank.
    public static final BlockPos SAW = new BlockPos(7, 1, 4), SAW_DEPOT = new BlockPos(6, 1, 4);
    public static final BlockPos DISSOLVER = new BlockPos(5, 3, 4), SEPARATOR = new BlockPos(4, 2, 4), COLLECTOR = new BlockPos(3, 1, 4);
    public static final BlockPos WASTE_PUMP = new BlockPos(2, 1, 4), WASTE_TANK = new BlockPos(0, 1, 4);
    // waste: the glass mixer (x 4) pours into the basin of a press (x 3); the three storage blocks (x 0).
    public static final BlockPos GLASS = new BlockPos(4, 2, 3), COMPACTOR = new BlockPos(3, 1, 3);
    public static final BlockPos VITRIFIED = new BlockPos(0, 1, 1), SCRAP = new BlockPos(0, 1, 3), DEPLETED = new BlockPos(0, 1, 5);
    public static final BlockPos WASTE_ENGINE = VITRIFIED.above(), CASK = new BlockPos(2, 1, 5);

    /*
     * calandria: a CANDU-style core. Calandria Tanks at y 1 and y 3 over x 2..5, z 3..5; between them at y 2, horizontal
     * fuel channels along x at z 3 and z 5 with control rods at z 4. Push-through ports west (x 1) and catching ports
     * east (x 6) of each channel line, the controller west of the control rods, a coolant port east of them with pipes
     * up and east. Casings hold up the blocks at the ends.
     */
    public static final int CANDU_X0 = 2, CANDU_X1 = 5;
    public static final BlockPos CANDU_CONTROLLER = new BlockPos(1, 2, 4), CANDU_COOLANT = new BlockPos(6, 2, 4);
    public static final BlockPos[] CANDU_PUSH = {new BlockPos(1, 2, 3), new BlockPos(1, 2, 5)}, CANDU_CATCH = {new BlockPos(6, 2, 3), new BlockPos(6, 2, 5)};

    /*
     * pwr: a 5x5x5 Pressure Vessel (x, z 2..6, y 1..5) around fuel columns on the four sides of a column of control rods
     * (4, 4). The controller is in the west wall and the Coolant Port in the north wall, with its pipe; refuelling ports
     * stand in the roof over the fuel, one with a hopper. The Pressuriser is against the west wall on its burner, the
     * Relief Valve on the roof's corner.
     */
    public static final BlockPos PWR_CONTROLLER = new BlockPos(2, 3, 4), PWR_COOLANT = new BlockPos(4, 3, 2), PWR_GAP = new BlockPos(3, 3, 2);
    public static final BlockPos PWR_PRESSURISER = new BlockPos(1, 2, 3), PWR_VALVE = new BlockPos(2, 6, 2), PWR_HOPPER = new BlockPos(4, 6, 3);
    public static final BlockPos[] PWR_REFUEL = {new BlockPos(4, 5, 3), new BlockPos(3, 5, 4), new BlockPos(5, 5, 4), new BlockPos(4, 5, 5)};

    /*
     * steam_generator: a piece of vessel wall with the Coolant Port (x 8). Hot water goes west through a pump into the
     * Steam Generator's east face and returns from its south face along z 6 to the port's south face. Steam goes up and
     * west over to the Heat Exchanger; its water comes back underneath into the generator's bottom. No two lines touch.
     */
    public static final BlockPos SG = new BlockPos(4, 2, 4), SG_PORT = new BlockPos(8, 2, 4), SG_EXCHANGER = new BlockPos(2, 2, 4), SG_VALVE = new BlockPos(4, 2, 3);
    public static final BlockPos SG_RETURN_PUMP = new BlockPos(6, 2, 6), SG_STEAM_PUMP = new BlockPos(3, 4, 4), SG_FEED_PUMP = new BlockPos(3, 1, 4);
    public static final BlockPos[] SG_HOT = {new BlockPos(7, 2, 4), new BlockPos(6, 2, 4), new BlockPos(5, 2, 4)};
    public static final BlockPos[] SG_RETURN = {new BlockPos(4, 2, 5), new BlockPos(4, 2, 6), new BlockPos(5, 2, 6), SG_RETURN_PUMP, new BlockPos(7, 2, 6), new BlockPos(8, 2, 6), new BlockPos(8, 2, 5)};
    public static final BlockPos[] SG_STEAM = {new BlockPos(4, 3, 4), new BlockPos(4, 4, 4), SG_STEAM_PUMP, new BlockPos(2, 4, 4), new BlockPos(2, 3, 4)};
    public static final BlockPos[] SG_FEED = {new BlockPos(2, 1, 4), SG_FEED_PUMP, new BlockPos(4, 1, 4)};

    // siren: the Siren on the west face of a block with a lever on top; a comparator behind the block reads a Relief Valve on a Steam Generator.
    public static final BlockPos SIREN_WALL = new BlockPos(2, 1, 2), SIREN = new BlockPos(1, 1, 2), SIREN_LEVER = new BlockPos(2, 2, 2);
    public static final BlockPos SIREN_COMPARATOR = new BlockPos(3, 1, 2), SIREN_VALVE = new BlockPos(4, 1, 2), SIREN_GENERATOR = new BlockPos(4, 1, 3);

    /*
     * pebble_bed: four pebble columns of three channels (y 3..5) on the four sides of a column of control rods (4, 4),
     * with graphite in the corners between them (y 2..5) and under the rods, standing on casings (y 1). A Pebble Hopper
     * tops each column (y 6) and a Pebble Outlet ends it (y 2), with a chute under it for spent pebbles. The Coolant Port
     * is north of the north column with its gas pipes north; the controller is west. The north column comes first.
     */
    public static final BlockPos[] PEBBLE_HOPPERS = {new BlockPos(4, 6, 3), new BlockPos(3, 6, 4), new BlockPos(5, 6, 4), new BlockPos(4, 6, 5)};
    public static final BlockPos[] PEBBLE_OUTLETS = {new BlockPos(4, 2, 3), new BlockPos(3, 2, 4), new BlockPos(5, 2, 4), new BlockPos(4, 2, 5)};
    public static final BlockPos[] PEBBLE_GRAPHITE = {new BlockPos(3, 0, 3), new BlockPos(5, 0, 3), new BlockPos(3, 0, 5), new BlockPos(5, 0, 5)};
    public static final BlockPos PEBBLE_COOLANT = new BlockPos(4, 4, 2), PEBBLE_CONTROLLER = new BlockPos(2, 4, 4);

    /*
     * pebble_making: a superheated mixer (x 7) coats the fuel and pours into the basin of a press (x 6) that packs the
     * pebbles; a fan (x 3) blows through lava onto a depot to fire them.
     */
    public static final BlockPos COATER = new BlockPos(7, 2, 3), PEBBLE_PRESS = new BlockPos(6, 1, 3), PEBBLE_FAN_DEPOT = new BlockPos(3, 1, 3);

    /*
     * msr: a molten salt reactor. The Core Vessel is x 3..9, y 5..11, z 2..8 (5x5x5 Sealed Graphite inside), with Salt
     * Ports in the middle of its bottom and top, four thimbles with control rods on top and the controller north. The loop
     * stands west of it: up out of the top port, west along y 13 through the High-Temperature Pump, down x 1 (Salt Feed Port,
     * Sparger, Primary Heat Exchanger) and back along y 4 into the bottom port. The Freeze Plug hangs under that run
     * with its fan north of it, over five Drain Tanks, each set with a Salt Heater on a blaze burner.
     */
    public static final BlockPos MSR_MIN = new BlockPos(3, 5, 2), MSR_MAX = new BlockPos(9, 11, 8), MSR_CONTROLLER = new BlockPos(6, 8, 1);
    public static final BlockPos MSR_BOTTOM_PORT = new BlockPos(6, 5, 5), MSR_TOP_PORT = new BlockPos(6, 11, 5);
    public static final BlockPos[] MSR_THIMBLES = {new BlockPos(5, 11, 4), new BlockPos(7, 11, 4), new BlockPos(5, 11, 6), new BlockPos(7, 11, 6)};
    public static final BlockPos MSR_PUMP = new BlockPos(3, 13, 5), MSR_FEED = new BlockPos(1, 10, 5), MSR_HOPPER = new BlockPos(1, 10, 4);
    public static final BlockPos MSR_SPARGER = new BlockPos(1, 8, 5), MSR_OFF_GAS = new BlockPos(1, 8, 4), MSR_EXCHANGER = new BlockPos(1, 6, 5);
    public static final BlockPos MSR_PLUG = new BlockPos(4, 3, 5), MSR_FAN = new BlockPos(4, 3, 4);
    public static final BlockPos[] MSR_DRAINS = {new BlockPos(4, 2, 5), new BlockPos(4, 2, 4), new BlockPos(4, 2, 6), new BlockPos(3, 2, 5), new BlockPos(5, 2, 5)};
    public static final BlockPos MSR_DRAIN_HEATER = new BlockPos(2, 2, 5), MSR_LOOP_HEATER = new BlockPos(2, 4, 4);
    /** Breeding: the Salt Processing Unit beside the loop's down leg, its Decay Tanks, and the Tritium Removal Unit. */
    public static final BlockPos MSR_PROCESSOR = new BlockPos(0, 9, 5), MSR_TRITIUM = new BlockPos(0, 8, 4);
    public static final BlockPos[] MSR_DECAY_TANKS = {new BlockPos(0, 9, 6), new BlockPos(0, 10, 6), new BlockPos(0, 11, 6)};

    // calutron: the Calutron on a motor, with a funnel north to feed it.
    public static final BlockPos CALUTRON = new BlockPos(2, 2, 2);

    // salt_making: a superheated mixer dissolving beryllium (x 7), a heated one for the fluorides (x 4), a superheated one blending the salts (x 1).
    public static final BlockPos DISSOLVE = new BlockPos(7, 2, 3), FLUORIDES = new BlockPos(4, 2, 3), BLEND = new BlockPos(1, 2, 3);

    private PonderLayouts() {}

    /** Places the scene's blocks (plate included) through set. */
    public static void build(String scene, BiConsumer<BlockPos, BlockState> set) {
        int size = PLATES.get(scene);
        for (int x = 0; x < size; x++)
            for (int z = 0; z < size; z++)
                set.accept(new BlockPos(x, 0, z), ((x + z) % 2 == 0 ? Blocks.SNOW_BLOCK : Blocks.WHITE_CONCRETE).defaultBlockState());
        switch (scene) {
            case "reactor_controller" -> {
                for (int x : CONTROLLER_FUEL_X) {
                    set.accept(new BlockPos(x, 1, 1), cna("reactor_heat_vent").setValue(BlockStateProperties.FACING, Direction.NORTH));
                    for (int z = 2; z <= 4; z++) set.accept(new BlockPos(x, 1, z), rod(Direction.Axis.Z));
                }
                for (int x : CONTROLLER_ROD_X)
                    for (int z = 2; z <= 4; z++) set.accept(new BlockPos(x, 1, z), Registration.BORON_CARBIDE_CONTROL_ROD.get().defaultBlockState());
                set.accept(CONTROLLER, controller(Direction.WEST));
            }
            case "control_rods" -> {
                for (int x = 1; x <= 3; x++)
                    for (int z = 1; z <= 3; z++)
                        set.accept(new BlockPos(x, 1, z), x == 2 && z == 2
                                ? Registration.BORON_CARBIDE_CONTROL_ROD.get().defaultBlockState() : rod(Direction.Axis.Y));
            }
            case "neutron_detector" -> {
                set.accept(new BlockPos(3, 1, 1), rod(Direction.Axis.Y));
                set.accept(new BlockPos(3, 1, 2), Registration.BORON_CARBIDE_CONTROL_ROD.get().defaultBlockState());
                set.accept(new BlockPos(3, 1, 3), rod(Direction.Axis.Y));
                set.accept(DETECTOR, Registration.NEUTRON_DETECTOR.get().defaultBlockState());
                set.accept(COMPARATOR, Blocks.COMPARATOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
                set.accept(LAMP, Blocks.REDSTONE_LAMP.defaultBlockState());
            }
            case "refuelling" -> {
                set.accept(PORT_IN, cna("reactor_fuel_acceptor").setValue(BlockStateProperties.FACING, Direction.WEST));
                for (int x = 2; x <= 4; x++) set.accept(new BlockPos(x, 1, 3), rod(Direction.Axis.X));
                set.accept(PORT_OUT, cna("reactor_fuel_acceptor").setValue(BlockStateProperties.FACING, Direction.EAST));
                set.accept(HOPPER, Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, Direction.DOWN));
            }
            case "graphite_core" -> {
                for (int x = 2; x <= 6; x++)
                    for (int z = 3; z <= 5; z++) {
                        BlockPos pos = new BlockPos(x, 1, z);
                        if ((x + z) % 2 == 0) set.accept(pos, rod(Direction.Axis.Y));
                        else if (z == 4) set.accept(pos, Registration.BORON_CARBIDE_CONTROL_ROD.get().defaultBlockState());
                        else set.accept(pos, Registration.GRAPHITE_BLOCK.get().defaultBlockState());
                    }
                set.accept(COOLANT_PORT, Registration.COOLANT_PORT.get().defaultBlockState());
                set.accept(COOLANT_PORT.north(), block("create", "fluid_pipe"));
                set.accept(COOLANT_PORT.above(), block("create", "fluid_pipe"));
                set.accept(COOLANT_PORT.above(2), block("create", "fluid_pipe"));
                set.accept(CORE_CONTROLLER, controller(Direction.WEST));
            }
            case "heat_exchanger" -> {
                set.accept(EXCHANGER, Registration.HEAT_EXCHANGER.get().defaultBlockState());
                for (int z : new int[] {0, 1, 3, 4}) set.accept(new BlockPos(2, 1, z), block("create", "fluid_pipe"));
                set.accept(new BlockPos(1, 1, 2), cna("heat_pipe"));
                set.accept(new BlockPos(0, 1, 2), cna("heat_pipe"));
            }
            case "coolant_loop" -> {
                for (int x = 4; x <= 8; x++)
                    for (int z = 5; z <= 7; z++) {
                        BlockPos pos = new BlockPos(x, 1, z);
                        if ((x + z) % 2 == 0) set.accept(pos, rod(Direction.Axis.Y));
                        else if (z == 6) set.accept(pos, Registration.BORON_CARBIDE_CONTROL_ROD.get().defaultBlockState());
                        else set.accept(pos, Registration.GRAPHITE_BLOCK.get().defaultBlockState());
                    }
                set.accept(LOOP_CONTROLLER, controller(Direction.WEST));
                set.accept(LOOP_PORT, Registration.COOLANT_PORT.get().defaultBlockState());
                set.accept(LOOP_EXCHANGER, Registration.HEAT_EXCHANGER.get().defaultBlockState());
                for (BlockPos p : STEAM_LINE) if (!p.equals(STEAM_PUMP)) set.accept(p, block("create", "fluid_pipe"));
                for (BlockPos p : WATER_LINE) if (!p.equals(WATER_PUMP)) set.accept(p, block("create", "fluid_pipe"));
                set.accept(STEAM_PUMP, block("create", "mechanical_pump").setValue(BlockStateProperties.FACING, Direction.NORTH));
                set.accept(WATER_PUMP, block("create", "mechanical_pump").setValue(BlockStateProperties.FACING, Direction.EAST));
                set.accept(new BlockPos(1, 1, 1), cna("heat_pipe"));
                set.accept(new BlockPos(0, 1, 1), cna("heat_pipe"));
            }
            case "electrolysis_cell" -> {
                set.accept(CELL, Registration.ELECTROLYSIS_CELL.get().defaultBlockState());
                for (BlockPos[] line : new BlockPos[][] {HF_LINE, H2_LINE, F2_LINE})
                    for (BlockPos p : line) set.accept(p, block("create", "fluid_pipe"));
                set.accept(CELL_CONNECTOR, cna("electrical_connector").setValue(BlockStateProperties.FACING, Direction.WEST));
            }
            case "gas_centrifuge" -> {
                set.accept(CENTRIFUGE_MOTOR, block("create", "creative_motor").setValue(BlockStateProperties.FACING, Direction.UP));
                for (int y = COLUMN_BOTTOM; y <= COLUMN_TOP; y++) set.accept(new BlockPos(2, y, 2), Registration.GAS_CENTRIFUGE.get().defaultBlockState());
                for (BlockPos[] line : new BlockPos[][] {FEED_LINE, PRODUCT_LINE, TAILS_LINE})
                    for (BlockPos p : line) set.accept(p, block("create", "fluid_pipe"));
            }
            case "spent_fuel_rack" -> {
                for (int pass = 0; pass < 2; pass++) // walls before water, so none of it runs out
                    for (int x = 0; x < 5; x++)
                        for (int z = 0; z < 5; z++)
                            for (int y = 1; y <= 2; y++) {
                                boolean wall = x % 4 == 0 || z % 4 == 0;
                                if (wall == (pass == 0)) set.accept(new BlockPos(x, y, z), (wall ? Blocks.GLASS : Blocks.WATER).defaultBlockState());
                            }
                set.accept(RACK, Registration.SPENT_FUEL_RACK.get().defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true));
            }
            case "uranium_ore" -> {
                mixing(set, LEACH, true, true);
                set.accept(ORE_COLLECTOR, block("create", "basin"));
                pump(set, ORE_PUMP);
                mixing(set, PRECIPITATE, false, false);
                mixing(set, REDUCE, true, false);
                for (BlockPos basin : new BlockPos[] {LEACH, REDUCE}) pipes(set, basin.north(), basin.north(2));
            }
            case "fuel_making" -> {
                for (BlockPos depot : new BlockPos[] {PRESS_DEPOT, FAN_DEPOT, DEPLOYER_DEPOT, CRAFTER_DEPOT}) set.accept(depot, block("create", "depot"));
                set.accept(PRESS_DEPOT.above(2), block("create", "mechanical_press").setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
                motor(set, PRESS_DEPOT.above(2).south(), Direction.NORTH);
                BlockPos lava = FAN_DEPOT.south();
                set.accept(lava.west(), Blocks.GLASS.defaultBlockState());
                set.accept(lava.east(), Blocks.GLASS.defaultBlockState());
                set.accept(lava.south(), block("create", "encased_fan").setValue(BlockStateProperties.FACING, Direction.NORTH));
                motor(set, lava.south(2), Direction.NORTH);
                set.accept(lava, Blocks.LAVA.defaultBlockState());
                set.accept(DEPLOYER_DEPOT.above(2), block("create", "deployer").setValue(BlockStateProperties.FACING, Direction.DOWN)
                        .setValue(DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE, false));
                motor(set, DEPLOYER_DEPOT.above(2).south(), Direction.NORTH);
                for (int y = 1; y <= 4; y++)
                    set.accept(CRAFTER_DEPOT.above(y), block("create", "mechanical_crafter").setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)
                            .setValue(MechanicalCrafterBlock.POINTING, Pointing.DOWN));
                cog(set, CRAFTER_COG, Direction.Axis.Z);
                motor(set, CRAFTER_COG.south(), Direction.NORTH);
            }
            case "choosing_fuel" -> {
                for (int z = 3; z <= 5; z++) set.accept(new BlockPos(1, 1, z), rod(Direction.Axis.Z));
                set.accept(new BlockPos(1, 1, 2), cna("reactor_heat_vent").setValue(BlockStateProperties.FACING, Direction.NORTH));
                graphite(set, 4, 8, 3, 5);
                set.accept(FUEL_CONTROLLER, controller(Direction.WEST));
                set.accept(FUEL_PORT, Registration.COOLANT_PORT.get().defaultBlockState());
                pipes(set, FUEL_PORT.north(), FUEL_PORT.above(), FUEL_PORT.above(2));
            }
            case "thorium_blanket" -> {
                graphite(set, 1, 7, 2, 6);
                set.accept(BLANKET_CONTROLLER, controller(Direction.WEST));
                set.accept(BLANKET_COOLANT, Registration.COOLANT_PORT.get().defaultBlockState());
                pipes(set, BLANKET_COOLANT.above(), BLANKET_COOLANT.south());
                set.accept(BLANKET.above(), cna("reactor_fuel_acceptor").setValue(BlockStateProperties.FACING, Direction.UP));
                set.accept(BLANKET.above(2), Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, Direction.DOWN));
            }
            case "reprocessing" -> {
                set.accept(SAW, block("create", "mechanical_saw").setValue(BlockStateProperties.FACING, Direction.UP)
                        .setValue(DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE, false));
                set.accept(SAW_DEPOT, block("create", "depot"));
                motor(set, SAW.south(), Direction.NORTH);
                mixing(set, DISSOLVER, true, true);
                mixing(set, SEPARATOR, false, true);
                set.accept(COLLECTOR, block("create", "basin"));
                pump(set, WASTE_PUMP);
                pipes(set, WASTE_PUMP.west());
                set.accept(WASTE_TANK, block("create", "fluid_tank"));
                pipes(set, DISSOLVER.north(), DISSOLVER.north(2));
            }
            case "waste" -> {
                mixing(set, GLASS, true, true);
                pipes(set, GLASS.north(), GLASS.north(2));
                set.accept(COMPACTOR, block("create", "basin"));
                set.accept(COMPACTOR.above(2), block("create", "mechanical_press").setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
                motor(set, COMPACTOR.above(2).south(), Direction.NORTH);
                set.accept(VITRIFIED, Registration.VITRIFIED_WASTE_BLOCK.get().defaultBlockState());
                set.accept(SCRAP, Registration.CLADDING_SCRAP_BLOCK.get().defaultBlockState());
                set.accept(DEPLETED, Registration.DEPLETED_URANIUM_BLOCK.get().defaultBlockState());
                set.accept(WASTE_ENGINE, cna("stirling_engine").setValue(BlockStateProperties.AXIS, Direction.Axis.X));
                set.accept(CASK, Registration.WASTE_CASK.get().defaultBlockState());
            }
            case "calandria" -> {
                for (int x = CANDU_X0; x <= CANDU_X1; x++)
                    for (int z = 3; z <= 5; z++) {
                        set.accept(new BlockPos(x, 1, z), Registration.CALANDRIA_TANK.get().defaultBlockState());
                        set.accept(new BlockPos(x, 3, z), Registration.CALANDRIA_TANK.get().defaultBlockState());
                        set.accept(new BlockPos(x, 2, z), z == 4 ? Registration.BORON_CARBIDE_CONTROL_ROD.get().defaultBlockState() : rod(Direction.Axis.X));
                    }
                for (int z = 3; z <= 5; z++) {
                    set.accept(new BlockPos(1, 1, z), block("create", "andesite_casing"));
                    set.accept(new BlockPos(6, 1, z), block("create", "andesite_casing"));
                }
                for (BlockPos p : CANDU_PUSH) set.accept(p, cna("reactor_fuel_acceptor").setValue(BlockStateProperties.FACING, Direction.WEST));
                for (BlockPos p : CANDU_CATCH) set.accept(p, cna("reactor_fuel_acceptor").setValue(BlockStateProperties.FACING, Direction.EAST));
                set.accept(CANDU_CONTROLLER, controller(Direction.WEST));
                set.accept(CANDU_COOLANT, Registration.COOLANT_PORT.get().defaultBlockState());
                pipes(set, CANDU_COOLANT.above(), CANDU_COOLANT.above(2), CANDU_COOLANT.east(), CANDU_COOLANT.east(2));
            }
            case "pwr" -> {
                for (int x = 2; x <= 6; x++) for (int y = 1; y <= 5; y++) for (int z = 2; z <= 6; z++)
                    if (x == 2 || x == 6 || y == 1 || y == 5 || z == 2 || z == 6)
                        set.accept(new BlockPos(x, y, z), Registration.PRESSURE_VESSEL.get().defaultBlockState());
                for (int y = 2; y <= 4; y++) {
                    for (BlockPos p : PWR_REFUEL) set.accept(p.atY(y), rod(Direction.Axis.Y));
                    set.accept(new BlockPos(4, y, 4), Registration.BORON_CARBIDE_CONTROL_ROD.get().defaultBlockState());
                }
                for (BlockPos p : PWR_REFUEL) set.accept(p, cna("reactor_fuel_acceptor").setValue(BlockStateProperties.FACING, Direction.UP));
                set.accept(PWR_HOPPER, Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, Direction.DOWN));
                set.accept(PWR_CONTROLLER, controller(Direction.WEST));
                set.accept(PWR_COOLANT, Registration.COOLANT_PORT.get().defaultBlockState());
                pipes(set, PWR_COOLANT.north(), PWR_COOLANT.north(2));
                set.accept(PWR_PRESSURISER.below(), block("create", "blaze_burner").setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.KINDLED));
                set.accept(PWR_PRESSURISER, Registration.PRESSURISER.get().defaultBlockState());
                set.accept(PWR_VALVE, valve(Direction.UP));
            }
            case "steam_generator" -> {
                for (int y = 1; y <= 3; y++) for (int z = 3; z <= 4; z++) set.accept(new BlockPos(8, y, z), Registration.PRESSURE_VESSEL.get().defaultBlockState());
                for (int y : new int[] {1, 3}) set.accept(new BlockPos(8, y, 5), Registration.PRESSURE_VESSEL.get().defaultBlockState());
                set.accept(SG_PORT, Registration.COOLANT_PORT.get().defaultBlockState());
                set.accept(SG, Registration.STEAM_GENERATOR.get().defaultBlockState());
                set.accept(SG_EXCHANGER, Registration.HEAT_EXCHANGER.get().defaultBlockState());
                pipes(set, SG_HOT);
                pipes(set, SG_RETURN);
                pipes(set, SG_STEAM);
                pipes(set, SG_FEED);
                set.accept(SG_HOT[1], pumpTo(Direction.WEST));
                set.accept(SG_RETURN_PUMP, pumpTo(Direction.EAST));
                set.accept(SG_STEAM_PUMP, pumpTo(Direction.WEST));
                set.accept(SG_FEED_PUMP, pumpTo(Direction.EAST));
                set.accept(SG_VALVE, valve(Direction.NORTH));
                set.accept(new BlockPos(1, 2, 4), cna("heat_pipe"));
                set.accept(new BlockPos(0, 2, 4), cna("heat_pipe"));
            }
            case "siren" -> {
                set.accept(SIREN_WALL, Blocks.POLISHED_ANDESITE.defaultBlockState());
                set.accept(SIREN, Registration.SIREN.get().defaultBlockState().setValue(com.cnaadditions.siren.SirenBlock.FACING, Direction.WEST));
                set.accept(SIREN_LEVER, Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE,
                        net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
                set.accept(SIREN_GENERATOR, Registration.STEAM_GENERATOR.get().defaultBlockState());
                set.accept(SIREN_VALVE, valve(Direction.NORTH));
                set.accept(SIREN_COMPARATOR, Blocks.COMPARATOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
            }
            case "pebble_bed" -> {
                for (BlockPos g : PEBBLE_GRAPHITE) {
                    set.accept(g.atY(1), block("create", "andesite_casing"));
                    for (int y = 2; y <= 5; y++) set.accept(g.atY(y), Registration.GRAPHITE_BLOCK.get().defaultBlockState());
                }
                set.accept(new BlockPos(4, 1, 4), block("create", "andesite_casing"));
                set.accept(new BlockPos(4, 2, 4), Registration.GRAPHITE_BLOCK.get().defaultBlockState());
                for (int y = 3; y <= 5; y++) {
                    for (BlockPos h : PEBBLE_HOPPERS) set.accept(h.atY(y), rod(Direction.Axis.Y));
                    set.accept(new BlockPos(4, y, 4), Registration.BORON_CARBIDE_CONTROL_ROD.get().defaultBlockState());
                }
                for (BlockPos h : PEBBLE_HOPPERS) set.accept(h, Registration.PEBBLE_HOPPER.get().defaultBlockState());
                for (BlockPos o : PEBBLE_OUTLETS) {
                    set.accept(o, Registration.PEBBLE_OUTLET.get().defaultBlockState());
                    set.accept(o.below(), block("create", "chute"));
                }
                set.accept(PEBBLE_COOLANT, Registration.COOLANT_PORT.get().defaultBlockState());
                pipes(set, PEBBLE_COOLANT.north(), PEBBLE_COOLANT.north(2));
                set.accept(PEBBLE_CONTROLLER, controller(Direction.WEST));
            }
            case "pebble_making" -> {
                mixing(set, COATER, true, true);
                set.accept(COATER.below(), block("create", "blaze_burner").setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.SEETHING));
                pipes(set, COATER.north(), COATER.north(2));
                set.accept(PEBBLE_PRESS, block("create", "basin"));
                set.accept(PEBBLE_PRESS.above(2), block("create", "mechanical_press").setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
                motor(set, PEBBLE_PRESS.above(2).south(), Direction.NORTH);
                set.accept(PEBBLE_FAN_DEPOT, block("create", "depot"));
                BlockPos lava = PEBBLE_FAN_DEPOT.south();
                set.accept(lava.west(), Blocks.GLASS.defaultBlockState());
                set.accept(lava.east(), Blocks.GLASS.defaultBlockState());
                set.accept(lava.south(), block("create", "encased_fan").setValue(BlockStateProperties.FACING, Direction.NORTH));
                motor(set, lava.south(2), Direction.NORTH);
                set.accept(lava, Blocks.LAVA.defaultBlockState());
            }
            case "msr" -> moltenSalt(set);
            case "calutron" -> {
                set.accept(CALUTRON.below(), block("create", "creative_motor").setValue(BlockStateProperties.FACING, Direction.UP));
                set.accept(CALUTRON, Registration.CALUTRON.get().defaultBlockState());
                set.accept(CALUTRON.north(), block("create", "andesite_funnel").setValue(BlockStateProperties.FACING, Direction.NORTH));
            }
            case "salt_making" -> {
                for (BlockPos basin : new BlockPos[] {DISSOLVE, FLUORIDES, BLEND}) {
                    mixing(set, basin, true, false);
                    pipes(set, basin.north(), basin.north(2));
                }
                for (BlockPos basin : new BlockPos[] {DISSOLVE, BLEND})
                    set.accept(basin.below(), block("create", "blaze_burner").setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.SEETHING));
            }
            default -> throw new IllegalArgumentException(scene);
        }
    }

    private static void moltenSalt(BiConsumer<BlockPos, BlockState> out) {
        // Collected first: each pipe's shape depends on the blocks round it.
        Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        moltenSaltPlant(blocks::put);
        blocks.forEach((pos, state) -> out.accept(pos, state.getBlock() instanceof SaltPipeBlock
                ? SaltPipeBlock.connect(state, d -> blocks.getOrDefault(pos.relative(d), Blocks.AIR.defaultBlockState())) : state));
    }

    private static void moltenSaltPlant(BiConsumer<BlockPos, BlockState> set) {
        for (BlockPos p : BlockPos.betweenClosed(MSR_MIN, MSR_MAX)) {
            boolean shell = p.getX() == MSR_MIN.getX() || p.getX() == MSR_MAX.getX() || p.getY() == MSR_MIN.getY() || p.getY() == MSR_MAX.getY()
                    || p.getZ() == MSR_MIN.getZ() || p.getZ() == MSR_MAX.getZ();
            set.accept(p.immutable(), (shell ? Registration.CORE_VESSEL_WALL.get() : Registration.SEALED_GRAPHITE_BLOCK.get()).defaultBlockState());
        }
        set.accept(MSR_BOTTOM_PORT, Registration.SALT_PORT.get().defaultBlockState());
        set.accept(MSR_TOP_PORT, Registration.SALT_PORT.get().defaultBlockState());
        for (BlockPos t : MSR_THIMBLES) {
            set.accept(t, Registration.ROD_THIMBLE.get().defaultBlockState());
            set.accept(t.above(), Registration.BORON_CARBIDE_CONTROL_ROD.get().defaultBlockState());
        }
        set.accept(MSR_CONTROLLER, controller(Direction.NORTH));
        BlockState pipe = Registration.SALT_PIPE.get().defaultBlockState();
        for (int y = 12; y <= 13; y++) set.accept(new BlockPos(6, y, 5), pipe);
        for (int x = 1; x <= 5; x++) set.accept(new BlockPos(x, 13, 5), pipe);
        for (int y = 4; y <= 12; y++) set.accept(new BlockPos(1, y, 5), pipe);
        for (int x = 2; x <= 6; x++) set.accept(new BlockPos(x, 4, 5), pipe);
        set.accept(MSR_PUMP, Registration.SALT_PUMP.get().defaultBlockState().setValue(BlockStateProperties.FACING, Direction.WEST));
        cog(set, MSR_PUMP.south(), Direction.Axis.X);
        motor(set, MSR_PUMP.south().east(), Direction.WEST);
        set.accept(MSR_FEED, Registration.FEED_PORT.get().defaultBlockState());
        set.accept(MSR_HOPPER, Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, Direction.SOUTH));
        set.accept(MSR_SPARGER, Registration.SPARGER.get().defaultBlockState());
        set.accept(MSR_OFF_GAS, Registration.OFF_GAS_TANK.get().defaultBlockState());
        set.accept(MSR_EXCHANGER, Registration.PRIMARY_EXCHANGER.get().defaultBlockState());
        pipes(set, MSR_EXCHANGER.north(), MSR_EXCHANGER.north(2));
        set.accept(MSR_PLUG, Registration.FREEZE_PLUG.get().defaultBlockState());
        set.accept(MSR_FAN, block("create", "encased_fan").setValue(BlockStateProperties.FACING, Direction.SOUTH));
        motor(set, MSR_FAN.north(), Direction.SOUTH);
        set.accept(MSR_PROCESSOR, Registration.SALT_PROCESSOR.get().defaultBlockState());
        set.accept(MSR_TRITIUM, Registration.TRITIUM_REMOVAL_UNIT.get().defaultBlockState());
        for (BlockPos unit : new BlockPos[] {MSR_PROCESSOR, MSR_TRITIUM}) motor(set, unit.below(), Direction.UP);
        for (BlockPos t : MSR_DECAY_TANKS) set.accept(t, Registration.DECAY_TANK.get().defaultBlockState());
        for (BlockPos t : MSR_DRAINS) {
            set.accept(t, Registration.DRAIN_TANK.get().defaultBlockState());
            set.accept(t.below(), block("create", "andesite_casing"));
        }
        for (BlockPos heater : new BlockPos[] {MSR_DRAIN_HEATER, MSR_LOOP_HEATER}) {
            set.accept(heater, Registration.SALT_HEATER.get().defaultBlockState());
            set.accept(heater.below(), block("create", "blaze_burner").setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.SEETHING));
        }
    }

    private static BlockState valve(Direction outlet) {
        return Registration.RELIEF_VALVE.get().defaultBlockState().setValue(com.cnaadditions.pressure.ReliefValveBlock.FACING, outlet);
    }

    private static BlockState pumpTo(Direction direction) {
        return block("create", "mechanical_pump").setValue(BlockStateProperties.FACING, direction);
    }

    /** A checker of fuel rods and graphite; in the row at z 4, control rods take the graphite's place. */
    private static void graphite(BiConsumer<BlockPos, BlockState> set, int x0, int x1, int z0, int z1) {
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++)
                set.accept(new BlockPos(x, 1, z), (x + z) % 2 == 0 ? rod(Direction.Axis.Y)
                        : z == 4 ? Registration.BORON_CARBIDE_CONTROL_ROD.get().defaultBlockState() : Registration.GRAPHITE_BLOCK.get().defaultBlockState());
    }

    /**
     * A basin with a mixer over it, on a lit blaze burner when heated, with casings filling any gap below. The mixer's
     * motor and cogwheel stand behind it. When it pours, the basin's spout points west.
     */
    private static void mixing(BiConsumer<BlockPos, BlockState> set, BlockPos basin, boolean heated, boolean pours) {
        for (int y = 1; y < basin.getY(); y++)
            set.accept(basin.atY(y), heated && y == basin.getY() - 1
                    ? block("create", "blaze_burner").setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.KINDLED) : block("create", "andesite_casing"));
        set.accept(basin, block("create", "basin").setValue(BasinBlock.FACING, pours ? Direction.WEST : Direction.DOWN));
        set.accept(basin.above(2), block("create", "mechanical_mixer"));
        cog(set, basin.above(2).south(), Direction.Axis.Y);
        motor(set, basin.above().south(), Direction.UP);
    }

    /** A pump sending fluid west, turned by a cogwheel and motor behind it. */
    private static void pump(BiConsumer<BlockPos, BlockState> set, BlockPos pos) {
        set.accept(pos, block("create", "mechanical_pump").setValue(BlockStateProperties.FACING, Direction.WEST));
        cog(set, pos.south(), Direction.Axis.X);
        motor(set, pos.south().east(), Direction.WEST);
    }

    private static void cog(BiConsumer<BlockPos, BlockState> set, BlockPos pos, Direction.Axis axis) {
        set.accept(pos, block("create", "cogwheel").setValue(BlockStateProperties.AXIS, axis));
    }

    private static void motor(BiConsumer<BlockPos, BlockState> set, BlockPos pos, Direction facing) {
        set.accept(pos, block("create", "creative_motor").setValue(BlockStateProperties.FACING, facing));
    }

    private static void pipes(BiConsumer<BlockPos, BlockState> set, BlockPos... line) {
        for (BlockPos p : line) set.accept(p, block("create", "fluid_pipe"));
    }

    private static BlockState rod(Direction.Axis axis) {
        return cna("reactor_rod").setValue(BlockStateProperties.AXIS, axis);
    }

    private static BlockState controller(Direction facing) {
        return Registration.REACTOR_CONTROLLER.get().defaultBlockState().setValue(ReactorControllerBlock.FACING, facing);
    }

    private static BlockState cna(String id) {
        return block("create_new_age", id);
    }

    private static BlockState block(String namespace, String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(namespace, id)).defaultBlockState();
    }
}
