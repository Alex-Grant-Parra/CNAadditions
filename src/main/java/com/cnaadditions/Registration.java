package com.cnaadditions;

import com.cnaadditions.reactor.control.ControlRodBlock;
import com.cnaadditions.reactor.control.ControlRodBlockEntity;
import com.cnaadditions.reactor.control.NeutronDetectorBlock;
import com.cnaadditions.reactor.control.NeutronDetectorBlockEntity;
import com.cnaadditions.reactor.control.ReactorControllerBlock;
import com.cnaadditions.reactor.control.ReactorControllerBlockEntity;
import com.cnaadditions.reactor.physics.RodType;
import java.util.function.Function;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class Registration {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CnaAdditions.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CnaAdditions.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CnaAdditions.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CnaAdditions.MOD_ID);

    private static BlockBehaviour.Properties metal() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(5f, 6f).requiresCorrectToolForDrops().sound(SoundType.NETHERITE_BLOCK);
    }

    public static final DeferredBlock<ReactorControllerBlock> REACTOR_CONTROLLER =
            block("reactor_controller", p -> new ReactorControllerBlock(p.lightLevel(s -> 4)));
    public static final DeferredBlock<ControlRodBlock> GRAPHITE_TIPPED_CONTROL_ROD =
            block("graphite_tipped_control_rod", p -> new ControlRodBlock(RodType.GRAPHITE_TIPPED, p));
    public static final DeferredBlock<ControlRodBlock> BORON_CARBIDE_CONTROL_ROD =
            block("boron_carbide_control_rod", p -> new ControlRodBlock(RodType.BORON_CARBIDE, p));
    public static final DeferredBlock<NeutronDetectorBlock> NEUTRON_DETECTOR =
            block("neutron_detector", NeutronDetectorBlock::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ReactorControllerBlockEntity>> REACTOR_CONTROLLER_BE =
            BLOCK_ENTITIES.register("reactor_controller", () -> BlockEntityType.Builder
                    .of((pos, state) -> new ReactorControllerBlockEntity(Registration.REACTOR_CONTROLLER_BE.get(), pos, state), REACTOR_CONTROLLER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ControlRodBlockEntity>> CONTROL_ROD_BE =
            BLOCK_ENTITIES.register("control_rod", () -> BlockEntityType.Builder
                    .of((pos, state) -> new ControlRodBlockEntity(Registration.CONTROL_ROD_BE.get(), pos, state), GRAPHITE_TIPPED_CONTROL_ROD.get(), BORON_CARBIDE_CONTROL_ROD.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<NeutronDetectorBlockEntity>> NEUTRON_DETECTOR_BE =
            BLOCK_ENTITIES.register("neutron_detector", () -> BlockEntityType.Builder
                    .of((pos, state) -> new NeutronDetectorBlockEntity(Registration.NEUTRON_DETECTOR_BE.get(), pos, state), NEUTRON_DETECTOR.get()).build(null));

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.cnaadditions"))
            .icon(() -> REACTOR_CONTROLLER.get().asItem().getDefaultInstance())
            .displayItems((params, output) -> {
                output.accept(REACTOR_CONTROLLER.get());
                output.accept(GRAPHITE_TIPPED_CONTROL_ROD.get());
                output.accept(BORON_CARBIDE_CONTROL_ROD.get());
                output.accept(NEUTRON_DETECTOR.get());
            })
            .build());

    private Registration() {}

    private static <B extends Block> DeferredBlock<B> block(String name, Function<BlockBehaviour.Properties, B> factory) {
        DeferredBlock<B> block = BLOCKS.register(name, () -> factory.apply(metal()));
        ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties()));
        return block;
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        TABS.register(modBus);
    }
}
