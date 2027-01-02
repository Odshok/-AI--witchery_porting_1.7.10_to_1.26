package com.witcheryport.entity;

import com.witcheryport.registry.WitcherySounds;
import net.minecraft.sounds.SoundEvent;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.witcheryport.curse.Curses;
import com.witcheryport.dimension.Dreaming;
import com.witcheryport.dimension.Nightmares;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryDimensions;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * The nightmare that stalks a victim: it only hunts its victim, vanishes when the victim is gone, far away or no longer
 * dreaming or cursed. Each hit can rip off armour unless the victim carries a charm of disrupted dreams.
 */
public class Nightmare extends Monster {
    private static final SoundEvent AMBIENT = WitcherySounds.event("mob.nightmare.nightmare_live");
    private static final SoundEvent HURT = WitcherySounds.event("mob.nightmare.nightmare_hit");
    private static final SoundEvent DEATH = WitcherySounds.event("mob.nightmare.nightmare_dead");

    @Override
    protected SoundEvent getAmbientSound() {
        return AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return DEATH;
    }

    private static final EntityDataAccessor<Boolean> DEFENDED = SynchedEntityData.defineId(Nightmare.class, EntityDataSerializers.BOOLEAN);

    private @Nullable UUID victim;
    private int attackTimer;
    private int defenseTicks;

    public Nightmare(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 100.0).add(Attributes.MOVEMENT_SPEED, 0.35).add(Attributes.ATTACK_DAMAGE, 4.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.0, true));
        goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 0, false, true, (target, level) -> victim == null || target.getUUID().equals(victim)));
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return (victim == null || victim.equals(target.getUUID())) && super.canAttack(target);
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        if (target == null || victim == null || victim.equals(target.getUUID())) super.setTarget(target);
    }

    public void setVictim(@Nullable UUID victim) {
        this.victim = victim;
        setPersistenceRequired();
    }

    public @Nullable UUID getVictim() {
        return victim;
    }

    public int getAttackTimer() {
        return attackTimer;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(DEFENDED, false);
    }

    public boolean isDefended() {
        return entityData.get(DEFENDED);
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (attackTimer > 0) {
            attackTimer--;
        }
        if (!level().isClientSide() && defenseTicks > 0 && --defenseTicks == 0) {
            entityData.set(DEFENDED, false);
        }
        if (level() instanceof ServerLevel level && victim != null && tickCount % 20 == 0) {
            boolean gone = !(level.getEntity(victim) instanceof ServerPlayer target) || !target.isAlive()
                    || distanceToSqr(target) > 256.0 || !Curses.has(target, Curses.WAKING_NIGHTMARE)
                    && (level.dimension() != WitcheryDimensions.SPIRIT_WORLD || Dreaming.kind(target) == Nightmares.DREAM);
            if (gone) {
                level.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 1.0, getZ(), 1, 0.0, 0.0, 0.0, 0.0);
                discard();
            }
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurtServer(level, source, damage);
        }
        if (isDefended() || !super.hurtServer(level, source, Math.min(damage, 15.0F))) {
            return false;
        }
        if (isAlive() && !level.getBlockState(blockPosition()).is(WitcheryBlocks.ALL.get("spiritflowing").get())) {
            boolean spear = source.getDirectEntity() instanceof LivingEntity attacker && attacker == source.getEntity()
                    && attacker.getMainHandItem().is(WitcheryItems.ALL.get("huntsmanspear").get());
            boolean spiritWorld = level.dimension() == WitcheryDimensions.SPIRIT_WORLD;
            defenseTicks = spiritWorld ? (spear ? 40 : 80) : (spear ? 30 : 40);
            entityData.set(DEFENDED, true);
        }
        return true;
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == 4) {
            attackTimer = 15;
        } else {
            super.handleEntityEvent(id);
        }
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        if (victim != null && !victim.equals(target.getUUID())) return false;
        attackTimer = 15;
        level.broadcastEntityEvent(this, (byte) 4);
        if (target instanceof Player player && !carriesCharm(player)) {
            EquipmentSlot[] armour = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
            EquipmentSlot slot = armour[random.nextInt(armour.length)];
            ItemStack worn = player.getItemBySlot(slot);
            if (!worn.isEmpty()) {
                player.drop(worn.copy(), true);
                player.setItemSlot(slot, ItemStack.EMPTY);
            }
        }
        float damage = level.dimension() == WitcheryDimensions.SPIRIT_WORLD ? (float) getAttributeValue(Attributes.ATTACK_DAMAGE) : 0.5F;
        return target.hurtServer(level, damageSources().mobAttack(this), damage);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (dead && level().dimension() == WitcheryDimensions.SPIRIT_WORLD && source.getEntity() instanceof ServerPlayer player
                && player.getUUID().equals(victim)) Nightmares.killed(player);
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
        super.dropCustomDeathLoot(level, source, killedByPlayer);
        if (level.dimension() != WitcheryDimensions.SPIRIT_WORLD) return;
        var looting = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.LOOTING);
        int bonus = source.getEntity() instanceof LivingEntity killer ? EnchantmentHelper.getEnchantmentLevel(looting, killer) : 0;
        int count = bonus > 0 && random.nextInt(Math.max(10 - bonus, 5)) == 0 ? 2 : 1;
        spawnAtLocation(level, new ItemStack(WitcheryItems.ALL.get("ingredient_mellifluoushunger").get(), count));
    }

    private static boolean carriesCharm(Player player) {
        net.minecraft.world.item.Item charm = WitcheryItems.ALL.get("ingredient_charmdisrupteddreams").get();
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).is(charm)) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (victim != null) {
            output.putString("Victim", victim.toString());
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        String stored = input.getStringOr("Victim", "");
        victim = stored.isEmpty() ? null : UUID.fromString(stored);
    }
}
