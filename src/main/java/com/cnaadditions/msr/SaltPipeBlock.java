package com.cnaadditions.msr;

import java.util.HashMap;
import java.util.Map;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import java.util.function.Function;

/**
 * The High-Temperature Pipe of a molten salt loop, shaped like a Create fluid pipe: it joins the pipes and loop parts
 * round it, with a flange against anything that is not a pipe. A pipe with fewer than two neighbours keeps open ends.
 */
public class SaltPipeBlock extends SaltPartBlock {
    /** What a side of the pipe has: nothing, an arm running on into the next pipe, or an arm ending in a flange. */
    public enum End implements StringRepresentable {
        NONE, PIPE, RIM;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** A straight run along an axis, or a joint (bend or branch). */
    public enum Run implements StringRepresentable {
        JOINT, X, Y, Z;

        static Run of(Direction.Axis axis) {
            return axis == Direction.Axis.X ? X : axis == Direction.Axis.Y ? Y : Z;
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final EnumProperty<Run> RUN = EnumProperty.create("run", Run.class);
    private static final Map<Direction, EnumProperty<End>> ENDS = new java.util.EnumMap<>(Direction.class);
    static {
        for (Direction d : Direction.values()) ENDS.put(d, EnumProperty.create(d.getName(), End.class));
    }

    private final Map<BlockState, VoxelShape> shapes = new HashMap<>();

    public SaltPipeBlock(Properties properties) {
        super(Kind.SALT_PIPE, 2, properties);
        BlockState state = defaultBlockState().setValue(RUN, Run.Y);
        for (Direction d : Direction.values()) state = state.setValue(ENDS.get(d), d.getAxis() == Direction.Axis.Y ? End.RIM : End.NONE);
        registerDefaultState(state);
    }

    public static EnumProperty<End> end(Direction side) {
        return ENDS.get(side);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(RUN);
        for (Direction d : Direction.values()) builder.add(ENDS.get(d));
    }

    /** True when a pipe joins the block on that side of it. */
    private static boolean joins(BlockState neighbour, Direction side) {
        if (neighbour.getBlock() instanceof SaltPumpBlock) return SaltPumpBlock.carries(neighbour, side);
        return neighbour.getBlock() instanceof SaltPart part && (part.saltKind().loop() || part.saltKind() == Kind.SALT_PORT);
    }

    /** The state a pipe with these neighbours has. */
    public static BlockState connect(BlockState state, Function<Direction, BlockState> neighbours) {
        Map<Direction, End> ends = new java.util.EnumMap<>(Direction.class);
        for (Direction d : Direction.values()) {
            BlockState n = neighbours.apply(d);
            if (joins(n, d)) ends.put(d, n.getBlock() instanceof SaltPipeBlock ? End.PIPE : End.RIM);
        }
        if (ends.isEmpty()) {
            // On its own: keep the way it was laid.
            Direction.Axis axis = switch (state.getValue(RUN)) {
                case X -> Direction.Axis.X;
                case Z -> Direction.Axis.Z;
                default -> Direction.Axis.Y;
            };
            for (Direction d : Direction.values()) if (d.getAxis() == axis) ends.put(d, End.RIM);
        } else if (ends.size() == 1) {
            ends.put(ends.keySet().iterator().next().getOpposite(), End.RIM);
        }
        for (Direction d : Direction.values()) state = state.setValue(ENDS.get(d), ends.getOrDefault(d, End.NONE));
        Direction first = ends.keySet().iterator().next();
        boolean straight = ends.size() == 2 && ends.containsKey(first.getOpposite());
        return state.setValue(RUN, straight ? Run.of(first.getAxis()) : Run.JOINT);
    }

    private static BlockState connect(BlockState state, BlockGetter level, BlockPos pos) {
        return connect(state, d -> level.getBlockState(pos.relative(d)));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = super.getStateForPlacement(context).setValue(RUN, Run.of(context.getClickedFace().getAxis()));
        return connect(state, context.getLevel(), context.getClickedPos());
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        // Pipes put down by a command or a machine find their neighbours too.
        if (old.is(this)) return;
        BlockState joined = connect(state, level, pos);
        if (joined != state) level.setBlock(pos, joined, Block.UPDATE_CLIENTS);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        return connect(super.updateShape(state, direction, neighbour, level, pos, neighbourPos), level, pos);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        BlockState turned = state;
        for (Direction d : Direction.values()) turned = turned.setValue(ENDS.get(rotation.rotate(d)), state.getValue(ENDS.get(d)));
        Run run = state.getValue(RUN);
        if (rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90)
            turned = turned.setValue(RUN, run == Run.X ? Run.Z : run == Run.Z ? Run.X : run);
        return turned;
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        BlockState turned = state;
        for (Direction d : Direction.values()) turned = turned.setValue(ENDS.get(mirror.mirror(d)), state.getValue(ENDS.get(d)));
        return turned;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.computeIfAbsent(state, s -> {
            VoxelShape shape = Block.box(4, 4, 4, 12, 12, 12);
            for (Direction d : Direction.values()) {
                if (s.getValue(ENDS.get(d)) == End.NONE) continue;
                double[] lo = {4, 4, 4}, hi = {12, 12, 12};
                int axis = d.getAxis().ordinal();
                if (d.getAxisDirection() == Direction.AxisDirection.POSITIVE) hi[axis] = 16;
                else lo[axis] = 0;
                shape = Shapes.or(shape, Block.box(lo[0], lo[1], lo[2], hi[0], hi[1], hi[2]));
            }
            return shape;
        });
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }
}
