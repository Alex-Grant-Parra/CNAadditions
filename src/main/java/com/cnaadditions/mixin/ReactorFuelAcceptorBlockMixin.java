package com.cnaadditions.mixin;

import com.cnaadditions.fuel.RefuellingPortAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.antarcticgardens.cna.content.nuclear.reactor.ReactorBlock;
import org.antarcticgardens.cna.content.nuclear.reactor.fuelacceptor.ReactorFuelAcceptorBlock;
import org.spongepowered.asm.mixin.Mixin;

/** Comparator output of a refuelling port: how burnt its channels are (see RefuellingPort). */
@Mixin(ReactorFuelAcceptorBlock.class)
public abstract class ReactorFuelAcceptorBlockMixin extends ReactorBlock {
    private ReactorFuelAcceptorBlockMixin(Properties properties) {
        super(properties);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof RefuellingPortAccess port ? port.cnaadditions$port().signal : 0;
    }
}
