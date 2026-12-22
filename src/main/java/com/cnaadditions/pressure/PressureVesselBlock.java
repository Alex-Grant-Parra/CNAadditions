package com.cnaadditions.pressure;

import com.cnaadditions.reactor.control.ReactorPartBlock;

/** The thick steel wall of a PWR-style reactor: built as a closed shell around the fuel channels ({@link PressureVessel}). */
public class PressureVesselBlock extends ReactorPartBlock {
    public PressureVesselBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(WATERLOGGED, false));
    }
}
