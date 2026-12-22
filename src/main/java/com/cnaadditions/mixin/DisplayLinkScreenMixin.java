package com.cnaadditions.mixin;

import com.cnaadditions.reactor.ReactorDisplayOptions;
import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkBlockEntity;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkScreen;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Drops the reactor display sources a reactor has no use for from the Display Link screen. */
@Mixin(value = DisplayLinkScreen.class, remap = false)
public abstract class DisplayLinkScreenMixin {
    @Shadow
    private DisplayLinkBlockEntity blockEntity;

    @Redirect(method = "initGathererOptions", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/api/behaviour/display/DisplaySource;getAll(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;)Ljava/util/List;"))
    private List<DisplaySource> cnaadditions$forThisReactor(LevelAccessor level, BlockPos pos) {
        return ReactorDisplayOptions.sources(blockEntity.getLevel(), pos, DisplaySource.getAll(level, pos), blockEntity.activeSource);
    }
}
