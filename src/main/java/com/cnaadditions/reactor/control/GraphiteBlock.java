package com.cnaadditions.reactor.control;


/**
 * Nuclear graphite, the moderator of RBMK- and Magnox-style cores. Part of the reactor structure: a fuel channel
 * touching graphite on enough faces counts as moderated.
 */
public class GraphiteBlock extends ReactorPartBlock {
    public GraphiteBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(WATERLOGGED, false));
    }
}
