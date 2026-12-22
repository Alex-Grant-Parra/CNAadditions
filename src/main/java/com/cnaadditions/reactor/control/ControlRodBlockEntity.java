package com.cnaadditions.reactor.control;

import com.cnaadditions.reactor.physics.RodType;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Holds a control rod's insertion. Only the Reactor Controller moves it. */
public class ControlRodBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    public enum Drive { IDLE, AUTOMATIC, MANUAL, SCRAM }

    /** New rods arrive fully inserted, so adding one never adds reactivity. */
    private double insertion = 1;
    private Drive drive = Drive.IDLE;
    private double syncedInsertion = -1;
    /** Client only: the insertion drawn, easing toward the synced one. */
    private float shown = -1, shownBefore = -1;

    public ControlRodBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {}

    public RodType rodType() {
        return getBlockState().getBlock() instanceof ControlRodBlock b ? b.type : RodType.BORON_CARBIDE;
    }

    public double insertion() {
        return insertion;
    }

    public Drive drive() {
        return drive;
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || !level.isClientSide) return;
        if (shown < 0) shown = (float) insertion;
        shownBefore = shown;
        shown += (float) (insertion - shown) * 0.5f;
        if (Math.abs(insertion - shown) < 0.002) shown = (float) insertion;
    }

    public float shownInsertion(float partialTick) {
        return shown < 0 ? (float) insertion : shownBefore < 0 ? shown : shownBefore + (shown - shownBefore) * partialTick;
    }

    /** Called by the controller each tick; syncs to clients only when the change is visible. */
    public void update(double insertion, Drive drive) {
        boolean driveChanged = this.drive != drive;
        if (driveChanged || Math.abs(insertion - this.insertion) > 1e-9) setChanged();
        this.insertion = insertion;
        this.drive = drive;
        boolean endStop = insertion != syncedInsertion && (insertion == 0 || insertion == 1);
        if (driveChanged || endStop || Math.abs(insertion - syncedInsertion) >= 0.01) {
            syncedInsertion = insertion;
            sendData();
        }
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putDouble("Insertion", insertion);
        tag.putString("Drive", drive.name());
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        if (tag.contains("Insertion")) insertion = tag.getDouble("Insertion");
        try {
            drive = Drive.valueOf(tag.getString("Drive"));
        } catch (IllegalArgumentException e) {
            drive = Drive.IDLE;
        }
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        String type = rodType() == RodType.GRAPHITE_TIPPED ? "graphite_tipped" : "boron_carbide";
        tooltip.add(Component.literal("    ").append(Component.translatable("block.cnaadditions." + type + "_control_rod")).withStyle(ChatFormatting.WHITE));
        tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.insertion",
                String.format(Locale.ROOT, "%.0f%%", insertion * 100))).withStyle(ChatFormatting.GRAY));
        ChatFormatting colour = drive == Drive.SCRAM ? ChatFormatting.RED : drive == Drive.IDLE ? ChatFormatting.DARK_GRAY : ChatFormatting.AQUA;
        tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.drive." + drive.name().toLowerCase(Locale.ROOT)))
                .withStyle(colour));
        return true;
    }
}
