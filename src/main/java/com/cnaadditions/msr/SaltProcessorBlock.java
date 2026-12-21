package com.cnaadditions.msr;

import com.cnaadditions.Registration;
import com.simibubi.create.content.kinetics.base.KineticBlock;
import com.simibubi.create.foundation.block.IBE;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** The Salt Processing Unit of a molten salt breeder, turned by a shaft from below. See {@link SaltProcessorBlockEntity}. */
public class SaltProcessorBlock extends KineticBlock implements IBE<SaltProcessorBlockEntity>, SaltPart {
    public SaltProcessorBlock(Properties properties) {
        super(properties);
    }

    @Override
    public Kind saltKind() {
        return Kind.PROCESSOR;
    }

    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return Direction.Axis.Y;
    }

    /** The top face is taken by the uranium hexafluoride outlet. */
    @Override
    public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
        return face == Direction.DOWN;
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    /** How full its U-233 Oxide slot is. */
    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof SaltProcessorBlockEntity be ? be.comparator() : 0;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        for (int i = 0; i < 4; i++)
            tooltip.add(Component.translatable("cnaadditions.tooltip.salt_processor" + (i == 0 ? "" : "." + i))
                    .withStyle(i == 0 ? ChatFormatting.GRAY : ChatFormatting.DARK_GRAY));
    }

    @Override
    public Class<SaltProcessorBlockEntity> getBlockEntityClass() {
        return SaltProcessorBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends SaltProcessorBlockEntity> getBlockEntityType() {
        return Registration.SALT_PROCESSOR_BE.get();
    }
}
