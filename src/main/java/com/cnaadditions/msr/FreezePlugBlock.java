package com.cnaadditions.msr;

import com.cnaadditions.reactor.control.ReactorPartBlock;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * The lowest point of a molten salt loop, over its Drain Tanks: a short pipe of salt kept frozen by an Encased Fan
 * blowing on it. While it is frozen it holds the salt up in the loop; without the fan it melts in about half a minute
 * and the salt falls into the tanks. The controller sets MELTED, and DRAIN when it wants the salt drained (the salt has
 * stayed too hot): DRAIN gives a redstone signal, for a clutch that stops the fan.
 */
public class FreezePlugBlock extends ReactorPartBlock implements SaltPart {
    public static final BooleanProperty MELTED = BooleanProperty.create("melted");
    public static final BooleanProperty DRAIN = BooleanProperty.create("drain");

    public FreezePlugBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(WATERLOGGED, false).setValue(MELTED, true).setValue(DRAIN, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(MELTED, DRAIN);
    }

    @Override
    public Kind saltKind() {
        return Kind.FREEZE_PLUG;
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return state.getValue(DRAIN) ? 15 : 0;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("cnaadditions.tooltip.freeze_plug").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("cnaadditions.tooltip.freeze_plug.1").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("cnaadditions.tooltip.freeze_plug.2").withStyle(ChatFormatting.DARK_GRAY));
    }
}
