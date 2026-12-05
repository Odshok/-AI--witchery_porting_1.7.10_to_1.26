package com.witcheryport.item;

import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorMaterials;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Legacy armor values and durability, backed by vanilla equipment and damage handling. */
@EventBusSubscriber(modid = Witchery.MODID)
public final class ClothesEquipment {
    private ClothesEquipment() {
    }

    static ArmorType armorType(EquipmentSlot slot) {
        return switch (slot) {
            case HEAD -> ArmorType.HELMET;
            case CHEST -> ArmorType.CHESTPLATE;
            case LEGS -> ArmorType.LEGGINGS;
            case FEET -> ArmorType.BOOTS;
            default -> throw new IllegalArgumentException("Unsupported clothing slot " + slot);
        };
    }

    public static Item.Properties properties(Item.Properties properties, String id, EquipmentSlot slot) {
        ArmorType type = armorType(slot);
        ArmorMaterial leather = ArmorMaterials.LEATHER;
        ArmorMaterial iron = ArmorMaterials.IRON;
        ArmorMaterial defense = leather;
        int durability = leather.durability();
        int enchantability = leather.enchantmentValue();
        if (id.startsWith("hunter") || id.equals("gurdleofgulg") || id.equals("quiverofmog")) {
            durability = iron.durability();
        } else if (id.startsWith("deaths") || id.equals("kobolditehelm")) {
            defense = iron;
            durability = ArmorMaterials.DIAMOND.durability();
            enchantability = iron.enchantmentValue();
        } else if (id.startsWith("vampire")) {
            durability = iron.durability();
            enchantability = ArmorMaterials.GOLD.enchantmentValue();
            if (id.equals("vampirehelmet") || id.startsWith("vampirechaincoat")) {
                defense = iron;
            }
        }
        var asset = ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(Witchery.MODID, id));
        return properties.humanoidArmor(new ArmorMaterial(durability, defense.defense(), enchantability, defense.equipSound(),
                0.0F, 0.0F, defense.repairIngredient(), asset), type);
    }

    /** Older port saves stored these three belts in the chest slot. Preserve the belt and any leggings. */
    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (!chest.is(WitcheryItems.ALL.get("bitingbelt").get()) && !chest.is(WitcheryItems.ALL.get("barkbelt").get())
                && !chest.is(WitcheryItems.ALL.get("gurdleofgulg").get())) {
            return;
        }
        player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        if (player.getItemBySlot(EquipmentSlot.LEGS).isEmpty()) {
            player.setItemSlot(EquipmentSlot.LEGS, chest);
        } else {
            player.getInventory().placeItemBackInInventory(chest);
        }
    }
}
