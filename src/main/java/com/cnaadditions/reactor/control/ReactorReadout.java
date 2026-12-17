package com.cnaadditions.reactor.control;

import com.cnaadditions.reactor.physics.ReactorType;
import com.cnaadditions.reactor.physics.TripReason;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Formats a controller's readout (see ReactorControllerBlockEntity#updateReadout) for goggles and Display Links. */
public final class ReactorReadout {
    public enum Stat {
        STATUS, POWER, THERMAL_POWER, TARGET_POWER, PERIOD, REACTIVITY, FUEL_TEMPERATURE, ROD_INSERTION, ORM,
        DECAY_HEAT, SHUTDOWN_MARGIN, FUELLED_RODS, REACTOR_TYPE, FUEL_BURNUP, REFUEL, COOLANT_LEVEL, STEAM_VOID, XENON, XENON_RESTART;

        public String key() {
            return "cnaadditions.display_source.reactor_control." + name().toLowerCase(Locale.ROOT);
        }
    }

    private final CompoundTag r;
    private final boolean autoRestart;

    public ReactorReadout(CompoundTag readout, boolean autoRestart) {
        this.r = readout;
        this.autoRestart = autoRestart;
    }

    public ReactorControllerBlockEntity.Status status() {
        try {
            return ReactorControllerBlockEntity.Status.valueOf(r.getString("Status"));
        } catch (IllegalArgumentException e) {
            return ReactorControllerBlockEntity.Status.NO_REACTOR;
        }
    }

    public TripReason trip() {
        try {
            return TripReason.valueOf(r.getString("Trip"));
        } catch (IllegalArgumentException e) {
            return TripReason.NONE;
        }
    }

    public MutableComponent statusText() {
        if (r.getBoolean("Frozen")) return Component.translatable("cnaadditions.status.waiting_for_chunks");
        ReactorControllerBlockEntity.Status s = status();
        if (s == ReactorControllerBlockEntity.Status.TRIPPED)
            return Component.translatable("cnaadditions.status.tripped_reason", Component.translatable(trip().key()));
        return Component.translatable(s.key());
    }

    public MutableComponent value(Stat stat) {
        return switch (stat) {
            case STATUS -> statusText();
            case POWER -> Component.literal(percent(r.getDouble("Power")));
            case THERMAL_POWER -> Component.literal(percent(r.getDouble("Thermal")));
            case TARGET_POWER -> Component.literal(percent(r.getDouble("Target")));
            case PERIOD -> Component.literal(period(r.getDouble("Period")));
            case REACTIVITY -> Component.literal(String.format(Locale.ROOT, "%+.2f $", r.getDouble("Dollars")));
            case FUEL_TEMPERATURE -> Component.literal(String.format(Locale.ROOT, "%.0f", r.getDouble("FuelTemp")));
            case ROD_INSERTION -> Component.literal(String.format(Locale.ROOT, "%.0f%%", r.getDouble("Insertion") * 100));
            case ORM -> {
                double orm = r.getDouble("Orm");
                MutableComponent c = Component.literal(Double.isNaN(orm) ? "-" : String.format(Locale.ROOT, "%.1f", orm));
                yield r.getBoolean("OrmLow") ? c.append(" ").append(Component.translatable("cnaadditions.goggles.orm_low")) : c;
            }
            case DECAY_HEAT -> Component.literal(percent(r.getDouble("Decay")));
            case SHUTDOWN_MARGIN -> Component.literal(String.format(Locale.ROOT, "%.1f $", r.getDouble("Margin")));
            case FUELLED_RODS -> Component.literal(r.getInt("Fuelled") + "/" + r.getInt("FuelRods"));
            case REACTOR_TYPE -> Component.translatable(type().key());
            case FUEL_BURNUP -> {
                double b = r.getDouble("Burnup");
                yield Component.literal(Double.isNaN(b) || !r.contains("Burnup") ? "-" : String.format(Locale.ROOT, "%.1f%%", b * 100));
            }
            case REFUEL -> Component.translatable(r.getBoolean("FuelLimited") ? "cnaadditions.goggles.refuel_needed" : "cnaadditions.goggles.refuel_ok");
            case COOLANT_LEVEL -> {
                double level = r.contains("CoolantLevel") ? r.getDouble("CoolantLevel") : -1;
                yield Component.literal(level < 0 ? "-" : String.format(Locale.ROOT, "%.0f%%", level * 100));
            }
            case STEAM_VOID -> Component.literal(r.getBoolean("Voids") ? String.format(Locale.ROOT, "%.0f%%", r.getDouble("Void") * 100) : "-");
            case XENON -> {
                if (!r.getBoolean("XenonOn")) yield Component.literal("-");
                yield Component.literal(String.format(Locale.ROOT, "%.2f $ ", r.getDouble("Xenon")))
                        .append(Component.translatable(r.getBoolean("XenonRising") ? "cnaadditions.goggles.xenon_rising" : "cnaadditions.goggles.xenon_falling"));
            }
            case XENON_RESTART -> {
                double wait = r.getDouble("XenonWait");
                if (Double.isInfinite(wait)) yield Component.translatable("cnaadditions.goggles.xenon_needs_fuel");
                yield wait > 0 ? Component.literal(minutes(wait)) : Component.literal("-");
            }
        };
    }

    public ReactorType type() {
        try {
            return ReactorType.valueOf(r.getString("Type"));
        } catch (IllegalArgumentException e) {
            return ReactorType.UNCLASSIFIED;
        }
    }

    /** Hint about the moderator: how much of the core touches graphite when it is not enough for a graphite core. */
    private void moderationHint(List<Component> lines) {
        double m = r.getDouble("Moderation");
        if (type() != ReactorType.UNCLASSIFIED || m <= 0) return;
        lines.add(Component.translatable("cnaadditions.goggles.moderation_low",
                String.format(Locale.ROOT, "%.0f%%", m * 100), String.format(Locale.ROOT, "%.0f%%", r.getDouble("ModerationNeeded") * 100))
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    public List<Component> goggleLines(boolean detailed) {
        List<Component> lines = new ArrayList<>();
        ReactorControllerBlockEntity.Status s = status();
        ChatFormatting colour = switch (s) {
            case RUNNING -> ChatFormatting.GREEN;
            case STARTING, SHUT_DOWN -> ChatFormatting.AQUA;
            case TRIPPED -> ChatFormatting.RED;
            default -> ChatFormatting.GOLD;
        };
        lines.add(statusText().withStyle(colour));
        if (!s.operating) {
            if (s == ReactorControllerBlockEntity.Status.LOW_SHUTDOWN_MARGIN)
                lines.add(line("shutdown_margin", value(Stat.SHUTDOWN_MARGIN)));
            if (s == ReactorControllerBlockEntity.Status.NO_COOLANT || s == ReactorControllerBlockEntity.Status.MIXED_COOLANT)
                lines.add(Component.translatable("cnaadditions.goggles.coolant_hint").withStyle(ChatFormatting.GRAY));
            moderationHint(lines);
            lines.add(Component.translatable("cnaadditions.goggles.legacy_mode").withStyle(ChatFormatting.DARK_GRAY));
            return lines;
        }
        lines.add(line("reactor_type", value(Stat.REACTOR_TYPE)));
        moderationHint(lines);
        lines.add(line("power", value(Stat.POWER).append(" / ").append(value(Stat.TARGET_POWER))));
        lines.add(line("period", value(Stat.PERIOD)));
        lines.add(line("reactivity", value(Stat.REACTIVITY)));
        lines.add(line("rod_insertion", value(Stat.ROD_INSERTION)));
        if (type().coolantCooled()) {
            Component coolant = line("coolant_level", value(Stat.COOLANT_LEVEL));
            boolean low = r.getDouble("CoolantLevel") < 0.5;
            lines.add(low ? coolant.copy().withStyle(ChatFormatting.GOLD) : coolant);
            if (low && r.getBoolean("HotBackup"))
                lines.add(Component.translatable("cnaadditions.goggles.hot_backup", Component.translatable(
                        "cnaadditions.goggles.hot_backup." + r.getString("Coolant").toLowerCase(java.util.Locale.ROOT))).withStyle(ChatFormatting.GOLD));
        }
        if (r.getBoolean("Voids")) lines.add(line("steam_void", value(Stat.STEAM_VOID)));
        if (!Double.isNaN(r.getDouble("Orm"))) {
            Component orm = line("orm", value(Stat.ORM));
            lines.add(r.getBoolean("OrmLow") ? orm.copy().withStyle(ChatFormatting.RED) : orm);
        }
        if (r.getBoolean("XenonOn")) lines.add(line("xenon", value(Stat.XENON)));
        double xenonWait = r.getDouble("XenonWait");
        if (Double.isInfinite(xenonWait))
            lines.add(Component.translatable("cnaadditions.goggles.xenon_needs_fuel").withStyle(ChatFormatting.GOLD));
        else if (xenonWait > 0)
            lines.add(Component.translatable("cnaadditions.goggles.xenon_pit", minutes(xenonWait)).withStyle(ChatFormatting.GOLD));
        if (r.getBoolean("FuelLimited"))
            lines.add(Component.translatable("cnaadditions.goggles.refuel_needed").withStyle(ChatFormatting.GOLD));
        double restart = r.getDouble("Restart");
        if (restart >= 0) lines.add(line("restart_in", Component.literal(String.format(Locale.ROOT, "%.0f s", restart))));
        if (detailed) {
            lines.add(line("thermal_power", value(Stat.THERMAL_POWER)));
            lines.add(line("decay_heat", value(Stat.DECAY_HEAT)));
            lines.add(line("fuel_temperature", value(Stat.FUEL_TEMPERATURE)));
            lines.add(line("fuelled_rods", value(Stat.FUELLED_RODS)));
            lines.add(line("fuel_burnup", value(Stat.FUEL_BURNUP)));
            lines.add(line("control_rods", Component.literal(Integer.toString(r.getInt("ControlRods")))));
            lines.add(line("shutdown_margin", value(Stat.SHUTDOWN_MARGIN)));
            lines.add(line("cooling", Component.literal(percent(Math.max(0, r.getDouble("Cooling"))))));
            lines.add(Component.translatable(autoRestart ? "cnaadditions.goggles.auto_restart_on" : "cnaadditions.goggles.auto_restart_off")
                    .withStyle(ChatFormatting.DARK_GRAY));
        } else {
            lines.add(Component.translatable("cnaadditions.goggles.sneak_for_more").withStyle(ChatFormatting.DARK_GRAY));
        }
        return lines;
    }

    private static Component line(String key, Component value) {
        return Component.translatable("cnaadditions.goggles." + key).withStyle(ChatFormatting.GRAY)
                .append(Component.literal(": ").withStyle(ChatFormatting.GRAY))
                .append(value.copy().withStyle(ChatFormatting.AQUA));
    }

    public static String percent(double fraction) {
        double pct = fraction * 100;
        if (pct != 0 && Math.abs(pct) < 0.1) return String.format(Locale.ROOT, "%.1e%%", pct);
        return String.format(Locale.ROOT, "%.1f%%", pct);
    }

    /** A wait as minutes and seconds, rounded up to the next 10 s. */
    public static String minutes(double seconds) {
        long s = (long) Math.ceil(seconds / 10) * 10;
        return s >= 60 ? String.format(Locale.ROOT, "%d min %02d s", s / 60, s % 60) : s + " s";
    }

    public static String period(double seconds) {
        if (Double.isInfinite(seconds) || Math.abs(seconds) > 9999) return "∞";
        return String.format(Locale.ROOT, "%.1f s", seconds);
    }
}
