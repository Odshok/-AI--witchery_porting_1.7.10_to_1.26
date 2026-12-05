package com.witcheryport.poppet;

import org.jspecify.annotations.Nullable;

import com.witcheryport.Witchery;
import com.witcheryport.item.PoppetItem;
import com.witcheryport.vampire.Vampirism;
import com.witcheryport.werewolf.WerewolfPlayer;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * The protective poppets (legacy GenericEvents.onLivingHurt and ItemPoppet.PoppetEventHooks). A blow that would kill a
 * player is stopped by an element poppet of its kind (earth: falling and suffocating, fire: fire and explosions, water:
 * drowning, hunger: starving) or else by a death poppet; a hunger poppet also steps in at two health points. Armour and
 * the held tool are mended when nearly broken. Not in wolf or wolfman form, not for vampires.
 * DEVIATION: damage that bypasses invulnerability ({@code /kill}, the void) is never stopped.
 */
@EventBusSubscriber(modid = Witchery.MODID)
public final class PoppetEvents {
    private static final int SHORT = 60;
    private static final int LONG = 120;

    private PoppetEvents() {
    }

    /** Wear of a vampiric poppet each time it passes a blow on (legacy 66). */
    public static final int VAMPIRIC_DAMAGE = 66;
    /** Set while a vampiric poppet passes a blow on, so that the passed blow is not passed on again. */
    private static boolean redirecting;

    /**
     * A vampiric poppet bound to the player (taglock 1) and to a victim (taglock 2) passes each blow on to the victim,
     * before armour (legacy LivingHurtEvent): a player takes it whole, a creature at most 7.5 hearts; a creature killed
     * this way is cleared from the poppet. Not in wolf form, not for vampires; the victim's anti-voodoo poppets and
     * full hunter clothes stop it. DEVIATION: a passed blow is never passed on again (the legacy mod could bounce it
     * between poppets) and /kill and the void are not passed on.
     */
    @SubscribeEvent
    static void onIncomingDamage(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
        if (redirecting || !(event.getEntity() instanceof ServerPlayer player) || event.getAmount() <= 0.0F
                || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || WerewolfPlayer.isWerewolf(player) && WerewolfPlayer.isBeast(player) || Vampirism.isVampire(player)) {
            return;
        }
        ItemStack poppet = Poppets.find(PoppetItem.Type.VAMPIRIC, player, VAMPIRIC_DAMAGE, true, false);
        if (poppet == null) {
            return;
        }
        com.witcheryport.entity.WitchHunter.blackMagicPerformed(player);
        net.minecraft.world.entity.LivingEntity victim = com.witcheryport.item.Taglocks.find(player.level().getServer(), poppet, 2);
        if (victim == null || Poppets.isFullHunterSetWorn(victim, false) || Poppets.voodooProtection(player, poppet, victim, 1)
                || !(victim.level() instanceof net.minecraft.server.level.ServerLevel level)) {
            return;
        }
        redirecting = true;
        try {
            if (victim instanceof Player) {
                victim.hurtServer(level, event.getSource(), event.getAmount());
                event.setCanceled(true);
            } else if (victim instanceof net.minecraft.world.entity.Mob && victim.isAlive()) {
                victim.hurtServer(level, event.getSource(), Math.min(event.getAmount(), 15.0F));
                if (!victim.isAlive()) {
                    com.witcheryport.item.Taglocks.set(poppet, 2, null);
                }
                event.setCanceled(true);
            }
        } finally {
            redirecting = false;
        }
    }

    /** After armour and other reductions, so the damage is what the player would really lose (legacy healthAfterDamage). */
    @SubscribeEvent(priority = EventPriority.LOW)
    static void onDamage(LivingDamageEvent.Pre event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getNewDamage() > 0.0F
                && protect(player, event.getSource(), event.getNewDamage())) {
            event.setNewDamage(0.0F);
        }
    }

    /** Armour worn down by the blow (the durability is already spent when Post fires). */
    @SubscribeEvent
    static void onDamaged(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            mendArmor(player);
        }
    }

    @SubscribeEvent
    static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        mendTool(event.getEntity());
    }

    @SubscribeEvent
    static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        mendTool(event.getEntity());
    }

    @SubscribeEvent
    static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        mendTool(event.getEntity());
    }

    /** True when a poppet stops this blow; the caller then lets no damage through. */
    public static boolean protect(ServerPlayer player, DamageSource source, float damage) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return false;
        }
        float healthAfter = player.getHealth() + player.getAbsorptionAmount() - damage;
        boolean starving = source.is(DamageTypes.STARVE);
        boolean wolfForm = WerewolfPlayer.isWerewolf(player) && WerewolfPlayer.isBeast(player);
        if (healthAfter <= 0.0F && !wolfForm && !Vampirism.isVampire(player) && saveFromDeath(player, source)) {
            return true;
        }
        return healthAfter <= 2.0F && starving && use(player, PoppetItem.Type.STARVATION, true, MobEffects.SATURATION, SHORT);
    }

    private static boolean saveFromDeath(ServerPlayer player, DamageSource source) {
        boolean fiery = source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_EXPLOSION);
        boolean drowning = source.is(DamageTypes.DROWN);
        boolean starving = source.is(DamageTypes.STARVE);
        if (source.is(DamageTypes.FALL) || source.is(DamageTypes.IN_WALL)) {
            if (use(player, PoppetItem.Type.EARTH, false, null, 0)) {
                return true;
            }
        } else if (fiery) {
            if (use(player, PoppetItem.Type.FIRE, true, MobEffects.FIRE_RESISTANCE, SHORT)) {
                return true;
            }
        } else if (drowning) {
            if (use(player, PoppetItem.Type.WATER, true, MobEffects.WATER_BREATHING, SHORT)) {
                return true;
            }
        } else if (starving && use(player, PoppetItem.Type.STARVATION, true, MobEffects.SATURATION, SHORT)) {
            return true;
        }
        if (!use(player, PoppetItem.Type.DEATH, true, null, 0)) {
            return false;
        }
        if (player.isOnFire() || fiery) {
            player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, LONG, 0));
        } else if (drowning) {
            player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, LONG, 0));
        } else if (starving) {
            player.addEffect(new MobEffectInstance(MobEffects.SATURATION, LONG, 0));
        }
        return true;
    }

    /** Spends a poppet of this type; heals to 5 hearts when asked and plays the orb sound (legacy cancelEventIfPoppetFound). */
    private static boolean use(ServerPlayer player, PoppetItem.Type type, boolean heal, @Nullable Holder<MobEffect> effect, int duration) {
        if (Poppets.find(type, player, PoppetItem.MAX_DAMAGE) == null) {
            return false;
        }
        if (heal && player.getHealth() < 10.0F) {
            player.setHealth(10.0F);
        }
        if (effect != null) {
            player.addEffect(new MobEffectInstance(effect, duration, 0));
        }
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.5F, 1.0F);
        return true;
    }

    /** Each worn armour piece at 90 % wear is mended whole by an armour poppet (legacy checkForArmorProtection). */
    public static void mendArmor(Player player) {
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            mend(player, player.getItemBySlot(slot), PoppetItem.Type.ARMOR);
        }
    }

    /** The held item at 90 % wear is mended whole by a tool poppet (legacy PoppetEventHooks.onPlayerInteract). */
    public static void mendTool(Player player) {
        if (!player.level().isClientSide()) {
            mend(player, player.getMainHandItem(), PoppetItem.Type.TOOL);
        }
    }

    private static void mend(Player player, ItemStack stack, PoppetItem.Type type) {
        if (stack.isEmpty() || !stack.isDamageableItem() || stack.getDamageValue() < (int) (stack.getMaxDamage() * 0.9F)) {
            return;
        }
        if (Poppets.find(type, player, PoppetItem.MAX_DAMAGE) != null) {
            stack.setDamageValue(0);
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS,
                    0.5F, 0.4F / (player.getRandom().nextFloat() * 0.4F + 0.8F));
        }
    }
}
