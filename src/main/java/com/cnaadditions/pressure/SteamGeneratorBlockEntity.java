package com.cnaadditions.pressure;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.coolant.CoolantFluids;
import com.cnaadditions.coolant.CoolantPortBlockEntity;
import com.cnaadditions.reactor.control.Containment;
import com.cnaadditions.reactor.control.ReactorAccident;
import com.cnaadditions.reactor.physics.Params;
import com.cnaadditions.reactor.physics.PrimaryLoop;
import com.cnaadditions.reactor.physics.ReactorType.Coolant;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

/**
 * A PWR's steam generator. Pressurised water from the core comes in at the sides, gives up its heat and leaves by the sides
 * as water for the pumps to return. Its heat boils clean water, piped in from below, into steam drawn from the top:
 * ordinary steam for a Heat Exchanger, which never touched the fuel.
 * <p>
 * The steam side is a pressure vessel of its own. Its pressure follows the steam held: {@link Params#steamNominal} with the
 * tank just full. It goes on boiling past that for as long as the core sends heat, until a Relief Valve mounted on it
 * opens, or it bursts. With no water to boil it stops, and the hot water backs up into the core instead.
 */
public class SteamGeneratorBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    public static final int CAPACITY = 8000;

    private final FluidTank hot = tank(s -> CoolantFluids.hotKind(s) == Coolant.PRESSURISED_WATER);
    private final FluidTank returned = tank(s -> true);
    private final FluidTank feed = tank(s -> s.is(Tags.Fluids.WATER));
    /** Steam held, mB: more than {@link #CAPACITY} when it is over pressure. */
    private int steam;
    /** Heat taken from the loop and not yet turned into whole mB of steam. */
    private double heat;
    private boolean relieving, dirty;
    private int syncIn, signal, windowTicks, windowSteam, steamPerSecond;
    private final IFluidHandler sides = new Side(hot, returned), bottom = new Side(feed, null), top = new SteamSide();

    public SteamGeneratorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    private FluidTank tank(Predicate<FluidStack> accepts) {
        return new FluidTank(CAPACITY, accepts) {
            @Override
            protected void onContentsChanged() {
                changed();
            }
        };
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {}

    public IFluidHandler fluidHandler(@Nullable Direction side) {
        return side == Direction.UP ? top : side == Direction.DOWN ? bottom : sides;
    }

    private void changed() {
        dirty = true;
        setChanged();
    }

    /** Pressure of the steam side, bar. */
    public double pressure() {
        return PrimaryLoop.ATMOSPHERIC + (CnaConfig.params().steamNominal - PrimaryLoop.ATMOSPHERIC) * steam / CAPACITY;
    }

    public int steam() {
        return steam;
    }

    public int signal() {
        return signal;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level instanceof ServerLevel server)) return;
        Params p = CnaConfig.params();
        boil(p);
        relieve(p);
        if (++windowTicks >= 20) {
            if (windowSteam != steamPerSecond) changed();
            steamPerSecond = windowSteam;
            windowTicks = windowSteam = 0;
        }
        int s = (int) Math.clamp(Math.round(15 * (pressure() - PrimaryLoop.ATMOSPHERIC) / p.steamBurst), 0, 15);
        if (s != signal) {
            signal = s;
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
        if (--syncIn <= 0 && dirty) {
            syncIn = 10;
            dirty = false;
            sendData();
        }
        if (pressure() >= p.steamBurst) burst(server, p);
    }

    /** Cools loop water for as long as there is clean water left to boil with its heat. */
    private void boil(Params p) {
        double perMb = p.waterHeatPerMb;
        int n = Math.min(Math.min(hot.getFluidAmount(), returned.getSpace()), p.steamGeneratorRate);
        n = Math.min(n, (int) Math.floor((feed.getFluidAmount() * perMb - heat) / p.pwrHeatPerMb));
        if (n <= 0) return;
        hot.drain(n, IFluidHandler.FluidAction.EXECUTE);
        returned.fill(new FluidStack(Fluids.WATER, n), IFluidHandler.FluidAction.EXECUTE);
        heat += n * p.pwrHeatPerMb;
        int boiled = (int) Math.floor(heat / perMb);
        if (boiled <= 0) return;
        heat -= boiled * perMb;
        feed.drain(boiled, IFluidHandler.FluidAction.EXECUTE);
        steam += boiled;
        windowSteam += boiled;
    }

    private void relieve(Params p) {
        double bar = pressure();
        if (bar <= p.steamReliefClose) relieving = false;
        else if (bar >= p.steamReliefOpen) relieving = true;
        if (!relieving) return;
        for (Direction d : Direction.values()) {
            if (!(level.getBlockEntity(worldPosition.relative(d)) instanceof ReliefValveBlockEntity valve)) continue;
            if (valve.outlet() != d || valve.blocked()) continue;
            valve.vent();
            steam = Math.max(0, steam - p.steamReliefFlow);
            changed();
        }
    }

    private void burst(ServerLevel server, Params p) {
        steam = 0;
        relieving = false;
        changed();
        Containment c = Containment.scan(server, worldPosition, p);
        if (p.explosionDamage) server.removeBlock(worldPosition, false);
        ReactorAccident.pressureBurst(server, Vec3.atCenterOf(worldPosition), List.of(), c, p.steamBurstRadius, false, p);
    }

    /** The block was broken: what steam it held blows out. */
    void release() {
        Params p = CnaConfig.params();
        double bar = pressure();
        steam = 0;
        if (bar > PrimaryLoop.SAFE && level instanceof ServerLevel server)
            SteamJet.blowdown(server, worldPosition, Direction.UP, bar / p.nominalPressure, p.steamDamage);
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.put("Hot", hot.writeToNBT(registries, new CompoundTag()));
        tag.put("Return", returned.writeToNBT(registries, new CompoundTag()));
        tag.put("Feed", feed.writeToNBT(registries, new CompoundTag()));
        tag.putInt("Steam", steam);
        tag.putDouble("Heat", heat);
        tag.putBoolean("Relieving", relieving);
        tag.putInt("Signal", signal);
        tag.putInt("SteamPerSecond", steamPerSecond);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        hot.readFromNBT(registries, tag.getCompound("Hot"));
        returned.readFromNBT(registries, tag.getCompound("Return"));
        feed.readFromNBT(registries, tag.getCompound("Feed"));
        steam = tag.getInt("Steam");
        heat = tag.getDouble("Heat");
        relieving = tag.getBoolean("Relieving");
        signal = tag.getInt("Signal");
        steamPerSecond = tag.getInt("SteamPerSecond");
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        Params p = CnaConfig.params();
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("block.cnaadditions.steam_generator").withStyle(ChatFormatting.WHITE));
        double bar = pressure();
        lines.add(Component.translatable("cnaadditions.goggles.steam_pressure", PressuriserBlockEntity.bar(bar), PressuriserBlockEntity.bar(p.steamBurst))
                .withStyle(bar >= p.steamReliefOpen ? ChatFormatting.RED : bar > p.steamNominal + 1 ? ChatFormatting.GOLD : ChatFormatting.GREEN));
        lines.add(Component.translatable("cnaadditions.goggles.steam_made", steamPerSecond, steam).withStyle(ChatFormatting.GRAY));
        if (feed.isEmpty()) lines.add(Component.translatable("cnaadditions.goggles.steam_generator_dry").withStyle(ChatFormatting.RED));
        for (Component line : lines) tooltip.add(Component.literal("    ").append(line));
        tooltip.add(CoolantPortBlockEntity.tankLine("cnaadditions.goggles.coolant_hot", hot));
        tooltip.add(CoolantPortBlockEntity.tankLine("cnaadditions.goggles.coolant_cold", returned));
        tooltip.add(CoolantPortBlockEntity.tankLine("cnaadditions.goggles.feedwater", feed));
        return true;
    }

    /** A face that pipes fill one tank through and drain another from (or none). */
    private record Side(FluidTank in, @Nullable FluidTank out) implements IFluidHandler {
        @Override
        public int getTanks() {
            return out == null ? 1 : 2;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return tank == 0 || out == null ? in.getFluid() : out.getFluid();
        }

        @Override
        public int getTankCapacity(int tank) {
            return CAPACITY;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return tank == 0 && in.isFluidValid(stack);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return in.fill(resource, action);
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return out == null ? FluidStack.EMPTY : out.drain(resource, action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return out == null ? FluidStack.EMPTY : out.drain(maxDrain, action);
        }
    }

    private final class SteamSide implements IFluidHandler {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return steam > 0 ? new FluidStack(CoolantFluids.STEAM.get(), steam) : FluidStack.EMPTY;
        }

        @Override
        public int getTankCapacity(int tank) {
            return CAPACITY;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return false;
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return 0;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return resource.getFluid().isSame(CoolantFluids.STEAM.get()) ? drain(resource.getAmount(), action) : FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            int n = Math.min(maxDrain, steam);
            if (n <= 0) return FluidStack.EMPTY;
            if (action.execute()) {
                steam -= n;
                changed();
            }
            return new FluidStack(CoolantFluids.STEAM.get(), n);
        }
    }
}
