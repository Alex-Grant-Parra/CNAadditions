package com.cnaadditions.waste;

import com.cnaadditions.Registration;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * High Level Waste is the Vitrified Waste Block. It stays warm for longer than any world lasts, so a Stirling Engine
 * standing on it turns forever. The blocks themselves do nothing on their own: they do not tick, warm up or melt,
 * however many are piled together.
 */
public final class WasteHeat {
    /** Blocks under one engine that count; the eighth brings it to the engine's ordinary half speed. */
    public static final int MAX_BLOCKS = 8;
    /** The engine gives 32 SU per RPM, so 2 RPM a block is 64 SU: an eighth of the 50 heat a second its half speed uses. */
    public static final float RPM_PER_BLOCK = 2;

    private WasteHeat() {}

    /** Vitrified Waste Blocks standing in an unbroken column directly under {@code engine}. */
    public static int blocksUnder(Level level, BlockPos engine) {
        int n = 0;
        while (n < MAX_BLOCKS && level.getBlockState(engine.below(n + 1)).is(Registration.VITRIFIED_WASTE_BLOCK.get())) n++;
        return n;
    }
}
