package com.witcheryport.item;

import java.util.function.Supplier;

import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.werewolf.WerewolfPlayer;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingGetProjectileEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Passive koboldite helm effect (legacy ItemGoblinClothes.onArmorTick). */
@EventBusSubscriber(modid = Witchery.MODID)
public final class GoblinClothesEvents {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Witchery.MODID);
    public static final Supplier<AttachmentType<Boolean>> MOGGED_ARROW = ATTACHMENTS.register("mogged_arrow",
            () -> AttachmentType.<Boolean>builder(() -> false).serialize(com.mojang.serialization.Codec.BOOL.fieldOf("mogged")).build());
    private static final int RANGE = 16;
    private static final int EFFECT_TICKS = 100;

    private GoblinClothesEvents() {
    }

    @SubscribeEvent
    static void onGetProjectile(LivingGetProjectileEvent event) {
        if (event.getEntity() instanceof Player wearer && wearsQuiver(wearer) && !WerewolfPlayer.isBeast(wearer)
                && event.getProjectileWeaponItemStack().getItem() instanceof BowItem) {
            ItemStack arrow = new ItemStack(Items.ARROW);
            arrow.set(DataComponents.INTANGIBLE_PROJECTILE, Unit.INSTANCE);
            event.setProjectileItemStack(arrow);
        }
    }

    @SubscribeEvent
    static void onArrowJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || event.loadedFromDisk() || !(event.getEntity() instanceof Arrow arrow)
                || arrow.getWeaponItem() == null || !(arrow.getWeaponItem().getItem() instanceof BowItem)
                || !(arrow.getOwner() instanceof Player shooter)) {
            return;
        }
        if (markMoggedArrow(arrow, shooter)) {
            arrow.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
        }
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            long time = player.level().getGameTime();
            tick(player, time);
            if (Math.floorMod(time, 100L) == 0L) {
                AABB range = player.getBoundingBox().inflate(8.0);
                grantStrengthIfPaired(player, player.level().getEntitiesOfClass(Player.class, range, other -> other != player));
            }
        }
    }

    @SubscribeEvent
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getSource().getDirectEntity() instanceof AbstractArrow arrow && arrow.getData(MOGGED_ARROW)) {
            LivingEntity victim = event.getEntity();
            event.setAmount(moggedArrowDamage(arrow, victim, event.getAmount()));
            applyMoggedArrowBlindness(victim);
            return;
        }
        if (!event.getSource().is(DamageTypes.PLAYER_ATTACK)
                || !(event.getSource().getDirectEntity() instanceof Player attacker) || !hasUnarmedGurdle(attacker)) return;
        event.setAmount(unarmedGurdleDamage(attacker, event.getAmount()));
        LivingEntity victim = event.getEntity();
        victim.push(0.0, 1.0, 0.0);
        if (victim instanceof ServerPlayer) {
            victim.hurtMarked = true;
        }
    }

    /** At the legacy 5-tick cadence, turn living creatures that stare at the wearer away. */
    public static void tick(ServerPlayer wearer, long gameTime) {
        if (Math.floorMod(gameTime, 5L) != 1L
                || !wearer.getItemBySlot(EquipmentSlot.HEAD).is(WitcheryItems.ALL.get("kobolditehelm").get())) {
            return;
        }
        hypnoticStare(wearer);
    }

    public static int hypnoticStare(ServerPlayer wearer) {
        AABB range = wearer.getBoundingBox().inflate(RANGE);
        int affected = 0;
        for (LivingEntity target : wearer.level().getEntitiesOfClass(LivingEntity.class, range,
                entity -> entity != wearer && entity.isAlive() && !entity.isSpectator())) {
            if (target.getItemBySlot(EquipmentSlot.HEAD).is(Items.CARVED_PUMPKIN) || !looksAt(target, wearer)) {
                continue;
            }
            if (target instanceof Player) {
                if (target instanceof ServerPlayer otherPlayer) {
                    affectPlayer(wearer, otherPlayer);
                } else if (!target.hasEffect(MobEffects.NAUSEA)) {
                    target.addEffect(new MobEffectInstance(MobEffects.NAUSEA, EFFECT_TICKS));
                }
            } else if (!target.hasEffect(MobEffects.BLINDNESS)) {
                target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, EFFECT_TICKS));
            }
            affected++;
        }
        return affected;
    }

    /** The wearer gains Strength II while within 8 blocks of a player wearing the paired goblin piece. */
    static boolean grantStrengthIfPaired(ServerPlayer wearer, Iterable<? extends Player> nearbyPlayers) {
        boolean hasQuiver = wearsQuiver(wearer);
        boolean hasGurdle = wearsGirdle(wearer);
        if (!hasQuiver && !hasGurdle) {
            return false;
        }
        for (Player nearby : nearbyPlayers) {
            if (nearby == wearer || Math.abs(nearby.getX() - wearer.getX()) > 8.0
                    || Math.abs(nearby.getY() - wearer.getY()) > 8.0 || Math.abs(nearby.getZ() - wearer.getZ()) > 8.0) {
                continue;
            }
            if (hasQuiver && wearsGirdle(nearby) || hasGurdle && wearsQuiver(nearby)) {
                wearer.removeEffect(MobEffects.STRENGTH);
                wearer.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 200, 1));
                return true;
            }
        }
        return false;
    }

    static float unarmedGurdleDamage(Player attacker, float incomingDamage) {
        return hasUnarmedGurdle(attacker) ? 5.0F : incomingDamage;
    }

    static boolean markMoggedArrow(AbstractArrow arrow, Player shooter) {
        if (!wearsQuiver(shooter)) return false;
        arrow.setData(MOGGED_ARROW, true);
        return true;
    }

    static float moggedArrowDamage(AbstractArrow arrow, LivingEntity victim, float damage) {
        return arrow.getData(MOGGED_ARROW) && !victim.onGround() ? damage * 3.0F : damage;
    }

    static void applyMoggedArrowBlindness(LivingEntity victim) {
        victim.removeEffect(MobEffects.BLINDNESS);
        victim.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 200, 0));
    }

    private static boolean hasUnarmedGurdle(Player player) {
        return wearsGirdle(player) && player.getMainHandItem().isEmpty();
    }

    private static boolean wearsQuiver(Player player) {
        return player.getItemBySlot(EquipmentSlot.CHEST).is(WitcheryItems.ALL.get("quiverofmog").get());
    }

    private static boolean wearsGirdle(Player player) {
        return player.getItemBySlot(EquipmentSlot.LEGS).is(WitcheryItems.ALL.get("gurdleofgulg").get());
    }

    static void affectPlayer(ServerPlayer wearer, ServerPlayer target) {
        if (!target.hasEffect(MobEffects.NAUSEA)) {
            target.addEffect(new MobEffectInstance(MobEffects.NAUSEA, EFFECT_TICKS));
        }
        double dx = target.getX() - wearer.getX();
        double dz = target.getZ() - wearer.getZ();
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        target.forceSetRotation(yaw, false, target.getXRot(), false);
        target.setYHeadRot(yaw);
        target.setYBodyRot(yaw);
    }

    static boolean looksAt(LivingEntity target, ServerPlayer wearer) {
        Vec3 toWearer = wearer.getBoundingBox().getCenter().subtract(target.getEyePosition());
        double distance = toWearer.length();
        if (distance < 1.0e-4 || distance > RANGE || !target.hasLineOfSight(wearer)) {
            return false;
        }
        double dot = target.getViewVector(1.0F).normalize().dot(toWearer.scale(1.0 / distance));
        return dot > 1.0 - 0.025 / distance;
    }
}
