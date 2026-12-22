package com.cnaadditions.fuel;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.Registration;
import com.cnaadditions.coolant.CalandriaBlock;
import com.cnaadditions.reactor.control.ControlledRod;
import com.cnaadditions.reactor.control.ReactorControllerBlockEntity;
import com.cnaadditions.reactor.physics.Params;
import com.cnaadditions.reactor.physics.ReactorType;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.antarcticgardens.cna.CNATags;
import org.antarcticgardens.cna.content.nuclear.reactor.fuelacceptor.ReactorFuelAcceptorBlock;
import org.antarcticgardens.cna.content.nuclear.reactor.fuelacceptor.ReactorFuelAcceptorBlockEntity;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlockEntity;

/**
 * CNA's fuel acceptor, reworked into a refuelling port (its tick is replaced by mixin). It works on the lines of fuel
 * channels (CNA reactor rods) running straight out from its faces, as CNA's acceptor did.
 * <ul>
 *   <li>{@link PortMode#AUTO_SWAP}: every few seconds, loads an empty channel, else swaps out an assembly that is
 *   (nearly) spent (past the discharge burnup, so channels never run dry in a running core), else,
 *   when the Reactor Controller is running short of excess reactivity, swaps out the most burnt one. One channel per swap
 *   interval, so refuelling is staggered on its own. A redstone signal pauses it. Thorium blankets are only swapped
 *   for blankets and fuel only for fuel, so each keeps its place in the core.</li>
 *   <li>{@link PortMode#PUSH_THROUGH}: each redstone pulse pushes a fresh assembly into the line behind the port. Every
 *   assembly moves one channel along and the one at the far end leaves into whatever is there: another port (its
 *   output slots) or any inventory. With nowhere to go, the push does not happen.</li>
 * </ul>
 * Ports at the two ends of a line of channels share one mode: setting either sets the other, and a newly placed port
 * takes the mode of the one already there.
 * <p>
 * Comparator: the most burnt channel (auto-swap; an empty channel counts as fully burnt) or the far-end channel
 * (push-through), 0 to 15.
 * <p>
 * A port whose channels are pressure tubes (they touch Calandria Tanks: a CANDU core) loads only CANDU bundles; any
 * other port loads only assemblies and Nuclear Fuel. Its inputs refuse the other shape. No port takes fuel pebbles:
 * they go into a pebble bed through its Pebble Hoppers.
 * <p>
 * A PWR-style core's ports work only while its vessel is open, and replace the assemblies its controller chose for the
 * outage.
 */
public final class RefuellingPort {
    public static final int INPUT_SLOTS = 4, OUTPUT_SLOTS = 2, SLOTS = INPUT_SLOTS + OUTPUT_SLOTS;
    public static final int FUEL_PER_ASSEMBLY = 12;

    private RefuellingPort() {}

    public static boolean isInputSlot(int slot) {
        return slot < INPUT_SLOTS;
    }

    /** What a port accepts as fuel: an assembly with life left, or CNA Nuclear Fuel to pack into one. */
    public static boolean isPortFuel(ItemStack stack) {
        return FuelAssemblyItem.isLoadable(stack) || stack.is(CNATags.Item.NUCLEAR_FUEL.tag);
    }

    /** True for the fuel channel of a heavy-water core: a pressure tube through a Calandria Tank. */
    public static boolean pressureTube(ReactorRodBlockEntity rod) {
        Level level = rod.getLevel();
        if (level == null) return false;
        for (Direction d : Direction.values())
            if (level.getBlockState(rod.getBlockPos().relative(d)).getBlock() instanceof CalandriaBlock) return true;
        return false;
    }

    /** True when the port feeds pressure tubes (any channel in line with it is one), so it takes CANDU bundles. */
    public static boolean tubePort(ReactorFuelAcceptorBlockEntity port) {
        for (List<ReactorRodBlockEntity> line : lines(port)) for (ReactorRodBlockEntity rod : line) if (pressureTube(rod)) return true;
        return false;
    }

    /** True when the stack has the shape of the port's channels: a bundle for pressure tubes, an assembly or Nuclear Fuel otherwise. */
    public static boolean fits(ItemStack stack, boolean tube) {
        // Fuel pebbles only ever go in through a Pebble Hopper.
        if (FuelAssemblyItem.isPebble(stack)) return false;
        if (FuelAssemblyItem.isAssembly(stack)) return FuelAssemblyItem.kind(stack).bundle() == tube;
        return !tube && stack.is(CNATags.Item.NUCLEAR_FUEL.tag);
    }

    /** Fuel this port can load: port fuel of the shape its channels take. */
    public static boolean usable(ReactorFuelAcceptorBlockEntity port, ItemStack stack) {
        return isPortFuel(stack) && fits(stack, tubePort(port));
    }

    public static PortMode mode(ReactorFuelAcceptorBlockEntity port) {
        ScrollValueBehaviour b = port.getBehaviour(ScrollValueBehaviour.TYPE);
        int v = b == null ? 0 : b.getValue();
        return PortMode.values()[Math.clamp(v, 0, PortMode.values().length - 1)];
    }

    public static void setMode(ReactorFuelAcceptorBlockEntity port, PortMode mode) {
        ScrollValueBehaviour b = port.getBehaviour(ScrollValueBehaviour.TYPE);
        if (b != null) b.setValue(mode.ordinal());
    }

    /** The ports at the far ends of this port's lines of channels. */
    private static List<ReactorFuelAcceptorBlockEntity> partners(ReactorFuelAcceptorBlockEntity port) {
        List<ReactorFuelAcceptorBlockEntity> found = new ArrayList<>();
        Level level = port.getLevel();
        if (level == null) return found;
        for (Direction d : Direction.values()) {
            List<ReactorRodBlockEntity> line = new ArrayList<>();
            port.findRods(line, d);
            if (!line.isEmpty() && level.getBlockEntity(line.getLast().getBlockPos().relative(d)) instanceof ReactorFuelAcceptorBlockEntity other
                    && other != port) found.add(other);
        }
        return found;
    }

    /** Gives this port's mode to the ports sharing its lines; they pass it on in turn until all agree. */
    public static void shareMode(ReactorFuelAcceptorBlockEntity port) {
        Level level = port.getLevel();
        if (level == null || level.isClientSide) return;
        PortMode mode = mode(port);
        for (ReactorFuelAcceptorBlockEntity other : partners(port)) setMode(other, mode);
    }

    // ------------------------------------------------------------------ tick

    public static void tick(ReactorFuelAcceptorBlockEntity port) {
        Level level = port.getLevel();
        if (level == null || level.isClientSide) return;
        PortState st = ((RefuellingPortAccess) port).cnaadditions$port();
        Params p = CnaConfig.params();
        if (!st.joined) {
            st.joined = true;
            List<ReactorFuelAcceptorBlockEntity> others = partners(port);
            if (!others.isEmpty()) setMode(port, mode(others.getFirst()));
        }
        boolean powered = level.hasNeighborSignal(port.getBlockPos());
        boolean rising = powered && !st.powered;
        st.powered = powered;
        if (st.cooldown > 0) st.cooldown--;
        PortMode mode = mode(port);

        if (mode == PortMode.PUSH_THROUGH && rising && push(port, st)) st.checkIn = 0; // update the comparator now
        if (--st.checkIn > 0) return;
        st.checkIn = 20;

        if (mode == PortMode.AUTO_SWAP) {
            if (powered) st.status = "cnaadditions.port.status.paused";
            else if (st.cooldown <= 0 && autoSwap(port, st, p)) st.cooldown = (int) Math.round(p.portSwapInterval * 20);
        }
        int signal = computeSignal(port, mode);
        if (signal != st.signal) {
            st.signal = signal;
            BlockState state = port.getBlockState();
            level.updateNeighbourForOutputSignal(port.getBlockPos(), state.getBlock());
        }
    }

    // ------------------------------------------------------------------ channels

    public static List<List<ReactorRodBlockEntity>> lines(ReactorFuelAcceptorBlockEntity port) {
        List<List<ReactorRodBlockEntity>> lines = new ArrayList<>();
        for (Direction d : Direction.values()) {
            List<ReactorRodBlockEntity> line = new ArrayList<>();
            port.findRods(line, d);
            lines.add(line);
        }
        return lines;
    }

    /** The line a push-through port feeds: the one behind its face, else the first line it touches. */
    public static Direction pushDirection(ReactorFuelAcceptorBlockEntity port) {
        BlockState state = port.getBlockState();
        Direction behind = state.hasProperty(ReactorFuelAcceptorBlock.FACING) ? state.getValue(ReactorFuelAcceptorBlock.FACING).getOpposite() : Direction.DOWN;
        List<ReactorRodBlockEntity> line = new ArrayList<>();
        port.findRods(line, behind);
        if (!line.isEmpty()) return behind;
        for (Direction d : Direction.values()) {
            line.clear();
            port.findRods(line, d);
            if (!line.isEmpty()) return d;
        }
        return behind;
    }

    private static FuelChannel channel(ReactorRodBlockEntity rod) {
        return (FuelChannel) rod;
    }

    // ------------------------------------------------------------------ auto-swap

    private static boolean autoSwap(ReactorFuelAcceptorBlockEntity port, PortState st, Params p) {
        List<ReactorRodBlockEntity> all = new ArrayList<>();
        for (List<ReactorRodBlockEntity> line : lines(port)) all.addAll(line);
        if (all.isEmpty()) {
            st.status = "cnaadditions.port.status.no_channels";
            return false;
        }
        ReactorControllerBlockEntity vessel = vessel(all.getFirst());
        if (vessel != null && !vessel.openForFuel()) {
            st.status = "cnaadditions.port.status.vessel_closed";
            return false;
        }
        // An empty channel takes fuel first; a blanket only when the port has nothing else.
        boolean tube = tubePort(port);
        ReactorRodBlockEntity target = null;
        boolean blanketReady = !peekFresh(port.container, true, tube).isEmpty();
        boolean blanket = blanketReady && peekFresh(port.container, false, tube).isEmpty();
        for (ReactorRodBlockEntity rod : all) if (!channel(rod).cnaadditions$hasAssembly()) { target = rod; break; }
        if (target == null) {
            // Spent, or nearly: the most burnt assembly past the discharge burnup. A finished blanket waits for a new
            // one to replace it, and never holds up the fuel.
            target = mostBurnt(all, false, p.dischargeBurnup);
            if (target == null && blanketReady) target = mostBurnt(all, true, p.dischargeBurnup);
            blanket = target != null && isBlanket(target);
        }
        if (target == null) {
            // Burnt down to where the regulator is nearly out of reactivity: replace the most burnt assembly, if a
            // fresh one would actually be better.
            ReactorRodBlockEntity most = null;
            for (ReactorRodBlockEntity rod : all) {
                // A PWR's controller has chosen what its outage replaces.
                if (isBlanket(rod) || !(vessel != null ? vessel.chosenForOutage(rod.getBlockPos()) : fuelLimited(rod, p))) continue;
                if (most == null || channel(rod).cnaadditions$burnup() > channel(most).cnaadditions$burnup()) most = rod;
            }
            ItemStack fresh = peekFresh(port.container, false, tube);
            if (most != null && !fresh.isEmpty()
                    && channel(most).cnaadditions$burnup()
                    >= FuelAssemblyItem.burnup(fresh, FuelAssemblyItem.remaining(fresh)) + 0.05) target = most;
        }
        if (target == null) {
            st.status = "cnaadditions.port.status.idle";
            return false;
        }
        FuelChannel ch = channel(target);
        if (ch.cnaadditions$hasAssembly() && outputRoom(port.container) < 0) {
            st.status = "cnaadditions.port.status.output_full";
            return false;
        }
        ItemStack fresh = takeFresh(port.container, blanket, tube);
        if (fresh.isEmpty()) {
            st.status = "cnaadditions.port.status.no_fuel";
            return false;
        }
        ItemStack spent = ch.cnaadditions$unload();
        if (!spent.isEmpty()) port.container.setItem(outputRoom(port.container), spent);
        ch.cnaadditions$load(fresh);
        port.setChanged();
        st.status = "cnaadditions.port.status.swapped";
        return true;
    }

    private static boolean isBlanket(ReactorRodBlockEntity rod) {
        return FuelAssemblyItem.isBlanket(channel(rod).cnaadditions$assembly());
    }

    /** The most burnt blanket, or the most burnt other assembly, at or past the given burnup; null when there is none. */
    private static ReactorRodBlockEntity mostBurnt(List<ReactorRodBlockEntity> rods, boolean blankets, double atLeast) {
        ReactorRodBlockEntity most = null;
        for (ReactorRodBlockEntity rod : rods) {
            double burnup = channel(rod).cnaadditions$burnup();
            if (isBlanket(rod) != blankets || burnup < atLeast) continue;
            if (most == null || burnup > channel(most).cnaadditions$burnup()) most = rod;
        }
        return most;
    }

    /** The controller of the PWR-style core a channel belongs to, whose vessel must be open to move its fuel; else null. */
    @Nullable
    public static ReactorControllerBlockEntity vessel(ReactorRodBlockEntity rod) {
        BlockPos owner = ((ControlledRod) rod).cnaadditions$getController();
        Level level = rod.getLevel();
        if (owner == null || level == null || !level.isLoaded(owner)) return null;
        return level.getBlockEntity(owner) instanceof ReactorControllerBlockEntity c && c.reactorType() == ReactorType.PWR
                && (level.isClientSide || c.controls(rod.getBlockPos())) ? c : null;
    }

    private static boolean fuelLimited(ReactorRodBlockEntity rod, Params p) {
        BlockPos owner = ((ControlledRod) rod).cnaadditions$getController();
        Level level = rod.getLevel();
        if (owner == null || level == null || !level.isLoaded(owner)) return false;
        return level.getBlockEntity(owner) instanceof ReactorControllerBlockEntity c && c.controls(rod.getBlockPos()) && c.core().fuelLimited(p);
    }

    // ------------------------------------------------------------------ push-through

    /** Pushes one fresh assembly into the line. Returns false (and leaves everything as it was) if it cannot. */
    public static boolean push(ReactorFuelAcceptorBlockEntity port, PortState st) {
        Level level = port.getLevel();
        Direction dir = pushDirection(port);
        List<ReactorRodBlockEntity> line = new ArrayList<>();
        port.findRods(line, dir);
        if (line.isEmpty()) {
            st.status = "cnaadditions.port.status.no_channels";
            return false;
        }
        ReactorControllerBlockEntity vessel = vessel(line.getFirst());
        if (vessel != null && !vessel.openForFuel()) {
            st.status = "cnaadditions.port.status.vessel_closed";
            return false;
        }
        boolean tube = pressureTube(line.getFirst());
        if (peekFresh(port.container, tube).isEmpty()) {
            st.status = "cnaadditions.port.status.no_fuel";
            return false;
        }
        ReactorRodBlockEntity last = line.getLast();
        if (channel(last).cnaadditions$hasAssembly()) {
            BlockPos outlet = last.getBlockPos().relative(dir);
            ItemStack outgoing = FuelAssemblyItem.discharged(channel(last).cnaadditions$assembly().copy(), channel(last).cnaadditions$remaining());
            if (!acceptsAtOutlet(level, outlet, dir, outgoing, true)) {
                st.status = "cnaadditions.port.status.no_outlet";
                return false;
            }
            acceptsAtOutlet(level, outlet, dir, channel(last).cnaadditions$unload(), false);
        }
        for (int i = line.size() - 1; i > 0; i--) {
            ItemStack moving = channel(line.get(i - 1)).cnaadditions$unload();
            if (!moving.isEmpty()) channel(line.get(i)).cnaadditions$load(moving);
        }
        channel(line.getFirst()).cnaadditions$load(takeFresh(port.container, tube));
        port.setChanged();
        st.status = "cnaadditions.port.status.pushed";
        return true;
    }

    /** Hands an assembly to the block beyond the far end of a line: a port's output, or any inventory. */
    private static boolean acceptsAtOutlet(Level level, BlockPos outlet, Direction dir, ItemStack stack, boolean simulate) {
        if (level.getBlockEntity(outlet) instanceof ReactorFuelAcceptorBlockEntity other) {
            int slot = outputRoom(other.container);
            if (slot < 0) return false;
            if (!simulate) {
                other.container.setItem(slot, stack);
                other.setChanged();
            }
            return true;
        }
        IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, outlet, dir.getOpposite());
        if (handler == null) return false;
        return ItemHandlerHelper.insertItem(handler, stack, simulate).isEmpty();
    }

    // ------------------------------------------------------------------ inventory

    /** First free output slot, or -1. */
    public static int outputRoom(SimpleContainer c) {
        for (int i = INPUT_SLOTS; i < Math.min(SLOTS, c.getContainerSize()); i++) if (c.getItem(i).isEmpty()) return i;
        return -1;
    }

    /** True when a port's inputs already hold a blanket: they take only one, so blankets can never crowd the fuel out. */
    public static boolean hasBlanket(SimpleContainer c) {
        for (int i = 0; i < Math.min(INPUT_SLOTS, c.getContainerSize()); i++) if (FuelAssemblyItem.isBlanket(c.getItem(i))) return true;
        return false;
    }

    /** The assembly (or, for pressure tubes, bundle) the port would load next, of either sort, without taking it. */
    public static ItemStack peekFresh(SimpleContainer c, boolean tube) {
        ItemStack fuel = peekFresh(c, false, tube);
        return fuel.isEmpty() ? peekFresh(c, true, tube) : fuel;
    }

    /** The next thorium blanket, or the next assembly that is not one, of the shape the channels take, without taking it. */
    public static ItemStack peekFresh(SimpleContainer c, boolean blanket, boolean tube) {
        int fuel = 0;
        for (int i = 0; i < Math.min(INPUT_SLOTS, c.getContainerSize()); i++) {
            ItemStack s = c.getItem(i);
            if (FuelAssemblyItem.isLoadable(s) && FuelAssemblyItem.isBlanket(s) == blanket && fits(s, tube)) return s;
            if (s.is(CNATags.Item.NUCLEAR_FUEL.tag)) fuel += s.getCount();
        }
        return !blanket && !tube && fuel >= FUEL_PER_ASSEMBLY ? new ItemStack(Registration.LEGACY_FUEL_ASSEMBLY.get()) : ItemStack.EMPTY;
    }

    /** Takes the next assembly, packing 12 Nuclear Fuel into a legacy assembly if no ready assembly is stored. */
    public static ItemStack takeFresh(SimpleContainer c, boolean tube) {
        return takeFresh(c, peekFresh(c, false, tube).isEmpty(), tube);
    }

    private static ItemStack takeFresh(SimpleContainer c, boolean blanket, boolean tube) {
        for (int i = 0; i < Math.min(INPUT_SLOTS, c.getContainerSize()); i++) {
            ItemStack s = c.getItem(i);
            if (FuelAssemblyItem.isLoadable(s) && FuelAssemblyItem.isBlanket(s) == blanket && fits(s, tube)) {
                c.setItem(i, ItemStack.EMPTY);
                return s;
            }
        }
        if (peekFresh(c, blanket, tube).isEmpty()) return ItemStack.EMPTY;
        int need = FUEL_PER_ASSEMBLY;
        for (int i = 0; i < Math.min(INPUT_SLOTS, c.getContainerSize()) && need > 0; i++) {
            ItemStack s = c.getItem(i);
            if (!s.is(CNATags.Item.NUCLEAR_FUEL.tag)) continue;
            int take = Math.min(need, s.getCount());
            s.shrink(take);
            need -= take;
            if (s.isEmpty()) c.setItem(i, ItemStack.EMPTY);
        }
        return new ItemStack(Registration.LEGACY_FUEL_ASSEMBLY.get());
    }

    /** Fresh assemblies ready to load, counting stored Nuclear Fuel in whole assemblies. */
    public static int freshCount(SimpleContainer c) {
        int n = 0, fuel = 0;
        for (int i = 0; i < Math.min(INPUT_SLOTS, c.getContainerSize()); i++) {
            ItemStack s = c.getItem(i);
            if (FuelAssemblyItem.isLoadable(s)) n++;
            else if (s.is(CNATags.Item.NUCLEAR_FUEL.tag)) fuel += s.getCount();
        }
        return n + fuel / FUEL_PER_ASSEMBLY;
    }

    public static int spentCount(SimpleContainer c) {
        int n = 0;
        for (int i = INPUT_SLOTS; i < Math.min(SLOTS, c.getContainerSize()); i++) if (!c.getItem(i).isEmpty()) n++;
        return n;
    }

    // ------------------------------------------------------------------ comparator

    private static int computeSignal(ReactorFuelAcceptorBlockEntity port, PortMode mode) {
        if (mode == PortMode.PUSH_THROUGH) {
            List<ReactorRodBlockEntity> line = new ArrayList<>();
            port.findRods(line, pushDirection(port));
            return line.isEmpty() ? 0 : channel(line.getLast()).cnaadditions$comparator();
        }
        int max = 0;
        for (List<ReactorRodBlockEntity> line : lines(port))
            for (ReactorRodBlockEntity rod : line)
                max = Math.max(max, channel(rod).cnaadditions$hasAssembly() ? channel(rod).cnaadditions$comparator() : 15);
        return max;
    }
}
