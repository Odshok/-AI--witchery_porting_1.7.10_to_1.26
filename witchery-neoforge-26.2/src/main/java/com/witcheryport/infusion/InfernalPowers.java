package com.witcheryport.infusion;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.witcheryport.Witchery;
import com.witcheryport.entity.ThrownBrew;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * The infernal infusion, used through the Witch's Hand: enslave creatures (left-click while sneaking), send your
 * minions at a target (left-click) or to a spot (sneak and release on a block's top), and sacrifice a minion to take on
 * its creature power, which a plain release then fires. Charges of the creature power are kept apart from the infusion's.
 */
@EventBusSubscriber(modid = Witchery.MODID)
public final class InfernalPowers {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Witchery.MODID);

    /** The creature power a player has taken on (id 0 = none) and its charges. */
    public record Beast(int id, int charges) {
        public static final Beast NONE = new Beast(0, 0);
        public static final MapCodec<Beast> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.INT.optionalFieldOf("id", 0).forGetter(Beast::id),
                Codec.INT.optionalFieldOf("charges", 0).forGetter(Beast::charges)).apply(i, Beast::new));
    }

    public static final Supplier<AttachmentType<Beast>> BEAST = ATTACHMENTS.register("beast",
            () -> AttachmentType.<Beast>builder(() -> Beast.NONE).serialize(Beast.CODEC).sync(net.minecraft.network.codec.ByteBufCodecs.fromCodecWithRegistries(Beast.CODEC.codec())).copyOnDeath().build());

    /** The player a creature is enslaved to. */
    public static final Supplier<AttachmentType<Optional<UUID>>> MASTER = ATTACHMENTS.register("master",
            () -> AttachmentType.<Optional<UUID>>builder(Optional::empty).serialize(net.minecraft.core.UUIDUtil.CODEC.optionalFieldOf("owner")).build());

    private static final int MAX_BEAST_CHARGES = 20;
    private static final double MINION_RANGE = 50.0;

    static final int CAVE_SPIDER = 1;
    static final int SPIDER = 2;
    private static final int CREEPER = 3;
    static final int BAT = 4;
    private static final int SQUID = 5;
    private static final int GHAST = 6;
    private static final int BLAZE = 7;
    private static final int PIGMAN = 8;
    private static final int ZOMBIE = 9;
    private static final int SKELETON = 10;
    private static final int SLIME = 11;
    private static final int SPEEDY = 13;
    private static final int ENDERMAN = 17;
    private static final int HEAL = 18;

    private static Map<EntityType<?>, Integer> powers;

    private InfernalPowers() {
    }

    /** Creature power ids as in the original: cave spider 1, spider 2, creeper 3 ... chicken 20. */
    private static synchronized Map<EntityType<?>, Integer> powers() {
        if (powers == null) {
            powers = Map.ofEntries(Map.entry(EntityTypes.CAVE_SPIDER, CAVE_SPIDER), Map.entry(EntityTypes.SPIDER, SPIDER), Map.entry(EntityTypes.CREEPER, CREEPER),
                    Map.entry(EntityTypes.BAT, BAT), Map.entry(EntityTypes.SQUID, SQUID), Map.entry(EntityTypes.GHAST, GHAST), Map.entry(EntityTypes.BLAZE, BLAZE),
                    Map.entry(EntityTypes.ZOMBIFIED_PIGLIN, PIGMAN), Map.entry(EntityTypes.ZOMBIE, ZOMBIE), Map.entry(EntityTypes.SKELETON, SKELETON),
                    Map.entry(EntityTypes.MAGMA_CUBE, SLIME), Map.entry(EntityTypes.SLIME, 12), Map.entry(EntityTypes.SILVERFISH, SPEEDY),
                    Map.entry(EntityTypes.OCELOT, 14), Map.entry(EntityTypes.WOLF, 15), Map.entry(EntityTypes.HORSE, 16), Map.entry(EntityTypes.ENDERMAN, ENDERMAN),
                    Map.entry(EntityTypes.SHEEP, HEAL), Map.entry(EntityTypes.COW, 19), Map.entry(EntityTypes.CHICKEN, 20));
        }
        return powers;
    }

    public static boolean isEnslavedBy(Mob mob, net.minecraft.world.entity.player.Player player) {
        return mob.getData(MASTER.get()).filter(player.getUUID()::equals).isPresent();
    }

    public static void defendEnslaver(ServerLevel level, Mob mob) {
        var master = mob.getData(MASTER.get()).map(level::getPlayerByUUID).orElse(null);
        if (master != null && master.tickCount - master.getLastHurtByMobTimestamp() < 100) {
            LivingEntity attacker = master.getLastHurtByMob();
            if (attacker != null && attacker != mob && attacker.isAlive() && mob.canAttack(attacker)) {
                mob.setTarget(attacker);
            }
        }
    }

    private static boolean canEnslave(LivingEntity entity) {
        return entity instanceof Mob && entity.getType() != EntityTypes.ENDER_DRAGON && entity.getType() != EntityTypes.WITHER;
    }

    /** Minions never turn on their master. */
    @SubscribeEvent
    static void onTarget(LivingChangeTargetEvent event) {
        if (event.getEntity() instanceof Mob mob && event.getNewAboutToBeSetTarget() != null
                && mob.getData(MASTER.get()).filter(event.getNewAboutToBeSetTarget().getUUID()::equals).isPresent()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void onFall(LivingFallEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && Infusions.id(player) == Infusions.INFERNAL) {
            int id = player.getData(BEAST.get()).id();
            if (id == SLIME || id == 12) {
                player.level().playSound(null, player.blockPosition(), SoundEvents.SLIME_BLOCK_FALL, SoundSource.PLAYERS, 1.0F, 1.0F);
                event.setDistance(0);
            } else if (id == BAT && event.getDistance() > 5.0F) {
                event.setDistance(5.0F);
            }
        }
    }

    /** Fire, and for the skeleton and squid powers drowning, are shrugged off at the cost of infusion charges. */
    @SubscribeEvent
    static void onHurt(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || Infusions.id(player) != Infusions.INFERNAL) {
            return;
        }
        int id = player.getData(BEAST.get()).id();
        boolean fire = event.getSource().is(DamageTypeTags.IS_FIRE);
        boolean drown = event.getSource().is(DamageTypeTags.IS_DROWNING);
        if (fire && (id == PIGMAN || id == GHAST || id == BLAZE) && !player.hasEffect(MobEffects.FIRE_RESISTANCE) && Infusions.acquire(player, Infusions.INFERNAL, 3, false)) {
            player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, id == PIGMAN ? 1200 : 200, 0));
            if (id == PIGMAN) {
                event.setCanceled(true);
            }
        } else if (drown && (id == SKELETON || id == SQUID) && Infusions.acquire(player, Infusions.INFERNAL, id == SKELETON ? 5 : 1, false)) {
            player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, id == SKELETON ? 600 : 1200, id == SKELETON ? 0 : 1));
            player.setAirSupply(id == SKELETON ? 30 : 300);
            event.setCanceled(true);
        }
    }

    /** Left-click: sneaking enslaves (5 charges) or sacrifices a minion (1); otherwise sends the minions at the creature (1). */
    public static void onLeftClick(ServerPlayer player, LivingEntity target) {
        ServerLevel level = player.level();
        if (player.isShiftKeyDown()) {
            if (!canEnslave(target)) {
                snare(player);
                return;
            }
            Mob mob = (Mob) target;
            if (isEnslavedBy(mob, player)) {
                if (Infusions.acquire(player, Infusions.INFERNAL, 1, true)) {
                    sacrifice(player, mob);
                }
            } else if (Infusions.acquire(player, Infusions.INFERNAL, 5, true)) {
                mob.setData(MASTER.get(), Optional.of(player.getUUID()));
                mob.setTarget(null);
                level.sendParticles(ParticleTypes.WITCH, mob.getX(), mob.getY() + 1, mob.getZ(), 16, 0.4, 0.6, 0.4, 0.1);
                level.playSound(null, mob.blockPosition(), SoundEvents.ZOMBIE_VILLAGER_CONVERTED, SoundSource.PLAYERS, 1.0F, 1.0F);
            }
        } else if (Infusions.acquire(player, Infusions.INFERNAL, 1, true)) {
            int minions = 0;
            for (Mob minion : minions(player)) {
                if (minion != target) {
                    minion.setTarget(target);
                    minions++;
                }
            }
            if (minions > 0) {
                level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY() + 1, target.getZ(), 12, 0.4, 0.6, 0.4, 0.1);
            }
        }
    }

    public static void onRelease(ServerPlayer player, int elapsed) {
        ServerLevel level = player.level();
        HitResult hit = OtherwherePowers.trace(player, 15.0);
        if (player.isShiftKeyDown()) {
            if (hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK && block.getDirection() == net.minecraft.core.Direction.UP) {
                BlockPos spot = block.getBlockPos().above();
                int minions = 0;
                for (Mob minion : minions(player)) {
                    minion.setTarget(null);
                    minion.getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 1.0);
                    minions++;
                }
                if (minions > 0) {
                    level.sendParticles(ParticleTypes.HAPPY_VILLAGER, spot.getX() + 0.5, spot.getY() + 0.5, spot.getZ() + 0.5, 12, 0.4, 0.6, 0.4, 0.1);
                }
            } else {
                snare(player);
            }
            return;
        }
        InfernalPowers.Beast beast = player.getData(BEAST.get());
        if (beast.id() <= 0) {
            snare(player);
            return;
        }
        int cost = beast.id() == CREEPER && elapsed >= 60 ? 2 : 1;
        if (beast.charges() - cost >= 0 && Infusions.acquire(player, Infusions.INFERNAL, 1, true)) {
            activate(player, beast.id(), elapsed, hit);
            if (!player.isCreative()) {
                player.setData(BEAST.get(), new Beast(beast.id(), beast.charges() - cost));
            }
        } else {
            snare(player);
        }
    }

    private static java.util.List<Mob> minions(ServerPlayer player) {
        return player.level().getEntitiesOfClass(Mob.class, new AABB(player.blockPosition()).inflate(MINION_RANGE, 15, MINION_RANGE), m -> isEnslavedBy(m, player));
    }

    private static void sacrifice(ServerPlayer player, Mob mob) {
        Integer id = powers().get(mob.getType());
        if (id == null) {
            snare(player);
            return;
        }
        int per = id >= HEAL ? 1 : 10;
        Beast current = player.getData(BEAST.get());
        Beast next = current.id() == id ? new Beast(id, Math.min(current.charges() + per, MAX_BEAST_CHARGES)) : new Beast(id, per);
        player.setData(BEAST.get(), next);
        Infusions.message(player, Component.translatable("witchery.infuse.beastcharges", next.charges()));
        mob.hurtServer(player.level(), player.level().damageSources().indirectMagic(player, null), mob.getHealth() + 1.0F);
    }

    private static void activate(ServerPlayer player, int id, int elapsed, HitResult hit) {
        ServerLevel level = player.level();
        Vec3 look = player.getLookAngle();
        switch (id) {
            case CAVE_SPIDER, SPIDER -> {
                if (hit != null) {
                    ThrownBrew.impact(level, "ingredient_brewweb", BlockPos.containing(hit.getLocation()), null, player);
                }
            }
            case CREEPER -> level.explode(player, player.getX(), player.getY(), player.getZ(), elapsed >= 60 ? 6.0F : 3.0F, net.minecraft.world.level.Level.ExplosionInteraction.MOB);
            case BAT -> player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0));
            case SQUID -> {
                if (hit instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof LivingEntity victim) {
                    victim.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 200, 0));
                }
            }
            case GHAST -> level.addFreshEntity(new LargeFireball(level, player, look, 1));
            case BLAZE -> {
                for (int i = 0; i < 3; i++) {
                    Vec3 spread = look.add(level.getRandom().nextDouble() * 0.2, level.getRandom().nextDouble() * 0.1, level.getRandom().nextDouble() * 0.2);
                    SmallFireball ball = new SmallFireball(level, player, spread.normalize().scale(0.1));
                    ball.setPos(player.getX() + look.x, player.getEyeY() - 0.2, player.getZ() + look.z);
                    level.addFreshEntity(ball);
                }
            }
            case PIGMAN -> {
                player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 600, 2));
                player.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 600, 2));
            }
            case ZOMBIE -> {
                player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 600, 1));
                player.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 600, 0));
            }
            case SKELETON -> {
                float power = Math.min(1.0F, (elapsed / 20.0F * elapsed / 20.0F + elapsed / 10.0F) / 3.0F);
                ItemStack ammo = new ItemStack(Items.ARROW);
                Projectile.spawnProjectileFromRotation((l, owner, s) -> new Arrow(l, owner, s.copy(), null), level, ammo, player, 0.0F, power * 3.0F, 1.0F);
            }
            case SLIME, 12 -> player.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 400, 3));
            case SPEEDY, 14, 15, 16 -> player.addEffect(new MobEffectInstance(MobEffects.SPEED, 400, 3));
            case ENDERMAN -> {
                if (hit != null) {
                    Vec3 at = hit.getLocation();
                    player.fallDistance = 0;
                    player.teleportTo(at.x, at.y, at.z);
                    level.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.5F, 1.0F);
                } else {
                    snare(player);
                }
            }
            case HEAL, 19, 20 -> player.addEffect(new MobEffectInstance(MobEffects.INSTANT_HEALTH, 1, 0));
            default -> {
            }
        }
        level.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.3F, 1.0F + Mth.nextFloat(level.getRandom(), 0.0F, 0.4F));
    }

    private static void snare(ServerPlayer player) {
        player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_SNARE.value(), SoundSource.PLAYERS, 0.5F, 1.0F);
    }
}
