package com.cnaadditions.coolant;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.reactor.physics.ReactorType.Coolant;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import org.antarcticgardens.cna.content.heat.HeatBlockEntity;

/**
 * Closes a reactor's coolant loop. Hot coolant piped in (steam or hot CO2) gives up its heat and leaves as cold
 * coolant (water or CO2) for the pumps to return to the reactor. The heat goes into a CNA heat store that heat pipes,
 * stirling engines and heat pumps draw from, exactly as from a reactor heat vent. When nothing draws the heat away the
 * store fills, the exchanger stops, and hot coolant backs up into the reactor, which then trips on low coolant.
 */
public class HeatExchangerBlockEntity extends SmartBlockEntity implements HeatBlockEntity, IHaveGoggleInformation {
    public static final int CAPACITY = 8000;
    /** The exchanger stops taking hot coolant once its heat store passes this, well below CNA's overheat limit. */
    public static final float HEAT_LIMIT = 8000;
    /** Most hot coolant converted per tick. */
    public static final int RATE = 500;

    private final FluidTank hot = new FluidTank(CAPACITY, this::acceptsHot) {
        @Override
        protected void onContentsChanged() {
            changed();
        }
    };
    private final FluidTank cold = new FluidTank(CAPACITY) {
        @Override
        protected void onContentsChanged() {
            changed();
        }
    };
    private final IFluidHandler handler = new Handler();
    private float heat;
    private int transferIn, syncIn;
    private boolean dirty;

    public HeatExchangerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {}

    public IFluidHandler fluidHandler() {
        return handler;
    }

    private boolean acceptsHot(FluidStack stack) {
        Coolant kind = CoolantFluids.hotKind(stack);
        if (kind == Coolant.NONE) return false;
        if (!cold.isEmpty() && CoolantFluids.coldKind(cold.getFluid()) != kind) return false;
        return hot.isEmpty() || hot.getFluid().getFluid().isSame(stack.getFluid());
    }

    private void changed() {
        dirty = true;
        setChanged();
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
        exchange();
        if (++transferIn >= 10) {
            transferIn = 0;
            HeatBlockEntity.transferAround(this);
        }
        if (--syncIn <= 0 && dirty) {
            syncIn = 10;
            dirty = false;
            sendData();
        }
    }

    /** Turns hot coolant into cold coolant while the heat store has room. */
    private void exchange() {
        Coolant kind = CoolantFluids.hotKind(hot.getFluid());
        if (kind == Coolant.NONE) return;
        Fluid out = CoolantFluids.cold(kind);
        if (out == null || (!cold.isEmpty() && !cold.getFluid().is(out))) return;
        double perMb = kind.heatPerMb(CnaConfig.params());
        int n = Math.min(Math.min(hot.getFluidAmount(), cold.getSpace()), RATE);
        n = Math.min(n, (int) Math.floor((HEAT_LIMIT - heat) / perMb));
        if (n <= 0) return;
        hot.drain(n, IFluidHandler.FluidAction.EXECUTE);
        cold.fill(new FluidStack(out, n), IFluidHandler.FluidAction.EXECUTE);
        heat += (float) (n * perMb);
        changed();
    }

    @Override
    public float getHeat() {
        return heat;
    }

    @Override
    public void addHeat(float amount) {
        heat += amount;
        changed();
    }

    @Override
    public void setHeat(float amount) {
        heat = amount;
        changed();
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.put("Hot", hot.writeToNBT(registries, new CompoundTag()));
        tag.put("Cold", cold.writeToNBT(registries, new CompoundTag()));
        tag.putFloat("Heat", heat);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        hot.readFromNBT(registries, tag.getCompound("Hot"));
        cold.readFromNBT(registries, tag.getCompound("Cold"));
        heat = tag.getFloat("Heat");
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    ").append(Component.translatable("block.cnaadditions.heat_exchanger")).withStyle(ChatFormatting.WHITE));
        HeatBlockEntity.addToolTips(this, tooltip);
        tooltip.add(CoolantPortBlockEntity.tankLine("cnaadditions.goggles.coolant_hot", hot));
        tooltip.add(CoolantPortBlockEntity.tankLine("cnaadditions.goggles.coolant_cold", cold));
        return true;
    }

    /** Pipes: fill goes to the hot tank, drain comes from the cold tank. */
    private final class Handler implements IFluidHandler {
        @Override
        public int getTanks() {
            return 2;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return tank == 0 ? hot.getFluid() : cold.getFluid();
        }

        @Override
        public int getTankCapacity(int tank) {
            return CAPACITY;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return tank == 0 && acceptsHot(stack);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return hot.fill(resource, action);
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return cold.drain(resource, action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return cold.drain(maxDrain, action);
        }
    }
}
