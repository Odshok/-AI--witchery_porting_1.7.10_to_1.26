package com.witcheryport.item;

import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

/** Loot from direct kills with the arthana, with the legacy mob-specific odds and Looting bonuses. */
@EventBusSubscriber(modid = Witchery.MODID)
public final class ArthanaEvents {
    private ArthanaEvents() {
    }

    @SubscribeEvent
    static void onDrops(LivingDropsEvent event) {
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel level) || !(event.getSource().getEntity() instanceof Player player)) {
            return;
        }
        ItemStack weapon = player.getMainHandItem();
        boolean arthana = event.getSource().getDirectEntity() == player && event.getSource().is(DamageTypes.PLAYER_ATTACK)
                && weapon.is(WitcheryItems.ALL.get("arthana").get());
        if (victim.getType() == EntityTypes.WITCH && level.getRandom().nextFloat() < (arthana ? 0.5F : 0.33F)) {
            event.getDrops().add(new ItemEntity(level, victim.getX(), victim.getY(), victim.getZ(), new ItemStack(WitcheryItems.ALL.get("witchhand").get())));
        }
        if (!event.getSource().is(DamageTypes.PLAYER_ATTACK) || !arthana && victim.getType() != EntityTypes.CREEPER) {
            return;
        }
        var looting = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.LOOTING);
        ItemStack drop = rollDrop(victim, arthana, EnchantmentHelper.getItemEnchantmentLevel(looting, weapon), level.getRandom());
        if (!drop.isEmpty()) {
            event.getDrops().add(new ItemEntity(level, victim.getX(), victim.getY() + 0.5, victim.getZ(), drop));
        }
    }

    static ItemStack rollDrop(Entity victim, boolean arthana, int looting, RandomSource random) {
        var type = victim.getType();
        double multiplier = 1.0 + looting;
        if (type == EntityTypes.CREEPER) {
            if (arthana && random.nextDouble() < 0.01 * multiplier) {
                return headOf(victim);
            }
            return random.nextDouble() < (arthana ? 0.08 : 0.02) * multiplier
                    ? ingredient("creeperheart") : ItemStack.EMPTY;
        }
        if (!arthana) {
            return ItemStack.EMPTY;
        }
        if (type == EntityTypes.SKELETON && random.nextDouble() < 0.05 * multiplier
                || type == EntityTypes.ZOMBIE && random.nextDouble() < 0.02 * multiplier) {
            return headOf(victim);
        }
        double dust = type == EntityTypes.SKELETON || type == EntityTypes.WITHER_SKELETON ? 0.04
                : type == EntityTypes.ZOMBIE ? 0.03 : 0.0;
        return dust > 0.0 && random.nextDouble() < dust * multiplier ? ingredient("spectraldust") : ItemStack.EMPTY;
    }

    private static ItemStack ingredient(String name) {
        return new ItemStack(WitcheryItems.ALL.get("ingredient_" + name).get());
    }

    /** The vanilla head corresponding to each of the arthana's wild-mob drops. */
    public static ItemStack headOf(Entity victim) {
        if (victim.getType() == EntityTypes.ZOMBIE) {
            return new ItemStack(Items.ZOMBIE_HEAD);
        }
        if (victim.getType() == EntityTypes.SKELETON) {
            return new ItemStack(Items.SKELETON_SKULL);
        }
        if (victim.getType() == EntityTypes.CREEPER) {
            return new ItemStack(Items.CREEPER_HEAD);
        }
        return ItemStack.EMPTY;
    }
}
