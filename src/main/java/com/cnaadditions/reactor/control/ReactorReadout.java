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
        DECAY_HEAT, SHUTDOWN_MARGIN, FUELLED_RODS, REACTOR_TYPE, FUEL_BURNUP, REFUEL, COOLANT_LEVEL, STEAM_VOID, XENON, XENON_RESTART,
        COOLANT_FLOW, COOLANT_OUTLET, OVERRIDES, CONTAINMENT, HYDROGEN, MODERATOR, MODERATOR_TEMPERATURE, TRITIUM,
        LOOP_PRESSURE, OUTAGE, SALT_LOOP, SALT_TEMPERATURE;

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
            // Flow as a share of what the core needs now (the low flow trip acts below 60%).
            case COOLANT_LEVEL -> {
                double flow = r.contains("Flow") ? r.getDouble("Flow") : -1, need = r.getDouble("FlowNeeded");
                yield Component.literal(flow < 0 ? "-" : need <= 1e-6 ? "OK" : String.format(Locale.ROOT, "%.0f%%", flow / need * 100));
            }
            case COOLANT_FLOW -> {
                double flow = r.contains("Flow") ? r.getDouble("Flow") : -1;
                yield Component.literal(flow < 0 ? "-" : String.format(Locale.ROOT, "%.1f / %.1f mB/t", flow, r.getDouble("FlowNeeded")));
            }
            case COOLANT_OUTLET -> {
                if (!type().coolantCooled()) yield Component.literal("-");
                if (type() == ReactorType.RBMK) yield Component.translatable("cnaadditions.goggles.steam_quality", String.format(Locale.ROOT, "%.0f%%", r.getDouble("Quality") * 100));
                yield Component.literal(String.format(Locale.ROOT, "%.0f \u00b0C", r.getDouble("Outlet")));
            }
            case OVERRIDES -> {
                String on = r.getString("Overrides");
                if (on.isEmpty()) yield Component.translatable("cnaadditions.goggles.none");
                MutableComponent c = Component.empty();
                boolean first = true;
                for (String name : on.split(",")) {
                    if (!first) c.append(", ");
                    c.append(Component.translatable("cnaadditions.override." + name.toLowerCase(Locale.ROOT)));
                    first = false;
                }
                yield c;
            }
            case CONTAINMENT -> r.getBoolean("Contained")
                    ? Component.translatable("cnaadditions.goggles.contained", r.getInt("Volume"), String.format(Locale.ROOT, "%.0f", r.getDouble("Rating")))
                    : Component.translatable("cnaadditions.goggles.not_contained");
            case HYDROGEN -> {
                double h = r.contains("Hydrogen") ? r.getDouble("Hydrogen") : -1;
                yield Component.literal(h < 0 ? "-" : String.format(Locale.ROOT, "%.1f%%", h * 100));
            }
            case MODERATOR -> {
                double m = r.contains("Moderator") ? r.getDouble("Moderator") : -1;
                yield Component.literal(m < 0 ? "-" : String.format(Locale.ROOT, "%.0f%%", m * 100));
            }
            case MODERATOR_TEMPERATURE -> {
                double t = r.contains("ModTemp") ? r.getDouble("ModTemp") : -1;
                if (t < 0) yield Component.literal("-");
                MutableComponent c = Component.literal(String.format(Locale.ROOT, "%.0f \u00b0C", t));
                double sb = r.contains("Setback") ? r.getDouble("Setback") : 1;
                yield sb < 0.999 ? c.append(" ").append(Component.translatable("cnaadditions.goggles.setback_short", percent(sb))) : c;
            }
            case TRITIUM -> {
                double c = r.contains("Tritium") ? r.getDouble("Tritium") : -1;
                yield Component.literal(c < 0 ? "-" : String.format(Locale.ROOT, "%.1f Ci/kg", c));
            }
            case LOOP_PRESSURE -> {
                double bar = r.contains("Pressure") ? r.getDouble("Pressure") : -1;
                yield Component.literal(bar < 0 ? "-" : String.format(Locale.ROOT, "%.0f bar", bar));
            }
            case OUTAGE -> {
                String phase = r.getString("Outage");
                if (phase.isEmpty()) yield Component.literal("-");
                if (r.getBoolean("Pressurising")) yield Component.translatable("cnaadditions.outage.pressurising");
                yield Component.translatable("cnaadditions.outage." + phase.toLowerCase(Locale.ROOT));
            }
            case SALT_LOOP -> {
                String phase = r.getString("SaltPhase");
                yield phase.isEmpty() ? Component.literal("-") : Component.translatable("cnaadditions.salt_phase." + phase.toLowerCase(Locale.ROOT));
            }
            case SALT_TEMPERATURE -> r.getString("SaltPhase").isEmpty() ? Component.literal("-")
                    : Component.literal(String.format(Locale.ROOT, "%.0f / %.0f \u00b0C", r.getDouble("SaltInlet"), r.getDouble("SaltOutlet")));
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

    /**
     * Hint about the moderator: how much of the core touches graphite or heavy water when it is not enough for a
     * moderated core, and channels standing vertically in Calandria Tanks.
     */
    private void moderationHint(List<Component> lines) {
        double m = r.getDouble("Moderation");
        boolean heavy = r.getBoolean("HeavyWater");
        if (type() == ReactorType.UNCLASSIFIED && m > 0)
            lines.add(Component.translatable(heavy ? "cnaadditions.goggles.moderation_low_heavy" : "cnaadditions.goggles.moderation_low",
                    String.format(Locale.ROOT, "%.0f%%", m * 100), String.format(Locale.ROOT, "%.0f%%", r.getDouble("ModerationNeeded") * 100))
                    .withStyle(ChatFormatting.DARK_GRAY));
        if (r.getInt("Vertical") > 0)
            lines.add(Component.translatable("cnaadditions.goggles.vertical_channels", r.getInt("Vertical")).withStyle(ChatFormatting.GOLD));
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
        if (!r.getString("Overrides").isEmpty())
            lines.add(Component.translatable("cnaadditions.goggles.override_on", value(Stat.OVERRIDES)).withStyle(ChatFormatting.RED));
        if (r.getBoolean("Exploded")) lines.add(Component.translatable("cnaadditions.goggles.exploded").withStyle(ChatFormatting.DARK_RED));
        if (!s.operating) {
            if (s == ReactorControllerBlockEntity.Status.LOW_SHUTDOWN_MARGIN)
                lines.add(line("shutdown_margin", value(Stat.SHUTDOWN_MARGIN)));
            if (s == ReactorControllerBlockEntity.Status.NO_COOLANT || s == ReactorControllerBlockEntity.Status.MIXED_COOLANT
                    || s == ReactorControllerBlockEntity.Status.WRONG_COOLANT)
                lines.add(Component.translatable(r.getBoolean("HeavyWater") ? "cnaadditions.goggles.coolant_hint_heavy"
                        : "cnaadditions.goggles.coolant_hint").withStyle(ChatFormatting.GRAY));
            if (s == ReactorControllerBlockEntity.Status.VESSEL_OPEN && !r.getString("Gap").isEmpty())
                lines.add(Component.translatable("cnaadditions.goggles.vessel_gap", r.getString("Gap")).withStyle(ChatFormatting.GRAY));
            if (s == ReactorControllerBlockEntity.Status.NO_PRESSURISER)
                lines.add(Component.translatable("cnaadditions.goggles.pressuriser_hint").withStyle(ChatFormatting.GRAY));
            if (s == ReactorControllerBlockEntity.Status.NO_PEBBLE_COLUMN)
                lines.add(Component.translatable("cnaadditions.goggles.pebble_column_hint").withStyle(ChatFormatting.GRAY));
            if (!r.getString("MsrProblem").isEmpty()) {
                String at = r.getString("MsrProblemAt");
                lines.add(Component.translatable("cnaadditions.msr_problem." + r.getString("MsrProblem").toLowerCase(Locale.ROOT)).withStyle(ChatFormatting.GRAY));
                if (!at.isEmpty()) lines.add(Component.translatable("cnaadditions.goggles.msr_problem_at", at).withStyle(ChatFormatting.DARK_GRAY));
            }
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
            Component flow = line("coolant_flow", value(Stat.COOLANT_FLOW));
            boolean low = r.getDouble("Flow") < r.getDouble("FlowNeeded") * 0.75;
            lines.add(low ? flow.copy().withStyle(ChatFormatting.GOLD) : flow);
            lines.add(line(type() == ReactorType.RBMK ? "coolant_quality" : "coolant_outlet", value(Stat.COOLANT_OUTLET)));
            if (r.getDouble("OutletRoom") < 0.5)
                lines.add(Component.translatable("cnaadditions.goggles.hot_backup", Component.translatable(
                        "cnaadditions.goggles.hot_backup." + r.getString("Coolant").toLowerCase(java.util.Locale.ROOT))).withStyle(ChatFormatting.GOLD));
        }
        if (type() == ReactorType.PWR) pressureLines(lines);
        if (type() == ReactorType.PEBBLE_BED) pebbleLines(lines);
        if (r.getDouble("Boron") >= 0.05)
            lines.add(Component.translatable("cnaadditions.goggles.boron", String.format(Locale.ROOT, "%.1f", r.getDouble("Boron")))
                    .withStyle(ChatFormatting.GRAY));
        if (r.getBoolean("AirIn"))
            lines.add(Component.translatable("cnaadditions.goggles.air_ingress").withStyle(ChatFormatting.RED));
        if (type() == ReactorType.MOLTEN_SALT) saltLines(lines, detailed);
        if (type() == ReactorType.CANDU) {
            Component mod = line("moderator", value(Stat.MODERATOR));
            lines.add(r.getDouble("Moderator") < 0.999 ? mod.copy().withStyle(ChatFormatting.GOLD) : mod);
            if (r.contains("ModTemp") && r.getDouble("ModTemp") >= 0) {
                double sb = r.getDouble("Setback");
                Component temp = line("moderator_temperature", value(Stat.MODERATOR_TEMPERATURE));
                lines.add(sb < 0.999 ? temp.copy().withStyle(ChatFormatting.GOLD) : temp);
                if (sb < 0.999)
                    lines.add(Component.translatable("cnaadditions.goggles.setback", percent(sb)).withStyle(ChatFormatting.GOLD));
                lines.add(line("tritium", value(Stat.TRITIUM)));
            }
        }
        if (r.getBoolean("Voids")) lines.add(line("steam_void", value(Stat.STEAM_VOID)));
        if (r.getBoolean("OrmInterlock")) lines.add(Component.translatable("cnaadditions.goggles.orm_interlock").withStyle(ChatFormatting.GOLD));
        if (r.getInt("FailedFuel") > 0)
            lines.add(Component.translatable("cnaadditions.goggles.failed_fuel", r.getInt("FailedFuel")).withStyle(ChatFormatting.RED));
        lines.add(line("containment", value(Stat.CONTAINMENT)));
        if (r.getBoolean("Contained") && r.getDouble("Hydrogen") > 0.001) {
            Component h = line("hydrogen", value(Stat.HYDROGEN));
            lines.add(r.getDouble("Hydrogen") > 0.02 ? h.copy().withStyle(ChatFormatting.RED) : h);
        }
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
            lines.add(Component.translatable(type() == ReactorType.MOLTEN_SALT ? "cnaadditions.goggles.makeup_needed" : "cnaadditions.goggles.refuel_needed")
                    .withStyle(ChatFormatting.GOLD));
        double restart = r.getDouble("Restart");
        if (restart >= 0) lines.add(line("restart_in", Component.literal(String.format(Locale.ROOT, "%.0f s", restart))));
        if (detailed) {
            lines.add(line("thermal_power", value(Stat.THERMAL_POWER)));
            lines.add(line("decay_heat", value(Stat.DECAY_HEAT)));
            boolean salt = type() == ReactorType.MOLTEN_SALT;
            if (!salt) {
                // A molten salt core has no fuel channels: its fuel is the salt (see saltLines).
                lines.add(line("fuel_temperature", value(Stat.FUEL_TEMPERATURE)));
                lines.add(line("fuelled_rods", value(Stat.FUELLED_RODS)));
                lines.add(line("fuel_burnup", value(Stat.FUEL_BURNUP)));
            }
            lines.add(line("control_rods", Component.literal(Integer.toString(r.getInt("ControlRods")))));
            lines.add(line("shutdown_margin", value(Stat.SHUTDOWN_MARGIN)));
            if (!salt) lines.add(line("cooling", Component.literal(percent(Math.max(0, r.getDouble("Cooling"))))));
            lines.add(Component.translatable(autoRestart ? "cnaadditions.goggles.auto_restart_on" : "cnaadditions.goggles.auto_restart_off")
                    .withStyle(ChatFormatting.DARK_GRAY));
        } else {
            lines.add(Component.translatable("cnaadditions.goggles.sneak_for_more").withStyle(ChatFormatting.DARK_GRAY));
        }
        return lines;
    }

    /** A molten salt plant: where its salt is, its temperatures and flow, its plug, gas and heaters. */
    private void saltLines(List<Component> lines, boolean detailed) {
        var p = com.cnaadditions.CnaConfig.params();
        String phase = r.getString("SaltPhase");
        double total = r.getDouble("SaltTotal"), full = r.getDouble("SaltFull");
        lines.add(line("salt_loop", value(Stat.SALT_LOOP).append(String.format(Locale.ROOT, " (%.0f / %.0f B)", r.getDouble("SaltInLoop") / 1000, full / 1000))));
        if (total < full)
            lines.add(Component.translatable("cnaadditions.goggles.salt_short", String.format(Locale.ROOT, "%.0f", total / 1000),
                    String.format(Locale.ROOT, "%.0f", full / 1000)).withStyle(ChatFormatting.GOLD));
        if (total > r.getDouble("SaltDrainCapacity"))
            lines.add(Component.translatable("cnaadditions.goggles.salt_drain_small").withStyle(ChatFormatting.RED));
        Component temps = line("salt_temperature", value(Stat.SALT_TEMPERATURE));
        boolean hot = r.getDouble("SaltOutlet") > p.msrTripOutlet - 20, cold = "FILLED".equals(phase) && r.getDouble("SaltInlet") < p.msrTripInlet + 10;
        lines.add(hot ? temps.copy().withStyle(ChatFormatting.RED) : cold ? temps.copy().withStyle(ChatFormatting.GOLD) : temps);
        double flow = r.getDouble("PumpFlow"), need = r.getDouble("PumpNeeded");
        Component pumps = line("salt_flow", Component.literal(String.format(Locale.ROOT, "%.0f / %.0f mB/t", flow, need)));
        lines.add(flow < need * 0.75 ? pumps.copy().withStyle(ChatFormatting.GOLD) : pumps);
        if (r.getBoolean("LoopFrozen")) lines.add(Component.translatable("cnaadditions.goggles.salt_frozen").withStyle(ChatFormatting.GOLD));
        if (r.getBoolean("DrainFrozen")) lines.add(Component.translatable("cnaadditions.goggles.salt_drain_frozen").withStyle(ChatFormatting.GOLD));
        if (!r.getBoolean("Fan"))
            lines.add(Component.translatable("FILLED".equals(phase) ? "cnaadditions.goggles.plug_melting" : "cnaadditions.goggles.plug_no_fan")
                    .withStyle("FILLED".equals(phase) ? ChatFormatting.RED : ChatFormatting.GOLD));
        if (r.getBoolean("DrainDemand")) lines.add(Component.translatable("cnaadditions.goggles.drain_demand").withStyle(ChatFormatting.RED));
        if (r.getBoolean("ExchangerForced")) lines.add(Component.translatable("cnaadditions.goggles.exchanger_forced").withStyle(ChatFormatting.GOLD));
        if (r.getInt("Spargers") == 0) lines.add(Component.translatable("cnaadditions.goggles.no_sparger").withStyle(ChatFormatting.GOLD));
        else if (!r.getBoolean("Sparging") && "FILLED".equals(phase))
            lines.add(Component.translatable("cnaadditions.goggles.not_sparging").withStyle(ChatFormatting.GOLD));
        if ("DRAINED".equals(phase) && r.getDouble("Helium") < p.msrFillHelium * full / 1000)
            lines.add(Component.translatable("cnaadditions.goggles.salt_helium_low", String.format(Locale.ROOT, "%.0f", p.msrFillHelium * full / 1000))
                    .withStyle(ChatFormatting.GOLD));
        if ("DRAINED".equals(phase) && total >= full) {
            double fillTemp = p.msrFillTemp;
            if (r.getDouble("SaltDrain") < fillTemp || r.getDouble("SaltInlet") < fillTemp || r.getDouble("SaltGraphite") < fillTemp)
                lines.add(Component.translatable("cnaadditions.goggles.salt_heating", String.format(Locale.ROOT, "%.0f", fillTemp)).withStyle(ChatFormatting.AQUA));
        }
        if (detailed) {
            lines.add(line("salt_core", Component.literal(r.getString("CoreSize") + ", " + r.getInt("Channels"))));
            lines.add(line("salt_fissile", Component.literal(String.format(Locale.ROOT, "%.3f (k\u221e %.3f)", r.getDouble("Fissile"), r.getDouble("KInf")))));
            lines.add(line("salt_graphite", Component.literal(String.format(Locale.ROOT, "%.0f \u00b0C", r.getDouble("SaltGraphite")))));
            lines.add(line("salt_drain", Component.literal(String.format(Locale.ROOT, "%.0f \u00b0C, %.0f B", r.getDouble("SaltDrain"),
                    Math.max(0, total - r.getDouble("SaltInLoop")) / 1000))));
            lines.add(line("salt_heaters", Component.translatable("cnaadditions.goggles.salt_heaters_value", r.getInt("LoopHeaters"), r.getInt("DrainHeaters"),
                    String.format(Locale.ROOT, "%.0f", r.getDouble("LoopHeat") + r.getDouble("DrainHeat")))));
            lines.add(line("salt_helium", Component.literal(String.format(Locale.ROOT, "%.0f mB", r.getDouble("Helium")))));
            lines.add(line("salt_plug", Component.translatable(r.getDouble("Plug") > 0.5 ? "cnaadditions.goggles.plug_open" : "cnaadditions.goggles.plug_frozen")));
            lines.add(line("salt_exchanged", Component.literal(percent(r.getDouble("Exchanged")))));
            lines.add(line("salt_breeding", Component.translatable("cnaadditions.goggles.salt_breeding_value",
                    String.format(Locale.ROOT, "%.2f", r.getDouble("BreedingRatio")), String.format(Locale.ROOT, "%.2f", r.getDouble("Thorium")))));
            lines.add(line("salt_protactinium", Component.translatable("cnaadditions.goggles.salt_protactinium_value",
                    String.format(Locale.ROOT, "%.1f", r.getDouble("Pa")), String.format(Locale.ROOT, "%.1f", r.getDouble("PaTank")),
                    String.format(Locale.ROOT, "%.0f", r.getDouble("PaCapacity")), r.getInt("Processors"))));
        }
    }

    /** A pebble bed's gas, its columns, and the setback when its gas flow or hot gas limits it. */
    private void pebbleLines(List<Component> lines) {
        lines.add(line("pebble_columns", Component.translatable("cnaadditions.goggles.pebble_columns_value", r.getInt("PebbleColumns"),
                Component.translatable("cnaadditions.coolant." + r.getString("Coolant").toLowerCase(Locale.ROOT)))));
        if (r.getInt("LooseChannels") > 0)
            lines.add(Component.translatable("cnaadditions.goggles.loose_channels", r.getInt("LooseChannels")).withStyle(ChatFormatting.GOLD));
        double sb = r.contains("GasSetback") ? r.getDouble("GasSetback") : 1;
        if (sb < 0.999)
            lines.add(Component.translatable(r.getBoolean("Runback") ? "cnaadditions.goggles.gas_runback" : "cnaadditions.goggles.gas_setback", percent(sb))
                    .withStyle(ChatFormatting.GOLD));
    }

    /** A PWR's pressure, its vessel and its refuelling outage. */
    private void pressureLines(List<Component> lines) {
        double bar = r.getDouble("Pressure");
        var p = com.cnaadditions.CnaConfig.params();
        if (r.getBoolean("Breached"))
            lines.add(Component.translatable("cnaadditions.goggles.vessel_breached", r.getString("Gap")).withStyle(ChatFormatting.RED));
        Component pressure = line("loop_pressure_short", value(Stat.LOOP_PRESSURE));
        lines.add(bar >= p.reliefOpen ? pressure.copy().withStyle(ChatFormatting.RED) : pressure);
        if (!r.getBoolean("Heated")) lines.add(Component.translatable("cnaadditions.goggles.pressuriser_cold").withStyle(ChatFormatting.GOLD));
        if (r.getInt("ReliefValves") == 0) lines.add(Component.translatable("cnaadditions.goggles.no_relief_valve").withStyle(ChatFormatting.RED));
        lines.add(line("outage", value(Stat.OUTAGE)));
        if (r.getInt("Pending") > 0)
            lines.add(Component.translatable("cnaadditions.goggles.outage_pending", r.getInt("Pending")).withStyle(ChatFormatting.GOLD));
        if (!r.getBoolean("AutoRefuel")) lines.add(Component.translatable("cnaadditions.goggles.no_auto_refuel").withStyle(ChatFormatting.GOLD));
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
