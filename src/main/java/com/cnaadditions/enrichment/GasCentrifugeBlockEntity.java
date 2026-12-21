package com.cnaadditions.enrichment;

import com.cnaadditions.CnaConfig;
import com.cnaadditions.reactor.physics.Params;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.CenteredSideValueBoxTransform;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * A stage of a Gas Centrifuge column: a vertical stack of these blocks forms one countercurrent cascade, with no pipes
 * between stages. Each block passes slightly enriched gas up and slightly depleted gas down.
 * <ul>
 *   <li>Natural UF6 piped into any block is fed in at that stage. More blocks above the feed raise the product assay;
 *   more below lower the tails assay, so less uranium is wasted.</li>
 *   <li>The top block gives the product to pipes: LEU 2% UF6, or 4.5% when the column is set to it (on any block's side).
 *   The bottom block gives depleted UF6. Product richer than the grade is down-blended with feed, so nothing is wasted.
 *   After a change the column waits until its old product has been piped out.</li>
 *   <li>Separation needs speed: nothing below {@link Params#centrifugeMinRpm}, the full stage separation factor at
 *   {@link Params#centrifugeFullRpm}. Throughput per column is limited, so more output means more columns.</li>
 * </ul>
 * The bottom block runs the column and holds its product and tails.
 */
public class GasCentrifugeBlockEntity extends KineticBlockEntity {
    public static final int FEED_CAPACITY = 1000, PRODUCT_CAPACITY = 4000, TAILS_CAPACITY = 4000, MAX_HEIGHT = 32;
    /** Grades a column can be set to make, weakest first. A column makes the first until told otherwise. */
    public static final List<UraniumGrade> PRODUCTS = List.of(UraniumGrade.LEU_2, UraniumGrade.LEU_45, UraniumGrade.LEU_12);

    public enum Status {
        NO_SPEED, TOO_SLOW, NO_FEED, TOO_SHORT, FULL, CHANGING, RUNNING;

        public String key() {
            return "cnaadditions.centrifuge.status." + name().toLowerCase(Locale.ROOT);
        }
    }

    /** Natural UF6 waiting to be fed in at this stage, mB. */
    private double feed;
    private ScrollValueBehaviour gradeSetting;
    /** Bottom block only: the grade of the product in the tank. */
    private int storedGrade;
    // Bottom block only: the column's output and what it last did (synced for goggles).
    private double product, tails;
    private Status status = Status.NO_FEED;
    private int height = 1, feedStage = -1, stagesShort;
    private double alpha = 1, productAssay = Cascade.NATURAL, tailsAssay = Cascade.NATURAL, feedPerSecond;
    private double windowFeed;
    private int windowTicks, signal, syncIn;
    private boolean dirty;
    private final IFluidHandler handler = new Handler();

    public GasCentrifugeBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public IFluidHandler fluidHandler() {
        return handler;
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        super.addBehaviours(behaviours);
        gradeSetting = new ScrollValueBehaviour(Component.translatable("cnaadditions.centrifuge.grade"), this,
                new CenteredSideValueBoxTransform((state, side) -> side.getAxis().isHorizontal()))
                .between(0, PRODUCTS.size() - 1)
                .withFormatter(v -> percent1(PRODUCTS.get(Math.clamp(v, 0, PRODUCTS.size() - 1)).assay))
                .withCallback(v -> setGrade(PRODUCTS.get(Math.clamp(v, 0, PRODUCTS.size() - 1))));
        behaviours.add(gradeSetting);
    }

    private static String percent1(double assay) {
        return String.format(Locale.ROOT, assay * 100 % 1 == 0 ? "%.0f%%" : "%.1f%%", assay * 100);
    }

    /** Sets the grade the whole column makes. */
    public void setGrade(UraniumGrade grade) {
        if (level == null || level.isClientSide) return;
        int v = PRODUCTS.indexOf(grade);
        for (GasCentrifugeBlockEntity be : column()) {
            if (be.gradeSetting.value == v) continue;
            be.gradeSetting.value = v; // not setValue: that would come back here
            be.changed();
        }
        bottom().changed();
    }

    /** The grade this block's column is set to make. */
    public UraniumGrade grade() {
        return PRODUCTS.get(Math.clamp(bottom().gradeSetting.getValue(), 0, PRODUCTS.size() - 1));
    }

    /** The grade of the product in this block's column: the old one until the tank has been emptied after a change. */
    public UraniumGrade productGrade() {
        return PRODUCTS.get(Math.clamp(bottom().storedGrade, 0, PRODUCTS.size() - 1));
    }

    // ------------------------------------------------------------------ column

    private boolean isStage(BlockPos pos) {
        return level != null && level.getBlockEntity(pos) instanceof GasCentrifugeBlockEntity;
    }

    /** The bottom block of this block's column. */
    public GasCentrifugeBlockEntity bottom() {
        BlockPos pos = worldPosition;
        for (int i = 0; i < MAX_HEIGHT && isStage(pos.below()); i++) pos = pos.below();
        return level != null && level.getBlockEntity(pos) instanceof GasCentrifugeBlockEntity be ? be : this;
    }

    /** The column from the bottom up, at most {@link #MAX_HEIGHT} blocks. */
    public List<GasCentrifugeBlockEntity> column() {
        List<GasCentrifugeBlockEntity> list = new ArrayList<>();
        BlockPos pos = bottom().worldPosition;
        while (list.size() < MAX_HEIGHT && level.getBlockEntity(pos) instanceof GasCentrifugeBlockEntity be) {
            list.add(be);
            pos = pos.above();
        }
        return list;
    }

    private boolean isBottom() {
        return !isStage(worldPosition.below());
    }

    private boolean isTop() {
        return !isStage(worldPosition.above());
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
        if (isBottom()) run(CnaConfig.params());
        if (--syncIn <= 0 && dirty) {
            syncIn = 10;
            dirty = false;
            sendData();
        }
    }

    private void changed() {
        dirty = true;
        setChanged();
    }

    /** One tick of the whole column, run by its bottom block. */
    private void run(Params p) {
        List<GasCentrifugeBlockEntity> col = column();
        int n = col.size();
        double share = p.centrifugeSpeedShare(getSpeed());
        double a = 1 + (p.centrifugeAlpha - 1) * share;
        double budget = p.centrifugeFeedRate * share;
        Status st;
        if (getSpeed() == 0) st = Status.NO_SPEED;
        else if (share <= 0) st = Status.TOO_SLOW;
        else st = Status.NO_FEED;

        UraniumGrade grade = grade();
        if (PRODUCTS.get(storedGrade) != grade && product < 1) {
            storedGrade = PRODUCTS.indexOf(grade);
            product = 0;
            changed();
        }
        boolean waiting = PRODUCTS.get(storedGrade) != grade;
        if (waiting && st == Status.NO_FEED) st = Status.CHANGING;

        int shownStage = -1, shortBy = 0;
        double shownProduct = Cascade.NATURAL, shownTails = Cascade.NATURAL, used = 0;
        for (int i = 0; i < n; i++) {
            GasCentrifugeBlockEntity stage = col.get(i);
            if (stage.feed < 1e-9) continue;
            double xp = Cascade.productAssay(Cascade.NATURAL, a, n - 1 - i, p.maxAssay);
            double xw = Cascade.tailsAssay(Cascade.NATURAL, a, i);
            if (shownStage < 0) {
                shownStage = i;
                shownProduct = xp;
                shownTails = xw;
            }
            if (share <= 0 || waiting) continue;
            if (xp < grade.assay - 1e-9) {
                if (st == Status.NO_FEED) {
                    st = Status.TOO_SHORT;
                    int need = Cascade.stagesAbove(Cascade.NATURAL, a, grade.assay);
                    shortBy = need < 0 ? 0 : need - (n - 1 - i);
                }
                continue;
            }
            Cascade.Step step = Cascade.step(Math.min(stage.feed, budget - used), Cascade.NATURAL, xp, xw, grade.assay,
                    PRODUCT_CAPACITY - product, TAILS_CAPACITY - tails);
            if (step.feedUsed() <= 0) {
                if (st == Status.NO_FEED || st == Status.TOO_SHORT) st = budget - used > 1e-9 ? Status.FULL : st;
                continue;
            }
            stage.feed -= step.feedUsed();
            stage.changed();
            product += step.product();
            tails += step.tails();
            used += step.feedUsed();
            st = Status.RUNNING;
            shownStage = i;
            shownProduct = xp;
            shownTails = xw;
        }
        windowFeed += used;
        if (++windowTicks >= 20) {
            feedPerSecond = windowFeed * 20.0 / windowTicks;
            windowFeed = 0;
            windowTicks = 0;
            changed();
        }
        if (st != status || n != height || shownStage != feedStage || shortBy != stagesShort || Math.abs(a - alpha) > 1e-4
                || Math.abs(shownProduct - productAssay) > 1e-6) changed();
        status = st;
        height = n;
        feedStage = shownStage;
        stagesShort = shortBy;
        alpha = a;
        productAssay = shownProduct;
        tailsAssay = shownTails;
        if (used > 0) changed();
        updateSignal(col);
    }

    private void updateSignal(List<GasCentrifugeBlockEntity> col) {
        int s = (int) Math.floor(product / PRODUCT_CAPACITY * 14) + (product >= 1 ? 1 : 0);
        s = Math.clamp(s, 0, 15);
        if (s == signal) return;
        signal = s;
        for (GasCentrifugeBlockEntity be : col) level.updateNeighbourForOutputSignal(be.worldPosition, be.getBlockState().getBlock());
    }

    /** Comparator level of this block's column: how full its product tank is. */
    public int comparator() {
        return bottom().signal;
    }

    public Status status() {
        return bottom().status;
    }

    public double productAssay() {
        return bottom().productAssay;
    }

    public double tailsAssay() {
        return bottom().tailsAssay;
    }

    public double productAmount() {
        return bottom().product;
    }

    public double tailsAmount() {
        return bottom().tails;
    }

    public double feedAmount() {
        return feed;
    }

    // ------------------------------------------------------------------ fluids

    /** Pipes: natural UF6 goes into this stage; the top block gives product, the bottom block tails. */
    private final class Handler implements IFluidHandler {
        @Nullable
        private UraniumGrade output() {
            if (level == null) return null;
            if (isTop()) return productGrade();
            if (isBottom()) return UraniumGrade.DEPLETED;
            return null;
        }

        @Override
        public int getTanks() {
            return 2;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            if (tank == 0) return feed >= 1 ? new FluidStack(UraniumGrade.NATURAL.hexafluoride(), (int) feed) : FluidStack.EMPTY;
            UraniumGrade out = output();
            if (out == null) return FluidStack.EMPTY;
            GasCentrifugeBlockEntity b = bottom();
            int amount = (int) Math.floor(out == UraniumGrade.DEPLETED ? b.tails : b.product);
            return amount > 0 ? new FluidStack(out.hexafluoride(), amount) : FluidStack.EMPTY;
        }

        @Override
        public int getTankCapacity(int tank) {
            if (tank == 0) return FEED_CAPACITY;
            return output() == UraniumGrade.DEPLETED ? TAILS_CAPACITY : PRODUCT_CAPACITY;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return tank == 0 && stack.getFluid().isSame(UraniumGrade.NATURAL.hexafluoride());
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            if (!isFluidValid(0, resource)) return 0;
            int room = (int) Math.floor(FEED_CAPACITY - feed);
            int n = Math.min(room, resource.getAmount());
            if (n > 0 && action.execute()) {
                feed += n;
                changed();
            }
            return Math.max(n, 0);
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            UraniumGrade out = output();
            if (out == null || !resource.getFluid().isSame(out.hexafluoride())) return FluidStack.EMPTY;
            return drain(resource.getAmount(), action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            UraniumGrade out = output();
            if (out == null) return FluidStack.EMPTY;
            GasCentrifugeBlockEntity b = bottom();
            boolean depleted = out == UraniumGrade.DEPLETED;
            int n = Math.min(maxDrain, (int) Math.floor(depleted ? b.tails : b.product));
            if (n <= 0) return FluidStack.EMPTY;
            if (action.execute()) {
                if (depleted) b.tails -= n;
                else b.product -= n;
                b.changed();
            }
            return new FluidStack(out.hexafluoride(), n);
        }
    }

    // ------------------------------------------------------------------ save and goggles

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putDouble("Feed", feed);
        tag.putDouble("Product", product);
        tag.putDouble("Tails", tails);
        tag.putString("Status", status.name());
        tag.putInt("Height", height);
        tag.putInt("FeedStage", feedStage);
        tag.putInt("StagesShort", stagesShort);
        tag.putDouble("Alpha", alpha);
        tag.putDouble("ProductAssay", productAssay);
        tag.putDouble("TailsAssay", tailsAssay);
        tag.putDouble("FeedPerSecond", feedPerSecond);
        tag.putInt("Signal", signal);
        tag.putInt("StoredGrade", storedGrade);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        feed = tag.getDouble("Feed");
        product = tag.getDouble("Product");
        tails = tag.getDouble("Tails");
        try {
            status = Status.valueOf(tag.getString("Status"));
        } catch (IllegalArgumentException e) {
            status = Status.NO_FEED;
        }
        height = Math.max(1, tag.getInt("Height"));
        feedStage = tag.contains("FeedStage") ? tag.getInt("FeedStage") : -1;
        stagesShort = tag.getInt("StagesShort");
        alpha = tag.contains("Alpha") ? tag.getDouble("Alpha") : 1;
        productAssay = tag.contains("ProductAssay") ? tag.getDouble("ProductAssay") : Cascade.NATURAL;
        tailsAssay = tag.contains("TailsAssay") ? tag.getDouble("TailsAssay") : Cascade.NATURAL;
        feedPerSecond = tag.getDouble("FeedPerSecond");
        signal = tag.getInt("Signal");
        storedGrade = Math.clamp(tag.getInt("StoredGrade"), 0, PRODUCTS.size() - 1);
    }

    public static String percent(double assay) {
        return String.format(Locale.ROOT, "%.2f%%", assay * 100);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        GasCentrifugeBlockEntity b = bottom();
        int stage = 0;
        for (BlockPos pos = worldPosition; pos.getY() > b.worldPosition.getY(); pos = pos.below()) stage++;
        tooltip.add(Component.literal("    ").append(Component.translatable("block.cnaadditions.gas_centrifuge")).withStyle(ChatFormatting.WHITE));
        tooltip.add(line(Component.translatable("cnaadditions.goggles.centrifuge.stage", stage + 1, b.height), ChatFormatting.GRAY));
        Component status = b.status == Status.TOO_SHORT
                ? Component.translatable(b.status.key(), b.stagesShort, percent1(grade().assay))
                : Component.translatable(b.status.key(), (int) Math.round(CnaConfig.params().centrifugeMinRpm));
        tooltip.add(line(status, b.status == Status.RUNNING ? ChatFormatting.GREEN : ChatFormatting.GOLD));
        tooltip.add(line(Component.translatable("cnaadditions.goggles.centrifuge.separation", String.format(Locale.ROOT, "%.3f", b.alpha)), ChatFormatting.GRAY));
        if (b.feedStage >= 0) {
            tooltip.add(line(Component.translatable("cnaadditions.goggles.centrifuge.assays", b.feedStage + 1, percent(b.productAssay), percent(b.tailsAssay)), ChatFormatting.GRAY));
        }
        tooltip.add(line(Component.translatable("cnaadditions.goggles.centrifuge.feed", (int) Math.floor(feed), FEED_CAPACITY,
                String.format(Locale.ROOT, "%.1f", b.feedPerSecond)), ChatFormatting.GRAY));
        tooltip.add(line(Component.translatable("cnaadditions.goggles.centrifuge.product", Component.translatable(productGrade().key()),
                (int) Math.floor(b.product), PRODUCT_CAPACITY), ChatFormatting.GRAY));
        tooltip.add(line(Component.translatable("cnaadditions.goggles.centrifuge.tails", (int) Math.floor(b.tails), TAILS_CAPACITY), ChatFormatting.GRAY));
        super.addToGoggleTooltip(tooltip, isPlayerSneaking);
        return true;
    }

    private static Component line(Component c, ChatFormatting style) {
        return Component.literal("    ").append(c).withStyle(style);
    }
}
