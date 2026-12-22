package com.cnaadditions.msr;

import com.cnaadditions.Registration;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Holds a Frozen Fuel Salt block's record. A block from before the record was kept has none. */
public class FrozenSaltBlockEntity extends BlockEntity {
    @Nullable
    private SaltContent content;

    public FrozenSaltBlockEntity(BlockPos pos, BlockState state) {
        super(Registration.FROZEN_SALT_BE.get(), pos, state);
    }

    @Nullable
    public SaltContent content() {
        return content;
    }

    public void setContent(SaltContent content) {
        this.content = content;
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (content != null) SaltContent.CODEC.encodeStart(NbtOps.INSTANCE, content).result().ifPresent(t -> tag.put("Content", t));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        content = tag.contains("Content") ? SaltContent.CODEC.parse(NbtOps.INSTANCE, tag.get("Content")).result().orElse(null) : null;
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        content = input.get(Registration.SALT_CONTENT.get());
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (content != null) builder.set(Registration.SALT_CONTENT.get(), content);
    }

    @SuppressWarnings("deprecation")
    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        tag.remove("Content");
    }
}
