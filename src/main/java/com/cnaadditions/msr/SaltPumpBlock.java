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
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** A pump for molten fuel salt, part of a molten salt loop, driven by a vertical shaft. See {@link SaltPumpBlockEntity}. */
public class SaltPumpBlock extends KineticBlock implements IBE<SaltPumpBlockEntity>, SaltPart {
    public SaltPumpBlock(Properties properties) {
        super(properties);
    }

    @Override
    public Kind saltKind() {
        return Kind.SALT_PUMP;
    }

    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return Direction.Axis.Y;
    }

    @Override
    public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
        return face.getAxis() == Direction.Axis.Y;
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
