package com.cnaadditions.mixin;

import com.simibubi.create.foundation.gui.ModularGuiLineBuilder;
import com.simibubi.create.foundation.gui.widget.ScrollInput;
import java.util.function.BiConsumer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lets a display source add its own kind of scroll input to a Display Link screen line. */
@Mixin(value = ModularGuiLineBuilder.class, remap = false)
public interface ModularGuiLineBuilderAccessor {
    @Accessor("x")
    int cnaadditions$x();

    @Accessor("y")
    int cnaadditions$y();

    @Invoker("addScrollInput")
    <T extends ScrollInput> void cnaadditions$addScrollInput(T input, BiConsumer<T, Object> setup, String key);
}
