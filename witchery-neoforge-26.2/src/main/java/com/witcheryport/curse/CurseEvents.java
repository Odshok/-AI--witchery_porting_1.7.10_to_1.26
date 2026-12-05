package com.witcheryport.curse;

import com.witcheryport.Witchery;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * What curses do to the cursed. Ported from the legacy {@code Infusion.handleCurseEffects}. Not ported yet: the
 * illusion creatures of insanity and the nightmare of the waking nightmare (they need those creatures); both curses
 * can already be laid and removed, insanity at level 4 and up plays its scary sounds.
 */
@EventBusSubscriber(modid = Witchery.MODID)
public final class CurseEvents {
    private CurseEvents() {
    }

    @SubscribeEvent
    static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity entity) || !(entity.level() instanceof ServerLevel level) || !Curses.hasAny(entity)) {
            return;
        }
        RandomSource random = level.getRandom();

        int sinking = Curses.level(entity, Curses.SINKING);
        if (sinking > 0 && !(entity instanceof Player) && entity.isInWater()) {
            Vec3 motion = entity.getDeltaMovement();
            double factor = Math.min(0.1 * sinking, 0.4);
            if (motion.y < 0.0) {
                entity.setDeltaMovement(motion.x, motion.y * (1.0 + factor), motion.z);
            } else if (motion.y > 0.0) {
                entity.setDeltaMovement(motion.x, motion.y * (1.0 - factor), motion.z);
            }
        }

        int cursed = Curses.level(entity, Curses.CURSED);
        if (cursed > 0 && !entity.hasEffect(MobEffects.BLINDNESS) && !entity.hasEffect(MobEffects.WEAKNESS) && !entity.hasEffect(MobEffects.MINING_FATIGUE)
                && !entity.hasEffect(MobEffects.SLOWNESS) && !entity.hasEffect(MobEffects.POISON) && random.nextInt(20) == 0) {
            int options = cursed >= 5 ? 6 : cursed >= 4 ? 5 : cursed >= 3 ? 4 : cursed >= 2 ? 3 : 2;
            switch (random.nextInt(options)) {
                case 0 -> entity.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, 600, Math.min(cursed - 1, 4)));
                case 1 -> entity.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 600, Math.min(cursed - 1, 4)));
                case 2 -> entity.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, (13 + 2 * cursed) * 20, Math.min(cursed - 2, 4)));
                case 3 -> {
                    entity.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 5 * cursed * 20, 0));
                    if (cursed > 5) {
                        entity.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 5 * cursed * 20, 0));
                    }
                }
                case 5 -> dropHeldItem(entity);
                default -> {
                }
            }
        }

        int overheating = Curses.level(entity, Curses.OVERHEATING);
        if (overheating > 0 && !entity.isOnFire() && random.nextInt(overheating > 2 ? 20 : overheating > 1 ? 25 : 30) == 0) {
            BlockPos pos = entity.blockPosition();
            if (level.getBiome(pos).value().getBaseTemperature() >= 1.5F && !level.isRainingAt(pos) && !entity.isInWater()) {
                entity.igniteForSeconds(Math.min(random.nextInt(overheating < 4 ? 2 : overheating - 1) + 1, 4));
            }
        }

        int nightmare = Curses.level(entity, Curses.WAKING_NIGHTMARE);
        if (entity instanceof ServerPlayer dreamer && nightmare > 0 && random.nextInt(nightmare > 4 ? 30 : nightmare > 2 ? 60 : 180) == 0) {
            boolean alreadyStalked = !level.getEntitiesOfClass(com.witcheryport.entity.Nightmare.class, dreamer.getBoundingBox().inflate(16.0, 8.0, 16.0),
                    existing -> dreamer.getUUID().equals(existing.getVictim())).isEmpty();
            if (!alreadyStalked
                    && com.witcheryport.entity.Illusions.spawnNear(dreamer, com.witcheryport.registry.WitcheryEntities.NIGHTMARE.get(), 2, 6) instanceof com.witcheryport.entity.Nightmare stalker) {
                stalker.setVictim(dreamer.getUUID());
            }
        }

        int insanity = Curses.level(entity, Curses.INSANITY);
        if (entity instanceof ServerPlayer player && insanity > 0 && random.nextInt(insanity > 2 ? 25 : insanity > 1 ? 30 : 35) == 0) {
            com.witcheryport.entity.Illusions.haunt(player, 4, 9);
        } else if (entity instanceof ServerPlayer player && insanity >= 4 && random.nextInt(20) == 0) {
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(
                    random.nextInt(3) == 1 ? net.minecraft.core.Holder.direct(SoundEvents.ENDERMAN_AMBIENT) : net.minecraft.core.Holder.direct(SoundEvents.GENERIC_EXPLODE.value()),
                    SoundSource.HOSTILE, player.getX(), player.getY(), player.getZ(), 1.0F, 1.0F, random.nextLong()));
        }
    }

    private static void dropHeldItem(LivingEntity entity) {
        ItemStack held = entity.getMainHandItem();
        if (!held.isEmpty()) {
            entity.spawnAtLocation((ServerLevel) entity.level(), held.copy());
            entity.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        }
    }
}
