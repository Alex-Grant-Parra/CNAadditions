package com.cnaadditions.mixin;

import com.cnaadditions.reactor.control.ControlledRod;
import java.util.List;
import net.minecraft.core.Direction;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlockEntity;
import org.antarcticgardens.cna.content.nuclear.reactor.vent.ReactorHeatVentBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * In a reactor whose coolant carries the heat (an RBMK- or Magnox-style core run by a controller), heat vents no
 * longer draw heat from the fuel rods: the coolant does. Vents keep working on every other rod.
 */
@Mixin(ReactorHeatVentBlockEntity.class)
public abstract class ReactorHeatVentBlockEntityMixin {
    @Redirect(method = "tick", remap = false, at = @At(value = "INVOKE",
            target = "Lorg/antarcticgardens/cna/content/nuclear/reactor/vent/ReactorHeatVentBlockEntity;findRods(Ljava/util/List;Lnet/minecraft/core/Direction;)V"))
    private void cnaadditions$skipCoolantCooledRods(ReactorHeatVentBlockEntity self, List<ReactorRodBlockEntity> rods, Direction direction) {
        int before = rods.size();
        self.findRods(rods, direction);
        for (int i = rods.size() - 1; i >= before; i--)
            if (((ControlledRod) rods.get(i)).cnaadditions$coolantCooled()) rods.remove(i);
    }
}
