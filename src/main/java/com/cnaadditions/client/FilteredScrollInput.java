package com.cnaadditions.client;

import com.cnaadditions.mixin.ModularGuiLineBuilderAccessor;
import com.simibubi.create.foundation.gui.ModularGuiLineBuilder;
import com.simibubi.create.foundation.gui.widget.ScrollInput;
import com.simibubi.create.foundation.gui.widget.SelectionScrollInput;
import java.util.Arrays;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * A selection scroll input listing only some of its options, while the value saved and loaded stays the option's number
 * in the full list. So a Display Link keeps its meaning whatever the list happened to hold when it was set.
 */
public class FilteredScrollInput extends SelectionScrollInput {
    private final int[] values;

    private FilteredScrollInput(int x, int y, int width, int height, int[] values) {
        super(x, y, width, height);
        this.values = values;
    }

    /** Adds the input to a Display Link screen line, as {@code addSelectionScrollInput} would. */
    public static void add(ModularGuiLineBuilder builder, int width, int[] values, List<? extends Component> allOptions,
            MutableComponent title, String key) {
        ModularGuiLineBuilderAccessor line = (ModularGuiLineBuilderAccessor) builder;
        // The same box the builder's own method makes.
        FilteredScrollInput input = new FilteredScrollInput(line.cnaadditions$x(), line.cnaadditions$y() - 4, width, 18, values);
        line.cnaadditions$addScrollInput(input, (ScrollInput i, Object label) -> {
            input.forOptions(Arrays.stream(values).mapToObj(allOptions::get).toList());
            input.titled(title);
        }, key);
    }

    @Override
    public int getState() {
        return values[state];
    }

    @Override
    public ScrollInput setState(int value) {
        int index = 0;
        for (int i = 0; i < values.length; i++) if (values[i] == value) index = i;
        return super.setState(index);
    }
}
