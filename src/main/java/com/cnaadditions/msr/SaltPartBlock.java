package com.cnaadditions.msr;

import com.cnaadditions.reactor.control.ReactorPartBlock;

/**
 * A plain block of a molten salt plant: Core Vessel Wall, Sealed Graphite Block, Salt Port, Control Rod Thimble, Salt
 * Pipe, Sparger, Drain Tank or Salt Heater. What each does is worked out by the Reactor Controller.
 */
public class SaltPartBlock extends ReactorPartBlock implements SaltPart {
    private final Kind kind;

    public SaltPartBlock(Kind kind, Properties properties) {
        super(properties);
        this.kind = kind;
        registerDefaultState(defaultBlockState().setValue(WATERLOGGED, false));
    }

    @Override
    public Kind saltKind() {
        return kind;
    }
}
