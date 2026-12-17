package com.cnaadditions.fuel;

import net.minecraft.world.item.ItemStack;

/**
 * Added to CNA's ReactorRodBlockEntity by mixin: the rod is a fuel channel holding at most one assembly. While an
 * assembly is in the channel, the rod's own {@code fuel} field is its remaining life, so CNA's tick (for rods with no
 * controller) and the controller both burn it the same way.
 */
public interface FuelChannel {
    /** The assembly in the channel, or empty. Its stored life is stale while inside: read {@link #cnaadditions$remaining}. */
    ItemStack cnaadditions$assembly();

    /** Life left in the loaded assembly, in ticks at full power; 0 when empty or spent. */
    int cnaadditions$remaining();

    /** Loads an assembly into an empty channel. */
    void cnaadditions$load(ItemStack assembly);

    /** Takes the assembly out, with its remaining life written to the stack; empty if there was none. */
    ItemStack cnaadditions$unload();

    /** Fraction of a tick of fuel burnt but not yet taken off the assembly (controller use only, not saved). */
    double cnaadditions$burnCarry();

    void cnaadditions$setBurnCarry(double carry);

    default boolean cnaadditions$hasAssembly() {
        return !cnaadditions$assembly().isEmpty();
    }

    /** Burnup of the loaded assembly, 0 to 1; 1 when the channel is empty. */
    default double cnaadditions$burnup() {
        return cnaadditions$hasAssembly() ? FuelAssemblyItem.burnup(cnaadditions$assembly(), cnaadditions$remaining()) : 1;
    }

    /** Comparator level: 0 empty, 1 fresh, rising to 15 when spent. */
    default int cnaadditions$comparator() {
        if (!cnaadditions$hasAssembly()) return 0;
        double burnup = cnaadditions$burnup();
        return 1 + (int) Math.floor(Math.clamp(burnup, 0, 1) * 14);
    }
}
