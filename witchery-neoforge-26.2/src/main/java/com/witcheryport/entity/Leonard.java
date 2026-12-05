package com.witcheryport.entity;

import java.util.List;
import java.util.Optional;

import com.witcheryport.Witchery;
import com.witcheryport.infusion.BossSpells;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.BossEvent;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;

/**
 * Leonard: the goat-headed devil of the old witches. 600 health, only players can hurt him (at most 12 per hit, 4 once he is
 * below a quarter, 1 when he has grown huge). Under his gaze every player within 40 blocks gets the mortal coil for 90
 * seconds, and now and then one is cured of good effects or given sinking, insanity or overheating. Below half health he
 * calls lost souls and cannot be harmed while any are about. Dying lifts every mortal coil near him.
 * TODO: burning brew gas around him.
 */
public class Leonard extends HellBoss {
    private static final SoundEvent SAY = sound("mob.leonard.say");
    private static final SoundEvent HIT = sound("mob.leonard.hit");
    private static final SoundEvent DEATH = sound("mob.leonard.death");

    private boolean immune;
    private int spawnDelay;

    public Leonard(EntityType<? extends Monster> type, Level level) {
        super(type, level, BossEvent.BossBarColor.PURPLE);
        this.xpReward = 100;
    }

    private static SoundEvent sound(String name) {
        return SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Witchery.MODID, name));
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 600.0).add(Attributes.MOVEMENT_SPEED, 0.35).add(Attributes.FOLLOW_RANGE, 50.0)
                .add(Attributes.ATTACK_DAMAGE, 7.0).add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    private boolean isHuge() {
        MobEffectInstance resizing = getEffect(effect("resizing"));
        return resizing != null && resizing.getAmplifier() >= 2;
    }

    @Override
    protected void bossTick(ServerLevel level) {
        if (tickCount % 20 == 0) {
            heal(1.0F);
        }
        if (tickCount % 20 == 0 && random.nextInt(5) == 0 && getTarget() != null) {
            hexPlayers(level);
        }
        if (tickCount % 20 == 2) {
            if (getHealth() < getMaxHealth() * 0.5F && getTarget() != null) {
                callSouls(level);
            } else if (getHealth() >= getMaxHealth() * 0.5F) {
                immune = false;
            }
        }
    }

    private void hexPlayers(ServerLevel level) {
        List<Player> players = level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(40.0), p -> distanceToSqr(p.getX(), getY(), p.getZ()) <= 1600.0 && p.isAlive());
        boolean hexed = false;
        for (Player player : players) {
            if (!player.hasEffect(effect("mortalcoil"))) {
                hexed = true;
                player.addEffect(new MobEffectInstance(effect("mortalcoil"), 90 * 20, 0));
                level.sendParticles(ParticleTypes.WITCH, player.getX(), player.getY() + 1.0, player.getZ(), 20, 0.4, 0.8, 0.4, 0.02);
            }
        }
        if (hexed || players.isEmpty() || random.nextInt(5) != 1) {
            return;
        }
        Player player = players.get(random.nextInt(players.size()));
        level.sendParticles(ParticleTypes.WITCH, player.getX(), player.getY() + 1.0, player.getZ(), 20, 0.4, 0.8, 0.4, 0.02);
        switch (random.nextInt(10)) {
            case 0, 1, 2 -> player.getActiveEffects().stream().filter(e -> e.getEffect().value().isBeneficial()).map(MobEffectInstance::getEffect).toList()
                    .forEach(player::removeEffect);
            case 3, 4, 5 -> player.addEffect(new MobEffectInstance(effect("sinking"), 60 * 20, 3));
            case 6, 7, 8 -> player.addEffect(new MobEffectInstance(effect("insane"), 60 * 20, 3));
            default -> player.addEffect(new MobEffectInstance(effect("overheating"), 60 * 20, 3));
        }
    }

    private void callSouls(ServerLevel level) {
        if (getHealth() < getMaxHealth() * 0.25F && random.nextInt(3) == 1 && !hasEffect(effect("resizing"))) {
            addEffect(new MobEffectInstance(effect("resizing"), 60 * 20, 3));
        }
        AABB area = getBoundingBox().inflate(15.0, 5.0, 15.0);
        if (!level.getEntitiesOfClass(LostSoul.class, area).isEmpty()) {
            immune = true;
            return;
        }
        immune = false;
        if (--spawnDelay > 0) {
            return;
        }
        removeCoilEffects(level, 15, 5.0);
        spawnDelay = 10;
        int count = Math.max(3, 4 + random.nextInt(2));
        for (int i = 0; i < count; i++) {
            LostSoul soul = WitcheryEntities.LOSTSOUL.get().create(level, EntitySpawnReason.MOB_SUMMONED);
            if (soul != null) {
                soul.snapTo(getX() + random.nextGaussian() * 2.0, getY() + 1.0, getZ() + random.nextGaussian() * 2.0, random.nextFloat() * 360.0F, 0.0F);
                soul.setTimeToLive((60 + random.nextInt(30)) * 20);
                soul.setSoulType(random.nextInt(3));
                level.addFreshEntity(soul);
            }
        }
    }

    private void removeCoilEffects(ServerLevel level, int radius, double radiusY) {
        for (Player player : level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(radius, radiusY, radius))) {
            player.removeEffect(effect("mortalcoil"));
        }
    }

    @Override
    protected void castRangedSpell(ServerLevel level, LivingEntity target, float power) {
        BossSpells.leonard(level, this, target, power);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurtServer(level, source, amount);
        }
        if (immune || !(source.getEntity() instanceof Player)) {
            return false;
        }
        float cap = getHealth() < getMaxHealth() * 0.25F ? (isHuge() ? 1.0F : 4.0F) : 12.0F;
        return super.hurtServer(level, source, Math.min(amount, cap));
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel server) {
            removeCoilEffects(server, 40, 40.0);
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SAY;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return HIT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return DEATH;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
        super.dropCustomDeathLoot(level, source, killedByPlayer);
        spawnAtLocation(level, EnchantmentHelper.enchantItem(random, new ItemStack(Items.BOOK), 33 + random.nextInt(8), level.registryAccess(), Optional.empty()));
        spawnAtLocation(level, new ItemStack(WitcheryItems.ALL.get("ingredient_demonheart").get()));
        spawnAtLocation(level, new ItemStack(WitcheryItems.ALL.get("leonardsurn").get()));
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Immune", immune);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        immune = input.getBooleanOr("Immune", false);
    }
}
