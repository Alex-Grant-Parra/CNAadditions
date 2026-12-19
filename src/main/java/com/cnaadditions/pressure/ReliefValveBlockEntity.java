package com.cnaadditions.pressure;

import com.cnaadditions.CnaConfig;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** A Relief Valve: blows while the controller or Steam Generator it guards calls {@link #vent} each tick. */
public class ReliefValveBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    private int venting;

    public ReliefValveBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {}

    public Direction outlet() {
        return getBlockState().getValue(ReliefValveBlock.FACING);
    }

    /** The block this valve is mounted on. */
    public BlockPos guarded() {
        return worldPosition.relative(outlet().getOpposite());
    }

    /** True when a solid block in front of the outlet keeps the valve from opening. */
    public boolean blocked() {
        return level != null && SteamJet.blocked(level, worldPosition.relative(outlet()));
    }

    /** Blows steam this tick. */
    public void vent() {
        venting = 3;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level instanceof ServerLevel server)) return;
        boolean open = venting > 0;
        if (open) {
            venting--;
            SteamJet.blow(server, worldPosition, outlet(), SteamJet.PLUME, CnaConfig.params().steamDamage);
        }
        BlockState state = getBlockState();
        if (state.getValue(ReliefValveBlock.OPEN) != open) {
            level.setBlock(worldPosition, state.setValue(ReliefValveBlock.OPEN, open), 3);
            level.updateNeighbourForOutputSignal(worldPosition, state.getBlock());
        }
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(Component.translatable("block.cnaadditions.relief_valve")).withStyle(ChatFormatting.WHITE));
        boolean open = getBlockState().getValue(ReliefValveBlock.OPEN), blocked = blocked();
        String key = blocked ? "blocked" : open ? "open" : "closed";
        tooltip.add(Component.literal("    ").append(Component.translatable("cnaadditions.goggles.relief_valve." + key))
                .withStyle(blocked || open ? ChatFormatting.RED : ChatFormatting.GREEN));
        boolean generator = level != null && level.getBlockEntity(guarded()) instanceof SteamGeneratorBlockEntity;
        var p = CnaConfig.params();
        tooltip.add(Component.literal("    ").append(Component.translatable(generator ? "cnaadditions.goggles.relief_valve.generator"
                : "cnaadditions.goggles.relief_valve.vessel", PressuriserBlockEntity.bar(generator ? p.steamReliefOpen : p.reliefOpen)))
                .withStyle(ChatFormatting.GRAY));
        return true;
    }
}
