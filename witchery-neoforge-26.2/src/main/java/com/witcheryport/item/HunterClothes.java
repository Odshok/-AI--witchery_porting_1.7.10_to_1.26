package com.witcheryport.item;

import java.util.List;

import com.witcheryport.Witchery;
import com.witcheryport.entity.Vampire;
import com.witcheryport.entity.Wolfman;
import com.witcheryport.vampire.Vampirism;
import com.witcheryport.werewolf.WerewolfPlayer;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.ArmorMaterials;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.ArmorHurtEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jspecify.annotations.Nullable;

/** Full-set checks and the per-piece properties of treated witch-hunter armor. */
@EventBusSubscriber(modid = Witchery.MODID)
public final class HunterClothes {
    private static final List<EquipmentSlot> SLOTS = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

    private enum Treatment {
        NONE, PLAIN, SILVER, GARLIC;

        boolean isSilvered() {
            return this == SILVER || this == GARLIC;
        }
    }

    private enum Attacker {
        ORDINARY, WEREWOLF, VAMPIRE;

        static Attacker of(@Nullable Entity entity) {
            if (entity instanceof Wolfman || entity instanceof Player player && WerewolfPlayer.isBeast(player)) {
                return WEREWOLF;
            }
            if (entity instanceof Vampire || entity instanceof Player player && Vampirism.isVampire(player)) {
                return VAMPIRE;
            }
            return ORDINARY;
        }

        boolean repelledBy(Treatment treatment) {
            return this == WEREWOLF && treatment.isSilvered() || this == VAMPIRE && treatment == Treatment.GARLIC;
        }
    }

    private HunterClothes() {}

    private static Treatment treatment(ItemStack stack, EquipmentSlot slot) {
        if (stack.isEmpty()) {
            return Treatment.NONE;
        }
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!Witchery.MODID.equals(id.getNamespace())) {
            return Treatment.NONE;
        }
        String base = switch (slot) {
            case HEAD -> "hunterhat";
            case CHEST -> "huntercoat";
            case LEGS -> "hunterlegs";
            case FEET -> "hunterboots";
            default -> "";
        };
        String name = id.getPath();
        if (name.equals(base)) return Treatment.PLAIN;
        if (name.equals(base + "silvered")) return Treatment.SILVER;
        return name.equals(base + "garlicked") ? Treatment.GARLIC : Treatment.NONE;
    }

    public static boolean isFullSet(LivingEntity wearer, boolean needsSilver) {
        for (EquipmentSlot slot : SLOTS) {
            Treatment worn = treatment(wearer.getItemBySlot(slot), slot);
            if (worn == Treatment.NONE || needsSilver && !worn.isSilvered()) {
                return false;
            }
        }
        return true;
    }

    @SubscribeEvent
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity wearer = event.getEntity();
        var source = event.getSource();
        if (!(wearer.level() instanceof ServerLevel) || source.is(DamageTypeTags.BYPASSES_ARMOR)) {
            return;
        }
        var attacker = Attacker.of(source.getEntity());
        if (attacker == Attacker.ORDINARY) {
            return;
        }
        int protectedArmor = 0;
        for (EquipmentSlot slot : SLOTS) {
            if (attacker.repelledBy(treatment(wearer.getItemBySlot(slot), slot))) {
                protectedArmor += ArmorMaterials.LEATHER.defense().get(ClothesEquipment.armorType(slot));
            }
        }
        if (protectedArmor == 0) {
            return;
        }
        float bonus = protectedArmor * 1.5F;
        event.addReductionModifier(DamageContainer.Reduction.ARMOR, (container, reduction) -> {
            float damage = container.getNewDamage();
            if (damage <= 0.0F) {
                return reduction;
            }
            float absorbed = damage - CombatRules.getDamageAfterAbsorb(wearer, damage, source,
                    wearer.getArmorValue() + bonus, (float) wearer.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
            return Math.max(reduction, absorbed);
        });
    }

    @SubscribeEvent
    static void onDamaged(LivingDamageEvent.Post event) {
        LivingEntity wearer = event.getEntity();
        var source = event.getSource();
        if (!(wearer.level() instanceof ServerLevel server) || source.is(DamageTypeTags.BYPASSES_ARMOR)
                || !(source.getEntity() instanceof LivingEntity wolf) || wolf == wearer || Attacker.of(wolf) != Attacker.WEREWOLF
                || event.getInflictedDamage() <= 0.0F && event.getReduction(DamageContainer.Reduction.ARMOR) <= 0.0F) {
            return;
        }
        for (EquipmentSlot slot : SLOTS) {
            if (treatment(wearer.getItemBySlot(slot), slot).isSilvered()) {
                wolf.hurtServer(server, wolf.damageSources().generic(), 1.0F);
                return;
            }
        }
    }

    @SubscribeEvent
    static void onArmorHurt(ArmorHurtEvent event) {
        var attacker = Attacker.of(event.getDamageSource().getEntity());
        if (attacker == Attacker.ORDINARY) {
            return;
        }
        for (EquipmentSlot slot : SLOTS) {
            if (attacker.repelledBy(treatment(event.getArmorItemStack(slot), slot))) {
                event.setNewDamage(slot, 0.0F);
            }
        }
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer wearer) || wearer.tickCount % 20 != 2) {
            return;
        }
        boolean werewolf = WerewolfPlayer.isWerewolf(wearer);
        boolean vampire = Vampirism.isVampire(wearer);
        if (!werewolf && !vampire) {
            return;
        }
        for (EquipmentSlot slot : SLOTS) {
            Treatment worn = treatment(wearer.getItemBySlot(slot), slot);
            if (werewolf && worn.isSilvered() || vampire && worn == Treatment.GARLIC) {
                wearer.hurtServer(wearer.level(), wearer.damageSources().generic(), 1.0F);
                return;
            }
        }
    }
}
