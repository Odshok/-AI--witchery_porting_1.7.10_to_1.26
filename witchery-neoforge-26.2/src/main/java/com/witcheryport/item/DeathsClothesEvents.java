package com.witcheryport.item;

import com.witcheryport.Config;
import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Passive effects of the Death hood (legacy ItemDeathsClothes.onArmorTick). */
@EventBusSubscriber(modid = Witchery.MODID)
public final class DeathsClothesEvents {
    private static final int TICK_PERIOD = 10;
    private static final int FREEZE_TICKS = 60;
    private static final int NIGHT_VISION_TICKS = 20 * 20;
    private static final int REFRESH_THRESHOLD = 15 * 20;

    private DeathsClothesEvents() {
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            long time = player.level().getGameTime();
            tick(player, time, player.level().getMaxLocalRawBrightness(player.blockPosition()));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onFireDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer wearer && event.getSource().is(DamageTypeTags.IS_FIRE)
                && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && WitchClothesEvents.wears(wearer, EquipmentSlot.CHEST, "deathsrobe")) {
            if (!wearer.hasEffect(MobEffects.FIRE_RESISTANCE)) {
                wearer.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 100));
            }
            event.setCanceled(true);
        }
    }

    /** Public for the server selftest; production passes world time and local brightness. */
    public static void tick(ServerPlayer player, long gameTime, int brightness) {
        if (!player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(WitcheryItems.ALL.get("deathscowl").get())) {
            return;
        }
        int offset = (int) Math.floorMod(gameTime, TICK_PERIOD);
        if (offset == 1 && Config.ALLOW_DEATHS_HOOD_TO_FREEZE_VICTIMS.getAsBoolean()) {
            freezeLookTarget(player);
        } else if (offset == 2) {
            refreshNightVision(player, brightness);
        }
    }

    /** In darkness, keep the hood's 20-second night vision buff refreshed until it has 15 seconds left. */
    public static boolean refreshNightVision(LivingEntity wearer, int brightness) {
        if (brightness >= 8) {
            return false;
        }
        MobEffectInstance current = wearer.getEffect(MobEffects.NIGHT_VISION);
        if (current != null && current.getDuration() > REFRESH_THRESHOLD) {
            return false;
        }
        wearer.removeEffect(MobEffects.NIGHT_VISION);
        wearer.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, NIGHT_VISION_TICKS, 0, true, false));
        return true;
    }

    /** Applies the legacy 3-second Slowness III effect to a visible living target within 16 blocks. */
    public static boolean freezeLookTarget(ServerPlayer wearer) {
        Vec3 eye = wearer.getEyePosition();
        Vec3 look = wearer.getLookAngle();
        Vec3 end = eye.add(look.scale(16.0));
        AABB search = wearer.getBoundingBox().expandTowards(look.scale(16.0)).inflate(1.0);
        LivingEntity target = wearer.level().getEntitiesOfClass(LivingEntity.class, search,
                        entity -> entity != wearer && !entity.isSpectator())
                .stream()
                .filter(entity -> entity.getBoundingBox().inflate(0.3).clip(eye, end).isPresent())
                .min(java.util.Comparator.comparingDouble(entity -> eye.distanceToSqr(entity.getBoundingBox().getCenter())))
                .orElse(null);
        if (target == null || !wearer.hasLineOfSight(target) || target.hasEffect(MobEffects.SLOWNESS)) {
            return false;
        }
        target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, FREEZE_TICKS, 2));
        return true;
    }
}
