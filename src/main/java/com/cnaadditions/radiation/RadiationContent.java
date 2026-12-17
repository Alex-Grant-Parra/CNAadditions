package com.cnaadditions.radiation;

import com.cnaadditions.CnaAdditions;
import java.util.EnumMap;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.Util;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Registers what radiation adds: the dose each entity carries, radiation sickness, the lead-lined suit and the Geiger Counter. */
public final class RadiationContent {
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, CnaAdditions.MOD_ID);
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, CnaAdditions.MOD_ID);
    private static final DeferredRegister<ArmorMaterial> MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, CnaAdditions.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CnaAdditions.MOD_ID);

    /** Not copied on death: a respawned player starts with no dose. */
    public static final Supplier<AttachmentType<RadiationDose>> DOSE = ATTACHMENTS.register("radiation_dose",
            () -> AttachmentType.serializable(RadiationDose::new).build());

    /** Whether the Geiger Counter shows its reading above the hotbar; kept through death. */
    public static final Supplier<AttachmentType<Boolean>> GEIGER_HUD = ATTACHMENTS.register("geiger_hud",
            () -> AttachmentType.builder(() -> true).serialize(com.mojang.serialization.Codec.BOOL).copyOnDeath().build());
    /** Whether the Geiger Counter clicks; kept through death. */
    public static final Supplier<AttachmentType<Boolean>> GEIGER_CLICKS = ATTACHMENTS.register("geiger_clicks",
            () -> AttachmentType.builder(() -> true).serialize(com.mojang.serialization.Codec.BOOL).copyOnDeath().build());

    public static final DeferredHolder<MobEffect, RadiationSicknessEffect> RADIATION_SICKNESS = EFFECTS.register("radiation_sickness", RadiationSicknessEffect::new);

    private static final TagKey<Item> LEAD_PLATES = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "plates/lead"));

    /** Leather lined with lead sheet: about chainmail's protection, heavy, repaired with lead sheet. */
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> LEAD_LINED = MATERIALS.register("lead_lined_hazmat", () -> new ArmorMaterial(
            Util.make(new EnumMap<>(ArmorItem.Type.class), m -> {
                m.put(ArmorItem.Type.BOOTS, 1);
                m.put(ArmorItem.Type.LEGGINGS, 4);
                m.put(ArmorItem.Type.CHESTPLATE, 5);
                m.put(ArmorItem.Type.HELMET, 2);
                m.put(ArmorItem.Type.BODY, 5);
            }),
            9, SoundEvents.ARMOR_EQUIP_LEATHER, () -> Ingredient.of(LEAD_PLATES),
            List.of(new ArmorMaterial.Layer(ResourceLocation.fromNamespaceAndPath(CnaAdditions.MOD_ID, "lead_lined_hazmat"))),
            0f, 0.1f));

    public static final DeferredHolder<Item, ArmorItem> HAZMAT_HELMET = armour("lead_lined_hazmat_helmet", ArmorItem.Type.HELMET);
    public static final DeferredHolder<Item, ArmorItem> HAZMAT_CHESTPLATE = armour("lead_lined_hazmat_chestplate", ArmorItem.Type.CHESTPLATE);
    public static final DeferredHolder<Item, ArmorItem> HAZMAT_LEGGINGS = armour("lead_lined_hazmat_leggings", ArmorItem.Type.LEGGINGS);
    public static final DeferredHolder<Item, ArmorItem> HAZMAT_BOOTS = armour("lead_lined_hazmat_boots", ArmorItem.Type.BOOTS);

    public static final DeferredHolder<Item, GeigerCounterItem> GEIGER_COUNTER = ITEMS.register("geiger_counter",
            () -> new GeigerCounterItem(new Item.Properties().stacksTo(1)));

    private RadiationContent() {}

    private static DeferredHolder<Item, ArmorItem> armour(String name, ArmorItem.Type type) {
        return ITEMS.register(name, () -> new HazmatArmorItem(LEAD_LINED, type, new Item.Properties().durability(type.getDurability(15))));
    }

    public static Holder<MobEffect> sickness() {
        return RADIATION_SICKNESS;
    }

    public static void register(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
        EFFECTS.register(modBus);
        MATERIALS.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(Radiation::registerDataMaps);
        NeoForge.EVENT_BUS.addListener(RadiationField::onLevelTick);
        NeoForge.EVENT_BUS.addListener(GeigerCounterItem::onPlayerTick);
        modBus.addListener(GeigerSettings::registerPayloads);
    }
}
