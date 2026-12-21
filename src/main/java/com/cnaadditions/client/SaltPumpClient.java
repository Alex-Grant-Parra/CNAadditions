package com.cnaadditions.client;

import com.cnaadditions.CnaAdditions;
import com.cnaadditions.Registration;
import com.cnaadditions.msr.SaltPumpBlockEntity;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import com.simibubi.create.content.kinetics.base.SingleAxisRotatingVisual;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Draws the High-Temperature Pump's turning cogwheel, as Create draws a Mechanical Pump's. */
public final class SaltPumpClient {
    /** Made when the mod is constructed: partial models must exist before models are baked. */
    private static final PartialModel COG = PartialModel.of(ResourceLocation.fromNamespaceAndPath(CnaAdditions.MOD_ID, "block/salt_pump_cog"));

    private SaltPumpClient() {}

    public static void register(IEventBus modBus) {
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class,
                e -> e.registerBlockEntityRenderer(Registration.SALT_PUMP_BE.get(), Renderer::new));
        modBus.addListener(FMLClientSetupEvent.class, e -> e.enqueueWork(() -> SimpleBlockEntityVisualizer.builder(Registration.SALT_PUMP_BE.get())
                .factory(SingleAxisRotatingVisual.ofZ(COG))
                .apply()));
    }

    private static final class Renderer extends KineticBlockEntityRenderer<SaltPumpBlockEntity> {
        private Renderer(BlockEntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        protected SuperByteBuffer getRotatedModel(SaltPumpBlockEntity pump, BlockState state) {
            return CachedBuffers.partialFacing(COG, state);
        }
    }
}
