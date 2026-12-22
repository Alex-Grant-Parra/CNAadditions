package com.cnaadditions.reactor.control;

import com.cnaadditions.Registration;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.world.level.block.entity.BlockEntityType;

public class OverridePanelBlock extends ReactorPartBlock implements IBE<OverridePanelBlockEntity> {
    public OverridePanelBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(WATERLOGGED, false));
    }

    @Override
    public Class<OverridePanelBlockEntity> getBlockEntityClass() {
        return OverridePanelBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends OverridePanelBlockEntity> getBlockEntityType() {
        return Registration.OVERRIDE_PANEL_BE.get();
    }
}
