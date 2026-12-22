package com.cnaadditions.coolant;

import com.cnaadditions.Registration;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Hot coolant in, cold coolant out, heat to CNA heat pipes. Not part of the reactor: it stands anywhere on the loop. */
public class HeatExchangerBlock extends Block implements IBE<HeatExchangerBlockEntity>, IWrenchable {
    public HeatExchangerBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    /** One level per 500 heat a second being produced from hot coolant (a seething CNA Heater's worth), up to 15. */
    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof HeatExchangerBlockEntity be ? be.signal() : 0;
    }

    @Override
    public Class<HeatExchangerBlockEntity> getBlockEntityClass() {
        return HeatExchangerBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends HeatExchangerBlockEntity> getBlockEntityType() {
        return Registration.HEAT_EXCHANGER_BE.get();
    }
}
