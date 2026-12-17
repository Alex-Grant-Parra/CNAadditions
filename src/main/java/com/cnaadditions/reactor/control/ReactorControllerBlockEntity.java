package com.cnaadditions.reactor.control;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.fuel.FuelAssemblyItem;
import com.cnaadditions.fuel.FuelChannel;
import com.cnaadditions.reactor.physics.ControlRod;
import com.cnaadditions.reactor.physics.Params;
import com.cnaadditions.reactor.physics.ReactorCore;
import com.cnaadditions.reactor.physics.RodType;
import com.cnaadditions.reactor.physics.TripReason;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.CenteredSideValueBoxTransform;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.antarcticgardens.cna.config.CNAConfig;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlockEntity;

/**
 * Owns the physics of one reactor. Every tick it reads the reactor (rod heat, fuel, control rod inputs), steps
 * {@link ReactorCore}, moves the control rods, and adds the resulting heat to the CNA fuel rods in place of CNA's
 * fixed heat (the rods' own fuel and heat logic is switched off by mixin while a controller owns them).
 * <p>
 * Redstone: a signal on the top face sets the target power (strength / 15); a signal on any other face is SCRAM.
 */
public class ReactorControllerBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    private static final double ROD_MAX_HEAT = 26_000;

    public enum Status {
        NO_REACTOR(false), NO_CONTROL_RODS(false), LOW_SHUTDOWN_MARGIN(false), SECONDARY(false),
        SHUT_DOWN(true), STARTING(true), RUNNING(true), TRIPPED(true);

        public final boolean operating;

        Status(boolean operating) {
            this.operating = operating;
        }

        public String key() {
            return "cnaadditions.status." + name().toLowerCase(Locale.ROOT);
        }
    }

    private ScrollValueBehaviour targetSetting;
    private final ReactorCore core = new ReactorCore();
    private boolean autoRestart;
    private Status status = Status.NO_REACTOR;
    private BlockPos primary;

    // Structure, rebuilt by rescan().
    private ReactorStructure structure;
    private int rescanIn;
    private final Set<BlockPos> owned = new HashSet<>();
    private final List<ReactorRodBlockEntity> fuelRods = new ArrayList<>();
    private final List<ControlRodBlockEntity> controlRods = new ArrayList<>();
    private double[] rodWorth = new double[0];
    private int[][] fuelNeighbours = new int[0][];
    private double shutdownMargin;
    private boolean frozen;
    private double heatAddedLastTick;
    private ReactorCore.Inputs lastInputs;
    private List<ControlRod> lastRods = List.of();
    private int syncIn;

    // Readout, computed on the server and sent to clients for goggles.
    private final CompoundTag readout = new CompoundTag();

    public ReactorControllerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        primary = pos;
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        targetSetting = new ScrollValueBehaviour(Component.translatable("cnaadditions.controller.target_power"), this,
                new CenteredSideValueBoxTransform((state, dir) -> state.hasProperty(ReactorControllerBlock.FACING)
                        && dir == state.getValue(ReactorControllerBlock.FACING)))
                .between(0, 100)
                .withFormatter(v -> v + "%");
        targetSetting.setValue(100);
        behaviours.add(targetSetting);
    }

    // ------------------------------------------------------------------ queries used by rods, detectors, displays

    /** True when this controller runs the fuel rod at pos. */
    public boolean controls(BlockPos rod) {
        return status.operating && owned.contains(rod);
    }

    /** True while part of the reactor is in a chunk that is not ticking: everything holds still. */
    public boolean isFrozen() {
        return frozen;
    }

    public boolean rodActive(boolean fuelled) {
        return fuelled && core.thermalPower() > 0.01;
    }

    public BlockPos primaryPos() {
        return primary;
    }

    public ReactorCore core() {
        return core;
    }

    public Status status() {
        return status;
    }

    public List<ControlRod> rods() {
        return lastRods;
    }

    public double shutdownMargin() {
        return shutdownMargin;
    }

    public double targetPower() {
        return lastInputs == null ? targetSetting.getValue() / 100.0 : lastInputs.targetPower;
    }

    public boolean autoRestart() {
        return autoRestart;
    }

    public CompoundTag readout() {
        return readout;
    }

    // ------------------------------------------------------------------ tick

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
        Params p = CnaConfig.params();
        if (structure == null || --rescanIn <= 0 || partsRemoved()) rescan(p);
        frozen = structure == null || structure.incomplete || !chunksTicking();
        if (!frozen && status.operating) run(p);
        if (--syncIn <= 0) {
            syncIn = 10;
            updateReadout(p);
            sendData();
        }
    }

    private boolean partsRemoved() {
        for (ReactorRodBlockEntity r : fuelRods) if (r.isRemoved()) return true;
        for (ControlRodBlockEntity r : controlRods) if (r.isRemoved()) return true;
        return false;
    }

    private boolean chunksTicking() {
        for (long chunk : structure.chunks) if (!level.shouldTickBlocksAt(chunk)) return false;
        return true;
    }

    private void rescan(Params p) {
        ReactorStructure s = ReactorStructure.scan(level, worldPosition);
        rescanIn = 40;
        if (s.incomplete && structure != null) {
            // Part of the reactor is unloaded: keep the last full picture and hold still until it loads.
            structure.incomplete = true;
            return;
        }
        structure = s;
        BlockPos first = s.primaryController();
        primary = first == null ? worldPosition : first;

        fuelRods.clear();
        controlRods.clear();
        for (BlockPos pos : s.fuelRods) if (level.getBlockEntity(pos) instanceof ReactorRodBlockEntity r) fuelRods.add(r);
        for (BlockPos pos : s.controlRods) if (level.getBlockEntity(pos) instanceof ControlRodBlockEntity r) controlRods.add(r);

        // Worth grows with the number of fuel rods beside the control rod, up to four.
        rodWorth = new double[controlRods.size()];
        List<ControlRod> allIn = new ArrayList<>();
        for (int i = 0; i < controlRods.size(); i++) {
            ControlRodBlockEntity rod = controlRods.get(i);
            int neighbours = 0;
            for (Direction d : Direction.values())
                if (level.getBlockEntity(rod.getBlockPos().relative(d)) instanceof ReactorRodBlockEntity) neighbours++;
            rodWorth[i] = p.worth(rod.rodType()) * Math.min(neighbours, 4) / 4.0;
            allIn.add(new ControlRod(rod.rodType(), rodWorth[i], 1));
        }
        fuelNeighbours = new int[fuelRods.size()][];
        for (int i = 0; i < fuelRods.size(); i++) {
            List<Integer> adjacent = new ArrayList<>();
            for (int j = 0; j < controlRods.size(); j++)
                if (fuelRods.get(i).getBlockPos().distManhattan(controlRods.get(j).getBlockPos()) == 1) adjacent.add(j);
            fuelNeighbours[i] = adjacent.stream().mapToInt(Integer::intValue).toArray();
        }
        // Judged with every channel fuelled, so refuelling can never take the core beyond the rods' reach.
        shutdownMargin = -ReactorCore.shutdownReactivity(fuelRods.size(), allIn, p);

        Status before = status;
        if (fuelRods.isEmpty()) status = Status.NO_REACTOR;
        else if (!primary.equals(worldPosition)) status = Status.SECONDARY;
        else if (controlRods.isEmpty()) status = Status.NO_CONTROL_RODS;
        else if (shutdownMargin < p.minShutdownMargin) status = Status.LOW_SHUTDOWN_MARGIN;
        else if (!status.operating) status = core.tripped() ? Status.TRIPPED : Status.SHUT_DOWN;

        owned.clear();
        if (status.operating) {
            for (ReactorRodBlockEntity rod : fuelRods) {
                owned.add(rod.getBlockPos());
                ControlledRod c = (ControlledRod) rod;
                if (!worldPosition.equals(c.cnaadditions$getController())) {
                    c.cnaadditions$setController(worldPosition);
                    rod.setChanged();
                }
            }
        } else {
            for (ControlRodBlockEntity rod : controlRods) rod.update(rod.insertion(), ControlRodBlockEntity.Drive.IDLE);
        }
        if (before != status) setChanged();
    }

    private void run(Params p) {
        ReactorCore.Inputs in = new ReactorCore.Inputs();
        double meltdown = ROD_MAX_HEAT * overheatMultiplier();
        double sum = 0, hottest = 0;
        for (ReactorRodBlockEntity rod : fuelRods) {
            sum += rod.heat;
            hottest = Math.max(hottest, rod.heat);
            int remaining = ((FuelChannel) rod).cnaadditions$remaining();
            if (remaining > 0) {
                in.fuelledRods++;
                in.fuelKSum += p.legacyK(FuelAssemblyItem.burnup(remaining));
            }
        }
        in.averageRodHeat = fuelRods.isEmpty() ? 0 : sum / fuelRods.size();
        in.totalRodHeat = sum;
        in.hottestFraction = meltdown > 0 ? hottest / meltdown : 0;
        in.heatAddedLastTick = heatAddedLastTick;

        List<ControlRod> rods = new ArrayList<>(controlRods.size());
        for (int i = 0; i < controlRods.size(); i++) {
            ControlRodBlockEntity be = controlRods.get(i);
            ControlRod rod = new ControlRod(be.rodType(), rodWorth[i], be.insertion());
            int signal = level.getBestNeighborSignal(be.getBlockPos());
            if (signal > 0) rod.manualTarget = (signal - 1) / 14.0;
            rods.add(rod);
        }
        in.rods = rods;

        int setpoint = level.getSignal(worldPosition.above(), Direction.UP);
        in.targetPower = setpoint > 0 ? setpoint / 15.0 : targetSetting.getValue() / 100.0;
        for (Direction d : Direction.values()) {
            if (d != Direction.UP && level.getSignal(worldPosition.relative(d), d) > 0) in.scramSignal = true;
        }
        in.autoRestart = autoRestart;

        core.step(in, p);
        lastInputs = in;
        lastRods = rods;

        for (int i = 0; i < rods.size(); i++) {
            ControlRod rod = rods.get(i);
            ControlRodBlockEntity.Drive drive = core.tripped() ? ControlRodBlockEntity.Drive.SCRAM
                    : rod.automatic() ? ControlRodBlockEntity.Drive.AUTOMATIC : ControlRodBlockEntity.Drive.MANUAL;
            controlRods.get(i).update(rod.insertion, drive);
        }
        addHeatAndBurnFuel(rods, in.fuelledRods);

        double power = core.power();
        if (core.tripped()) status = Status.TRIPPED;
        else if (in.targetPower <= 0 && power < 1e-3) status = Status.SHUT_DOWN;
        else if (power < 0.95 * in.targetPower) status = Status.STARTING;
        else status = Status.RUNNING;
        setChanged();
    }

    /**
     * 100% power gives the whole reactor CNA's normal heat for every channel, so a controlled reactor at full power
     * makes as much heat as the same reactor did before. Rods next to inserted control rods see less flux and get
     * less of it; empty rods get none unless all are empty (then decay heat goes to all).
     */
    private void addHeatAndBurnFuel(List<ControlRod> rods, int fuelled) {
        double base = CNAConfig.getServer().nuclearReactorRodHeat.get();
        double total = base * core.thermalPower() * fuelRods.size();
        double[] shape = new double[fuelRods.size()];
        double shapeSum = 0;
        for (int i = 0; i < fuelRods.size(); i++) {
            if (fuelled > 0 && ((FuelChannel) fuelRods.get(i)).cnaadditions$remaining() <= 0) continue;
            double shadow = 0;
            for (int j : fuelNeighbours[i]) shadow += ControlRod.integralWorth(rods.get(j).insertion);
            shape[i] = 1 / (1 + 0.5 * shadow);
            shapeSum += shape[i];
        }
        heatAddedLastTick = 0;
        for (int i = 0; i < fuelRods.size(); i++) {
            ReactorRodBlockEntity rod = fuelRods.get(i);
            if (shape[i] > 0 && shapeSum > 0) {
                float add = (float) (total * shape[i] / shapeSum);
                rod.addHeat(add);
                heatAddedLastTick += add;
            }
            // Fission burns each assembly in proportion to its flux: at 100% power the average channel uses one
            // tick of life per tick, as in CNA. Channels shaded by control rods burn more slowly.
            FuelChannel ch = (FuelChannel) rod;
            if (fuelled > 0 && shape[i] > 0 && ch.cnaadditions$remaining() > 0) {
                double carry = ch.cnaadditions$burnCarry() + core.power() * shape[i] * fuelled / shapeSum;
                int whole = (int) Math.floor(carry);
                ch.cnaadditions$setBurnCarry(carry - whole);
                if (whole > 0) {
                    rod.fuel = Math.max(0, rod.fuel - whole);
                    rod.setChanged();
                }
            }
        }
    }

    private static double overheatMultiplier() {
        try {
            return CNAConfig.getServer().overheatingMultiplier.get();
        } catch (RuntimeException e) {
            return 1;
        }
    }

    // ------------------------------------------------------------------ player interaction

    /** Right-click: reset a trip, or report status. Sneak-right-click: toggle automatic restart. */
    public Component interact(boolean sneaking) {
        if (sneaking) {
            autoRestart = !autoRestart;
            setChanged();
            sendData();
            return Component.translatable(autoRestart ? "cnaadditions.controller.auto_restart_on" : "cnaadditions.controller.auto_restart_off");
        }
        if (core.tripped() && lastInputs != null) {
            TripReason blocker = core.reset(lastInputs, CnaConfig.params());
            if (blocker == null) return Component.translatable("cnaadditions.controller.reset_done");
            return Component.translatable("cnaadditions.controller.reset_blocked", Component.translatable(blocker.key()));
        }
        return statusLine(Component.translatable(status.key()));
    }

    private MutableComponent statusLine(MutableComponent text) {
        return Component.translatable("cnaadditions.controller.status_line", text,
                String.format(Locale.ROOT, "%.1f%%", core.power() * 100));
    }

    // ------------------------------------------------------------------ saving and sync

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        CompoundTag c = new CompoundTag();
        core.save(c);
        tag.put("Core", c);
        tag.putBoolean("AutoRestart", autoRestart);
        tag.putString("Status", status.name());
        if (clientPacket) tag.put("Readout", readout.copy());
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        core.load(tag.getCompound("Core"));
        autoRestart = tag.getBoolean("AutoRestart");
        try {
            status = Status.valueOf(tag.getString("Status"));
        } catch (IllegalArgumentException e) {
            status = Status.NO_REACTOR;
        }
        if (clientPacket && tag.contains("Readout")) {
            CompoundTag r = tag.getCompound("Readout");
            for (String key : r.getAllKeys()) readout.put(key, r.get(key).copy());
        }
    }

    private void updateReadout(Params p) {
        readout.putString("Status", status.name());
        readout.putBoolean("Frozen", frozen);
        readout.putString("Trip", core.tripReason().name());
        readout.putDouble("Power", core.power());
        readout.putDouble("Thermal", core.thermalPower());
        readout.putDouble("Decay", core.decayHeat());
        readout.putDouble("Period", core.period());
        readout.putDouble("Dollars", core.reactivity() / p.beta);
        readout.putDouble("FuelTemp", core.fuelTemp());
        readout.putDouble("Target", targetPower());
        readout.putDouble("Margin", shutdownMargin / p.beta);
        readout.putInt("FuelRods", fuelRods.size());
        readout.putInt("Fuelled", lastInputs == null ? 0 : lastInputs.fuelledRods);
        readout.putInt("ControlRods", controlRods.size());
        double insertion = 0;
        for (ControlRodBlockEntity r : controlRods) insertion += r.insertion();
        readout.putDouble("Insertion", controlRods.isEmpty() ? 0 : insertion / controlRods.size());
        readout.putDouble("Orm", ReactorCore.orm(lastRods));
        readout.putBoolean("OrmLow", ReactorCore.ormLow(lastRods, p) && core.power() > 0.01 && !core.tripped());
        readout.putDouble("Cooling", core.coolingRatio());
        readout.putDouble("Burnup", meanBurnup());
        readout.putBoolean("FuelLimited", core.fuelLimited(p));
        readout.putDouble("Restart", autoRestart && core.tripped() ? Math.max(0, p.restartDelay - core.restartTimer()) : -1);
    }

    /** Mean burnup of the assemblies in the reactor's channels, 0 to 1; NaN when no channel holds one. */
    private double meanBurnup() {
        double total = 0;
        int n = 0;
        for (ReactorRodBlockEntity rod : fuelRods) {
            FuelChannel ch = (FuelChannel) rod;
            if (!ch.cnaadditions$hasAssembly()) continue;
            total += FuelAssemblyItem.burnup(ch.cnaadditions$remaining());
            n++;
        }
        return n == 0 ? Double.NaN : total / n;
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        ReactorReadout r = new ReactorReadout(readout, autoRestart);
        tooltip.add(Component.literal("    ").append(Component.translatable("block.cnaadditions.reactor_controller")).withStyle(ChatFormatting.WHITE));
        for (Component line : r.goggleLines(isPlayerSneaking)) tooltip.add(Component.literal("    ").append(line));
        return true;
    }
}
