package com.witcheryport.effect;

import java.util.ArrayList;
import java.util.List;

import com.witcheryport.Witchery;
import com.witcheryport.entity.HellBoss;
import com.witcheryport.entity.VillageGuard;
import com.witcheryport.infusion.Infusions;
import com.witcheryport.registry.WitcheryEffects;
import com.witcheryport.registry.WitcheryDimensions;
import com.witcheryport.ritual.RiteState;
import com.witcheryport.vampire.Vampirism;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.golem.AbstractGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * What the Witchery mob effects do, as in the original brewing potions. Effects that are only a marker for other systems
 * (brewing expertise, gas mask, queasy, worship, keep effects) have no behaviour here; double jump is client side
 * (client/DoubleJumpHandler); the curses of insanity,
 * sinking, overheating and the waking nightmare live in the curse system.
 */
@EventBusSubscriber(modid = Witchery.MODID)
public final class WitchEffectEvents {
    private static boolean reflecting;

    private WitchEffectEvents() {
    }

    private static Holder<MobEffect> effect(String name) {
        return WitcheryEffects.ALL.get(name);
    }

    private static boolean has(LivingEntity entity, String name) {
        return entity.hasEffect(effect(name));
    }

    private static int amplifier(LivingEntity entity, String name) {
        MobEffectInstance instance = entity.getEffect(effect(name));
        return instance == null ? -1 : instance.getAmplifier();
    }

    private static boolean isVillager(LivingEntity entity) {
        return entity instanceof Villager || entity instanceof VillageGuard;
    }

    // ---------------------------------------------------------------- every tick

    @SubscribeEvent
    static void onTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity living) || !(living.level() instanceof ServerLevel level) || living.getActiveEffectsMap().isEmpty()) {
            return;
        }
        for (MobEffectInstance instance : new ArrayList<>(living.getActiveEffects())) {
            if (instance.getEffect().value() instanceof WitchEffect witch) {
                tick(level, living, witch.getName(), instance.getAmplifier(), instance.getDuration());
            }
        }
    }

    /** One tick of the named effect on the entity; public for the self test. */
    public static void applyTick(ServerLevel level, LivingEntity entity, String name, int amp, int duration) {
        tick(level, entity, name, amp, duration);
    }

    private static void tick(ServerLevel level, LivingEntity entity, String name, int amp, int duration) {
        long time = level.getGameTime();
        switch (name) {
            case "paralysed" -> paralysed(entity, amp, duration);
            case "enslaved" -> {
                if (time % 20 == 3 && entity instanceof net.minecraft.world.entity.Mob mob) {
                    com.witcheryport.infusion.InfernalPowers.defendEnslaver(level, mob);
                }
            }
            case "spiked" -> {
                if (time % 5 == 3) {
                    double reach = 0.2 + 0.1 * amp;
                    for (LivingEntity other : level.getEntitiesOfClass(LivingEntity.class, entity.getBoundingBox().inflate(reach, 0.0, reach))) {
                        if (other != entity) {
                            other.hurtServer(level, level.damageSources().cactus(), 1 + amp);
                        }
                    }
                }
            }
            case "sprouting" -> {
                if (time % 20 == 9 && level.getRandom().nextInt(4) == 0) {
                    for (int i = 0; i <= amp; i++) {
                        BlockPos around = entity.blockPosition().offset(level.getRandom().nextInt(5) - 2, 0, level.getRandom().nextInt(5) - 2);
                        BoneMealItem.growCrop(new ItemStack(net.minecraft.world.item.Items.BONE_MEAL), level, around);
                    }
                }
            }
            case "grotesque" -> {
                if (time % 5 == 3) {
                    for (Mob victim : level.getEntitiesOfClass(Mob.class, entity.getBoundingBox().inflate(4.0))) {
                        boolean exempt = victim == entity || victim instanceof HellBoss || victim instanceof AbstractGolem;
                        if (!exempt && victim.distanceToSqr(entity) < 16.0) {
                            Vec3 away = victim.position().subtract(entity.position()).multiply(1, 0, 1).normalize().scale(0.6);
                            victim.setDeltaMovement(away.x, 0.3, away.z);
                            victim.hurtMarked = true;
                        }
                    }
                }
            }
            case "love" -> {
                if (time % 20 == 7) {
                    if (entity instanceof Animal animal) {
                        if (animal.getAge() == 0 && !animal.isInLove()) {
                            animal.setInLove(null);
                        }
                    } else if (entity instanceof Player) {
                        level.sendParticles(ParticleTypes.HEART, entity.getX(), entity.getY() + 1.0, entity.getZ(), 3, 0.4, 0.4, 0.4, 0.0);
                    }
                }
            }
            case "allergysun" -> sunAllergy(level, entity, amp);
            case "chilled" -> {
                int interval = 25 >> amp;
                if ((interval <= 0 || duration % interval == 0) && (entity.getType() == EntityTypes.BLAZE || amp >= 2)) {
                    entity.hurtServer(level, level.damageSources().freeze(), 1.0F);
                }
            }
            case "snowtrail" -> {
                if (duration % 10 == 0) {
                    for (int l = 0; l < 4; l++) {
                        BlockPos pos = BlockPos.containing(entity.getX() + (l % 2 * 2 - 1) * 0.25, entity.getY(), entity.getZ() + (l / 2 % 2 * 2 - 1) * 0.25);
                        BlockState snow = Blocks.SNOW.defaultBlockState();
                        if (level.getBlockState(pos).isAir() && snow.canSurvive(level, pos)) {
                            level.setBlock(pos, snow, 3);
                        }
                    }
                }
            }
            case "floating" -> floating(level, entity, amp);
            case "hellishaura" -> {
                int interval = 25 >> amp;
                if (interval <= 0 || duration % interval == 0) {
                    for (LivingEntity other : level.getEntitiesOfClass(LivingEntity.class, entity.getBoundingBox().inflate(1.5, 0.0, 1.5))) {
                        if (other != entity) {
                            other.hurtServer(level, level.damageSources().inFire(), 1.0F);
                            level.sendParticles(ParticleTypes.FLAME, other.getX(), other.getY() + other.getBbHeight() * 0.5, other.getZ(), 6, 0.2, 0.3, 0.2, 0.02);
                            if (amp > 0) {
                                other.igniteForSeconds(amp);
                            }
                        }
                    }
                }
            }
            case "featherfall" -> {
                int activation = amp >= 2 ? 3 : amp >= 1 ? 4 : 5;
                int maxFall = amp >= 3 ? 3 : amp >= 2 ? 4 : amp >= 1 ? 5 : 6;
                Vec3 motion = entity.getDeltaMovement();
                if (entity.fallDistance >= activation && motion.y < -0.2) {
                    entity.setDeltaMovement(motion.x, -0.2, motion.z);
                    entity.hurtMarked = true;
                    if (entity.fallDistance > maxFall) {
                        entity.fallDistance = maxFall;
                    }
                }
            }
            case "allergydark" -> {
                if (duration % 20 == 4 && level.getMaxLocalRawBrightness(entity.blockPosition()) < 2 + amp * 2) {
                    entity.hurtServer(level, level.damageSources().generic(), 1.0F);
                }
            }
            case "mortalcoil" -> {
                if (duration == 1) {
                    entity.hurtServer(level, level.damageSources().genericKill(), Float.MAX_VALUE);
                }
            }
            case "illfitting" -> illFitting(level, entity, amp, duration);
            case "stoutbelly" -> {
                if (time % 20 == 3 && amp > 0 && entity.hasEffect(MobEffects.NAUSEA)) {
                    entity.removeEffect(MobEffects.NAUSEA);
                }
            }
            case "feelnopain" -> {
                if (time % 20 == 2 && amp > 0 && !entity.hasEffect(MobEffects.NAUSEA) && !has(entity, "stoutbelly")
                        && level.getRandom().nextInt(5 - Math.min(amp, 3)) == 0) {
                    entity.addEffect(new MobEffectInstance(MobEffects.NAUSEA, (6 + amp * 2) * 20));
                }
            }
            case "reflectprojectiles" -> {
                for (Projectile projectile : level.getEntitiesOfClass(Projectile.class, entity.getBoundingBox().inflate(2.0))) {
                    if (projectile.getOwner() != entity) {
                        projectile.setDeltaMovement(projectile.getDeltaMovement().scale(-0.25 * (1.0 + amp)));
                        projectile.hurtMarked = true;
                    }
                }
            }
            case "attractprojectiles" -> {
                double radius = (1.0 + amp) * 3.0;
                for (Projectile projectile : level.getEntitiesOfClass(Projectile.class, entity.getBoundingBox().inflate(radius))) {
                    double speedSq = projectile.getDeltaMovement().lengthSqr();
                    if (projectile.tickCount >= (speedSq > 0.25 ? 1 : 10) && projectile.getOwner() != entity) {
                        double dx = entity.getX() - projectile.getX();
                        double dy = entity.getBoundingBox().minY + entity.getBbHeight() * 0.75 - projectile.getY();
                        double dz = entity.getZ() - projectile.getZ();
                        if (Math.sqrt(dx * dx + dz * dz) >= 1.0E-7) {
                            projectile.shoot(dx, dy, dz, 1.0F, 1.0F);
                        }
                    }
                }
            }
            case "diseased" -> {
                // every two seconds, now and then, the sick leave a puddle of disease where they stand
                if (duration % 40 == 4 && level.getRandom().nextInt(3) == 0) {
                    BlockPos at = entity.blockPosition();
                    BlockPos below = at.below();
                    if (level.getBlockState(at).isAir() && level.getBlockState(below).isFaceSturdy(level, below, net.minecraft.core.Direction.UP)
                            && (!(entity instanceof Player player) || player.mayBuild())) {
                        level.setBlock(at, com.witcheryport.registry.WitcheryBlocks.ALL.get("disease").get().defaultBlockState(), 3);
                    }
                }
            }
            case "colorful" -> {
                // DEVIATION: the legacy tinted the whole model; 26.2 gives no hook for that, so the colour shows as dust instead
                if (time % 10 == 0) {
                    level.sendParticles(new net.minecraft.core.particles.DustParticleOptions(colorfulRgb(amp), 1.2F), entity.getX(),
                            entity.getY() + entity.getBbHeight() * 0.5, entity.getZ(), 6, entity.getBbWidth() * 0.4, entity.getBbHeight() * 0.35,
                            entity.getBbWidth() * 0.4, 0.0);
                }
            }
            default -> {
            }
        }
    }

    /**
     * The colour of the colourful effect: its amplifier is the legacy dye number (0 ink sac ... 15 bone meal), which runs
     * the other way round from {@link net.minecraft.world.item.DyeColor}.
     */
    public static int colorfulRgb(int amplifier) {
        return net.minecraft.world.item.DyeColor.byId(15 - Math.max(0, Math.min(amplifier, 15))).getTextureDiffuseColor() & 0xFFFFFF;
    }

    /** Creatures the disease does not take hold of (legacy CreatureUtil.isImmuneToDisease). */
    public static boolean isImmuneToDisease(LivingEntity entity) {
        return entity.is(net.minecraft.tags.EntityTypeTags.UNDEAD) || isDemonic(entity) || entity instanceof AbstractGolem
                || entity instanceof com.witcheryport.entity.Wolfman || entity instanceof com.witcheryport.entity.WerewolfVillager
                || entity instanceof Player player && com.witcheryport.werewolf.WerewolfPlayer.isWerewolf(player)
                || entity.getType() == EntityTypes.ENDER_DRAGON || entity.getType() == EntityTypes.WITHER || entity instanceof HellBoss;
    }

    /** Demons and the creatures of the nether (legacy CreatureUtil.isDemonic). */
    public static boolean isDemonic(LivingEntity entity) {
        return entity instanceof com.witcheryport.entity.Demon || entity instanceof com.witcheryport.entity.Imp || entity instanceof com.witcheryport.entity.Leonard
                || entity instanceof com.witcheryport.entity.Lilith || entity instanceof com.witcheryport.entity.LordOfTorment
                || entity.getType() == EntityTypes.GHAST || entity.getType() == EntityTypes.BLAZE || entity.getType() == EntityTypes.MAGMA_CUBE
                || entity.getType() == EntityTypes.WITHER;
    }

    /** The effects milk does not wash away (the legacy setIncurable list). */
    private static final java.util.Set<String> INCURABLE = java.util.Set.of("colorful", "allergydark", "diseased", "feelnopain", "gasmask", "illfitting",
            "insane", "mortalcoil", "overheating", "paralysed", "queasy", "sinking", "stoutbelly", "allergysun", "volatility", "wakingnightmare",
            "wrappedinvine");

    public static boolean isIncurable(MobEffect effect) {
        return effect instanceof WitchEffect witch && INCURABLE.contains(witch.getName());
    }

    /** Milk leaves the incurable effects in place (other ways of taking them off still work). */
    @SubscribeEvent
    static void onEffectRemoved(net.neoforged.neoforge.event.entity.living.MobEffectEvent.Remove event) {
        LivingEntity entity = event.getEntity();
        if (event.getEffectInstance() != null && isIncurable(event.getEffectInstance().getEffect().value()) && entity.getUseItem().is(net.minecraft.world.item.Items.MILK_BUCKET)) {
            event.setCanceled(true);
        }
    }

    /**
     * Fortune: blocks the player breaks drop as if the tool had one more level of Fortune (two from the third level up),
     * unless it has Silk Touch or the block keeps a block entity.
     */
    @SubscribeEvent
    static void onBlockDrops(net.neoforged.neoforge.event.level.BlockDropsEvent event) {
        if (!(event.getBreaker() instanceof LivingEntity breaker) || event.getBlockEntity() != null || event.getDrops().isEmpty()) {
            return;
        }
        int amp = amplifier(breaker, "fortune");
        if (amp < 0) {
            return;
        }
        ServerLevel level = event.getLevel();
        var enchantments = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        var fortune = enchantments.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.FORTUNE);
        var silk = enchantments.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH);
        ItemStack tool = event.getTool().isEmpty() ? new ItemStack(net.minecraft.world.item.Items.STICK) : event.getTool().copy();
        if (net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(silk, tool) > 0) {
            return;
        }
        int current = net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(fortune, tool);
        tool.enchant(fortune, current + (amp > 2 ? 2 : 1));
        List<ItemStack> drops = net.minecraft.world.level.block.Block.getDrops(event.getState(), level, event.getPos(), null, breaker, tool);
        ItemEntity template = event.getDrops().get(0);
        event.getDrops().clear();
        for (ItemStack drop : drops) {
            ItemEntity item = new ItemEntity(level, template.getX(), template.getY(), template.getZ(), drop);
            item.setDefaultPickUpDelay();
            event.getDrops().add(item);
        }
    }

    /** Frozen in place: no drifting, no jumping, a creeper cannot swell, a boss cannot be held, and the mesmerized wake with a sickness at the end. */
    private static void paralysed(LivingEntity entity, int amp, int duration) {
        if (entity instanceof HellBoss || entity.getType() == EntityTypes.ENDER_DRAGON || entity.getType() == EntityTypes.WITHER) {
            entity.removeEffect(effect("paralysed"));
            return;
        }
        if (entity instanceof Creeper creeper) {
            creeper.setSwellDir(-1);
        }
        if (entity instanceof Mob mob) {
            mob.getNavigation().stop();
        }
        if (amp >= 4 && duration <= 1 && entity instanceof Player) {
            entity.addEffect(new MobEffectInstance(effect("queasy"), 90 * 20, 0, true, false));
        }
        if (!(isVillager(entity) && amp >= 5)) {
            Vec3 motion = entity.getDeltaMovement();
            entity.setDeltaMovement(0.0, Math.min(motion.y, -0.2), 0.0);
            entity.hurtMarked = true;
        }
    }

    private static void sunAllergy(ServerLevel level, LivingEntity entity, int amp) {
        if (level.getGameTime() % 20 == 0 && Vampirism.isInSunlight(entity) && !entity.isInWater() && level.getRandom().nextFloat() < 0.55F) {
            ItemStack helmet = entity.getItemBySlot(EquipmentSlot.HEAD);
            if (!helmet.isEmpty() && !(entity instanceof Player)) {
                if (helmet.isDamageableItem()) {
                    helmet.hurtAndBreak(level.getRandom().nextInt(2), entity, EquipmentSlot.HEAD);
                }
            } else if (entity instanceof Player) {
                entity.hurtServer(level, level.damageSources().generic(), amp >= 3 ? 2.0F : 1.0F);
            } else {
                entity.igniteForSeconds(8.0F);
            }
        }
    }

    /** Hovers a few blocks above the ground. */
    private static void floating(ServerLevel level, LivingEntity entity, int amp) {
        int height = 3 + amp;
        entity.fallDistance = 0;
        BlockPos pos = entity.blockPosition();
        boolean raised = false;
        for (int i = 1; i <= height; i++) {
            if (!level.getBlockState(pos.below(i)).isAir()) {
                entity.setDeltaMovement(entity.getDeltaMovement().x, 0.25, entity.getDeltaMovement().z);
                raised = true;
                break;
            }
        }
        if (!raised) {
            entity.setDeltaMovement(entity.getDeltaMovement().x, level.getRandom().nextInt(5) == 0 ? -0.05 : 0.0, entity.getDeltaMovement().z);
        }
        entity.hurtMarked = true;
    }

    /** Armour slips off, a piece at a time, at moments set by the level. */
    private static void illFitting(ServerLevel level, LivingEntity entity, int amp, int duration) {
        if (duration % 15 != 0) {
            return;
        }
        int limit = switch (amp) {
            case 1 -> 30;
            case 2 -> 45;
            case 3 -> 60;
            default -> 15;
        };
        if (duration > limit || entity instanceof com.witcheryport.entity.Reflection || entity instanceof com.witcheryport.entity.Follower) {
            return;
        }
        EquipmentSlot slot = new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}[level.getRandom().nextInt(4)];
        ItemStack piece = entity.getItemBySlot(slot);
        if (!piece.isEmpty()) {
            entity.setItemSlot(slot, ItemStack.EMPTY);
            ItemEntity dropped = entity.spawnAtLocation(level, piece);
            if (dropped != null) {
                dropped.setPickUpDelay(5 + 5 * amp);
            }
        }
    }

    // ---------------------------------------------------------------- damage

    @SubscribeEvent
    static void onHurt(LivingIncomingDamageEvent event) {
        LivingEntity entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        DamageSource source = event.getSource();
        boolean fire = source.is(DamageTypeTags.IS_FIRE);
        if (entity.getActiveEffectsMap().isEmpty() && !(source.getEntity() instanceof LivingEntity attacker && !attacker.getActiveEffectsMap().isEmpty())) {
            return;
        }
        int amp = amplifier(entity, "wrappedinvine");
        if (amp >= 0 && fire) {
            event.setAmount(event.getAmount() * Math.min(amp + 1, 4));
        }
        amp = amplifier(entity, "chilled");
        if (amp >= 0 && fire) {
            event.setAmount(Math.max(event.getAmount() - (1 + amp), Math.min(event.getAmount(), amp >= 2 ? 0.0F : 1.0F)));
        }
        amp = amplifier(entity, "paralysed");
        if (amp >= 4 && event.getAmount() >= 1.0F) {
            entity.removeEffect(effect("paralysed"));
        }
        amp = amplifier(entity, "volatility");
        if (amp >= 0 && explodable(source)) {
            if (source.is(DamageTypeTags.IS_EXPLOSION) || level.getRandom().nextInt(5 - Math.min(amp, 3)) == 0) {
                if (level.getRandom().nextInt(amp + 3) == 0) {
                    entity.removeEffect(effect("volatility"));
                }
                level.explode(source.is(DamageTypeTags.IS_EXPLOSION) ? entity : null, entity.getX(), entity.getY(), entity.getZ(), Math.min(2.0F + 0.5F * amp, 3.0F),
                        net.minecraft.world.level.Level.ExplosionInteraction.NONE);
            }
        }
        amp = amplifier(entity, "absorbmagic");
        if (amp >= 0 && (source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC))) {
            float absorbed = event.getAmount() * 0.2F * (amp + 1);
            event.setAmount(event.getAmount() - absorbed);
            if (entity instanceof Player player && Infusions.charges(player) > 0 && absorbed > 1.0F) {
                Infusions.recharge(player, (int) absorbed);
            }
        }
        LivingEntity attacker = source.getEntity() instanceof LivingEntity living ? living : null;
        boolean melee = attacker != null && source.getDirectEntity() == attacker;
        amp = amplifier(entity, "reflectdamage");
        if (amp >= 0 && attacker != null && attacker != entity && !reflecting && (!melee || amp >= 2)) {
            float amount = (float) Math.ceil(event.getAmount() * 0.1F * (amp + (melee ? 0 : 1)));
            reflecting = true;
            try {
                attacker.hurtServer(level, source, amount);
            } finally {
                reflecting = false;
            }
            event.setAmount(event.getAmount() - amount);
        }
        amp = amplifier(entity, "repellattacker");
        if (amp >= 0 && attacker != null && attacker != entity && !melee == false && attacker.distanceToSqr(entity) < 9.0) {
            Vec3 away = attacker.position().subtract(entity.position()).multiply(1, 0, 1).normalize().scale(1.0 + amp * 0.75);
            attacker.setDeltaMovement(away.x, 0.5 + amp * 0.2, away.z);
            attacker.hurtMarked = true;
        }
        amp = amplifier(entity, "feelnopain");
        if (amp >= 0 && entity instanceof Player player && attacker != null && melee) {
            int food = player.getFoodData().getFoodLevel();
            if (food > 0) {
                float damage = event.getAmount();
                int modified = (int) Math.ceil(amp > 0 ? Math.max(damage / amp, amp > 1 ? 1.0F : 2.0F) : Math.max(damage * 2.0F, 3.0F));
                player.getFoodData().setFoodLevel(food - Math.min(modified, food));
                event.setCanceled(true);
                return;
            }
        }
        if (attacker != null && melee) {
            int weapon = amplifier(attacker, "poisonweapons");
            if (weapon >= 0) {
                switch (weapon) {
                    case 0 -> entity.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 0));
                    case 1 -> entity.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1));
                    case 2 -> entity.addEffect(new MobEffectInstance(MobEffects.POISON, 300, 1));
                    default -> entity.addEffect(new MobEffectInstance(MobEffects.WITHER, 400, 0));
                }
            }
        }
    }

    private static boolean explodable(DamageSource source) {
        return !source.is(DamageTypeTags.IS_DROWNING) && !source.is(DamageTypes.STARVE) && !source.is(DamageTypeTags.IS_FALL) && !source.is(DamageTypes.FELL_OUT_OF_WORLD)
                && !source.is(DamageTypes.GENERIC_KILL);
    }

    // ---------------------------------------------------------------- death and teleporting

    @SubscribeEvent
    static void onDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        int reincarnate = amplifier(entity, "reincarnate");
        if (reincarnate >= 0) {
            boolean beast = entity instanceof Animal || entity instanceof Spider;
            var type = beast ? (reincarnate > 2 ? EntityTypes.CREEPER : reincarnate > 1 ? EntityTypes.CAVE_SPIDER : EntityTypes.SPIDER)
                    : (reincarnate > 2 ? EntityTypes.BLAZE : reincarnate > 1 ? EntityTypes.SKELETON : EntityTypes.ZOMBIE);
            Mob born = (Mob) type.create(level, EntitySpawnReason.MOB_SUMMONED);
            if (born != null) {
                born.snapTo(entity.getX(), entity.getY(), entity.getZ());
                if (event.getSource().getEntity() instanceof LivingEntity killer) {
                    born.setTarget(killer);
                }
                level.addFreshEntity(born);
                level.sendParticles(ParticleTypes.SMOKE, entity.getX(), entity.getY() + 1.0, entity.getZ(), 16, 0.4, 0.6, 0.4, 0.02);
            }
        }
        if (entity instanceof ServerPlayer player && has(player, "keepinventory")) {
            List<ItemStack> kept = new ArrayList<>();
            for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                kept.add(player.getInventory().getItem(slot).copy());
            }
            player.setData(RiteState.KEPT_INVENTORY.get(), kept);
        }
    }

    /** Keeps the dead player's things from dropping; they are handed back at respawn. */
    @SubscribeEvent
    static void onDrops(LivingDropsEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !player.getData(RiteState.KEPT_INVENTORY.get()).isEmpty()) {
            event.setCanceled(true);
        }
        // the dead raised by a brew of raising leave nothing behind
        if (event.getEntity().entityTags().contains(com.witcheryport.brew.Brewing.NO_DROPS_TAG)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            List<ItemStack> kept = player.getData(RiteState.KEPT_INVENTORY.get());
            if (!kept.isEmpty()) {
                for (int slot = 0; slot < kept.size() && slot < player.getInventory().getContainerSize(); slot++) {
                    player.getInventory().setItem(slot, kept.get(slot).copy());
                }
                player.setData(RiteState.KEPT_INVENTORY.get(), List.of());
            }
        }
    }

    @SubscribeEvent
    static void onEnderTeleport(EntityTeleportEvent.EnderEntity event) {
        if (event.getEntityLiving() != null && (event.getEntityLiving().level().dimension() == WitcheryDimensions.TORMENT
                || event.getEntityLiving().level().dimension() == WitcheryDimensions.MIRROR
                || has(event.getEntityLiving(), "enderinhibition"))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void onPearlTeleport(EntityTeleportEvent.EnderPearl event) {
        if (event.getPlayer().level().dimension() == WitcheryDimensions.TORMENT
                || event.getPlayer().level().dimension() == WitcheryDimensions.MIRROR || has(event.getPlayer(), "enderinhibition")) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void onChorusTeleport(EntityTeleportEvent.ItemConsumption event) {
        if (has(event.getEntityLiving(), "enderinhibition")) {
            event.setCanceled(true);
        }
    }

    /** Kept for the shared set of dangerous mobs the grotesque effect ignores. */
    public static boolean isMonster(LivingEntity entity) {
        return entity instanceof Monster;
    }
}
