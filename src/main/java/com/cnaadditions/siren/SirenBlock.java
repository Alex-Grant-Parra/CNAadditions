package com.cnaadditions.siren;

import com.cnaadditions.Registration;
import com.cnaadditions.client.SirenSounds;
import com.cnaadditions.reactor.control.ReactorPartBlock;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * An alarm siren, mounted on a face of another block. It wails while the block behind it has a redstone signal: that of a
 * powered solid block, or the block's own if it gives one. Signals at its other sides do nothing. The stronger the signal,
 * the farther it carries.
 */
public class SirenBlock extends ReactorPartBlock implements EntityBlock {
    /** The way the siren points, away from the block it is mounted on. */
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final IntegerProperty POWER = BlockStateProperties.POWER;

    public SirenBlock(Properties properties) {
        super(properties.noOcclusion().pushReaction(PushReaction.DESTROY).lightLevel(s -> s.getValue(POWER) > 0 ? 9 : 0));
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.UP).setValue(POWER, 0).setValue(WATERLOGGED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FACING, POWER);
    }

    /** Redstone strength of the block a siren facing this way at pos is mounted on. */
    private static int signalBehind(Level level, BlockPos pos, Direction facing) {
        Direction back = facing.getOpposite();
        return Math.clamp(level.getSignal(pos.relative(back), back), 0, 15);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getClickedFace();
        BlockState state = withWater(defaultBlockState().setValue(FACING, facing), context);
        if (!state.canSurvive(context.getLevel(), context.getClickedPos())) return null;
        return state.setValue(POWER, signalBehind(context.getLevel(), context.getClickedPos(), facing));
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        return canSupportCenter(level, pos.relative(facing.getOpposite()), facing);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        BlockState next = super.updateShape(state, direction, neighbour, level, pos, neighbourPos);
        if (direction == state.getValue(FACING).getOpposite() && !state.canSurvive(level, pos))
            return state.getValue(WATERLOGGED) ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState();
        return next;
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean movedByPiston) {
        if (!level.isClientSide) refresh(state, level, pos);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean movedByPiston) {
        if (!level.isClientSide && !old.is(this)) refresh(state, level, pos);
    }

    private static void refresh(BlockState state, Level level, BlockPos pos) {
        int power = signalBehind(level, pos, state.getValue(FACING));
        if (power != state.getValue(POWER)) level.setBlock(pos, state.setValue(POWER, power), UPDATE_CLIENTS);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case UP -> Block.box(3, 0, 3, 13, 9, 13);
            case DOWN -> Block.box(3, 7, 3, 13, 16, 13);
            case NORTH -> Block.box(3, 3, 7, 13, 13, 16);
            case SOUTH -> Block.box(3, 3, 0, 13, 13, 9);
            case WEST -> Block.box(7, 3, 3, 16, 13, 13);
            case EAST -> Block.box(0, 3, 3, 9, 13, 13);
        };
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SirenBlockEntity(Registration.SIREN_BE.get(), pos, state);
    }

    /** Only clients tick it, to play its sound. */
    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (!level.isClientSide || type != Registration.SIREN_BE.get()) return null;
        return (l, pos, s, be) -> SirenSounds.tick((SirenBlockEntity) be);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("cnaadditions.tooltip.siren").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("cnaadditions.tooltip.siren.1").withStyle(ChatFormatting.DARK_GRAY));
    }
}
