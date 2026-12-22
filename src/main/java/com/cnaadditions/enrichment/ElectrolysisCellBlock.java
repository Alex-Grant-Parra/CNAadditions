package com.cnaadditions.enrichment;

import com.cnaadditions.Registration;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Electrolysis of hydrogen fluoride into fluorine and hydrogen; see {@link ElectrolysisCellBlockEntity}. */
public class ElectrolysisCellBlock extends Block implements IBE<ElectrolysisCellBlockEntity>, IWrenchable {
    public ElectrolysisCellBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    /** How full the fluorine tank is. */
    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof ElectrolysisCellBlockEntity be ? be.comparator() : 0;
    }

    @Override
    public Class<ElectrolysisCellBlockEntity> getBlockEntityClass() {
        return ElectrolysisCellBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends ElectrolysisCellBlockEntity> getBlockEntityType() {
        return Registration.ELECTROLYSIS_CELL_BE.get();
    }
}
