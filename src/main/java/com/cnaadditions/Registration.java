package com.cnaadditions;

import com.cnaadditions.coolant.CoolantFluids;
import com.cnaadditions.coolant.CoolantPortBlock;
import com.cnaadditions.coolant.CoolantPortBlockEntity;
import com.cnaadditions.coolant.HeatExchangerBlock;
import com.cnaadditions.coolant.HeatExchangerBlockEntity;
import com.cnaadditions.fuel.FuelAssemblyItem;
import com.cnaadditions.reactor.control.ControlRodBlock;
import com.cnaadditions.reactor.control.ControlRodBlockEntity;
import com.cnaadditions.reactor.control.GraphiteBlock;
import com.cnaadditions.reactor.control.NeutronDetectorBlock;
import com.cnaadditions.reactor.control.NeutronDetectorBlockEntity;
import com.cnaadditions.reactor.control.ReactorControllerBlock;
import com.cnaadditions.reactor.control.ReactorControllerBlockEntity;
import com.cnaadditions.reactor.physics.RodType;
import com.mojang.serialization.Codec;
import java.util.function.Function;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class Registration {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CnaAdditions.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CnaAdditions.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CnaAdditions.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CnaAdditions.MOD_ID);
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, CnaAdditions.MOD_ID);

    /** Ticks of full-power life left in a fuel assembly. Absent means fresh. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> FUEL_REMAINING =
            COMPONENTS.registerComponentType("fuel_remaining", b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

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

    public static final DeferredBlock<GraphiteBlock> GRAPHITE_BLOCK = block("graphite_block", GraphiteBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(3f, 6f).requiresCorrectToolForDrops().sound(SoundType.STONE));
    public static final DeferredBlock<CoolantPortBlock> COOLANT_PORT = block("coolant_port", CoolantPortBlock::new);
    public static final DeferredBlock<HeatExchangerBlock> HEAT_EXCHANGER = block("heat_exchanger", HeatExchangerBlock::new);

    public static final DeferredHolder<Item, Item> GRAPHITE = ITEMS.register("graphite", () -> new Item(new Item.Properties()));

    public static final DeferredHolder<Item, FuelAssemblyItem> LEGACY_FUEL_ASSEMBLY =
            ITEMS.register("legacy_fuel_assembly", () -> new FuelAssemblyItem(new Item.Properties()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ReactorControllerBlockEntity>> REACTOR_CONTROLLER_BE =
            BLOCK_ENTITIES.register("reactor_controller", () -> BlockEntityType.Builder
                    .of((pos, state) -> new ReactorControllerBlockEntity(Registration.REACTOR_CONTROLLER_BE.get(), pos, state), REACTOR_CONTROLLER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ControlRodBlockEntity>> CONTROL_ROD_BE =
            BLOCK_ENTITIES.register("control_rod", () -> BlockEntityType.Builder
                    .of((pos, state) -> new ControlRodBlockEntity(Registration.CONTROL_ROD_BE.get(), pos, state), GRAPHITE_TIPPED_CONTROL_ROD.get(), BORON_CARBIDE_CONTROL_ROD.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<NeutronDetectorBlockEntity>> NEUTRON_DETECTOR_BE =
            BLOCK_ENTITIES.register("neutron_detector", () -> BlockEntityType.Builder
                    .of((pos, state) -> new NeutronDetectorBlockEntity(Registration.NEUTRON_DETECTOR_BE.get(), pos, state), NEUTRON_DETECTOR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CoolantPortBlockEntity>> COOLANT_PORT_BE =
            BLOCK_ENTITIES.register("coolant_port", () -> BlockEntityType.Builder
                    .of((pos, state) -> new CoolantPortBlockEntity(Registration.COOLANT_PORT_BE.get(), pos, state), COOLANT_PORT.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HeatExchangerBlockEntity>> HEAT_EXCHANGER_BE =
            BLOCK_ENTITIES.register("heat_exchanger", () -> BlockEntityType.Builder
                    .of((pos, state) -> new HeatExchangerBlockEntity(Registration.HEAT_EXCHANGER_BE.get(), pos, state), HEAT_EXCHANGER.get()).build(null));

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.cnaadditions"))
            .icon(() -> REACTOR_CONTROLLER.get().asItem().getDefaultInstance())
            .displayItems((params, output) -> {
                output.accept(REACTOR_CONTROLLER.get());
                output.accept(GRAPHITE_TIPPED_CONTROL_ROD.get());
                output.accept(BORON_CARBIDE_CONTROL_ROD.get());
                output.accept(NEUTRON_DETECTOR.get());
                output.accept(GRAPHITE_BLOCK.get());
                output.accept(COOLANT_PORT.get());
                output.accept(HEAT_EXCHANGER.get());
                output.accept(GRAPHITE.get());
                output.accept(LEGACY_FUEL_ASSEMBLY.get());
            })
            .build());

    private Registration() {}

    private static <B extends Block> DeferredBlock<B> block(String name, Function<BlockBehaviour.Properties, B> factory) {
        return block(name, factory, null);
    }

    private static <B extends Block> DeferredBlock<B> block(String name, Function<BlockBehaviour.Properties, B> factory, BlockBehaviour.Properties props) {
        DeferredBlock<B> block = BLOCKS.register(name, () -> factory.apply(props == null ? metal() : props));
        ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties()));
        return block;
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        TABS.register(modBus);
        COMPONENTS.register(modBus);
        CoolantFluids.register(modBus);
        modBus.addListener(Registration::registerCapabilities);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, COOLANT_PORT_BE.get(), (be, side) -> be.fluidHandler());
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, HEAT_EXCHANGER_BE.get(), (be, side) -> be.fluidHandler());
    }
}
