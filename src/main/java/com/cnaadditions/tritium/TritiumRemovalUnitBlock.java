package com.cnaadditions.tritium;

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

/**
 * Takes tritium out of a CANDU moderator: placed against Calandria Tanks and driven by a vertical shaft. See
 * {@link TritiumRemovalUnitBlockEntity}.
 */
public class TritiumRemovalUnitBlock extends KineticBlock implements IBE<TritiumRemovalUnitBlockEntity> {
    public TritiumRemovalUnitBlock(Properties properties) {
        super(properties);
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
        for (int i = 0; i < 3; i++)
            tooltip.add(Component.translatable("cnaadditions.tooltip.tritium_removal_unit" + (i == 0 ? "" : "." + i))
                    .withStyle(i == 0 ? ChatFormatting.GRAY : ChatFormatting.DARK_GRAY));
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    /** How full its tritium gas tank is. */
    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof TritiumRemovalUnitBlockEntity be ? be.comparator() : 0;
    }

    @Override
    public Class<TritiumRemovalUnitBlockEntity> getBlockEntityClass() {
        return TritiumRemovalUnitBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends TritiumRemovalUnitBlockEntity> getBlockEntityType() {
        return Registration.TRITIUM_REMOVAL_UNIT_BE.get();
    }
}
