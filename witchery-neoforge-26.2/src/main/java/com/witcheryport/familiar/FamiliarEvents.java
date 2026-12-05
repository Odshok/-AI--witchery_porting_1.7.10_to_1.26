package com.witcheryport.familiar;

import com.witcheryport.Witchery;
import com.witcheryport.entity.Owl;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * What ties a familiar to its master: the master's damage is shared with it, its death is the master's, it follows
 * through portals and over great distances, and it waits (unsummoned) when the master dies.
 */
@EventBusSubscriber(modid = Witchery.MODID)
public final class FamiliarEvents {
    private FamiliarEvents() {
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            if (Familiar.bond(player).entity().isPresent()) {
                event.setAmount(Familiar.redirect(player, event.getAmount(), event.getSource()));
            }
        } else if (event.getEntity() instanceof TamableAnimal creature && Familiar.isFamiliar(creature) && event.getSource().is(DamageTypeTags.IS_FIRE)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)) {
            return;
        }
        if (event.getEntity() instanceof ServerPlayer player) {
            TamableAnimal familiar = Familiar.entityOf(player);
            if (familiar != null && familiar.isAlive()) {
                Familiar.dismiss(player, familiar);
            }
        } else if (event.getEntity() instanceof TamableAnimal creature && Familiar.isFamiliar(creature)) {
            ServerPlayer master = masterOf(level, creature);
            if (master != null) {
                // the familiar dies in its master's place: the bond is cut, and the master suffers for it
                Familiar.dismiss(master, creature);
                master.hurtServer(master.level(), master.damageSources().magic(), master.getMaxHealth() * 2.0F);
                event.setCanceled(true);
            } else {
                creature.setHealth(1.0F);
                event.setCanceled(true);
            }
        }
    }

    private static ServerPlayer masterOf(ServerLevel level, TamableAnimal creature) {
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            if (Familiar.isBoundTo(player, creature)) {
                return player;
            }
        }
        return null;
    }

    /** A familiar left far behind, or in another dimension, joins its master again unless it was told to sit. */
    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 40 != 0 || !Familiar.hasActive(player)) {
            return;
        }
        TamableAnimal familiar = Familiar.entityOf(player);
        if (familiar == null || familiar.isOrderedToSit() || familiar.isInSittingPose()
                || familiar instanceof Owl owl && owl.hasDeliveryRoute()) {
            return;
        }
        boolean otherLevel = familiar.level() != player.level();
        if (!otherLevel && familiar.distanceToSqr(player) <= 32.0 * 32.0) {
            return;
        }
        Vec3 target = landingNear(player);
        if (otherLevel) {
            familiar.teleport(new TeleportTransition(player.level(), target, Vec3.ZERO, familiar.getYRot(), familiar.getXRot(), TeleportTransition.DO_NOTHING));
        } else {
            familiar.setPos(target.x, target.y, target.z);
            familiar.getNavigation().stop();
        }
    }

    /** A free, solid spot within two blocks of the player (the player's own feet if there is none). */
    private static Vec3 landingNear(Player player) {
        net.minecraft.core.BlockPos base = player.blockPosition();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = -1; dy <= 2; dy++) {
                    net.minecraft.core.BlockPos pos = base.offset(dx, dy, dz);
                    var level = player.level();
                    if (level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP) && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                            && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()) {
                        return Vec3.atBottomCenterOf(pos);
                    }
                }
            }
        }
        return player.position();
    }
}
