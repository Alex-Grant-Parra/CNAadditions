package com.cnaadditions.fuel;

import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.INamedIconOptions;
import com.simibubi.create.foundation.gui.AllIcons;
import java.util.Locale;

/** How a refuelling port moves assemblies into the fuel channels it touches. */
public enum PortMode implements INamedIconOptions {
    /** Fills empty channels and replaces spent assemblies by itself, one channel at a time. */
    AUTO_SWAP(AllIcons.I_REFRESH),
    /** A redstone pulse pushes one fresh assembly into the line; the far end's assembly leaves the other side. */
    PUSH_THROUGH(AllIcons.I_MOVE_PLACE);

    private final AllIcons icon;

    PortMode(AllIcons icon) {
        this.icon = icon;
    }

    @Override
    public AllIcons getIcon() {
        return icon;
    }

    @Override
    public String getTranslationKey() {
        return "cnaadditions.port.mode." + name().toLowerCase(Locale.ROOT);
    }
}
