package com.witcheryport.vampire;

import java.util.Optional;

import com.witcheryport.item.GlassGobletItem;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/**
 * What Lilith does when a player she has made friends with shows her something: a goblet makes a mortal's blood hers (a goblet
 * of her blood), a clove of garlic cures a vampire, a poppy raises a level 6 vampire to bat flight, anything enchantable is
 * enchanted. She vanishes after granting a gift.
 */
public final class LilithOffers {
    private LilithOffers() {
    }

    private static void say(ServerPlayer player, String key) {
        player.sendSystemMessage(Component.translatable(key).withStyle(ChatFormatting.DARK_PURPLE));
    }

    /** Returns true when Lilith should vanish. */
    public static boolean offer(ServerPlayer player) {
        ServerLevel level = player.level();
        ItemStack stack = player.getMainHandItem();
        boolean vanish = false;
        if (stack.isEmpty()) {
            say(player, "item.witchery.glassgoblet.lilithquestcomplete2");
        } else if (stack.getItem() instanceof GlassGobletItem) {
            if (!Vampirism.isVampire(player)) {
                say(player, "item.witchery.glassgoblet.lilithquestcompletelife");
                ItemStack goblet = stack.copy();
                goblet.set(WitcheryComponents.BLOOD_OWNER.get(), GlassGobletItem.LILITH);
                player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                level.addFreshEntity(new ItemEntity(level, player.getX(), player.getY(), player.getZ(), goblet));
                Vampirism.setHumanBlood(player, 0);
                level.sendParticles(new DustParticleOptions(0xAA0000, 1.0F), player.getX(), player.getY() + player.getBbHeight() * 0.85, player.getZ(), 16, 0.8, 0.8, 0.8, 0.0);
                vanish = true;
            } else {
                say(player, "item.witchery.glassgoblet.lilithquestcompletelifefail");
            }
        } else if (stack.is(WitcheryItems.ALL.get("garlic").get())) {
            if (Vampirism.isVampire(player)) {
                say(player, "item.witchery.glassgoblet.lilithquestcompletecure");
                stack.shrink(1);
                Vampirism.setLevel(player, 0);
                vanish = true;
            } else {
                say(player, "item.witchery.glassgoblet.lilithquestcompletecurefail");
            }
        } else if (stack.is(Items.POPPY)) {
            if (Vampirism.level(player) == 6 && Vampirism.canLevelUp(player)) {
                say(player, "item.witchery.glassgoblet.lilithquestcompletebatflight");
                stack.shrink(1);
                Vampirism.levelUp(player);
                vanish = true;
            } else {
                say(player, "item.witchery.glassgoblet.lilithquestcompletebatflightfail");
            }
        } else if (stack.isEnchantable()) {
            ItemStack gift = EnchantmentHelper.enchantItem(level.getRandom(), stack.copy(), 40, level.registryAccess(), Optional.empty());
            if (gift.isEnchanted()) {
                say(player, "item.witchery.glassgoblet.lilithquestcompletemagic");
                player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                level.addFreshEntity(new ItemEntity(level, player.getX(), player.getY(), player.getZ(), gift));
                vanish = true;
            } else {
                say(player, "item.witchery.glassgoblet.lilithquestcomplete2");
            }
        } else {
            say(player, "item.witchery.glassgoblet.lilithquestcomplete2");
        }
        if (vanish) {
            level.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1.0, player.getZ(), 40, 0.5, 1.0, 0.5, 0.3);
            level.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.0F, 1.0F);
        }
        return vanish;
    }
}
