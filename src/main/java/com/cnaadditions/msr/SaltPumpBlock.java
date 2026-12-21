package com.cnaadditions.msr;

import com.cnaadditions.Registration;
import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.content.kinetics.simpleRelays.ICogWheel;
import com.simibubi.create.foundation.block.IBE;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The High-Temperature Pump of a molten salt loop, shaped like a Create Mechanical Pump: it sits in line with the pipe
 * and is turned by a cogwheel meshing with the one round its middle. See {@link SaltPumpBlockEntity}.
 */
public class SaltPumpBlock extends DirectionalKineticBlock implements IBE<SaltPumpBlockEntity>, SaltPart, ICogWheel {
    private static final VoxelShape X = Block.box(0, 2, 2, 16, 14, 14), Y = Block.box(2, 0, 2, 14, 16, 14), Z = Block.box(2, 2, 0, 14, 14, 16);

    public SaltPumpBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.UP));
    }

    @Override
    public Kind saltKind() {
        return Kind.SALT_PUMP;
    }

    /** True when salt can pass between a pump and its neighbour on that side: only through its two ends. */
    public static boolean carries(BlockState pump, Direction side) {
        return pump.getValue(FACING).getAxis() == side.getAxis();
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos pos = context.getClickedPos();
        Direction clicked = context.getClickedFace();
        // In line with a pipe beside it, trying the axis clicked first.
        Direction facing = clicked;
        if (!pipeOn(context, pos, clicked.getAxis()))
            for (Direction d : Direction.values())
                if (pipeOn(context, pos, d.getAxis())) {
                    facing = d;
                    break;
                }
        return defaultBlockState().setValue(FACING, facing);
    }

    private static boolean pipeOn(BlockPlaceContext context, BlockPos pos, Direction.Axis axis) {
        for (Direction d : Direction.values())
            if (d.getAxis() == axis && context.getLevel().getBlockState(pos.relative(d)).getBlock() instanceof SaltPipeBlock) return true;
        return false;
    }

    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return state.getValue(FACING).getAxis();
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING).getAxis()) {
            case X -> X;
            case Y -> Y;
            case Z -> Z;
        };
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("cnaadditions.tooltip.salt_pump").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("cnaadditions.tooltip.salt_pump.1").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public Class<SaltPumpBlockEntity> getBlockEntityClass() {
        return SaltPumpBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends SaltPumpBlockEntity> getBlockEntityType() {
        return Registration.SALT_PUMP_BE.get();
    }
}
