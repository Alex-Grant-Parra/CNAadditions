package com.cnaadditions.reactor.physics;

public enum RodType {
    /** Cheap, slow, and the graphite displacer adds reactivity at the start of insertion (positive scram). */
    GRAPHITE_TIPPED,
    /** Any insertion lowers reactivity, and it drops fast. */
    BORON_CARBIDE
}
