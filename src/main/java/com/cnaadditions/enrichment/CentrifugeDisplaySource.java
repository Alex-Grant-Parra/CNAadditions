package com.cnaadditions.enrichment;

import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.source.SingleLineDisplaySource;
import com.simibubi.create.content.redstone.displayLink.target.DisplayTargetStats;
import com.simibubi.create.foundation.gui.ModularGuiLineBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** One Gas Centrifuge column statistic as a single line: the UF6 assays, the column's status or its tanks. */
public class CentrifugeDisplaySource extends SingleLineDisplaySource {
    public enum Stat {
        PRODUCT_ASSAY, TAILS_ASSAY, STATUS, PRODUCT, TAILS;

        String key() {
            return "cnaadditions.display_source.centrifuge." + name().toLowerCase(Locale.ROOT);
        }
    }

    @Override
    protected MutableComponent provideLine(DisplayLinkContext context, DisplayTargetStats stats) {
        if (!(context.getSourceBlockEntity() instanceof GasCentrifugeBlockEntity be)) return Component.literal("-");
        return switch (stat(context)) {
            case PRODUCT_ASSAY -> Component.literal(GasCentrifugeBlockEntity.percent(be.productAssay()));
            case TAILS_ASSAY -> Component.literal(GasCentrifugeBlockEntity.percent(be.tailsAssay()));
            case STATUS -> Component.translatable(be.status().key(), 64);
            case PRODUCT -> Component.literal((int) Math.floor(be.productAmount()) + " mB");
            case TAILS -> Component.literal((int) Math.floor(be.tailsAmount()) + " mB");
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
        builder.addSelectionScrollInput(0, 120, (input, label) -> input
                .forOptions(options)
                .titled(Component.translatable("cnaadditions.display_source.centrifuge.display")), "Mode");
    }
}
