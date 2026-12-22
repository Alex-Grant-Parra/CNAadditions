package com.cnaadditions.reactor;

import com.cnaadditions.reactor.control.ReactorControllerBlockEntity;
import com.cnaadditions.reactor.control.ReactorReadout;
import com.cnaadditions.reactor.control.ReactorStructure;
import com.cnaadditions.reactor.physics.ReactorType;
import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * Which readings a Display Link offers for the reactor it is on, so that, say, a CANDU does not list salt readings.
 * Worked out on the client when the Display Link screen opens: it scans the structure itself, as a controller only
 * knows which one is in charge on the server.
 */
public final class ReactorDisplayOptions {

    private ReactorDisplayOptions() {}

    /** The reactor at a position: its controller, if it has one, and whether it is a molten salt plant. */
    private record Target(@Nullable ReactorControllerBlockEntity controller, boolean moltenSalt) {
        static Target at(Level level, BlockPos pos) {
            ReactorStructure s = ReactorStructure.scan(level, pos);
            BlockPos primary = s.primaryController();
            ReactorControllerBlockEntity c = primary != null && level.getBlockEntity(primary) instanceof ReactorControllerBlockEntity found ? found : null;
            // An unfinished salt plant is not classified yet, but its Core Vessel already tells it apart.
            return new Target(c, s.moltenSalt() || c != null && c.reactorType() == ReactorType.MOLTEN_SALT);
        }

        ReactorType type() {
            return moltenSalt ? ReactorType.MOLTEN_SALT : controller == null ? ReactorType.UNCLASSIFIED : controller.reactorType();
        }
    }

    /**
     * Whether a Reactor Controller reading means anything for a type of reactor.
     *
     * @param graphiteTippedRods whether there is an ORM to read
     */
    public static boolean applies(ReactorReadout.Stat stat, ReactorType type, boolean graphiteTippedRods) {
        return switch (stat) {
            case FUEL_TEMPERATURE, FUELLED_RODS, FUEL_BURNUP -> !type.moltenSalt();
            case COOLANT_LEVEL, COOLANT_FLOW, COOLANT_OUTLET -> type.coolantCooled();
            // Both come from water: it can boil, and it reacts with hot zirconium.
            case STEAM_VOID, HYDROGEN -> type.coolant.isWater();
            case ORM -> graphiteTippedRods;
            case MODERATOR, MODERATOR_TEMPERATURE, TRITIUM -> type == ReactorType.CANDU;
            case LOOP_PRESSURE, OUTAGE -> type == ReactorType.PWR;
            case SALT_LOOP, SALT_TEMPERATURE -> type.moltenSalt();
            default -> true;
        };
    }

    /** Whether a Reactor Status reading means anything for a type of reactor: only vents cool an unmoderated core. */
    public static boolean applies(ReactorStatusDisplaySource.Stat stat, ReactorType type) {
        return stat != ReactorStatusDisplaySource.Stat.VENT_HEAT || type == ReactorType.UNCLASSIFIED;
    }

    /** The controller readings to list, as ordinals. With no controller there is nothing to tell them apart by. */
    static int[] control(DisplayLinkContext context, DisplaySource source) {
        Target target = Target.at(context.blockEntity().getLevel(), context.getSourcePos());
        ReactorControllerBlockEntity c = target.controller();
        if (c == null && !target.moltenSalt()) return offered(context, source, ReactorReadout.Stat.values(), s -> true);
        boolean orm = c != null && c.readout().contains("Orm") && !Double.isNaN(c.readout().getDouble("Orm"));
        return offered(context, source, ReactorReadout.Stat.values(), s -> applies(s, target.type(), orm));
    }

    /** The rod and vent readings to list, as ordinals. */
    static int[] status(DisplayLinkContext context, DisplaySource source) {
        Target target = Target.at(context.blockEntity().getLevel(), context.getSourcePos());
        boolean unknown = target.controller() == null;
        return offered(context, source, ReactorStatusDisplaySource.Stat.values(), s -> unknown || applies(s, target.type()));
    }

    /**
     * The display sources to list on a reactor block. A molten salt reactor has no fuel rods, so the rod heat map and
     * rod readings are dropped. A link already showing one keeps it.
     */
    public static List<DisplaySource> sources(Level level, BlockPos pos, List<DisplaySource> all, @Nullable DisplaySource active) {
        if (!all.contains(ReactorDisplaySources.CONTROL.get()) || !Target.at(level, pos).moltenSalt()) return all;
        List<DisplaySource> shown = new ArrayList<>(all);
        shown.removeIf(s -> s != active && (s == ReactorDisplaySources.MAP.get() || s == ReactorDisplaySources.STATUS.get()));
        return shown;
    }

    /** The ordinals that pass, plus the one the link already shows, so that opening the screen never changes it. */
    private static <E extends Enum<E>> int[] offered(DisplayLinkContext context, DisplaySource source, E[] values, Predicate<E> applies) {
        int current = context.blockEntity().activeSource == source ? context.sourceConfig().getInt("Mode") : -1;
        return java.util.Arrays.stream(values).filter(v -> v.ordinal() == current || applies.test(v)).mapToInt(Enum::ordinal).toArray();
    }
}
