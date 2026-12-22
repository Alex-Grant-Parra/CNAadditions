package com.cnaadditions.reactor;

import com.cnaadditions.client.FilteredScrollInput;
import com.cnaadditions.reactor.control.ReactorControllerBlockEntity;
import com.cnaadditions.reactor.control.ReactorReadout;
import com.cnaadditions.reactor.control.ReactorStructure;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.source.SingleLineDisplaySource;
import com.simibubi.create.content.redstone.displayLink.target.DisplayTargetStats;
import com.simibubi.create.foundation.gui.ModularGuiLineBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** One Reactor Controller reading (power, period, reactivity...) as a single line. */
public class ReactorControlDisplaySource extends SingleLineDisplaySource {

    @Override
    protected MutableComponent provideLine(DisplayLinkContext context, DisplayTargetStats stats) {
        ReactorControllerBlockEntity c = ReactorStructure.findController(context.level(), context.getSourcePos());
        if (c == null) return Component.translatable("cnaadditions.display_source.no_controller");
        return new ReactorReadout(c.readout(), c.autoRestart()).value(stat(context));
    }

    private static ReactorReadout.Stat stat(DisplayLinkContext context) {
        int i = context.sourceConfig().getInt("Mode");
        return ReactorReadout.Stat.values()[Math.clamp(i, 0, ReactorReadout.Stat.values().length - 1)];
    }

    @Override
    protected boolean allowsLabeling(DisplayLinkContext context) {
        return true;
    }

    @Override
    public int getPassiveRefreshTicks() {
        return 20;
    }

    @Override
    public void initConfigurationWidgets(DisplayLinkContext context, ModularGuiLineBuilder builder, boolean isFirstLine) {
        super.initConfigurationWidgets(context, builder, isFirstLine);
        if (isFirstLine) return;
        List<Component> options = new ArrayList<>();
        for (ReactorReadout.Stat s : ReactorReadout.Stat.values()) options.add(Component.translatable(s.key()));
        FilteredScrollInput.add(builder, 120, ReactorDisplayOptions.control(context, this), options,
                Component.translatable("cnaadditions.display_source.reactor_status.display"), "Mode");
    }
}
