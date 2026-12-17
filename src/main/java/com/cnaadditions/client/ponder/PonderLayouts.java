package com.cnaadditions.client.ponder;

import com.cnaadditions.Registration;
import com.cnaadditions.reactor.control.ReactorControllerBlock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;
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
    }

    /** Height of every schematic (plate plus room above it). */
    public static final int HEIGHT = 4;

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
            default -> throw new IllegalArgumentException(scene);
        }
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
