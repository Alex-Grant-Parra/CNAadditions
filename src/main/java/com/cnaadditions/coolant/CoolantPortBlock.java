package com.cnaadditions.coolant;

import com.cnaadditions.Registration;
import com.cnaadditions.reactor.control.ReactorPartBlock;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** A reactor's coolant connection: cold coolant in, hot coolant out. Part of the reactor structure. */
public class CoolantPortBlock extends ReactorPartBlock implements IBE<CoolantPortBlockEntity> {
    public CoolantPortBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(WATERLOGGED, false));
    }

    @Override
    public Class<CoolantPortBlockEntity> getBlockEntityClass() {
        return CoolantPortBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends CoolantPortBlockEntity> getBlockEntityType() {
        return Registration.COOLANT_PORT_BE.get();
    }
}
