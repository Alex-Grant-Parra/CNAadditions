package com.cnaadditions.selftest;

import com.cnaadditions.Registration;
import com.cnaadditions.fuel.FuelAssemblyItem;
import com.cnaadditions.radiation.Radiation;
import com.cnaadditions.radiation.RadiationContent;
import com.cnaadditions.radiation.RadiationDose;
import com.cnaadditions.radiation.RadiationField;
import com.cnaadditions.reactor.control.ControlledRod;
import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlock;

/**
 * Phase 7, radiation and shielding. Each scenario stands 60 blocks from the next, beyond any source's reach, with a
 * pig (no AI) as the subject. Rates are checked against the inverse-square law and the half-value layers of what is in
 * between; the stages, the suit and recovery are checked on pigs given a dose directly.
 */
final class RadiationSelfTest {
    private static final int SPACING = 60;
    /** Saved entities load some ticks after their chunk: clean up last run's well after forcing the chunks. */
    private static final int SETUP = 61;
    private static BlockPos o;
    private static Pig open, wall, water, suited, dropped, waste, mild, sick, severe, lethal;
    private static Vec3 chestOpen, chestWall, chestWater, chestSuit, wasteBlock;
    private static ItemEntity hotFuel;
    private static final double MILD = 1500;

    private RadiationSelfTest() {}

    static void tick(ServerLevel level, int tick, BlockPos origin, BiConsumer<String, Boolean> check) {
        switch (tick) {
            case 21 -> forceChunks(level, origin);
            case SETUP - 1 -> clear(level);
            case SETUP -> setUp(level, check);
            case 320 -> checkAll(level, check);
            default -> {}
        }
    }

    private static BlockPos at(int scenario) {
        return o.offset(scenario * SPACING, 0, 0);
    }

    private static void forceChunks(ServerLevel level, BlockPos origin) {
        o = origin;
        for (int s = 0; s <= 7; s++) {
            BlockPos b = at(s);
            for (int cx = -1; cx <= 1; cx++) for (int cz = -1; cz <= 1; cz++) level.setChunkForced((b.getX() >> 4) + cx, (b.getZ() >> 4) + cz, true);
        }
    }

    /**
     * The test world is kept between runs: empty last run's containers (a replaced chest drops its contents) and remove
     * its pigs and dropped items, so every run starts from the same scene.
     */
    private static void clear(ServerLevel level) {
        for (int s = 0; s <= 7; s++) {
            BlockPos b = at(s);
            for (int x = -3; x <= 9; x++) for (int z = -3; z <= 3; z++) {
                level.setBlock(b.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 3);
                for (int y = 0; y <= 4; y++) {
                    if (level.getBlockEntity(b.offset(x, y, z)) instanceof net.minecraft.world.Container c) c.clearContent();
                    level.setBlock(b.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
                }
            }
            for (var e : level.getEntities((net.minecraft.world.entity.Entity) null, new net.minecraft.world.phys.AABB(b).inflate(16),
                    e -> !(e instanceof net.minecraft.world.entity.player.Player))) e.discard();
            RadiationField.addObserver(level, b);
        }
    }

    private static void setUp(ServerLevel level, BiConsumer<String, Boolean> check) {
        pure(level, check);

        // 0: open air.  1: a depleted uranium wall in between.  2: two blocks of water in a glass tank.  3: a full suit.
        chestOpen = chest(level, at(0));
        open = pig(level, at(0).offset(4, 0, 0));
        chestWall = chest(level, at(1));
        for (int y = 0; y <= 3; y++) for (int z = -1; z <= 1; z++) level.setBlock(at(1).offset(2, y, z), Registration.DEPLETED_URANIUM_BLOCK.get().defaultBlockState(), 3);
        wall = pig(level, at(1).offset(4, 0, 0));
        chestWater = chest(level, at(2));
        for (int x = 1; x <= 4; x++) for (int y = 0; y <= 3; y++) for (int z = -1; z <= 1; z++) {
            boolean inside = x >= 2 && x <= 3 && y <= 2 && z == 0;
            level.setBlock(at(2).offset(x, y, z), inside ? Blocks.WATER.defaultBlockState() : Blocks.GLASS.defaultBlockState(), 3);
        }
        water = pig(level, at(2).offset(6, 0, 0));
        chestSuit = chest(level, at(3));
        suited = pig(level, at(3).offset(4, 0, 0));
        suited.setItemSlot(EquipmentSlot.HEAD, new ItemStack(RadiationContent.HAZMAT_HELMET.get()));
        suited.setItemSlot(EquipmentSlot.CHEST, new ItemStack(RadiationContent.HAZMAT_CHESTPLATE.get()));
        suited.setItemSlot(EquipmentSlot.LEGS, new ItemStack(RadiationContent.HAZMAT_LEGGINGS.get()));
        suited.setItemSlot(EquipmentSlot.FEET, new ItemStack(RadiationContent.HAZMAT_BOOTS.get()));

        // 4: a hot spent assembly dropped on the ground.  5: one placed vitrified waste block.
        ItemStack hot = new ItemStack(Registration.LEU2_FUEL_ASSEMBLY.get());
        FuelAssemblyItem.withRemaining(hot, 0);
        hotFuel = new ItemEntity(level, at(4).getX() + 0.5, at(4).getY() + 0.1, at(4).getZ() + 0.5, hot, 0, 0, 0);
        hotFuel.setNeverPickUp();
        hotFuel.setUnlimitedLifetime();
        level.addFreshEntity(hotFuel);
        dropped = pig(level, at(4).offset(4, 0, 0));
        level.setBlock(at(5), Registration.VITRIFIED_WASTE_BLOCK.get().defaultBlockState(), 3);
        wasteBlock = Vec3.atCenterOf(at(5));
        waste = pig(level, at(5).offset(3, 0, 0));

        // 6: stages, given a dose directly, with no source near.
        mild = dosed(level, at(6), 0, MILD);
        sick = dosed(level, at(6), 2, 3000);
        severe = dosed(level, at(6), 4, 4500);
        lethal = dosed(level, at(6), 6, 7000);
    }

    /** Data maps and the shielding sum, with no world needed beyond a row of stone. */
    private static void pure(ServerLevel level, BiConsumer<String, Boolean> check) {
        check.accept("data maps loaded: yellowcake, waste block, fission product waste are radioactive",
                Radiation.itemStrength(Registration.YELLOWCAKE.get()) > 0 && Radiation.blockStrength(Registration.VITRIFIED_WASTE_BLOCK.get()) > 0
                        && Radiation.fluidStrength(new net.neoforged.neoforge.fluids.FluidStack(com.cnaadditions.fuel.ProcessFluids.FISSION_PRODUCT_WASTE.source.get(), 1000)) > 0);
        check.accept(String.format("half-value layers: depleted uranium %.1f, water %.1f, stone %.1f (default), air %.1f",
                        sh(Registration.DEPLETED_URANIUM_BLOCK.get().defaultBlockState()), sh(Blocks.WATER.defaultBlockState()),
                        sh(Blocks.STONE.defaultBlockState()), sh(Blocks.AIR.defaultBlockState())),
                sh(Registration.DEPLETED_URANIUM_BLOCK.get().defaultBlockState()) == 10 && sh(Blocks.WATER.defaultBlockState()) == 2.5
                        && sh(Blocks.STONE.defaultBlockState()) == Radiation.DEFAULT_SOLID && sh(Blocks.AIR.defaultBlockState()) == 0);
        for (String id : new String[]{"geiger_counter", "lead_lined_hazmat_helmet", "lead_lined_hazmat_chestplate", "lead_lined_hazmat_leggings", "lead_lined_hazmat_boots"}) {
            var recipe = level.getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("cnaadditions", "radiation/" + id));
            boolean craftable = recipe.isPresent() && recipe.get().value().getIngredients().stream()
                    .noneMatch(i -> i != net.minecraft.world.item.crafting.Ingredient.EMPTY && i.getItems().length == 0); // EMPTY: a blank grid slot
            check.accept("recipe radiation/" + id + " is loaded and every ingredient has items in this pack", craftable);
        }
        enchantment(level, check);
        blastStove(level, check);
        check.accept("a waterlogged block shields at least as well as water",
                Radiation.shielding(Blocks.OAK_SLAB.defaultBlockState(), Fluids.WATER.getSource(false)) >= 2.5);
        BlockPos b = at(7);
        for (int x = 2; x <= 4; x++) level.setBlock(b.offset(x, 1, 0), Blocks.STONE.defaultBlockState(), 3);
        double t = RadiationField.transmission(level, Vec3.atCenterOf(b.above()), Vec3.atCenterOf(b.offset(6, 1, 0)));
        check.accept(String.format("three stone blocks in a straight line pass %.5f (2^-4.5 = %.5f)", t, Math.pow(0.5, 4.5)),
                Math.abs(t - Math.pow(0.5, 4.5)) < 1e-9);
        double diag = RadiationField.transmission(level, Vec3.atCenterOf(b.offset(2, 3, 0)), Vec3.atCenterOf(b.offset(6, 3, 0)));
        check.accept("clear air passes everything: " + diag, diag == 1);
    }

    /** TFMG's Blast Stove throws when its storage is asked for with no side: the scan has to survive one. */
    private static void blastStove(ServerLevel level, BiConsumer<String, Boolean> check) {
        BlockPos pos = at(7).offset(0, 0, 3);
        level.setBlock(pos, net.minecraft.core.registries.BuiltInRegistries.BLOCK
                .get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("tfmg", "blast_stove")).defaultBlockState(), 3);
        boolean survived = level.getBlockEntity(pos) != null;
        try {
            RadiationField.pulse(level);
        } catch (RuntimeException e) {
            survived = false;
        }
        check.accept("the radiation scan runs past a TFMG Blast Stove", survived);
    }

    /** Radiation Protection, worked out on pigs that are never added to the world, and the sickness damage on two that are. */
    private static void enchantment(ServerLevel level, BiConsumer<String, Boolean> check) {
        var reg = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        var radProt = reg.getHolderOrThrow(Radiation.RADIATION_PROTECTION);
        var prot = reg.getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.PROTECTION);
        net.minecraft.world.item.Item[] lead = {RadiationContent.HAZMAT_HELMET.get(), RadiationContent.HAZMAT_CHESTPLATE.get(),
                RadiationContent.HAZMAT_LEGGINGS.get(), RadiationContent.HAZMAT_BOOTS.get()};
        net.minecraft.world.item.Item[] iron = {net.minecraft.world.item.Items.IRON_HELMET, net.minecraft.world.item.Items.IRON_CHESTPLATE,
                net.minecraft.world.item.Items.IRON_LEGGINGS, net.minecraft.world.item.Items.IRON_BOOTS};
        double leadI = suit(level, lead, radProt, 1, 4), ironIV = suit(level, iron, radProt, 4, 4), ironII = suit(level, iron, radProt, 2, 4);
        double leadHelmetOnly = suit(level, lead, radProt, 1, 1), ironProtIV = suit(level, iron, prot, 4, 4);
        check.accept(String.format("Radiation Protection: lead suit with I on every piece %.0f%%, iron with IV %.0f%%, iron with II %.0f%%, "
                        + "lead suit with only the helmet enchanted %.0f%%, iron with vanilla Protection IV %.0f%%",
                        leadI * 100, ironIV * 100, ironII * 100, leadHelmetOnly * 100, ironProtIV * 100),
                near(leadI, 1, 1e-9) && near(ironIV, 1, 1e-9) && near(ironII, 0.5, 1e-9) && near(leadHelmetOnly, 0.92, 1e-9) && ironProtIV == 0);
        check.accept("Radiation Protection goes up to IV and is in no enchanting table, trade or loot tag",
                radProt.value().getMaxLevel() == 4 && !radProt.is(net.minecraft.tags.EnchantmentTags.IN_ENCHANTING_TABLE)
                        && !radProt.is(net.minecraft.tags.EnchantmentTags.TRADEABLE) && !radProt.is(net.minecraft.tags.EnchantmentTags.ON_RANDOM_LOOT)
                        && !radProt.is(net.minecraft.tags.EnchantmentTags.NON_TREASURE));
        var book = level.getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("cnaadditions", "radiation/radiation_protection_book"));
        ItemStack result = book.map(r -> r.value().getResultItem(level.registryAccess())).orElse(ItemStack.EMPTY);
        var stored = result.get(net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS);
        check.accept("the Radiation Protection book recipe loads, needs items that exist here, and makes a level I book",
                book.isPresent() && book.get().value().getIngredients().stream().noneMatch(i -> i.getItems().length == 0)
                        && stored != null && stored.getLevel(radProt) == 1);

        // Sickness damage ignores armour, Protection and Resistance: a pig in diamond with Protection IV and Resistance IV
        // loses as much as a bare one.
        Pig bare = pig(level, at(7).offset(0, 0, -3)), armoured = pig(level, at(7).offset(2, 0, -3));
        for (var slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack piece = new ItemStack(switch (slot) {
                case HEAD -> net.minecraft.world.item.Items.DIAMOND_HELMET;
                case CHEST -> net.minecraft.world.item.Items.DIAMOND_CHESTPLATE;
                case LEGS -> net.minecraft.world.item.Items.DIAMOND_LEGGINGS;
                default -> net.minecraft.world.item.Items.DIAMOND_BOOTS;
            });
            piece.enchant(prot, 4);
            armoured.setItemSlot(slot, piece);
        }
        armoured.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 3));
        var source = new net.minecraft.world.damagesource.DamageSource(level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE)
                .getHolderOrThrow(com.cnaadditions.radiation.RadiationSicknessEffect.DAMAGE));
        bare.hurt(source, 3);
        armoured.hurt(source, 3);
        check.accept(String.format("radiation sickness damage ignores diamond armour, Protection IV and Resistance IV: %.1f vs %.1f health lost",
                        armoured.getMaxHealth() - armoured.getHealth(), bare.getMaxHealth() - bare.getHealth()),
                bare.getHealth() == bare.getMaxHealth() - 3 && armoured.getHealth() == bare.getHealth());
    }

    /** Protection of a pig wearing the given armour, the first n pieces carrying the enchantment at the level. */
    private static double suit(ServerLevel level, net.minecraft.world.item.Item[] pieces, net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> ench, int lvl, int n) {
        Pig p = EntityType.PIG.create(level);
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < 4; i++) {
            ItemStack s = new ItemStack(pieces[i]);
            if (i < n) s.enchant(ench, lvl);
            p.setItemSlot(slots[i], s);
        }
        return Radiation.protection(p);
    }

    private static double sh(net.minecraft.world.level.block.state.BlockState s) {
        return Radiation.shielding(s, s.getFluidState());
    }

    /** Where a Geiger Counter works from: either hand, or the Curios belt slot; and the readout toggle. */
    private static void geigerCarry(ServerLevel level, BiConsumer<String, Boolean> check) {
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(level);
        ItemStack counter = new ItemStack(RadiationContent.GEIGER_COUNTER.get());
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, ItemStack.EMPTY);
        boolean empty = !com.cnaadditions.radiation.GeigerCounterItem.carries(player);
        player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, counter.copy());
        boolean offhand = com.cnaadditions.radiation.GeigerCounterItem.carries(player);
        player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, ItemStack.EMPTY);
        check.accept("Geiger Counter works from the off hand, not from nowhere", empty && offhand);

        boolean tagged = counter.is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("curios", "belt")));
        var handler = top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player);
        boolean beltSlot = handler.flatMap(h -> h.getStacksHandler("belt")).isPresent();
        boolean worn = false, cosmeticIgnored = false;
        if (beltSlot) {
            handler.get().setEquippedCurio("belt", 0, counter.copy());
            worn = com.cnaadditions.radiation.GeigerCounterItem.carries(player);
            handler.get().setEquippedCurio("belt", 0, ItemStack.EMPTY);
            cosmeticIgnored = !com.cnaadditions.radiation.GeigerCounterItem.carries(player);
        }
        check.accept(String.format("Curios: Geiger Counter fits the belt (tag %s), players have a belt slot (%s), and it works from there (%s)",
                tagged, beltSlot, worn), tagged && beltSlot && worn && cosmeticIgnored);

        var reading = com.cnaadditions.radiation.GeigerSettings.Option.READING;
        var clicks = com.cnaadditions.radiation.GeigerSettings.Option.CLICKS;
        boolean defaults = com.cnaadditions.radiation.GeigerSettings.get(player, reading) && com.cnaadditions.radiation.GeigerSettings.get(player, clicks);
        com.cnaadditions.radiation.GeigerSettings.toggleReading(player);
        com.cnaadditions.radiation.GeigerSettings.set(player, clicks, false);
        boolean changed = !com.cnaadditions.radiation.GeigerSettings.get(player, reading) && !com.cnaadditions.radiation.GeigerSettings.get(player, clicks);
        com.cnaadditions.radiation.GeigerSettings.toggleReading(player);
        com.cnaadditions.radiation.GeigerSettings.set(player, clicks, true);
        check.accept("Geiger reading and clicks are on by default, and each can be turned off and on", defaults && changed
                && com.cnaadditions.radiation.GeigerSettings.get(player, reading) && com.cnaadditions.radiation.GeigerSettings.get(player, clicks));
        var cps = new double[] {com.cnaadditions.radiation.GeigerCounterItem.clicksPerSecond(0), com.cnaadditions.radiation.GeigerCounterItem.clicksPerSecond(0.01),
                com.cnaadditions.radiation.GeigerCounterItem.clicksPerSecond(0.1), com.cnaadditions.radiation.GeigerCounterItem.clicksPerSecond(1)};
        check.accept(String.format("Geiger clicks per second: %.0f in no radiation, %.1f at 0.01 mSv/s, %.1f at 0.1, %.0f at 1", cps[0], cps[1], cps[2], cps[3]),
                cps[0] == 0 && cps[1] >= 1.5 && cps[2] >= 5 && cps[3] == 20);

        boolean invulnerable = player.getAbilities().invulnerable;
        player.getAbilities().invulnerable = false;
        String bare = protectionKey(player);
        player.getAbilities().invulnerable = true;
        String god = protectionKey(player);
        player.getAbilities().invulnerable = invulnerable;
        Pig suited = EntityType.PIG.create(level);
        for (var slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack piece = new ItemStack(switch (slot) {
                case HEAD -> net.minecraft.world.item.Items.DIAMOND_HELMET;
                case CHEST -> net.minecraft.world.item.Items.DIAMOND_CHESTPLATE;
                case LEGS -> net.minecraft.world.item.Items.DIAMOND_LEGGINGS;
                default -> net.minecraft.world.item.Items.DIAMOND_BOOTS;
            });
            piece.enchant(level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                    .getHolderOrThrow(Radiation.RADIATION_PROTECTION), 4);
            suited.setItemSlot(slot, piece);
        }
        String full = protectionKey(suited);
        check.accept(String.format("Geiger readout: bare '%s', invulnerable '%s', Radiation Protection IV suit '%s'", bare, god, full),
                bare.equals("cnaadditions.geiger.protection") && god.equals("cnaadditions.geiger.immune") && full.equals("cnaadditions.geiger.immune"));
    }

    private static String protectionKey(net.minecraft.world.entity.LivingEntity entity) {
        return ((net.minecraft.network.chat.contents.TranslatableContents) com.cnaadditions.radiation.GeigerCounterItem.protectionText(entity).getContents()).getKey();
    }

    private static void checkAll(ServerLevel level, BiConsumer<String, Boolean> check) {
        geigerCarry(level, check);
        double s = 64 * Radiation.itemStrength(Registration.VITRIFIED_WASTE.get()) * Radiation.params().strength;
        double expectOpen = s / chestOpen.distanceToSqr(open.getEyePosition());
        double rOpen = rate(open);
        check.accept(String.format("a chest of 64 vitrified waste, 4 blocks away in the open: %.4f mSv/s (inverse square: %.4f)", rOpen, expectOpen),
                near(rOpen, expectOpen, 0.01));
        double ratio = rate(wall) / (s / chestWall.distanceToSqr(wall.getEyePosition()));
        check.accept(String.format("one depleted uranium block in the way passes %.5f (about 2^-10 = %.5f)", ratio, Math.pow(0.5, 10)),
                ratio > Math.pow(0.5, 11) && ratio < Math.pow(0.5, 9.5));
        double wr = rate(water) / (s / chestWater.distanceToSqr(water.getEyePosition()));
        check.accept(String.format("two blocks of water between two glass walls pass %.4f (about 2^-6 = %.4f)", wr, Math.pow(0.5, 6)),
                wr > Math.pow(0.5, 6.8) && wr < Math.pow(0.5, 5.7));
        RadiationDose sd = suited.getData(RadiationContent.DOSE);
        check.accept(String.format("a pig in a full lead-lined suit reads %.4f mSv/s but absorbs %.4f (90%% stopped)", sd.rate, sd.absorbedRate),
                near(sd.rate, s / chestSuit.distanceToSqr(suited.getEyePosition()), 0.01) && near(sd.absorbedRate, 0.1 * sd.rate, 1e-6));
        check.accept(String.format("... and has taken a tenth of the open pig's dose: %.2f vs %.2f mSv", sd.dose, dose(open)),
                near(sd.dose, 0.1 * dose(open), 0.25)); // loose: a pig can get one pulse more than the other
        double hot = Radiation.stackStrength(hotFuel.getItem());
        double expectHot = hot / hotFuel.position().add(0, hotFuel.getBbHeight() / 2, 0).distanceToSqr(dropped.getEyePosition());
        check.accept(String.format("hot spent fuel dropped on the ground: %.1f mSv/s at 4 blocks (expected %.1f)", rate(dropped), expectHot),
                hot > 50 && near(rate(dropped), expectHot, 0.01));
        double expectWaste = Radiation.blockStrength(Registration.VITRIFIED_WASTE_BLOCK.get()) / wasteBlock.distanceToSqr(waste.getEyePosition());
        check.accept(String.format("a placed vitrified waste block: %.4f mSv/s at 3 blocks (expected %.4f)", rate(waste), expectWaste),
                near(rate(waste), expectWaste, 0.01));

        check.accept("dose " + MILD + ": mild sickness (stage 1), no weakness, unhurt",
                stage(mild) == 0 && !mild.hasEffect(MobEffects.WEAKNESS) && mild.getHealth() == mild.getMaxHealth());
        check.accept("dose 3000: radiation sickness (stage 2) with weakness and mining fatigue, unhurt",
                stage(sick) == 1 && sick.hasEffect(MobEffects.WEAKNESS) && sick.hasEffect(MobEffects.DIG_SLOWDOWN) && sick.getHealth() == sick.getMaxHealth());
        check.accept(String.format("dose 4500: severe sickness (stage 3), slowed, slowly hurt: health %.0f of %.0f", severe.getHealth(), severe.getMaxHealth()),
                stage(severe) == 2 && severe.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && severe.isAlive() && severe.getHealth() < severe.getMaxHealth());
        check.accept("dose 7000: a lethal dose kills", !lethal.isAlive());
        double pulses = Math.floor((320 - SETUP) / (double) RadiationField.PULSE);
        double expect = MILD * Math.pow(Radiation.params().decay(RadiationField.SECONDS), pulses);
        double got = dose(mild);
        check.accept(String.format("away from radiation the dose falls with its half-life: %.1f mSv after %.0f pulses (expected %.1f to %.1f)",
                        got, pulses, MILD * Math.pow(Radiation.params().decay(RadiationField.SECONDS), pulses + 1), expect),
                got < MILD && got >= MILD * Math.pow(Radiation.params().decay(RadiationField.SECONDS), pulses + 1) - 1e-6 && got <= expect + 1e-6);

        var units = Radiation.params().units;
        String si = com.cnaadditions.radiation.GeigerCounterItem.formatRate(0.01) + " " + com.cnaadditions.radiation.GeigerCounterItem.formatDose(1500);
        Radiation.params().units = com.cnaadditions.radiation.RadiationParams.Units.SOVIET;
        String soviet = com.cnaadditions.radiation.GeigerCounterItem.formatRate(0.01) + " " + com.cnaadditions.radiation.GeigerCounterItem.formatRate(1e-5)
                + " " + com.cnaadditions.radiation.GeigerCounterItem.formatDose(36) + " " + com.cnaadditions.radiation.GeigerCounterItem.formatDose(1500);
        Radiation.params().units = units;
        check.accept("Geiger units: SI '" + si + "', Soviet '" + soviet + "'",
                si.equals("0.010 mSv/s 1.50 Sv") && soviet.equals("3.6 R/h 3.60 mR/h 3.6 R 150.0 R"));

        Map<BlockPos, Radiation.Emitter> emitters = Radiation.emitters(level);
        int rods = 0, controlled = 0, plain = 0, salt = 0;
        for (var e : emitters.entrySet()) {
            // A molten salt reactor's fuel is in its salt: its core, pumps, exchangers and drain tanks radiate instead.
            if (level.getBlockState(e.getKey()).getBlock() instanceof com.cnaadditions.msr.SaltPart) salt++;
            if (!(level.getBlockState(e.getKey()).getBlock() instanceof ReactorRodBlock)) continue;
            rods++;
            if (level.getBlockEntity(e.getKey()) instanceof ControlledRod c && c.cnaadditions$getController() != null) controlled++;
            else if (Math.abs(e.getValue().strength() - Radiation.params().rodStrength * Radiation.params().strength) < 1e-9) plain++;
        }
        check.accept(String.format("running reactors radiate from their fuel channels: %d emitters, %d on reactor rods (%d controlled, %d CNA rods at full strength), %d on salt plants",
                emitters.size(), rods, controlled, plain, salt), rods + salt == emitters.size() && controlled > 0 && plain > 0);
    }

    private static Pig dosed(ServerLevel level, BlockPos b, int z, double dose) {
        Pig p = pig(level, b.offset(0, 0, z - 3));
        p.getData(RadiationContent.DOSE).dose = dose;
        return p;
    }

    private static int stage(Pig p) {
        MobEffectInstance e = p.getEffect(RadiationContent.RADIATION_SICKNESS);
        return e == null ? -1 : e.getAmplifier();
    }

    private static double rate(Pig p) {
        return p.getData(RadiationContent.DOSE).rate;
    }

    private static double dose(Pig p) {
        return p.getData(RadiationContent.DOSE).dose;
    }

    private static boolean near(double a, double b, double rel) {
        return Math.abs(a - b) <= rel * Math.max(Math.abs(b), 1e-12);
    }

    private static Vec3 chest(ServerLevel level, BlockPos pos) {
        level.setBlock(pos, Blocks.CHEST.defaultBlockState(), 3);
        ChestBlockEntity chest = (ChestBlockEntity) level.getBlockEntity(pos);
        chest.setItem(0, new ItemStack(Registration.VITRIFIED_WASTE.get(), 64));
        return Vec3.atCenterOf(pos);
    }

    private static Pig pig(ServerLevel level, BlockPos pos) {
        Pig p = EntityType.PIG.create(level);
        p.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        p.setNoAi(true);
        p.setPersistenceRequired();
        level.addFreshEntity(p);
        return p;
    }
}
