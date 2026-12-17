package com.cnaadditions.mixin;

import com.cnaadditions.PatchedWaterloggable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Keeps WATERLOGGED false in the default state of patched blocks. Needed because the heat pipe and pump
 * never register a default, so it would otherwise be stateDefinition.any(), where every boolean is true.
 * Old saves without the property load with this default, so existing blocks come back dry.
 */
@Mixin(Block.class)
public abstract class BlockMixin {

    @ModifyVariable(method = "registerDefaultState", at = @At("HEAD"), argsOnly = true)
    private BlockState cnaadditions$dryByDefault(BlockState state) {
        if ((Object) this instanceof PatchedWaterloggable && state.hasProperty(BlockStateProperties.WATERLOGGED)) {
            return state.setValue(BlockStateProperties.WATERLOGGED, false);
        }
        return state;
    }
}
