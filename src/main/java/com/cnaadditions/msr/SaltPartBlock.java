package com.cnaadditions.msr;

import com.cnaadditions.reactor.control.ReactorPartBlock;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * A plain block of a molten salt plant: Core Vessel Wall, Sealed Graphite Block, Salt Port, Control Rod Thimble, Salt
 * Pipe, Sparger, Drain Tank or Salt Heater. What each does is worked out by the Reactor Controller.
 */
public class SaltPartBlock extends ReactorPartBlock implements SaltPart {
    private final Kind kind;
    private final int tooltipLines;

    public SaltPartBlock(Kind kind, int tooltipLines, Properties properties) {
        super(properties);
        this.kind = kind;
        this.tooltipLines = tooltipLines;
        registerDefaultState(defaultBlockState().setValue(WATERLOGGED, false));
    }

    @Override
    public Kind saltKind() {
        return kind;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        for (int i = 0; i < tooltipLines; i++)
            tooltip.add(Component.translatable("cnaadditions.tooltip." + kind.key() + (i == 0 ? "" : "." + i))
                    .withStyle(i == 0 ? ChatFormatting.GRAY : ChatFormatting.DARK_GRAY));
    }
}
