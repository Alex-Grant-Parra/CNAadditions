package com.cnaadditions.mixin;

import com.cnaadditions.PatchedWaterloggable;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkBlock;
import org.antarcticgardens.cna.content.heat.pipe.HeatPipeBlock;
import org.antarcticgardens.cna.content.heat.pump.HeatPumpBlock;
import org.antarcticgardens.cna.content.nuclear.reactor.ReactorBlock;
import org.antarcticgardens.cna.content.nuclear.reactor.fuelacceptor.ReactorFuelAcceptorBlock;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlock;
import org.antarcticgardens.cna.content.nuclear.reactor.vent.ReactorHeatVentBlock;
import org.spongepowered.asm.mixin.Mixin;

/**
 * The list of blocks made waterloggable. To patch another block, add its class here; nothing else changes.
 * Each entry patches that exact class only: ReactorBlock is the reactor casing, and its subclasses
 * (e.g. reactor glass) are only patched when listed themselves.
 * This only tags the classes; the other mixins act on blocks carrying the tag.
 */
@Mixin({
        HeatPipeBlock.class,
        HeatPumpBlock.class,
        ReactorBlock.class,
        ReactorRodBlock.class,
        ReactorFuelAcceptorBlock.class,
        ReactorHeatVentBlock.class,
        DisplayLinkBlock.class, // Create's Display Link
})
public abstract class PatchedBlocksMixin implements PatchedWaterloggable {
}
