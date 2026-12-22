package com.cnaadditions.reactor.control;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.coolant.CalandriaBlockEntity;
import com.cnaadditions.coolant.CoolantPortBlockEntity;
import com.cnaadditions.fuel.FuelAssemblyItem;
import com.cnaadditions.fuel.FuelChannel;
import com.cnaadditions.fuel.PortMode;
import com.cnaadditions.fuel.RefuellingPort;
import com.cnaadditions.pressure.PressureVessel;
import com.cnaadditions.pressure.PressureVesselBlock;
import com.cnaadditions.pressure.PressuriserBlockEntity;
import com.cnaadditions.pressure.ReliefValveBlockEntity;
import com.cnaadditions.pressure.SteamGeneratorBlockEntity;
import com.cnaadditions.pressure.SteamJet;
import com.cnaadditions.pebble.PebbleHopperBlock;
import net.minecraft.core.particles.ParticleTypes;
import com.cnaadditions.Registration;
import com.cnaadditions.reactor.physics.ControlRod;
import com.cnaadditions.reactor.physics.CoolantLoop;
import com.cnaadditions.reactor.physics.FluxSplit;
import com.cnaadditions.reactor.physics.Outage;
import com.cnaadditions.reactor.physics.OverrideMode;
import com.cnaadditions.reactor.physics.PrimaryLoop;
import com.cnaadditions.reactor.physics.SaltLoop;
import com.cnaadditions.msr.MsrPlant;
import com.cnaadditions.msr.SaltContent;
import com.cnaadditions.msr.SaltFeed;
import com.cnaadditions.msr.SaltFeedPortBlockEntity;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.antarcticgardens.cna.config.CNAConfig;
import org.antarcticgardens.cna.content.nuclear.reactor.fuelacceptor.ReactorFuelAcceptorBlockEntity;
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
        VESSEL_OPEN(false), NO_PRESSURISER(false), NO_PEBBLE_COLUMN(false), VESSEL_INCOMPLETE(false), SALT_LOOP_INCOMPLETE(false),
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
    private OutageShareBehaviour outageShare;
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
    /** Most Calandria Tanks counted as one vessel. */
    private static final int MAX_VESSEL_TANKS = 4096;
    private double moderatorLevel = 1;
    /** Each fuel channel's whole calandria (CANDU only): every tank joined to the ones it touches. */
    private List<List<CalandriaBlockEntity>> channelVessels = List.of();
    /** CANDU: the hottest Calandria Tank's temperature, the setback it causes (1 = none), and mean tritium, Ci/kg. */
    private double moderatorTemp = Double.NaN, setback = 1, tritium;
    private final List<CoolantPortBlockEntity> coolantPorts = new ArrayList<>();
    // PWR: the sealed vessel, the loop's pressure and the refuelling outage.
    private PressureVessel vessel = PressureVessel.NONE;
    private final PrimaryLoop loop = new PrimaryLoop();
    private Outage outage = new Outage();
    private final List<PressuriserBlockEntity> pressurisers = new ArrayList<>();
    private final List<ReliefValveBlockEntity> reliefValves = new ArrayList<>();
    /** Pebble bed: columns with a hopper over them and an outlet under them, and the channels in them. */
    private int pebbleColumns, pebbleChannels;
    /** Molten salt: the plant as last scanned (null when this is no molten salt reactor), and its fuel salt. */
    @Nullable
    private MsrPlant plant;
    private final SaltLoop salt = new SaltLoop();
    private boolean sparging;
    private int feedCooldown, leakCheckIn;
    /** The last salt model inputs, for the readout. */
    @Nullable
    private SaltLoop.Inputs lastSaltInputs;
    /** Channels the automatic refuelling ports reach. */
    private final List<ReactorRodBlockEntity> refuellable = new ArrayList<>();
    /** Assemblies the outage under way replaces: channel and burnup when chosen. */
    private final Map<BlockPos, Double> chosen = new HashMap<>();
    /** Where a running PWR's vessel came open, or where an unfinished one is open. */
    @Nullable
    private BlockPos breach, gap;
    /** Share of full power the loop made as heat last tick but could not pass on. */
    private double stuckHeat;
    private double coolantCarry;
    // Coolant flow this tick, mB: what the cold tanks hold, up to the most the core takes.
    private int flowMb;
    /** Pebble bed: its gas circuit's fittings, and those broken open while it was hot, letting air in. */
    private final Set<BlockPos> gasParts = new HashSet<>(), airHoles = new HashSet<>();
    private int fireTicks, fireCount;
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
        outageShare = new OutageShareBehaviour(this);
        outageShare.onlyActiveWhen(() -> type == ReactorType.PWR);
        behaviours.add(outageShare);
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

    /** Complete hopper-to-outlet columns a pebble bed's fuel flows through. */
    public int pebbleColumns() {
        return pebbleColumns;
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
        if (plant != null && salt.inLoop() > 0 && (--leakCheckIn <= 0 || rescanIn <= 1)) {
            leakCheckIn = 10;
            BlockPos hole = plant.missingPart(level);
            if (hole != null) leak(hole, p);
        }
        if (!frozen) checkGasCircuit(p); // before the rescan forgets a part that is gone
        if (structure == null || --rescanIn <= 0 || partsRemoved()) rescan(p);
        frozen = structure == null || structure.incomplete || !chunksTicking();
        if (!frozen) burnGraphite(p);
        // Read even while the reactor is not running, so the front panel follows the Override Panels at all times.
        if (!frozen) {
            overrides = activeOverrides(p);
            limitTargetSetting(p);
        }
        if (!frozen && status.operating) run(p);
        if (--syncIn <= 0) {
            syncIn = 10;
            updateReadout(p);
            sendData();
        }
    }

    /**
     * A pebble bed's Coolant Port, Pebble Hopper or Pebble Outlet gone while it is hot lets air at the graphite. Putting
     * a block back in the hole, or the core cooling, puts the fire out.
     */
    private void checkGasCircuit(Params p) {
        boolean hot = p.graphiteFires && core.thermalPower() > p.graphiteFireHeat;
        if (type == ReactorType.PEBBLE_BED && hot)
            for (BlockPos pos : gasParts)
                if (level.isLoaded(pos) && level.getBlockState(pos).isAir() && airHoles.add(pos)) {
                    core.forceTrip(TripReason.AIR_INGRESS);
                    setChanged();
                }
        if (airHoles.removeIf(pos -> !hot || level.isLoaded(pos) && !level.getBlockState(pos).canBeReplaced())) setChanged();
    }

    private void burnGraphite(Params p) {
        if (airHoles.isEmpty() || !(level instanceof ServerLevel server)) {
            fireTicks = 0;
            return;
        }
        BlockPos hole = airHoles.iterator().next();
        if (fireTicks % 10 == 0) for (BlockPos pos : airHoles) {
            server.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, 6, 0.3, 0.4, 0.3, 0.02);
            server.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 4, 0.3, 0.3, 0.3, 0.02);
        }
        if (++fireTicks < p.graphiteFireTicks) return;
        fireTicks = 0;
        setChanged();
        if (!containment.contained && p.explosionFallout) ReactorAccident.release(server, hole, 1, p);
        if (++fireCount % 3 != 0 || structure == null) return;
        structure.graphite.stream().filter(pos -> level.getBlockState(pos).getBlock() instanceof GraphiteBlock)
                .min(Comparator.comparingDouble(pos -> pos.distSqr(hole)))
                .ifPresent(pos -> level.setBlockAndUpdate(pos, Registration.RADIOACTIVE_GRAPHITE_DEBRIS.get().defaultBlockState()));
    }

    /** Where air is getting into a hot pebble bed. */
    public Set<BlockPos> airHoles() {
        return airHoles;
    }

    private boolean partsRemoved() {
        for (ReactorRodBlockEntity r : fuelRods) if (r.isRemoved()) return true;
        for (ControlRodBlockEntity r : controlRods) if (r.isRemoved()) return true;
        for (CoolantPortBlockEntity r : coolantPorts) if (r.isRemoved()) return true;
        for (PressuriserBlockEntity r : pressurisers) if (r.isRemoved()) return true;
        for (ReliefValveBlockEntity r : reliefValves) if (r.isRemoved()) return true;
        return type == ReactorType.PWR && breach == null && level.getGameTime() % 4 == 0 && vessel.firstGap(level) != null;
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
        if (s.moltenSalt()) {
            rescanMoltenSalt(s, p);
            return;
        }
        plant = null;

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
        panels.addAll(s.overridePanels);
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

    // ------------------------------------------------------------------ molten salt

    /**
     * A molten salt reactor: checks the plant, gives full worth to the control rods standing in its thimbles, and judges
     * the shutdown margin with the richest salt a Salt Feed Port allows, cold (the salt and graphite at freezing point).
     */
    private void rescanMoltenSalt(ReactorStructure s, Params p) {
        MsrPlant m = MsrPlant.scan(level, s, p);
        plant = m;
        Set<BlockPos> thimbles = new HashSet<>(m.thimbles);
        rodWorth = new double[controlRods.size()];
        List<ControlRod> allIn = new ArrayList<>();
        int inCore = 0;
        for (int i = 0; i < controlRods.size(); i++) {
            ControlRodBlockEntity rod = controlRods.get(i);
            boolean inThimble = thimbles.contains(rod.getBlockPos().below());
            rodWorth[i] = inThimble ? p.worth(rod.rodType()) : 0;
            if (inThimble) inCore++;
            allIn.add(new ControlRod(rod.rodType(), rodWorth[i], 1));
        }
        fuelNeighbours = new int[0][];
        coolantPorts.clear();
        channelTanks = List.of();
        channelVessels = List.of();
        pebbleColumns = 0;
        moderation = m.valid() ? 1 : 0;
        if (m.valid()) {
            double kWorst = Math.max(p.msrK(p.msrMaxConcentration, 0, 0), salt.kInfinity(p)) * SaltLoop.leakage(m.meanSide(), p);
            double cold = p.beta * (p.msrSaltCoefficient + p.msrGraphiteCoefficient) * (p.msrFreezeTemp - p.msrReferenceTemp());
            double rho = (kWorst - 1) / kWorst + cold;
            for (ControlRod r : allIn) rho -= r.worth;
            shutdownMargin = -rho;
            for (BlockPos pos : m.feeds) if (level.getBlockEntity(pos) instanceof SaltFeedPortBlockEntity port) port.link(worldPosition);
        } else {
            shutdownMargin = 0;
        }
        ReactorType newType = m.valid() ? ReactorType.MOLTEN_SALT : ReactorType.UNCLASSIFIED;
        if (newType != type) {
            if (status.operating && !core.tripped() && core.power() > 1e-3) core.forceTrip(TripReason.CORE_CHANGED);
            type = newType;
            setChanged();
        }
        panels.clear();
        panels.addAll(s.overridePanels);
        containment = m.valid() ? Containment.scan(level, worldPosition, p) : Containment.NONE;

        Status before = status;
        if (!primary.equals(worldPosition)) status = Status.SECONDARY;
        else if (!m.valid()) status = switch (m.problem) {
            case VESSEL_SHAPE, VESSEL_SIZE, VESSEL_GAP, VESSEL_INTERIOR, THIMBLE_PLACE -> Status.VESSEL_INCOMPLETE;
            default -> Status.SALT_LOOP_INCOMPLETE;
        };
        else if (inCore == 0) status = Status.NO_CONTROL_RODS;
        else if (shutdownMargin < requiredShutdownMargin(p)) status = Status.LOW_SHUTDOWN_MARGIN;
        else if (!status.operating) status = core.tripped() ? Status.TRIPPED : Status.SHUT_DOWN;
        owned.clear();
        if (!status.operating) for (ControlRodBlockEntity rod : controlRods) rod.update(rod.insertion(), ControlRodBlockEntity.Drive.IDLE);
        if (before != status) setChanged();
    }

    /**
     * One tick of a molten salt reactor: the salt model with what the world gives it (pumps, heaters, the plug's fan,
     * the exchangers' coolant salt, helium), then the core with the salt's reactivity, then the results back into the
     * world. A vessel past its temperature limit fails and the salt leaks.
     */
    private void runMoltenSalt(Params p) {
        if (plant == null || !plant.valid()) return;
        ReactorCore.Inputs in = new ReactorCore.Inputs();
        List<ControlRod> rods = readRods();
        in.rods = rods;
        in.overrides.addAll(overrides);
        in.targetPower = readTarget(p);
        in.scramSignal = scramSignal();
        in.autoRestart = autoRestart;
        in.type = type;
        if (feedCooldown > 0) feedCooldown--;

        double rated = plant.ratedHeat(baseRodHeat(), p);
        SaltLoop.Inputs si = plant.inputs(level, core.thermalPower(), core.power() * (1 - p.decayFraction()), in.targetPower > 0,
                !core.fuelLimited(p), rated, p);
        salt.step(si, p);
        lastSaltInputs = si;
        sparging = salt.filled() && salt.flow() > 0.05 && !plant.spargerTanks(level).isEmpty();
        plant.apply(level, salt, core, sparging, p);

        double fill = plant.coreVolume > 0 ? salt.coreSalt(si) / plant.coreVolume : 0;
        double k = salt.kInfinity(p) * SaltLoop.leakage(plant.meanSide(), p);
        if (fill > 0.01 && k > 0) {
            in.fuelledRods = Math.max(1, (int) Math.round(plant.channels * fill));
            in.fuelKSum = k * (0.5 + 0.5 * fill) * (in.fuelledRods + p.leakageRods);
        }
        in.saltRho = salt.reactivity(p);
        // The fuel's k is reckoned with the Sparger running; without it xenon builds up to its full worth.
        in.xenonReference = Math.min(p.msrSpargedXenonDollars, p.xenonDollars);
        in.xenonStripping = sparging ? SaltLoop.xenonStripping(p) : 0;
        in.saltFilled = salt.filled() && !salt.frozen(p);
        in.saltInlet = salt.inletTemp();
        in.saltOutlet = salt.outletTemp();
        in.saltFlow = salt.flow();

        core.step(in, p);
        lastInputs = in;
        lastRods = rods;
        for (int i = 0; i < rods.size(); i++) {
            ControlRod rod = rods.get(i);
            ControlRodBlockEntity.Drive drive = core.tripped() ? ControlRodBlockEntity.Drive.SCRAM
                    : rod.automatic() ? ControlRodBlockEntity.Drive.AUTOMATIC : ControlRodBlockEntity.Drive.MANUAL;
            controlRods.get(i).update(rod.insertion, drive);
        }
        if (salt.inLoop() > 0 && salt.outletTemp() > p.msrVesselLimit && level instanceof ServerLevel) {
            // The vessel wall gives way where it is weakest: at a random point of its shell.
            List<BlockPos> walls = new ArrayList<>(plant.shell);
            BlockPos hole = walls.get(level.random.nextInt(walls.size()));
            level.removeBlock(hole, false);
            leak(hole, p);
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
     * A block that held fuel salt is gone: the salt in the loop pours out of the hole and freezes into Frozen Fuel Salt,
     * taking its share of the fuel with it, and its fission gas escapes unless a containment building holds it.
     */
    private void leak(BlockPos hole, Params p) {
        double u233 = salt.u233(), u235 = salt.u235(), u238 = salt.u238(), thorium = salt.thorium();
        double products = salt.fissionProducts(), pa = salt.protactinium();
        double lost = salt.leak(salt.inLoop());
        core.forceTrip(TripReason.SALT_DRAINED);
        setChanged();
        if (lost <= 0 || !(level instanceof ServerLevel server)) return;
        MsrPlant.spill(level, hole, new SaltContent(lost, u233 - salt.u233(), u235 - salt.u235(), u238 - salt.u238(),
                thorium - salt.thorium(), products - salt.fissionProducts(), pa - salt.protactinium()));
        if (!containment.contained && p.explosionFallout) ReactorAccident.release(server, hole, 4 + lost / 1000, p);
        structure = null; // rescan what is left next tick
    }

    /** True for a molten salt reactor that asks for fissile make-up at its Salt Feed Ports. */
    public boolean msrWantsFissile() {
        return type == ReactorType.MOLTEN_SALT && status.operating && core.fuelLimited(CnaConfig.params());
    }

    /**
     * An item offered to a Salt Feed Port. Salt goes into the pool while the Drain Tanks can hold all of it. A capsule goes
     * in only while the core asks for fissile make-up (or is not running), at most one every {@link Params#portSwapInterval}
     * seconds, and never past {@link Params#msrMaxConcentration}. Returns whether it was (or would be) taken.
     */
    public boolean msrFeed(ItemStack stack, boolean simulate) {
        if (type != ReactorType.MOLTEN_SALT || plant == null || !plant.valid() || !status.operating) return false;
        // Frozen Fuel Salt with a record goes back as it was, while the Drain Tanks can hold it.
        SaltContent back = stack.is(Registration.FROZEN_FUEL_SALT.get().asItem()) ? stack.get(Registration.SALT_CONTENT.get()) : null;
        if (back != null) {
            if (salt.salt() + back.mb() > plant.drainCapacity + 1e-6) return false;
            if (!simulate) {
                salt.addBack(back.mb(), back.u233(), back.u235(), back.u238(), back.thorium(), back.fissionProducts(), back.pa());
                setChanged();
            }
            return true;
        }
        SaltFeed f = SaltFeed.of(stack);
        if (f == null) return false;
        Params p = CnaConfig.params();
        if (f.capsule() && f.thorium() > 0) {
            // Thorium tetrafluoride: up to what thorium salt carries.
            if (salt.salt() <= 0 || salt.thorium() + f.thorium() > salt.salt() / 1000) return false;
            if (!simulate) {
                salt.addThorium(f.thorium());
                setChanged();
            }
            return true;
        }
        if (!f.capsule()) {
            if (salt.salt() + f.mb() > plant.drainCapacity) return false;
            if (!simulate) {
                salt.addSalt(f.mb(), f.u233(), f.u235(), f.u238(), f.thorium());
                setChanged();
            }
            return true;
        }
        if (feedCooldown > 0 || salt.salt() <= 0) return false;
        double after = (salt.u233() + f.u233() + p.msrU235Worth * (salt.u235() + f.u235())) / (salt.salt() / 1000);
        if (after > p.msrMaxConcentration) return false;
        boolean running = salt.filled() && !core.tripped() && core.power() > 1e-3;
        if (running && !core.fuelLimited(p)) return false;
        if (!simulate) {
            salt.addFissile(f.u233(), f.u235(), f.u238());
            feedCooldown = (int) Math.round(p.portSwapInterval * 20);
            setChanged();
        }
        return true;
    }

    public SaltLoop salt() {
        return salt;
    }

    @Nullable
    public MsrPlant plant() {
        return plant;
    }

    /** True while a molten salt core's Sparger sweeps its xenon out. */
    public boolean sparging() {
        return sparging;
    }

    /** The control rods as the core sees them: their insertion and worth, and the target their own redstone sets. */
    private List<ControlRod> readRods() {
        List<ControlRod> rods = new ArrayList<>(controlRods.size());
        for (int i = 0; i < controlRods.size(); i++) {
            ControlRodBlockEntity be = controlRods.get(i);
            ControlRod rod = new ControlRod(be.rodType(), rodWorth[i], be.insertion());
            int signal = level.getBestNeighborSignal(be.getBlockPos());
            if (signal > 0) rod.manualTarget = (signal - 1) / 14.0;
            rods.add(rod);
        }
        return rods;
    }

    /** The front panel goes to 100 percent, and past it only while an Overpower panel is on. */
    private void limitTargetSetting(Params p) {
        int max = targetMax(overrides.contains(OverrideMode.OVERPOWER), p);
        targetSetting.between(0, max);
        if (targetSetting.getValue() > max) targetSetting.setValue(max);
    }

    private static int targetMax(boolean overpower, Params p) {
        return overpower ? (int) Math.round(p.overpowerLimit * 100) : 100;
    }

    /** Redstone on top: strength / 15 of full power, or of the Overpower limit while that override is on; else the setting. */
    private double readTarget(Params p) {
        int setpoint = level.getSignal(worldPosition.above(), Direction.UP);
        double top = overrides.contains(OverrideMode.OVERPOWER) ? p.overpowerLimit : 1;
        return setpoint > 0 ? setpoint / 15.0 * top : targetSetting.getValue() / 100.0;
    }

    /** Redstone on any other face is SCRAM. Panels are not SCRAM inputs: their own redstone only switches them on. */
    private boolean scramSignal() {
        for (Direction d : Direction.values()) {
            if (d != Direction.UP && level.getSignal(worldPosition.relative(d), d) > 0
                    && !(level.getBlockEntity(worldPosition.relative(d)) instanceof OverridePanelBlockEntity)) return true;
        }
        return false;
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
        // A gas-cooled graphite core is a pebble bed: its fuel must be able to flow through it.
        pebbleColumns = 0;
        pebbleChannels = 0;
        for (BlockPos hopper : s.pebbleHoppers) {
            if (!com.cnaadditions.pebble.PebbleColumn.complete(level, hopper)) continue;
            pebbleColumns++;
            pebbleChannels += com.cnaadditions.pebble.PebbleColumn.below(level, hopper).size();
        }
        if (newType == ReactorType.PEBBLE_BED && pebbleColumns == 0) {
            if (type == ReactorType.PEBBLE_BED && core.thermalPower() > 0.005) {
                // Still hot: it stays a pebble bed (its decay heat needs its gas) until it has cooled.
            } else {
                newType = ReactorType.UNCLASSIFIED;
                problem = Status.NO_PEBBLE_COLUMN;
            }
        }
        // Air getting in: it stays a pebble bed, so its core goes on being worked out and cools.
        if (type == ReactorType.PEBBLE_BED && !airHoles.isEmpty()) {
            newType = ReactorType.PEBBLE_BED;
            problem = null;
        }
        // Keep the old list while air is getting in, and until this core is something else when cold.
        if (newType == ReactorType.PEBBLE_BED) {
            gasParts.clear();
            for (CoolantPortBlockEntity port : coolantPorts) gasParts.add(port.getBlockPos());
            for (BlockPos hopper : s.pebbleHoppers) if (level.getBlockState(hopper).getBlock() instanceof PebbleHopperBlock) gasParts.add(hopper);
            for (BlockPos hopper : s.pebbleHoppers) {
                var column = com.cnaadditions.pebble.PebbleColumn.below(level, hopper);
                if (!column.isEmpty() && com.cnaadditions.pebble.PebbleColumn.outlet(level, column) != null)
                    gasParts.add(column.getLast().getBlockPos().below());
            }
        } else if (core.thermalPower() <= p.graphiteFireHeat) {
            gasParts.clear();
        }
        gap = null;
        pressurisers.clear();
        reliefValves.clear();
        refuellable.clear();
        if (problem == null && newType == ReactorType.UNCLASSIFIED && (s.hasVessel || !s.pressurisers.isEmpty() || type == ReactorType.PWR)) {
            problem = classifyVessel(s, mixed, p);
            if (problem == null) newType = ReactorType.PWR;
        }
        if (newType == ReactorType.PWR && type != ReactorType.PWR) {
            loop.set(PrimaryLoop.ATMOSPHERIC);
            loop.flush();
            outage = new Outage();
            chosen.clear();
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
        channelVessels = tanks.stream().map(this::vessel).toList();
        if (newType != type) {
            if (status.operating && !core.tripped() && core.power() > 1e-3) core.forceTrip(TripReason.CORE_CHANGED);
            type = newType;
            coolantCarry = 0;
            setChanged();
        }
        return problem;
    }

    // ------------------------------------------------------------------ PWR: vessel, pressure and outages

    /**
     * Recognises a PWR-style core: a vessel sealed around the fuel channels, a Pressuriser, and water in the Coolant Ports. A
     * core that was running stays a PWR when its vessel comes open, until it has cooled: its decay heat does not go away
     * with its water. Returns what is missing, or null.
     */
    @Nullable
    private Status classifyVessel(ReactorStructure s, boolean mixed, Params p) {
        for (BlockPos pos : s.pressurisers) if (level.getBlockEntity(pos) instanceof PressuriserBlockEntity be) pressurisers.add(be);
        for (BlockPos pos : s.reliefValves) if (level.getBlockEntity(pos) instanceof ReliefValveBlockEntity be
                && !(level.getBlockEntity(be.guarded()) instanceof SteamGeneratorBlockEntity)) reliefValves.add(be);
        Set<ReactorRodBlockEntity> reached = new LinkedHashSet<>();
        for (BlockPos pos : s.refuellingPorts)
            if (level.getBlockEntity(pos) instanceof ReactorFuelAcceptorBlockEntity port && RefuellingPort.mode(port) == PortMode.AUTO_SWAP)
                for (List<ReactorRodBlockEntity> line : RefuellingPort.lines(port)) reached.addAll(line);
        refuellable.addAll(reached);

        PressureVessel scanned = PressureVessel.scan(level, s);
        boolean hot = type == ReactorType.PWR && (core.thermalPower() > 0.005 || loop.pressure() > PrimaryLoop.SAFE);
        if (!scanned.sealed || pressurisers.isEmpty()) {
            gap = scanned.leak;
            if (hot) {
                if (breach == null) open(gap != null ? gap : worldPosition, p);
                return null;
            }
            vessel = PressureVessel.NONE;
            breach = null;
            return scanned.sealed ? Status.NO_PRESSURISER : Status.VESSEL_OPEN;
        }
        vessel = scanned;
        breach = null;
        if (hot) return null;
        if (mixed) return Status.MIXED_COOLANT;
        if (coolantPorts.isEmpty() || rememberedCoolant == Coolant.NONE) return Status.NO_COOLANT;
        return rememberedCoolant == Coolant.WATER ? null : Status.WRONG_COOLANT;
    }

    /** The vessel has come open: its water flashes to steam and blows out of the hole, and the core trips. */
    private void open(BlockPos hole, Params p) {
        breach = hole.immutable();
        loop.flush();
        double bar = loop.pressure();
        if (bar <= PrimaryLoop.SAFE || !(level instanceof ServerLevel server)) return;
        SteamJet.blowdown(server, hole, vessel.outward(hole), bar / p.nominalPressure, p.steamDamage);
        for (CoolantPortBlockEntity port : coolantPorts) port.takeCold(CoolantPortBlockEntity.CAPACITY);
        if (failedAssemblies > 0 && p.explosionFallout) ReactorAccident.release(server, hole, 10, p);
        core.forceTrip(TripReason.LOW_PRESSURE);
    }

    /** What the Coolant Ports carry: for a pebble bed the gas in them (neon or helium), else the type's own coolant. */
    private Coolant loopCoolant() {
        return type == ReactorType.PEBBLE_BED && rememberedCoolant.isNobleGas() ? rememberedCoolant : type.coolant;
    }

    /** The controller itself was broken. */
    void broken() {
        if (type == ReactorType.PWR && breach == null) open(worldPosition, CnaConfig.params());
    }

    /** True when breaking the block at pos would open this reactor's vessel under pressure. */
    public boolean holdsPressure(BlockPos pos) {
        if (type != ReactorType.PWR || breach != null || loop.pressure() <= PrimaryLoop.SAFE) return false;
        return pos.equals(worldPosition) || vessel.shell.contains(pos) || pressurisers.stream().anyMatch(b -> b.getBlockPos().equals(pos));
    }

    /** Pressure of a PWR's loop, bar. */
    public double pressure() {
        return loop.pressure();
    }

    public PrimaryLoop loop() {
        return loop;
    }

    public Outage outage() {
        return outage;
    }

    public PressureVessel vessel() {
        return vessel;
    }

    /** Where a running PWR's vessel is open, or null. */
    @Nullable
    public BlockPos breach() {
        return breach;
    }

    /** True when fuel may be moved: always, except in a PWR whose vessel is closed. */
    public boolean openForFuel() {
        return type != ReactorType.PWR || (outage.phase() == Outage.Phase.REFUEL && loop.pressure() < PrimaryLoop.SAFE);
    }

    /** True for an assembly the outage under way is to replace. */
    public boolean chosenForOutage(BlockPos channel) {
        return chosen.containsKey(channel);
    }

    /** Sets how much of the fuel each outage replaces, in percent. */
    public void setOutageShare(int percent) {
        outageShare.setValue(percent);
    }

    /** Before the physics step: runs the outage, and holds the power at zero unless the loop is closed and at pressure. */
    private void preparePwr(ReactorCore.Inputs in, Params p) {
        in.pressure = loop.pressure();
        chosen.entrySet().removeIf(e -> !(level.getBlockEntity(e.getKey()) instanceof ReactorRodBlockEntity rod)
                || (((FuelChannel) rod).cnaadditions$hasAssembly() && ((FuelChannel) rod).cnaadditions$burnup() < e.getValue() - 0.01));
        Outage.Inputs o = new Outage.Inputs();
        o.stopped = in.targetPower <= 0;
        o.fuelled = in.fuelledRods;
        for (ReactorRodBlockEntity rod : fuelRods) if (!((FuelChannel) rod).cnaadditions$hasAssembly()) o.empty++;
        o.pending = chosen.size();
        o.power = core.power();
        o.decayHeat = core.decayHeat();
        o.pressure = loop.pressure();
        double most = 0;
        List<ReactorRodBlockEntity> worn = replaceable();
        for (ReactorRodBlockEntity rod : worn) most = Math.max(most, ((FuelChannel) rod).cnaadditions$burnup());
        o.needsFuel = breach == null && !worn.isEmpty() && (core.fuelLimited(p) || most >= p.dischargeBurnup);
        if (outage.step(o, p)) {
            chosen.clear();
            worn.sort(Comparator.comparingDouble((ReactorRodBlockEntity rod) -> ((FuelChannel) rod).cnaadditions$burnup()).reversed());
            int n = Outage.batch(in.fuelledRods, outageShare.getValue() / 100.0);
            for (ReactorRodBlockEntity rod : worn.subList(0, Math.min(n, worn.size())))
                chosen.put(rod.getBlockPos(), ((FuelChannel) rod).cnaadditions$burnup());
        }
        boolean cold = core.power() < 1e-3 && loop.pressure() < p.startPressure;
        if (outage.phase() != Outage.Phase.NONE || cold || breach != null) in.targetPower = 0;
    }

    /**
     * Keeps the excess of fresh fuel in the water rather than on the rods, with Boric Acid from the Pressurisers. With
     * none in them nothing changes. Boron goes in only at steady power; it can always be diluted out again.
     */
    private void doseBoron(ReactorCore.Inputs in, List<ControlRod> rods, Params p) {
        if (breach != null || core.tripped() || in.targetPower <= 0 || outage.phase() != Outage.Phase.NONE) return;
        if (rods.stream().noneMatch(ControlRod::automatic)) return;
        boolean steady = core.power() >= 0.95 * in.targetPower;
        if (loop.dose(ReactorCore.heldByRods(rods, p), steady, true, p)) {
            for (PressuriserBlockEntity be : pressurisers) {
                if (be.acid().extractItem(0, 1, false).isEmpty()) continue;
                loop.addAcid(fuelRods.size(), p);
                break;
            }
        }
    }

    /** Assemblies an outage could usefully replace: fuel (not blankets) in reach of a port, at least 5% burnt. */
    private List<ReactorRodBlockEntity> replaceable() {
        List<ReactorRodBlockEntity> list = new ArrayList<>();
        for (ReactorRodBlockEntity rod : refuellable) {
            if (rod.isRemoved()) continue;
            FuelChannel ch = (FuelChannel) rod;
            if (ch.cnaadditions$hasAssembly() && !FuelAssemblyItem.isBlanket(ch.cnaadditions$assembly()) && ch.cnaadditions$burnup() >= 0.05) list.add(rod);
        }
        return list;
    }

    /** After the coolant has moved: the loop's pressure, the Relief Valves, a burst, and whoever is inside the vessel. */
    private void runLoop(Params p) {
        PrimaryLoop.Inputs l = new PrimaryLoop.Inputs();
        for (PressuriserBlockEntity be : pressurisers) {
            int heat = be.heatLevel();
            if (heat >= 2) l.superheated++;
            else if (heat == 1) l.heated++;
        }
        List<ReliefValveBlockEntity> working = new ArrayList<>();
        for (ReliefValveBlockEntity valve : reliefValves) if (!valve.blocked()) working.add(valve);
        l.channels = fuelRods.size();
        l.flowShare = core.coreFlow() / Math.max(1e-6, fuelRods.size() * p.pwrCirculation);
        l.stuckHeat = stuckHeat;
        l.valves = working.size();
        l.depressurise = outage.depressurising();
        l.breached = breach != null;
        loop.step(l, p);
        if (loop.relieving()) for (ReliefValveBlockEntity valve : working) {
            valve.vent();
            loseWater((int) Math.round(p.reliefWater));
        }
        if (loop.pressure() > PrimaryLoop.SAFE && vessel.bounds != null && level.getGameTime() % 10 == 0) {
            float damage = (float) (p.pressureDamage * loop.pressure() / p.nominalPressure);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, vessel.bounds))
                if (vessel.interior.contains(e.blockPosition()) || vessel.interior.contains(BlockPos.containing(e.getEyePosition())))
                    e.hurt(SteamJet.source((ServerLevel) level, SteamJet.PRESSURE), damage);
        }
        if (loop.burst()) burst(p);
    }

    private void loseWater(int mb) {
        for (CoolantPortBlockEntity port : coolantPorts) if (mb > 0) mb -= port.takeCold(mb).getAmount();
    }

    /** Too much pressure: the vessel wall gives way somewhere. The channels, rods and controller stand, but the water is gone. */
    private void burst(Params p) {
        double bar = loop.pressure();
        loop.set(PrimaryLoop.ATMOSPHERIC);
        loop.flush();
        for (CoolantPortBlockEntity port : coolantPorts) port.takeCold(CoolantPortBlockEntity.CAPACITY);
        core.forceTrip(TripReason.LOW_PRESSURE);
        List<BlockPos> wall = new ArrayList<>();
        for (BlockPos pos : vessel.shell) if (level.getBlockState(pos).getBlock() instanceof PressureVesselBlock) wall.add(pos);
        if (wall.isEmpty()) return;
        BlockPos at = wall.get(level.random.nextInt(wall.size()));
        double radius = Math.min(p.burstMax, (1 + p.burstPerRootChannel * Math.sqrt(fuelRods.size())) * Math.sqrt(bar / p.nominalPressure));
        double limit = meltdownHeat(p) * p.claddingLimit;
        boolean contaminated = failedAssemblies > 0 || fuelRods.stream().anyMatch(r -> r.heat > limit);
        if (p.explosionDamage) {
            wall.sort(Comparator.comparingDouble(pos -> pos.distSqr(at)));
            for (BlockPos pos : wall.subList(0, Math.min(wall.size(), 1 + fuelRods.size() / 8))) level.removeBlock(pos, false);
        }
        Set<BlockPos> keep = new HashSet<>(owned);
        for (ControlRodBlockEntity rod : controlRods) keep.add(rod.getBlockPos());
        keep.add(worldPosition);
        ReactorAccident.pressureBurst((ServerLevel) level, Vec3.atCenterOf(at), keep, containment, radius, contaminated, p);
        structure = null; // rescan what is left next tick
    }

    private void run(Params p) {
        if (type == ReactorType.MOLTEN_SALT) {
            runMoltenSalt(p);
            return;
        }
        ReactorCore.Inputs in = new ReactorCore.Inputs();
        double sum = 0, hottest = 0, moderatedKSum = 0, levels = 0;
        boolean candu = type == ReactorType.CANDU && channelTanks.size() == fuelRods.size();
        for (int i = 0; i < fuelRods.size(); i++) {
            ReactorRodBlockEntity rod = fuelRods.get(i);
            sum += rod.heat;
            hottest = Math.max(hottest, rod.heat);
            double level = candu ? moderatorLevel(channelVessels.get(i)) : 1;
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

        List<ControlRod> rods = readRods();
        in.rods = rods;

        in.overrides.addAll(overrides);
        in.targetPower = readTarget(p);
        // CANDU setback: a hot moderator lowers the target, never trips. Power comes back by itself as it cools.
        setback = candu ? p.setback(hottestModerator(p)) : 1;
        in.targetPower *= setback;
        in.scramSignal = scramSignal();
        in.autoRestart = autoRestart;
        in.type = type;
        if (type == ReactorType.PWR) preparePwr(in, p);
        if (type.coolantCooled()) {
            in.cooledChannels = fuelRods.size();
            in.portFlow = drawCoolant(p);
            in.outletRoom = outletRoom();
        }

        if (type == ReactorType.PWR) in.boron = loop.boron();
        core.step(in, p);
        lastInputs = in;
        lastRods = rods;
        if (type == ReactorType.PWR) doseBoron(in, rods, p);

        for (int i = 0; i < rods.size(); i++) {
            ControlRod rod = rods.get(i);
            ControlRodBlockEntity.Drive drive = core.tripped() ? ControlRodBlockEntity.Drive.SCRAM
                    : rod.automatic() ? ControlRodBlockEntity.Drive.AUTOMATIC : ControlRodBlockEntity.Drive.MANUAL;
            controlRods.get(i).update(rod.insertion, drive);
        }
        addHeatAndBurnFuel(rods, in.fuelledRods, p);
        if (type.coolantCooled()) coolWithCoolant(p);
        if (candu) heatModerator(p);
        if (type == ReactorType.PWR) runLoop(p);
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
        double perChannel = baseRodHeat() * type.heatMultiplier(p, loopCoolant()) * core.thermalPower();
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

    /** All the tanks joined to a channel's own: the heavy water in them is one body, as it flows between them. */
    private List<CalandriaBlockEntity> vessel(List<CalandriaBlockEntity> mine) {
        Set<CalandriaBlockEntity> found = new LinkedHashSet<>(mine);
        List<CalandriaBlockEntity> queue = new ArrayList<>(found);
        for (int i = 0; i < queue.size() && found.size() < MAX_VESSEL_TANKS; i++)
            for (Direction d : Direction.values())
                if (level.getBlockEntity(queue.get(i).getBlockPos().relative(d)) instanceof CalandriaBlockEntity next && found.add(next))
                    queue.add(next);
        return List.copyOf(found);
    }

    /**
     * Heavy water level of a channel's calandria, 0 to 1: everything in it against the share that counts as full. It is
     * measured over the whole vessel, not the tanks beside the channel, so water circulating through a cooling loop
     * (lower where it is drawn out than where it comes back) does not read as lost moderator.
     */
    private static double moderatorLevel(List<CalandriaBlockEntity> vessel) {
        if (vessel.isEmpty()) return 0;
        double total = 0;
        for (CalandriaBlockEntity t : vessel) total += t.isRemoved() ? 0 : t.level();
        return Math.min(1, total / (vessel.size() * CnaConfig.params().calandriaFullShare));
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
        double perRodFull = baseRodHeat() * type.heatMultiplier(p, loopCoolant());
        double meltdown = meltdownHeat(p);
        int channels = Math.max(1, fuelRods.size());
        CoolantLoop.State s = core.coolant();
        double cap = CoolantLoop.capacity(type, core.coreFlow() / channels, p) * perRodFull;
        double taken = 0;
        for (ReactorRodBlockEntity rod : fuelRods) {
            double want = CoolantLoop.rodRemoval(rod.heat, perRodFull, meltdown, s);
            double removed = want < 0 ? (cap > 0 ? want : 0) : Math.min(want, cap);
            double passive = CoolantLoop.passiveRemoval(type, rod.heat, perRodFull, meltdown, p);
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
        // A hole in a PWR's vessel: the hot water boils away through it, and has to be made up.
        if (breach != null) {
            loseWater(hotMb);
            stuckHeat = 0;
            flowMb = 0;
            return;
        }
        int left = Math.min(hotMb, room);
        stuckHeat = type == ReactorType.PWR ? (hotMb - left) / (p.pwrCirculation * channels) : 0;
        boolean contaminated = failedAssemblies > 0;
        List<CoolantPortBlockEntity> order = new ArrayList<>(coolantPorts);
        order.sort(Comparator.comparingInt(CoolantPortBlockEntity::coldAmount).reversed());
        int moved = 0;
        for (CoolantPortBlockEntity port : order) if (left - moved > 0) moved += port.takeCold(left - moved).getAmount();
        order.sort(Comparator.comparingInt(CoolantPortBlockEntity::hotRoom).reversed());
        Coolant hot = loopCoolant();
        for (CoolantPortBlockEntity port : order) if (moved > 0) moved -= port.putHot(hot, moved, contaminated);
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

    /** Overrides switched on by redstone-powered Operator Override Panels standing against any part of the reactor. */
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
        if (type == ReactorType.MOLTEN_SALT || salt.salt() > 0) {
            CompoundTag m = new CompoundTag();
            salt.save(m);
            tag.put("Salt", m);
        }
        if (type == ReactorType.PWR) {
            CompoundTag l = new CompoundTag();
            loop.save(l);
            outage.save(l);
            net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
            for (Map.Entry<BlockPos, Double> e : chosen.entrySet()) {
                CompoundTag t = new CompoundTag();
                t.putLong("Pos", e.getKey().asLong());
                t.putDouble("Burnup", e.getValue());
                list.add(t);
            }
            l.put("Chosen", list);
            if (breach != null) l.putLong("Breach", breach.asLong());
            tag.put("Pwr", l);
        }
        if (!gasParts.isEmpty()) tag.putLongArray("GasParts", gasParts.stream().mapToLong(BlockPos::asLong).toArray());
        if (!airHoles.isEmpty()) tag.putLongArray("AirHoles", airHoles.stream().mapToLong(BlockPos::asLong).toArray());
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
        gasParts.clear();
        for (long at : tag.getLongArray("GasParts")) gasParts.add(BlockPos.of(at));
        airHoles.clear();
        for (long at : tag.getLongArray("AirHoles")) airHoles.add(BlockPos.of(at));
        if (tag.contains("Salt")) salt.load(tag.getCompound("Salt"));
        if (tag.contains("Pwr")) {
            CompoundTag l = tag.getCompound("Pwr");
            loop.load(l);
            outage.load(l);
            chosen.clear();
            for (net.minecraft.nbt.Tag t : l.getList("Chosen", net.minecraft.nbt.Tag.TAG_COMPOUND))
                chosen.put(BlockPos.of(((CompoundTag) t).getLong("Pos")), ((CompoundTag) t).getDouble("Burnup"));
            breach = l.contains("Breach") ? BlockPos.of(l.getLong("Breach")) : null;
        }
        if (clientPacket && tag.contains("Readout")) {
            CompoundTag r = tag.getCompound("Readout");
            for (String key : r.getAllKeys()) readout.put(key, r.get(key).copy());
            // The client draws the front panel's scroll screen, so it needs the same limit.
            boolean overpower = readout.getString("Overrides").contains(OverrideMode.OVERPOWER.name());
            targetSetting.between(0, targetMax(overpower, CnaConfig.params()));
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
        readout.putDouble("Boron", type == ReactorType.PWR ? loop.boron() : 0);
        readout.putBoolean("AirIn", !airHoles.isEmpty());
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
        readout.putString("Coolant", type == ReactorType.PWR ? type.coolant.name() : rememberedCoolant.name());
        boolean pebbles = type == ReactorType.PEBBLE_BED;
        readout.putInt("PebbleColumns", pebbleColumns);
        readout.putInt("LooseChannels", pebbles ? Math.max(0, fuelRods.size() - pebbleChannels) : 0);
        readout.putDouble("GasSetback", pebbles ? core.gasSetback() : 1);
        readout.putBoolean("Runback", pebbles && core.runningBack());
        boolean pwr = type == ReactorType.PWR;
        readout.putDouble("Pressure", pwr ? loop.pressure() : -1);
        readout.putString("Outage", pwr ? outage.phase().name() : "");
        readout.putInt("Pending", chosen.size());
        readout.putBoolean("Pressurising", pwr && breach == null && outage.phase() == Outage.Phase.NONE && loop.pressure() < p.startPressure);
        readout.putBoolean("Heated", pressurisers.stream().anyMatch(b -> !b.isRemoved() && b.heatLevel() > 0));
        readout.putInt("ReliefValves", (int) reliefValves.stream().filter(v -> !v.isRemoved() && !v.blocked()).count());
        readout.putBoolean("AutoRefuel", !refuellable.isEmpty());
        BlockPos hole = breach != null ? breach : gap;
        readout.putString("Gap", hole == null ? "" : hole.toShortString());
        readout.putBoolean("Breached", breach != null);
        if (pwr) for (PressuriserBlockEntity be : pressurisers) if (!be.isRemoved()) be.show(loop.pressure());
        readout.putInt("CoolantPorts", coolantPorts.size());
        boolean cooled = type.coolantCooled();
        readout.putDouble("Flow", cooled ? core.flowAverage() : -1);
        readout.putDouble("FlowNeeded", cooled ? core.requiredFlow(type, core.thermalPower(), p) : 0);
        readout.putDouble("Outlet", cooled ? core.coolant().outletTemp() : 0);
        readout.putDouble("Quality", type == ReactorType.RBMK || type == ReactorType.CANDU || pwr ? core.coolant().exitQuality() : -1);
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
        readout.putBoolean("Voids", type.voidDollars(p) != 0);
        readout.putDouble("Restart", autoRestart && core.tripped() && core.xenonWait() == 0 ? Math.max(0, p.restartDelay - core.restartTimer()) : -1);
        readout.putDouble("Xenon", core.xenon() * p.xenonDollars);
        readout.putBoolean("XenonOn", p.xenonDollars > 0);
        readout.putBoolean("XenonRising", core.xenonRising(p));
        readout.putDouble("XenonWait", core.tripped() ? core.xenonWait() : 0);
        saltReadout(p);
    }

    /** A molten salt plant's state: its salt, temperatures, plug, gas and heaters; or what is wrong with its build. */
    private void saltReadout(Params p) {
        MsrPlant m = plant;
        readout.putString("MsrProblem", m == null || m.valid() ? "" : m.problem.name());
        readout.putString("MsrProblemAt", m == null || m.problemAt == null ? "" : m.problemAt.toShortString());
        if (m == null || !m.valid()) return;
        readout.putString("SaltPhase", salt.phase().name());
        readout.putDouble("SaltInlet", salt.inletTemp());
        readout.putDouble("SaltOutlet", salt.outletTemp());
        readout.putDouble("SaltGraphite", salt.graphiteTemp());
        readout.putDouble("SaltDrain", salt.drainTemp());
        readout.putDouble("SaltFlow", salt.flow());
        readout.putDouble("SaltInLoop", salt.inLoop());
        readout.putDouble("SaltTotal", salt.salt());
        readout.putDouble("SaltFull", m.fullVolume());
        readout.putDouble("SaltDrainCapacity", m.drainCapacity);
        readout.putDouble("Fissile", salt.concentration(p));
        readout.putDouble("KInf", salt.kInfinity(p));
        readout.putInt("Channels", m.channels);
        readout.putString("CoreSize", m.sideX + "x" + m.sideY + "x" + m.sideZ);
        readout.putDouble("Plug", salt.plug());
        readout.putBoolean("Fan", m.fanRunning(level));
        readout.putBoolean("DrainDemand", salt.drainDemand());
        readout.putBoolean("Sparging", sparging);
        readout.putInt("Spargers", m.spargers.size());
        readout.putDouble("Helium", m.helium(level));
        readout.putBoolean("LoopFrozen", salt.frozen(p));
        readout.putBoolean("DrainFrozen", salt.drainFrozen(p));
        SaltLoop.Inputs si = lastSaltInputs;
        readout.putDouble("LoopHeat", si == null ? 0 : si.loopHeat);
        readout.putDouble("DrainHeat", si == null ? 0 : si.drainHeat);
        readout.putInt("LoopHeaters", m.loopHeaters.size());
        readout.putInt("DrainHeaters", m.drainHeaters.size());
        readout.putDouble("PumpFlow", si == null ? 0 : si.pumpFlow);
        readout.putDouble("PumpNeeded", m.channels * p.msrCirculation);
        readout.putDouble("BreedingRatio", salt.breedingRatio());
        readout.putDouble("Thorium", salt.salt() <= 0 ? 0 : salt.thorium() / (salt.salt() / 1000));
        readout.putDouble("Pa", salt.protactinium());
        readout.putDouble("PaTank", salt.tankProtactinium());
        readout.putDouble("PaCapacity", m.decayTanks.size() * p.msrDecayTankCapacity);
        readout.putDouble("Bred", salt.bredU233());
        readout.putInt("Processors", m.processors.size());
        readout.putBoolean("ExchangerForced", si != null && si.exchangerForced);
        readout.putDouble("Exchanged", salt.exchanged() / Math.max(1e-9, m.ratedHeat(baseRodHeat(), p)));
        readout.putBoolean("FuelLimited", core.fuelLimited(p));
        readout.putDouble("Burnup", Double.NaN);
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
