package com.cnaadditions.mixin;

import com.cnaadditions.fuel.FuelChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.antarcticgardens.cna.content.nuclear.reactor.ReactorBlock;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlock;
import org.spongepowered.asm.mixin.Mixin;

/** Comparator output of a fuel channel: 0 empty, 1 fresh assembly, up to 15 spent. */
@Mixin(ReactorRodBlock.class)
public abstract class ReactorRodBlockMixin extends ReactorBlock {
    private ReactorRodBlockMixin(Properties properties) {
        super(properties);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof FuelChannel ch ? ch.cnaadditions$comparator() : 0;
    }
}
