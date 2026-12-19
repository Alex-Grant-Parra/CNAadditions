package com.cnaadditions.reactor.control;

import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BehaviourType;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueBoxTransform;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import net.createmod.catnip.math.VecHelper;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The Reactor Controller's second setting, under the target power and only there for PWR-style cores: how much of the fuel
 * each refuelling outage replaces, in percent. It has its own behaviour type, saved value and network id, so it does not
 * clash with the target power.
 */
public class OutageShareBehaviour extends ScrollValueBehaviour {
    public static final BehaviourType<OutageShareBehaviour> TYPE = new BehaviourType<>("cnaadditions_outage_share");
    public static final int DEFAULT = 33;

    public OutageShareBehaviour(SmartBlockEntity be) {
        super(Component.translatable("cnaadditions.controller.outage_share"), be, new Slot());
        between(10, 100);
        withFormatter(v -> v + "%");
        value = DEFAULT;
    }

    @Override
    public BehaviourType<?> getType() {
        return TYPE;
    }

    @Override
    public int netId() {
        return 1;
    }

    @Override
    public String getClipboardKey() {
        return "cnaadditions:outage_share";
    }

    @Override
    public void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        tag.putInt("OutageShare", value);
    }

    @Override
    public void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        value = tag.contains("OutageShare") ? Math.clamp(tag.getInt("OutageShare"), 10, 100) : DEFAULT;
    }

    /** Low on the front panel, below the target power. */
    private static final class Slot extends ValueBoxTransform.Sided {
        Slot() {
            scale = 0.35f;
        }

        @Override
        protected Vec3 getSouthLocation() {
            return VecHelper.voxelSpace(8, 2.5, 15.5);
        }

        @Override
        protected boolean isSideActive(BlockState state, Direction side) {
            return state.hasProperty(ReactorControllerBlock.FACING) && side == state.getValue(ReactorControllerBlock.FACING);
        }
    }
}
