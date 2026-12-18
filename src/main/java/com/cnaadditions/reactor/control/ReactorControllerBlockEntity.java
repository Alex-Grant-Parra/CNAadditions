package com.cnaadditions.reactor.control;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.coolant.CalandriaBlockEntity;
import com.cnaadditions.coolant.CoolantPortBlockEntity;
import com.cnaadditions.fuel.FuelAssemblyItem;
import com.cnaadditions.fuel.FuelChannel;
import com.cnaadditions.Registration;
import com.cnaadditions.reactor.physics.ControlRod;
import com.cnaadditions.reactor.physics.CoolantLoop;
import com.cnaadditions.reactor.physics.FluxSplit;
import com.cnaadditions.reactor.physics.OverrideMode;
import java.util.EnumSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import com.cnaadditions.reactor.physics.Params;
import com.cnaadditions.reactor.physics.ReactorCore;
import com.cnaadditions.reactor.physics.ReactorType;
import com.cnaadditions.reactor.physics.ReactorType.Coolant;
import com.cnaadditions.reactor.physics.RodType;
import com.cnaadditions.reactor.physics.TripReason;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.CenteredSideValueBoxTransform;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import java.util.ArrayList;
import javax.annotation.Nullable;
import java.util.Comparator;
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
import net.minecraft.world.item.ItemStack;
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
    public enum Status {
        NO_REACTOR(false), NO_CONTROL_RODS(false), LOW_SHUTDOWN_MARGIN(false), SECONDARY(false), NO_COOLANT(false), MIXED_COOLANT(false), WRONG_COOLANT(false),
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
    // Reactor type, from the build: moderator around the channels and the coolant in the ports.
    private ReactorType type = ReactorType.UNCLASSIFIED;
    /** Last coolant seen in the ports, so a core whose ports run dry keeps its type (and trips on low coolant). */
    private Coolant rememberedCoolant = Coolant.NONE;
    private double moderation;
    /** Which moderator the core has (or most nearly has): graphite or heavy water. */
    private boolean heavyWaterModerated;
    /** Channels standing vertically in Calandria Tanks: a heavy-water core needs horizontal channels. */
    private int verticalInCalandria;
    /** Each fuel channel's Calandria Tanks (CANDU only), whose heavy water level moderates it. */
    private List<List<CalandriaBlockEntity>> channelTanks = List.of();
    private double moderatorLevel = 1;
    /** CANDU: the hottest Calandria Tank's temperature, the setback it causes (1 = none), and mean tritium, Ci/kg. */
    private double moderatorTemp = Double.NaN, setback = 1, tritium;
    private final List<CoolantPortBlockEntity> coolantPorts = new ArrayList<>();
    private double coolantCarry;
    // Coolant flow this tick, mB: what the cold tanks hold, up to the most the core takes.
    private int flowMb;
    private Containment containment = Containment.NONE;
    private final List<BlockPos> panels = new ArrayList<>();
    private Set<OverrideMode> overrides = EnumSet.noneOf(OverrideMode.class);
    /** Hydrogen inside the containment, in blocks of gas. */
    private double hydrogen;
    private boolean explosionHandled;
    private int failedAssemblies;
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
                .between(0, 150)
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

    /** What the core was given on the last physics tick (fuel, rods, coolant), or null before the first. */
    @Nullable
    public ReactorCore.Inputs lastInputs() {
        return lastInputs;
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

    public ReactorType reactorType() {
        return type;
    }

    /** Share of the channels touching graphite on enough faces. */
    public double moderation() {
        return moderation;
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

    /** True when the goggles and detectors should warn of a low ORM. */
    public boolean ormWarning(Params p) {
        return ormWarning(type, ReactorCore.ormLow(lastRods, p), core.power(), core.tripped());
    }

    public static boolean ormWarning(ReactorType type, boolean ormLow, double power, boolean tripped) {
        return ReactorCore.ormWarning(type, ormLow, power, tripped);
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
        for (CoolantPortBlockEntity r : coolantPorts) if (r.isRemoved()) return true;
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
        // Judged with every channel holding fresh fuel of the most reactive kind loaded (at least CNA's legacy fuel),
        // so refuelling can never take the core beyond the rods' reach.
        double worstK = p.legacyKFresh;
        for (ReactorRodBlockEntity rod : fuelRods) {
            FuelChannel ch = (FuelChannel) rod;
            if (ch.cnaadditions$hasAssembly()) worstK = Math.max(worstK, FuelAssemblyItem.kind(ch.cnaadditions$assembly()).kFresh(p, type));
        }
        shutdownMargin = -ReactorCore.shutdownReactivity(fuelRods.size(), worstK, allIn, p);
        Status typeProblem = classify(s, p);
        panels.clear();
        for (BlockPos c : s.controllers) for (Direction d : Direction.values()) {
            if (level.getBlockEntity(c.relative(d)) instanceof OverridePanelBlockEntity) panels.add(c.relative(d));
        }
        containment = fuelRods.isEmpty() ? Containment.NONE : Containment.scan(level, worldPosition, p);

        Status before = status;
        if (fuelRods.isEmpty()) status = Status.NO_REACTOR;
        else if (!primary.equals(worldPosition)) status = Status.SECONDARY;
        else if (controlRods.isEmpty()) status = Status.NO_CONTROL_RODS;
        else if (shutdownMargin < requiredShutdownMargin(p)) status = Status.LOW_SHUTDOWN_MARGIN;
        else if (typeProblem != null) status = typeProblem;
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

    /**
     * The fuel's multiplication factors include steady full-power xenon, so a core whose xenon has decayed is that much
     * more reactive. The margin rule must still leave it shut down then (with the default settings it always does).
     */
    public static double requiredShutdownMargin(Params p) {
        return Math.max(p.minShutdownMargin, p.xenonDollars * p.beta + 0.001);
    }

    /**
     * Recognises the reactor type: a graphite core (enough channels touching graphite) takes its type from the coolant
     * in its ports. Returns the status that stops the controller running it, or null. A type change while the core is
     * at power trips it: the physics it runs under has changed.
     */
    private Status classify(ReactorStructure s, Params p) {
        coolantPorts.clear();
        for (BlockPos pos : s.coolantPorts) if (level.getBlockEntity(pos) instanceof CoolantPortBlockEntity port) coolantPorts.add(port);
        int graphite = 0, heavy = 0;
        verticalInCalandria = 0;
        for (ReactorRodBlockEntity r : fuelRods) {
            BlockPos pos = r.getBlockPos();
            if (s.graphiteFaces(pos) >= p.graphiteFacesPerChannel) graphite++;
            if (s.calandriaFaces(pos) >= p.graphiteFacesPerChannel) {
                if (s.horizontal(pos)) heavy++;
                else verticalInCalandria++;
            }
        }
        int moderated = Math.max(graphite, heavy);
        heavyWaterModerated = heavy > graphite || (graphite == 0 && verticalInCalandria > 0);
        moderation = fuelRods.isEmpty() ? 0 : (double) moderated / fuelRods.size();

        Coolant seen = Coolant.NONE;
        boolean mixed = false;
        for (CoolantPortBlockEntity port : coolantPorts) {
            Coolant c = port.coolant();
            if (c == Coolant.NONE) continue;
            if (seen == Coolant.NONE) seen = c;
            else if (seen != c) mixed = true;
        }
        if (seen != Coolant.NONE && !mixed) rememberedCoolant = seen;

        Status problem = null;
        ReactorType newType = ReactorType.UNCLASSIFIED;
        if (moderated > 0 && moderation >= p.moderatedShare) {
            if (mixed) problem = Status.MIXED_COOLANT;
            else if (coolantPorts.isEmpty() || rememberedCoolant == Coolant.NONE) problem = Status.NO_COOLANT;
            else if (heavyWaterModerated) {
                // A heavy-water core runs on heavy water: light water or CO2 in its channels would waste its neutrons.
                if (rememberedCoolant == Coolant.HEAVY_WATER) newType = ReactorType.CANDU;
                else problem = Status.WRONG_COOLANT;
            } else {
                newType = ReactorType.graphite(rememberedCoolant);
                if (newType == ReactorType.UNCLASSIFIED) problem = Status.WRONG_COOLANT;
            }
        }
        List<List<CalandriaBlockEntity>> tanks = new ArrayList<>();
        if (newType == ReactorType.CANDU) {
            for (ReactorRodBlockEntity r : fuelRods) {
                List<CalandriaBlockEntity> mine = new ArrayList<>();
                for (Direction d : Direction.values())
                    if (level.getBlockEntity(r.getBlockPos().relative(d)) instanceof CalandriaBlockEntity tank) mine.add(tank);
                tanks.add(mine);
            }
        }
        channelTanks = tanks;
        if (newType != type) {
            if (status.operating && !core.tripped() && core.power() > 1e-3) core.forceTrip(TripReason.CORE_CHANGED);
            type = newType;
            coolantCarry = 0;
            setChanged();
        }
        return problem;
    }

    private void run(Params p) {
        ReactorCore.Inputs in = new ReactorCore.Inputs();
        double sum = 0, hottest = 0, moderatedKSum = 0, levels = 0;
        boolean candu = type == ReactorType.CANDU && channelTanks.size() == fuelRods.size();
        for (int i = 0; i < fuelRods.size(); i++) {
            ReactorRodBlockEntity rod = fuelRods.get(i);
            sum += rod.heat;
            hottest = Math.max(hottest, rod.heat);
            double level = candu ? moderatorLevel(channelTanks.get(i)) : 1;
            levels += level;
            FuelChannel ch = (FuelChannel) rod;
            if (ch.cnaadditions$remaining() > 0) {
                in.fuelledRods++;
                double k = FuelAssemblyItem.kind(ch.cnaadditions$assembly()).k(p, type, ch.cnaadditions$burnup());
                in.fuelKSum += k;
                moderatedKSum += k * p.moderatorFactor(level);
            }
        }
        moderatorLevel = fuelRods.isEmpty() ? 1 : levels / fuelRods.size();
        // A part-drained calandria: the fuel is all there, but the moderator it needs is not.
        in.moderatorRho = candu && in.fuelledRods > 0
                ? ReactorCore.fuelReactivity(in.fuelledRods, moderatedKSum, p) - ReactorCore.fuelReactivity(in.fuelledRods, in.fuelKSum, p) : 0;
        double meltdown = p.rodMeltdownHeat * overheatMultiplier(); // 0 when CNA meltdowns are off: no fuel temperature trip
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

        overrides = activeOverrides(p);
        in.overrides.addAll(overrides);
        // Redstone on top: strength / 15 of full power, or of the Overpower limit while that override is on.
        int setpoint = level.getSignal(worldPosition.above(), Direction.UP);
        double top = overrides.contains(OverrideMode.OVERPOWER) ? p.overpowerLimit : 1;
        in.targetPower = setpoint > 0 ? setpoint / 15.0 * top : targetSetting.getValue() / 100.0;
        // CANDU setback: a hot moderator lowers the target, never trips. Power comes back by itself as it cools.
        setback = candu ? p.setback(hottestModerator(p)) : 1;
        in.targetPower *= setback;
        for (Direction d : Direction.values()) {
            // Panels are not SCRAM inputs: their own redstone only switches them on.
            if (d != Direction.UP && level.getSignal(worldPosition.relative(d), d) > 0
                    && !(level.getBlockEntity(worldPosition.relative(d)) instanceof OverridePanelBlockEntity)) in.scramSignal = true;
        }
        in.autoRestart = autoRestart;
        in.type = type;
        if (type.coolantCooled()) {
            in.cooledChannels = fuelRods.size();
            in.portFlow = drawCoolant(p);
            in.outletRoom = outletRoom();
        }

        core.step(in, p);
        lastInputs = in;
        lastRods = rods;

        for (int i = 0; i < rods.size(); i++) {
            ControlRod rod = rods.get(i);
            ControlRodBlockEntity.Drive drive = core.tripped() ? ControlRodBlockEntity.Drive.SCRAM
                    : rod.automatic() ? ControlRodBlockEntity.Drive.AUTOMATIC : ControlRodBlockEntity.Drive.MANUAL;
            controlRods.get(i).update(rod.insertion, drive);
        }
        addHeatAndBurnFuel(rods, in.fuelledRods, p);
        if (type.coolantCooled()) coolWithCoolant(p);
        if (candu) heatModerator(p);
        if (type.coolant.isWater()) updateHydrogen(p, meltdown);
        if (core.exploded() && !explosionHandled) {
            explode(p);
            return;
        }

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
     * less of it. Channels with no assembly never get heat. With no fuel left, the decay heat goes to the channels
     * still holding spent assemblies; with none, it left the core with them. Thorium blankets make only part of a fuel
     * channel's heat, and the core's total is that much lower, so they never push its fuel past full power.
     */
    private void addHeatAndBurnFuel(List<ControlRod> rods, int fuelled, Params p) {
        double perChannel = baseRodHeat() * type.heatMultiplier(p) * core.thermalPower();
        double life = type.lifeMultiplier(p);
        double[] shape = new double[fuelRods.size()], share = new double[fuelRods.size()];
        double channels = fuelRods.size(), burning = 0;
        for (int i = 0; i < fuelRods.size(); i++) {
            FuelChannel channel = (FuelChannel) fuelRods.get(i);
            if (!channel.cnaadditions$hasAssembly()) continue;
            if (fuelled > 0 && channel.cnaadditions$remaining() <= 0) continue;
            share[i] = FuelAssemblyItem.kind(channel.cnaadditions$assembly()).heatShare(p);
            channels -= 1 - share[i];
            burning += share[i];
            double shadow = 0;
            for (int j : fuelNeighbours[i]) shadow += ControlRod.integralWorth(rods.get(j).insertion);
            shape[i] = 1 / (1 + 0.5 * shadow);
        }
        FluxSplit split = FluxSplit.of(shape, share, channels, burning);
        heatAddedLastTick = 0;
        failedAssemblies = 0;
        for (int i = 0; i < fuelRods.size(); i++) {
            ReactorRodBlockEntity rod = fuelRods.get(i);
            float add = (float) (perChannel * split.heat[i]);
            if (add > 0) {
                rod.addHeat(add);
                heatAddedLastTick += add;
            }
            // Coolant cores lose this heat on the server only; their clients just show the synced heat.
            ((ControlledRod) rod).cnaadditions$setHeatRate(type.coolantCooled() ? 0 : add);
            ((ControlledRod) rod).cnaadditions$setOutput((float) (perChannel * split.heat[i] / baseRodHeat()));
            // Fission burns each assembly in proportion to its flux: at 100% power the average channel uses one
            // tick of life per tick, as in CNA. Channels shaded by control rods burn more slowly.
            FuelChannel ch = (FuelChannel) rod;
            if (fuelled > 0 && shape[i] > 0 && ch.cnaadditions$remaining() > 0) {
                double carry = ch.cnaadditions$burnCarry() + core.power() * split.burn[i] / life;
                int whole = (int) Math.floor(carry);
                ch.cnaadditions$setBurnCarry(carry - whole);
                if (whole > 0) {
                    rod.fuel = Math.max(0, rod.fuel - whole);
                    rod.setChanged();
                }
            }
            // Above 100% the fuel is damaged, faster the further above (one tick of damage a tick at 150%).
            if (ch.cnaadditions$hasAssembly() && core.power() > 1) {
                ItemStack assembly = ch.cnaadditions$assembly();
                int damage = (int) Math.round((core.power() - 1) / 0.5 * 100 * shape[i]);
                if (damage > 0) {
                    assembly.set(Registration.FUEL_DAMAGE.get(), fuelDamage(assembly) + damage);
                    rod.setChanged();
                }
            }
            if (ch.cnaadditions$hasAssembly() && failed(ch.cnaadditions$assembly(), p)) failedAssemblies++;
        }
    }

    /** Hottest Calandria Tank around the channels, degrees C; also updates the mean tritium shown. */
    private double hottestModerator(Params p) {
        double hottest = p.moderatorColdTemp, ci = 0;
        int n = 0;
        Set<CalandriaBlockEntity> seen = new HashSet<>();
        for (List<CalandriaBlockEntity> tanks : channelTanks)
            for (CalandriaBlockEntity t : tanks) {
                if (t.isRemoved() || !seen.add(t)) continue;
                hottest = Math.max(hottest, t.temperature());
                ci += t.tritiumConcentration();
                n++;
            }
        moderatorTemp = hottest;
        tritium = n == 0 ? 0 : ci / n;
        return hottest;
    }

    /**
     * A share of each channel's heat (fission and decay alike) goes into the heavy water of the Calandria Tanks it
     * touches, split evenly between them. Channel heat at 100% power is what its coolant carries away.
     */
    private void heatModerator(Params p) {
        if (fuelRods.isEmpty()) return;
        double perChannel = com.cnaadditions.reactor.physics.Moderator.channelHeat(core.thermalPower(), p);
        if (perChannel <= 0) return;
        for (List<CalandriaBlockEntity> tanks : channelTanks) {
            int n = 0;
            for (CalandriaBlockEntity t : tanks) if (!t.isRemoved() && t.amount() > 0) n++;
            if (n == 0) continue;
            for (CalandriaBlockEntity t : tanks) if (!t.isRemoved() && t.amount() > 0) t.addHeat(perChannel / n);
        }
    }

    /** Heavy water level of a channel's Calandria Tanks, 0 to 1; a tank that counts as full counts as 1. */
    private static double moderatorLevel(List<CalandriaBlockEntity> tanks) {
        if (tanks.isEmpty()) return 0;
        double total = 0;
        for (CalandriaBlockEntity t : tanks) total += t.isRemoved() ? 0 : t.full() ? 1 : t.level();
        return total / tanks.size();
    }

    /** Fuel damage of an assembly, in hundredths of a tick at 150%. */
    public static int fuelDamage(ItemStack assembly) {
        Integer d = assembly.get(Registration.FUEL_DAMAGE.get());
        return d == null ? 0 : d;
    }

    /** True once an assembly's cladding has failed: it leaks fission products into the coolant. */
    public static boolean failed(ItemStack assembly, Params p) {
        return fuelDamage(assembly) >= p.fuelDamageLimit * 20 * 100;
    }

    /**
     * This tick's coolant flow: the coolant in the ports' cold tanks, up to the core's most flow. It is not used up:
     * only the part the core heats leaves (see coolWithCoolant), and the rest goes round again.
     */
    private double drawCoolant(Params p) {
        int cold = 0;
        for (CoolantPortBlockEntity port : coolantPorts) cold += port.coldAmount();
        int max = (int) Math.floor(p.maxFlowMultiple * CoolantLoop.nominalFlow(type, p) * fuelRods.size());
        flowMb = Math.max(0, Math.min(max, cold));
        return flowMb;
    }

    /** The ports' room for hot coolant: 1 empty, 0 full. */
    private double outletRoom() {
        if (coolantPorts.isEmpty()) return 1;
        int hot = 0;
        for (CoolantPortBlockEntity port : coolantPorts) hot += port.hotRoom();
        return hot / (double) (coolantPorts.size() * CoolantPortBlockEntity.CAPACITY);
    }

    /**
     * The flow through the core takes each rod's heat down toward the coolant's temperature plus the film rise, as far
     * as the flow can carry it; a graphite stack also sheds a little heat by itself. The heat taken leaves as hot
     * coolant (steam or hot CO2); the rest of the flow stays in the cold tanks. Failed fuel contaminates the steam.
     */
    private void coolWithCoolant(Params p) {
        double perRodFull = baseRodHeat() * type.heatMultiplier(p);
        double meltdown = meltdownHeat(p);
        int channels = Math.max(1, fuelRods.size());
        CoolantLoop.State s = core.coolant();
        double cap = CoolantLoop.capacity(type, core.coreFlow() / channels, p) * perRodFull;
        double taken = 0;
        for (ReactorRodBlockEntity rod : fuelRods) {
            double want = CoolantLoop.rodRemoval(rod.heat, perRodFull, meltdown, s);
            double removed = want < 0 ? (cap > 0 ? want : 0) : Math.min(want, cap);
            double passive = CoolantLoop.passiveRemoval(rod.heat, perRodFull, meltdown, p);
            float next = (float) Math.max(0, rod.heat - removed - passive);
            if (next != rod.heat) {
                rod.heat = next;
                rod.setChanged();
            }
            if (removed > 0) taken += removed;
        }
        int flow = flowMb;
        coolantCarry += CoolantLoop.hotOut(type, taken / perRodFull, flow, p);
        int hotMb = Math.min(flow, (int) Math.floor(coolantCarry));
        coolantCarry = Math.min(coolantCarry - hotMb, 1);
        // The heated part leaves the cold tanks as hot coolant, as far as the hot tanks have room; the rest stays.
        int room = 0;
        for (CoolantPortBlockEntity port : coolantPorts) room += port.hotRoom();
        int left = Math.min(hotMb, room);
        boolean contaminated = failedAssemblies > 0;
        List<CoolantPortBlockEntity> order = new ArrayList<>(coolantPorts);
        order.sort(Comparator.comparingInt(CoolantPortBlockEntity::coldAmount).reversed());
        int moved = 0;
        for (CoolantPortBlockEntity port : order) if (left - moved > 0) moved += port.takeCold(left - moved).getAmount();
        order.sort(Comparator.comparingInt(CoolantPortBlockEntity::hotRoom).reversed());
        for (CoolantPortBlockEntity port : order) if (moved > 0) moved -= port.putHot(type.coolant, moved, contaminated);
        flowMb = 0;
    }

    /**
     * Fuel past the cladding limit in a water-cooled core makes hydrogen. Inside containment it builds up (recombiners
     * take it away) and above the ignition share it burns at the first spark; in the open air it escapes harmlessly.
     */
    private void updateHydrogen(Params p, double meltdown) {
        if (!containment.contained) {
            hydrogen = 0;
            return;
        }
        int hot = 0;
        double limit = meltdownHeat(p) * p.claddingLimit;
        for (ReactorRodBlockEntity rod : fuelRods) if (rod.heat > limit) hot++;
        hydrogen = Math.max(0, hydrogen + hot * p.hydrogenPerChannel - containment.recombiners * p.recombinerRate);
        double share = hydrogen / Math.max(1, containment.volume());
        if (share > p.hydrogenIgnition && (hot > 0 || level.random.nextInt(200) == 0)) {
            double energy = hydrogen * 0.2;
            hydrogen = 0;
            Vec3 at = Vec3.atCenterOf(worldPosition);
            if (!fuelRods.isEmpty()) at = Vec3.atCenterOf(fuelRods.get(fuelRods.size() / 2).getBlockPos().above(2));
            ReactorAccident.hydrogenBurn((ServerLevel) level, at, containment, energy, p);
        }
    }

    /** The core has blown apart: the blast, the debris, the fallout. Done once. */
    private void explode(Params p) {
        explosionHandled = true;
        setChanged();
        List<BlockPos> fuel = new ArrayList<>(), graphite = new ArrayList<>(structure == null ? Set.of() : structure.graphite);
        int fuelled = 0;
        for (ReactorRodBlockEntity rod : fuelRods) {
            fuel.add(rod.getBlockPos());
            if (((FuelChannel) rod).cnaadditions$remaining() > 0) fuelled++;
        }
        Containment c = containment;
        // The core's energy is in its own full-power seconds; a bigger core releases proportionally more.
        double energy = ReactorAccident.worldEnergy(core.explosionEnergy(), Math.max(1, fuelled), p);
        ReactorAccident.steamExplosion((ServerLevel) level, fuel, graphite, c, energy, p);
        structure = null; // rescan what is left next tick
    }

    /** Overrides switched on by redstone-powered Operator Override Panels touching any of the reactor's controllers. */
    private Set<OverrideMode> activeOverrides(Params p) {
        Set<OverrideMode> on = EnumSet.noneOf(OverrideMode.class);
        if (!p.overridesAllowed) return on;
        for (BlockPos pos : panels) {
            if (level.getBlockEntity(pos) instanceof OverridePanelBlockEntity panel && panel.active()) on.add(panel.override());
        }
        return on;
    }

    /** The overrides on at the last tick (shown red on goggles and displays). */
    public Set<OverrideMode> overrides() {
        return overrides;
    }

    private static double baseRodHeat() {
        return CNAConfig.getServer().nuclearReactorRodHeat.get();
    }

    /** Rod heat at meltdown, with CNA's overheating multiplier (0 turns meltdowns off; then the plain value). */
    private static double meltdownHeat(Params p) {
        double m = overheatMultiplier();
        return p.rodMeltdownHeat * (m > 0 ? m : 1);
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
            if (blocker == null) {
                double wait = core.xenonWait();
                if (Double.isInfinite(wait)) return Component.translatable("cnaadditions.controller.reset_done_no_excess");
                if (wait > 0) return Component.translatable("cnaadditions.controller.reset_done_xenon", ReactorReadout.minutes(wait));
                return Component.translatable("cnaadditions.controller.reset_done");
            }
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
        tag.putString("Type", type.name());
        tag.putString("Coolant", rememberedCoolant.name());
        tag.putDouble("CoolantCarry", coolantCarry);
        tag.putDouble("Hydrogen", hydrogen);
        tag.putBoolean("ExplosionHandled", explosionHandled);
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
        type = enumOr(ReactorType.class, tag.getString("Type"), ReactorType.UNCLASSIFIED);
        rememberedCoolant = enumOr(Coolant.class, tag.getString("Coolant"), Coolant.NONE);
        coolantCarry = tag.getDouble("CoolantCarry");
        hydrogen = tag.getDouble("Hydrogen");
        explosionHandled = tag.getBoolean("ExplosionHandled");
        if (clientPacket && tag.contains("Readout")) {
            CompoundTag r = tag.getCompound("Readout");
            for (String key : r.getAllKeys()) readout.put(key, r.get(key).copy());
        }
    }

    private static <E extends Enum<E>> E enumOr(Class<E> type, String name, E fallback) {
        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException e) {
            return fallback;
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
        readout.putBoolean("OrmLow", ormWarning(p));
        readout.putDouble("Cooling", core.coolingRatio());
        readout.putDouble("Burnup", meanBurnup());
        readout.putBoolean("FuelLimited", core.fuelLimited(p));
        readout.putString("Type", type.name());
        readout.putDouble("Moderation", moderation);
        readout.putDouble("ModerationNeeded", p.moderatedShare);
        readout.putBoolean("HeavyWater", heavyWaterModerated);
        readout.putInt("Vertical", verticalInCalandria);
        readout.putDouble("Moderator", type == ReactorType.CANDU ? moderatorLevel : -1);
        boolean canduNow = type == ReactorType.CANDU && !Double.isNaN(moderatorTemp);
        readout.putDouble("ModTemp", canduNow ? moderatorTemp : -1);
        readout.putDouble("Setback", canduNow ? setback : 1);
        readout.putDouble("Tritium", canduNow ? tritium : -1);
        readout.putString("Coolant", rememberedCoolant.name());
        readout.putInt("CoolantPorts", coolantPorts.size());
        boolean cooled = type.coolantCooled();
        readout.putDouble("Flow", cooled ? core.flowAverage() : -1);
        readout.putDouble("FlowNeeded", cooled ? core.requiredFlow(type, core.thermalPower(), p) : 0);
        readout.putDouble("Outlet", cooled ? core.coolant().outletTemp() : 0);
        readout.putDouble("Quality", type == ReactorType.RBMK || type == ReactorType.CANDU ? core.coolant().exitQuality() : -1);
        readout.putDouble("OutletRoom", cooled ? outletRoom() : 1);
        StringBuilder on = new StringBuilder();
        for (OverrideMode o : overrides) on.append(on.isEmpty() ? "" : ",").append(o.name());
        readout.putString("Overrides", on.toString());
        readout.putBoolean("OrmInterlock", core.ormInterlocked());
        readout.putDouble("Tilt", core.tipGain());
        readout.putBoolean("Contained", containment.contained);
        readout.putInt("Volume", containment.volume());
        readout.putDouble("Rating", containment.rating);
        readout.putDouble("Hydrogen", containment.contained ? hydrogen / Math.max(1, containment.volume()) : -1);
        readout.putInt("FailedFuel", failedAssemblies);
        readout.putBoolean("Exploded", core.exploded());
        readout.putDouble("Void", core.voidFraction());
        readout.putBoolean("Voids", type.voidDollars(p) > 0);
        readout.putDouble("Restart", autoRestart && core.tripped() && core.xenonWait() == 0 ? Math.max(0, p.restartDelay - core.restartTimer()) : -1);
        readout.putDouble("Xenon", core.xenon() * p.xenonDollars);
        readout.putBoolean("XenonOn", p.xenonDollars > 0);
        readout.putBoolean("XenonRising", core.xenonRising(p));
        readout.putDouble("XenonWait", core.tripped() ? core.xenonWait() : 0);
    }

    /** Mean burnup of the assemblies in the reactor's channels, 0 to 1; NaN when no channel holds one. */
    private double meanBurnup() {
        double total = 0;
        int n = 0;
        for (ReactorRodBlockEntity rod : fuelRods) {
            FuelChannel ch = (FuelChannel) rod;
            if (!ch.cnaadditions$hasAssembly()) continue;
            total += ch.cnaadditions$burnup();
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
