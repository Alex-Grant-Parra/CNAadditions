package com.cnaadditions.mixin;

import com.cnaadditions.fuel.FuelChannel;
import com.cnaadditions.fuel.PortMode;
import com.cnaadditions.fuel.PortState;
import com.cnaadditions.fuel.RefuellingPort;
import com.cnaadditions.fuel.RefuellingPortAccess;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.CenteredSideValueBoxTransform;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollOptionBehaviour;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.antarcticgardens.cna.content.nuclear.reactor.RodFindingReactorBlockEntity;
import org.antarcticgardens.cna.content.nuclear.reactor.fuelacceptor.ReactorFuelAcceptorBlock;
import org.antarcticgardens.cna.content.nuclear.reactor.fuelacceptor.ReactorFuelAcceptorBlockEntity;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Turns CNA's fuel acceptor into a refuelling port (see {@link RefuellingPort}): six slots instead of three (four in,
 * two out), a mode panel on every face, goggle information, and its tick replaced so it moves whole assemblies
 * instead of spreading fuel over the rods.
 */
@Mixin(ReactorFuelAcceptorBlockEntity.class)
public abstract class ReactorFuelAcceptorBlockEntityMixin extends RodFindingReactorBlockEntity implements RefuellingPortAccess, IHaveGoggleInformation {
    @Shadow public SimpleContainer container;
    @Unique private PortState cnaadditions$state;
    @Unique private String cnaadditions$sentStatus = "";

    private ReactorFuelAcceptorBlockEntityMixin(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public PortState cnaadditions$port() {
        if (cnaadditions$state == null) cnaadditions$state = new PortState();
        return cnaadditions$state;
    }

    @ModifyConstant(method = "<init>", constant = @Constant(intValue = 3))
    private int cnaadditions$slots(int cnaSlots) {
        return RefuellingPort.SLOTS;
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        // On every face: CNA's model sticks out past the front one and would hide it.
        ScrollOptionBehaviour<PortMode> mode = new ScrollOptionBehaviour<>(PortMode.class,
                Component.translatable("cnaadditions.port.mode"), this, new CenteredSideValueBoxTransform((state, dir) -> true));
        mode.withCallback(value -> RefuellingPort.shareMode((ReactorFuelAcceptorBlockEntity) (Object) this));
        behaviours.add(mode);
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, remap = false)
    private void cnaadditions$portTick(BlockPos pos, Level world, BlockState state, CallbackInfo ci) {
        ci.cancel();
        if (world.isClientSide) return;
        ReactorFuelAcceptorBlockEntity self = (ReactorFuelAcceptorBlockEntity) (Object) this;
        RefuellingPort.tick(self);
        if (!cnaadditions$port().status.equals(cnaadditions$sentStatus)) {
            cnaadditions$sentStatus = cnaadditions$port().status;
            sendData();
        }
    }

    @Inject(method = "write", at = @At("TAIL"), remap = false)
    private void cnaadditions$write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket, CallbackInfo ci) {
        if (clientPacket) tag.putString("cnaadditions:status", cnaadditions$port().status);
    }

    @Inject(method = "read", at = @At("TAIL"), remap = false)
    private void cnaadditions$read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket, CallbackInfo ci) {
        if (clientPacket && tag.contains("cnaadditions:status")) cnaadditions$port().status = tag.getString("cnaadditions:status");
        if (!clientPacket) cnaadditions$port().joined = true; // a saved port keeps the mode it has
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        ReactorFuelAcceptorBlockEntity self = (ReactorFuelAcceptorBlockEntity) (Object) this;
        int channels = 0, loaded = 0, spentIn = 0;
        for (List<ReactorRodBlockEntity> line : RefuellingPort.lines(self)) {
            for (ReactorRodBlockEntity rod : line) {
                FuelChannel ch = (FuelChannel) rod;
                channels++;
                if (ch.cnaadditions$hasAssembly()) {
                    loaded++;
                    if (ch.cnaadditions$remaining() <= 0) spentIn++;
                }
            }
        }
        tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.port.name")).withStyle(ChatFormatting.WHITE));
        tooltip.add(cnaadditions$line("mode", Component.translatable(RefuellingPort.mode(self).getTranslationKey())));
        tooltip.add(Component.literal("    ").append(Component.translatable(cnaadditions$port().status)).withStyle(ChatFormatting.AQUA));
        tooltip.add(cnaadditions$line("channels", Component.literal(loaded + "/" + channels + (spentIn > 0 ? " (" + spentIn + " spent)" : ""))));
        tooltip.add(cnaadditions$line("fresh", Component.literal(Integer.toString(RefuellingPort.freshCount(container)))));
        tooltip.add(cnaadditions$line("spent", Component.literal(Integer.toString(RefuellingPort.spentCount(container)))));
        return true;
    }

    @Unique
    private static Component cnaadditions$line(String key, Component value) {
        return Component.literal("    ").append(Component.translatable("cnaadditions.port." + key).withStyle(ChatFormatting.GRAY)
                .append(Component.literal(": ").withStyle(ChatFormatting.GRAY))
                .append(value.copy().withStyle(ChatFormatting.AQUA)));
    }
}
