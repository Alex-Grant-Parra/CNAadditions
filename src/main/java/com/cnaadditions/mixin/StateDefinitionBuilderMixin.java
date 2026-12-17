package com.cnaadditions.mixin;

import com.cnaadditions.PatchedWaterloggable;
import java.util.Map;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Adds the WATERLOGGED property to patched blocks, after the block's own createBlockStateDefinition ran,
 * so it works even for blocks that do not override that method.
 */
@Mixin(StateDefinition.Builder.class)
public abstract class StateDefinitionBuilderMixin<O, S extends StateHolder<O, S>> {
    @Shadow @Final private O owner;
    @Shadow @Final private Map<String, Property<?>> properties;

    @Shadow
    public abstract StateDefinition.Builder<O, S> add(Property<?>... newProperties);

    @Inject(method = "create", at = @At("HEAD"))
    private void cnaadditions$addWaterlogged(CallbackInfoReturnable<StateDefinition<O, S>> cir) {
        if (PatchedWaterloggable.isListed(owner) && !properties.containsKey(BlockStateProperties.WATERLOGGED.getName())) {
            add(BlockStateProperties.WATERLOGGED);
        }
    }
}
