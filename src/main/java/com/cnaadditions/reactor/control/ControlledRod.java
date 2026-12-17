package com.cnaadditions.reactor.control;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;

/** Added to CNA's ReactorRodBlockEntity by mixin: which Reactor Controller, if any, owns this fuel rod. */
public interface ControlledRod {
    @Nullable
    BlockPos cnaadditions$getController();

    void cnaadditions$setController(@Nullable BlockPos controller);

    /** True when a controller runs this rod in a core whose coolant, not CNA's heat vents, carries the heat away. */
    boolean cnaadditions$coolantCooled();
}
