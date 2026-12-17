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

    /**
     * The heat the controller added to this rod this tick. Sent to clients (when it changes noticeably) so they can
     * simulate the rod's heat between updates the way CNA's clients simulate plain rods; otherwise goggles, vents and
     * heat pipes on the client would see a cold reactor.
     */
    void cnaadditions$setHeatRate(float rate);

    /** This channel's share of rated output (fission power plus decay heat, 1 = a CNA rod's heat): what it radiates. */
    void cnaadditions$setOutput(float output);
}
