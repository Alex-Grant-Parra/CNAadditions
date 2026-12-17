package com.cnaadditions.enrichment;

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
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * One stage of a gas centrifuge cascade. Stacked vertically they form a column with one shaft through it; see
 * {@link GasCentrifugeBlockEntity}.
 */
public class GasCentrifugeBlock extends KineticBlock implements IBE<GasCentrifugeBlockEntity> {
    private static final VoxelShape SHAPE = box(2, 0, 2, 14, 16, 14);

    public GasCentrifugeBlock(Properties properties) {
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
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        for (int i = 0; i < 4; i++)
            tooltip.add(Component.translatable("cnaadditions.tooltip.gas_centrifuge" + (i == 0 ? "" : "." + i))
                    .withStyle(i == 0 ? ChatFormatting.GRAY : ChatFormatting.DARK_GRAY));
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    /** How full the column's product tank is. */
    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof GasCentrifugeBlockEntity be ? be.comparator() : 0;
    }

    @Override
    public Class<GasCentrifugeBlockEntity> getBlockEntityClass() {
        return GasCentrifugeBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends GasCentrifugeBlockEntity> getBlockEntityType() {
        return Registration.GAS_CENTRIFUGE_BE.get();
    }
}
