package com.witcheryport.item;

import java.util.function.Consumer;

import com.witcheryport.Witchery;
import com.witcheryport.brew.Brewing;
import com.witcheryport.entity.CovenWitch;
import com.witcheryport.entity.Imp;
import com.witcheryport.entity.WitchCat;
import com.witcheryport.familiar.Familiar;
import com.witcheryport.trade.CreatureMerchant;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.AgeableWaterCreature;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Both charms let a player bargain with eligible creatures. Only the Devil's Tongue discounts demon trades. */
@EventBusSubscriber(modid = Witchery.MODID)
public final class PolynesiaCharmItem extends Item {
    private final boolean devilsTongue;

    public PolynesiaCharmItem(Properties properties, boolean devilsTongue) {
        super(properties.durability(50).rarity(Rarity.UNCOMMON));
        this.devilsTongue = devilsTongue;
    }

    public static boolean isDevilsTongue(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof PolynesiaCharmItem charm && charm.devilsTongue;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer) {
            var hit = ProjectileUtil.getHitResultOnViewVector(player, entity -> !entity.isSpectator() && entity.isPickable(), CreatureMerchant.REACH);
            if (hit instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof Mob mob
                    && tryBargain(mob, serverPlayer, hand)) {
                return InteractionResult.SUCCESS_SERVER;
            }
            refuse(serverPlayer);
            return InteractionResult.FAIL;
        }
        return InteractionResult.SUCCESS_SERVER;
    }

    /** Intercept the direct entity click before a tamed animal or another mob handles it as ordinary interaction. */
    @SubscribeEvent
    static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getItemStack().getItem() instanceof PolynesiaCharmItem)
                || !(event.getTarget() instanceof Mob mob) || !canSpeakToType(mob, event.getEntity())) {
            return;
        }
        if (event.getEntity() instanceof ServerPlayer player && !tryBargain(mob, player, event.getHand())) {
            refuse(player);
        }
        event.setCancellationResult(InteractionResult.SUCCESS_SERVER);
        event.setCanceled(true);
    }

    private static boolean tryBargain(Mob mob, ServerPlayer player, InteractionHand hand) {
        if (!canCharm(mob, player) || !CreatureMerchant.open(mob, player)) {
            return false;
        }
        player.getItemInHand(hand).hurtAndBreak(1, player, hand);
        return true;
    }

    public static boolean canCharm(Mob mob, Player player) {
        return canSpeakToType(mob, player) && mob.isAlive() && !mob.isBaby() && mob.getTarget() == null
                && !Familiar.isFamiliar(mob) && !(mob instanceof WitchCat cat && cat.isFamiliar())
                && !(mob instanceof CovenWitch) && !(mob instanceof Imp)
                && !(mob instanceof Bat && mob.entityTags().contains(Brewing.NO_DROPS_TAG));
    }

    private static boolean canSpeakToType(Mob mob, Player player) {
        return mob instanceof Animal || mob instanceof AmbientCreature || mob instanceof WaterAnimal
                || mob instanceof AgeableWaterCreature || mob instanceof Spider
                || mob instanceof Creeper && WitchClothesEvents.wears(player, EquipmentSlot.CHEST, "witchrobe")
                || mob.is(EntityTypeTags.UNDEAD) && WitchClothesEvents.wears(player, EquipmentSlot.CHEST, "necromancerrobe");
    }

    private static void refuse(ServerPlayer player) {
        player.sendSystemMessage(Component.translatable("message.witchery.charm.no_trade"), true);
        player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_SNARE.value(), SoundSource.PLAYERS, 0.8F, 1.0F);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
        lines.accept(Component.translatable("item.witchery.polynesiacharm.tip"));
        if (devilsTongue) {
            lines.accept(Component.translatable("item.witchery.devilstonguecharm.tip"));
        }
    }
}
