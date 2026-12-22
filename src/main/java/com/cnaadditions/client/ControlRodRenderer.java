package com.cnaadditions.client;

import com.cnaadditions.CnaAdditions;
import com.cnaadditions.Registration;
import com.cnaadditions.pressure.PressureVesselBlock;
import com.cnaadditions.reactor.control.ControlRodBlock;
import com.cnaadditions.reactor.control.ControlRodBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * Draws a control rod sliding out of its channel as it is withdrawn. Rod blocks stacked along their axis are one
 * channel: the block at its open end draws one rod, as long as the column times how far out it is on average. It
 * comes out of the top of a vertical channel and out of either open end of a horizontal one, and passes through a
 * Pressure Vessel wall to stand above the lid. Nothing is drawn where the space beyond is taken.
 */
public final class ControlRodRenderer implements BlockEntityRenderer<ControlRodBlockEntity> {
    private static final PartialModel GRAPHITE = model("graphite_tipped");
    private static final PartialModel BORON = model("boron_carbide");
    private static final int MAX_COLUMN = 32, MAX_WALL = 4;

    private static PartialModel model(String type) {
        return PartialModel.of(ResourceLocation.fromNamespaceAndPath(CnaAdditions.MOD_ID, "block/" + type + "_control_rod_mast"));
    }

    /** Made when the mod is constructed: partial models must exist before models are baked. */
    public static void register(IEventBus modBus) {
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class,
                e -> e.registerBlockEntityRenderer(Registration.CONTROL_ROD_BE.get(), context -> new ControlRodRenderer()));
    }

    /** The rod a block draws: which way it comes out, the blocks in its column, and how many wall blocks it passes. */
    private record Mast(Direction out, int column, int wall) {}

    private static boolean sameChannel(Level level, BlockPos pos, BlockState state) {
        BlockState other = level.getBlockState(pos);
        return other.is(state.getBlock()) && other.getValue(ControlRodBlock.AXIS) == state.getValue(ControlRodBlock.AXIS);
    }

    /** The wall blocks between the channel's end and open space in direction {@code out}, or -1 when it is blocked. */
    private static int wallBeyond(Level level, BlockPos end, Direction out) {
        for (int n = 0; n <= MAX_WALL; n++) {
            BlockState beyond = level.getBlockState(end.relative(out, n + 1));
            if (beyond.canBeReplaced()) return n;
            if (!(beyond.getBlock() instanceof PressureVesselBlock)) return -1;
        }
        return -1;
    }

    private static int blocksToward(Level level, BlockPos from, BlockState state, Direction dir) {
        int n = 0;
        while (n < MAX_COLUMN && sameChannel(level, from.relative(dir, n + 1), state)) n++;
        return n;
    }

    private static Mast mast(ControlRodBlockEntity rod) {
        Level level = rod.getLevel();
        BlockState state = rod.getBlockState();
        BlockPos pos = rod.getBlockPos();
        if (level == null || !(state.getBlock() instanceof ControlRodBlock)) return null;
        Direction.Axis axis = state.getValue(ControlRodBlock.AXIS);
        Direction up = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
        int above = blocksToward(level, pos, state, up);
        int below = blocksToward(level, pos, state, up.getOpposite());
        BlockPos top = pos.relative(up, above), bottom = pos.relative(up.getOpposite(), below);
        int wall = wallBeyond(level, top, up);
        if (wall >= 0) return above == 0 ? new Mast(up, below + 1, wall) : null;
        if (axis == Direction.Axis.Y) return null;
        wall = wallBeyond(level, bottom, up.getOpposite());
        return wall >= 0 && below == 0 ? new Mast(up.getOpposite(), above + 1, wall) : null;
    }

    /** How far out the column's rod is, in blocks. */
    private static float length(ControlRodBlockEntity end, Mast mast, float partialTick) {
        float out = 0;
        for (int i = 0; i < mast.column(); i++) {
            if (end.getLevel().getBlockEntity(end.getBlockPos().relative(mast.out(), -i)) instanceof ControlRodBlockEntity rod)
                out += 1 - rod.shownInsertion(partialTick);
        }
        return out;
    }

    @Override
    public void render(ControlRodBlockEntity rod, float partialTick, PoseStack ms, MultiBufferSource buffers, int light, int overlay) {
        Mast mast = mast(rod);
        if (mast == null) return;
        float length = length(rod, mast, partialTick);
        if (length < 0.01f) return;
        BlockState state = rod.getBlockState();
        PartialModel model = state.is(Registration.BORON_CARBIDE_CONTROL_ROD.get()) ? BORON : GRAPHITE;
        int outside = LevelRenderer.getLightColor(rod.getLevel(), rod.getBlockPos().relative(mast.out(), mast.wall() + 1));

        ms.pushPose();
        ms.translate(0.5, 0.5, 0.5);
        ms.mulPose(mast.out().getRotation());
        ms.translate(-0.5, -0.5, -0.5);
        // Whole-block lengths of rod from the tip down; the last one reaches back into the channel, where it is hidden.
        for (int i = 0; i < Math.ceil(length); i++) {
            float base = mast.wall() + length - i;
            CachedBuffers.partial(model, state).translate(0, base, 0).light(outside).renderInto(ms, buffers.getBuffer(RenderType.solid()));
        }
        ms.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(ControlRodBlockEntity rod) {
        Mast mast = mast(rod);
        AABB block = new AABB(rod.getBlockPos());
        if (mast == null) return block;
        int reach = mast.column() + mast.wall();
        return block.expandTowards(mast.out().getStepX() * reach, mast.out().getStepY() * reach, mast.out().getStepZ() * reach);
    }
}
