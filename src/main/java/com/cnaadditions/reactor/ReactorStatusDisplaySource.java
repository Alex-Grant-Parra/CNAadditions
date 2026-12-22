package com.cnaadditions.reactor;

import com.cnaadditions.client.FilteredScrollInput;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.source.SingleLineDisplaySource;
import com.simibubi.create.content.redstone.displayLink.target.DisplayTargetStats;
import com.simibubi.create.foundation.gui.ModularGuiLineBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** One reactor statistic as a single line, chosen in the Display Link screen; optionally labelled. */
public class ReactorStatusDisplaySource extends SingleLineDisplaySource {

    public enum Stat {
        HOTSPOT, AVERAGE, MELTDOWN, FUEL_LEVEL, FUEL_TIME, ACTIVE_RODS, FUEL_ITEMS, VENT_HEAT;

        String key() {
            return "cnaadditions.display_source.reactor_status." + name().toLowerCase();
        }
    }

    @Override
    protected MutableComponent provideLine(DisplayLinkContext context, DisplayTargetStats stats) {
        ReactorScan scan = ReactorScan.scan(context.level(), context.getSourcePos());
        if (scan == null) return Component.translatable("cnaadditions.display_source.no_reactor");
        return Component.literal(value(scan, stat(context)));
    }

    /** The text shown for a statistic; "-" when the reactor has nothing to measure for it. */
    public static String value(ReactorScan scan, Stat stat) {
        if (stat == Stat.FUEL_ITEMS) return Integer.toString(scan.fuelItems);
        if (stat == Stat.VENT_HEAT) return scan.vents.isEmpty() ? "-" : ReactorMap.heat(scan.ventHeatTotal / scan.vents.size());
        if (!scan.hasRods()) return "-";
        return switch (stat) {
            case HOTSPOT -> ReactorMap.heat(scan.hottest().heat());
            case AVERAGE -> ReactorMap.heat(scan.averageHeat());
            case MELTDOWN -> ReactorMap.percent(scan.fraction(scan.hottest().heat()));
            case FUEL_LEVEL -> ReactorMap.percent((float) scan.totalFuel() / ((long) scan.rods.size() * ReactorScan.ROD_FUEL_CAPACITY));
            case FUEL_TIME -> ReactorMap.duration(scan.lowestActiveFuel());
            case ACTIVE_RODS -> scan.activeRods() + "/" + scan.rods.size();
            default -> "-";
        };
    }

    private static Stat stat(DisplayLinkContext context) {
        int i = context.sourceConfig().getInt("Mode");
        return Stat.values()[Math.clamp(i, 0, Stat.values().length - 1)];
    }

    @Override
    protected boolean allowsLabeling(DisplayLinkContext context) {
        return true;
    }

    @Override
    public int getPassiveRefreshTicks() {
        return 40;
    }

    @Override
    public void initConfigurationWidgets(DisplayLinkContext context, ModularGuiLineBuilder builder, boolean isFirstLine) {
        super.initConfigurationWidgets(context, builder, isFirstLine);
        if (isFirstLine) return;
        List<Component> options = new ArrayList<>();
        for (Stat s : Stat.values()) options.add(Component.translatable(s.key()));
        FilteredScrollInput.add(builder, 120, ReactorDisplayOptions.status(context, this), options,
                Component.translatable("cnaadditions.display_source.reactor_status.display"), "Mode");
    }
}
