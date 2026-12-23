package com.witcheryport.entity;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.vampire.Vampirism;
import com.witcheryport.werewolf.WerewolfPlayer;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * A witch hunter: a villager-sized hunter in a long coat and wide hat, in one of three outfits. He shoots crossbow bolts
 * and hunts the undead, demons, witches, werewolves and the one player he was sent after. Takes at most 9
 * from a hit, shrugs off poison, and never hurts or is hurt by guards and other hunters.
 */
public class WitchHunter extends PathfinderMob implements RangedAttackMob {
    private static final EntityDataAccessor<Integer> DATA_TYPE = SynchedEntityData.defineId(WitchHunter.class, EntityDataSerializers.INT);

    private final RangedAttackGoal rangedGoal = new RangedAttackGoal(this, 1.0, 20, 60, 15.0F);
    private final MeleeAttackGoal meleeGoal = new MeleeAttackGoal(this, 1.2, false);
    private @Nullable UUID targetPlayer;

    public WitchHunter(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.xpReward = 5;
        getNavigation().setCanOpenDoors(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 30.0).add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.ATTACK_DAMAGE, 3.0)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder entityData) {
        super.defineSynchedData(entityData);
        entityData.define(DATA_TYPE, 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, WitchHunter.class, VillageGuard.class));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 0, false, false, null) {
            @Override
            protected void findTarget() {
                Player assigned = targetPlayer == null ? null : level().getPlayerByUUID(targetPlayer);
                TargetingConditions conditions = targetConditions.range(getFollowDistance()).ignoreLineOfSight().ignoreInvisibilityTesting();
                target = assigned != null && assigned.level() == level() && canAttack(assigned, conditions) ? assigned : null;
            }

            @Override
            public boolean canContinueToUse() {
                return getTarget() instanceof Player player && player.level() == level() && player.getUUID().equals(targetPlayer)
                        && super.canContinueToUse();
            }
        });
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 0, false, true, (target, level) -> isQuarry(target)) {
            @Override
            public boolean canContinueToUse() {
                LivingEntity current = getTarget();
                return current != null && isQuarry(current) && super.canContinueToUse();
            }
        });
    }

    /** What a witch hunter hunts. */
    private boolean isQuarry(LivingEntity entity) {
        if (entity.level() != level()) {
            return false;
        }
        if (entity.is(EntityTypeTags.UNDEAD) || entity instanceof Demon || entity instanceof Imp || entity instanceof Witch || entity instanceof BabaYaga
                || entity instanceof Wolfman || entity instanceof Vampire) {
            return true;
        }
        if (!(entity instanceof Player player)) {
            return false;
        }
        return isWitchPlayer(player) || WerewolfPlayer.isBeast(player) || Vampirism.isVampire(player);
    }

    /**
     * A player counts as a witch while carrying a voodoo or vampiric poppet or holding the infernal infusion
     * (legacy CreatureUtil.isWitch).
     */
    public static boolean isWitchPlayer(Player player) {
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (com.witcheryport.item.PoppetItem.is(stack, com.witcheryport.item.PoppetItem.Type.VOODOO)
                    || com.witcheryport.item.PoppetItem.is(stack, com.witcheryport.item.PoppetItem.Type.VAMPIRIC)) {
                return true;
            }
        }
        return com.witcheryport.infusion.Infusions.id(player) == com.witcheryport.infusion.Infusions.INFERNAL;
    }

    public static final net.neoforged.neoforge.registries.DeferredRegister<net.neoforged.neoforge.attachment.AttachmentType<?>> ATTACHMENTS =
            net.neoforged.neoforge.registries.DeferredRegister.create(net.neoforged.neoforge.registries.NeoForgeRegistries.ATTACHMENT_TYPES, com.witcheryport.Witchery.MODID);

    public record HunterTrigger(long gameTime, long serverTime) {
        private static final long RESPONSE_DELAY = 2L * 60 * 20;
        static final HunterTrigger EMPTY = new HunterTrigger(0, 0);
        static final MapCodec<HunterTrigger> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Codec.LONG.optionalFieldOf("time", 0L).forGetter(HunterTrigger::gameTime),
                Codec.LONG.optionalFieldOf("server_time", 0L).forGetter(HunterTrigger::serverTime)
        ).apply(instance, HunterTrigger::new));

        public boolean isPending() {
            return serverTime > 0 || gameTime > 0;
        }

        boolean isReady(long nowGameTime, long nowServerTime) {
            if (serverTime > 0) {
                return nowServerTime - serverTime >= RESPONSE_DELAY;
            }
            return gameTime > 0 && nowGameTime - gameTime >= RESPONSE_DELAY;
        }
    }

    public static final java.util.function.Supplier<net.neoforged.neoforge.attachment.AttachmentType<HunterTrigger>> HUNTER_TRIGGER =
            ATTACHMENTS.register("hunter_trigger", () -> net.neoforged.neoforge.attachment.AttachmentType
                    .builder(() -> HunterTrigger.EMPTY).serialize(HunterTrigger.CODEC).copyOnDeath().build());

    static long wallClockTicks() {
        return System.currentTimeMillis() / 50;
    }

    /**
     * A player used black magic. One time in ten this marks the time, preserving any earlier notice.
     */
    public static void blackMagicPerformed(@Nullable Player player) {
        if (player != null && player.level() instanceof ServerLevel) {
            HunterTrigger pending = player.getExistingDataOrNull(HUNTER_TRIGGER);
            if ((pending == null || !pending.isPending()) && player.getRandom().nextDouble() < 0.1) {
                player.setData(HUNTER_TRIGGER, new HunterTrigger(0, wallClockTicks()));
            }
        }
    }

    public void setTargetPlayer(@Nullable UUID uuid) {
        targetPlayer = uuid;
    }

    public int getHunterType() {
        return entityData.get(DATA_TYPE);
    }

    public void setHunterType(int type) {
        entityData.set(DATA_TYPE, Math.floorMod(type, 3));
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, @Nullable SpawnGroupData groupData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, groupData);
        setHunterType(random.nextInt(3));
        setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(WitcheryItems.ALL.get("handbow").get()));
        setCombatTask();
        return data;
    }

    /** Ranged when a crossbow is in hand, otherwise fists. */
    public void setCombatTask() {
        if (level() == null || level().isClientSide()) {
            return;
        }
        goalSelector.removeGoal(meleeGoal);
        goalSelector.removeGoal(rangedGoal);
        ItemStack weapon = getMainHandItem();
        goalSelector.addGoal(4, weapon.is(WitcheryItems.ALL.get("handbow").get()) || weapon.is(Items.CROSSBOW) || weapon.is(Items.BOW)
                ? rangedGoal : meleeGoal);
    }

    @Override
    public void setItemSlot(EquipmentSlot slot, ItemStack stack) {
        super.setItemSlot(slot, stack);
        if (slot == EquipmentSlot.MAINHAND) {
            setCombatTask();
        }
    }

    @Override
    public void aiStep() {
        updateSwingTime();
        super.aiStep();
        if (!level().isClientSide() && tickCount % 20 == 2 && hasEffect(MobEffects.POISON)) {
            removeEffect(MobEffects.POISON);
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurtServer(level, source, amount);
        }
        if (source.getEntity() instanceof VillageGuard || source.getEntity() instanceof WitchHunter) {
            return false;
        }
        return super.hurtServer(level, source, Math.min(amount, 9.0F));
    }

    @Override
    public void performRangedAttack(LivingEntity target, float power) {
        if (!(level() instanceof ServerLevel serverLevel)) {
            return;
        }
        BoltProjectile.Kind kind = boltKind(target);
        BoltProjectile bolt = new BoltProjectile(serverLevel, this, kind, getMainHandItem());
        bolt.setBaseDamage(power * 2.0 + random.nextGaussian() * 0.25 + serverLevel.getDifficulty().getId() * 0.11);
        if ((target instanceof Vampire || target instanceof Player player && Vampirism.isVampire(player)) && random.nextInt(3) == 0) {
            bolt.igniteForSeconds(5.0F);
        }
        double dx = target.getX() - getX();
        double dy = target.getY(0.3333) - bolt.getY();
        double dz = target.getZ() - getZ();
        double flat = Math.sqrt(dx * dx + dz * dz);
        bolt.shoot(dx, dy + flat * 0.2, dz, 1.6F, 14 - serverLevel.getDifficulty().getId() * 4);
        if (serverLevel.addFreshEntity(bolt)) {
            bolt.applyOnProjectileSpawned(serverLevel, kind.recover());
            playSound(SoundEvents.ARROW_SHOOT, 1.0F, 1.0F / (random.nextFloat() * 0.4F + 0.8F));
        }
    }

    private BoltProjectile.Kind boltKind(LivingEntity target) {
        if (target instanceof Wolfman || target instanceof WerewolfVillager
                || target instanceof Player player && WerewolfPlayer.isBeast(player)) return BoltProjectile.Kind.SILVER;
        if (BoltProjectile.isHolyTarget(target)) return BoltProjectile.Kind.HOLY;
        return random.nextInt(4) == 0 ? BoltProjectile.Kind.POWERED_NULLIFYING : BoltProjectile.Kind.WOODEN;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.VILLAGER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.VILLAGER_DEATH;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
        super.dropCustomDeathLoot(level, source, killedByPlayer);
        int stakes = random.nextInt(3);
        for (int i = 0; i < stakes; i++) {
            spawnAtLocation(level, new ItemStack(WitcheryItems.ALL.get("ingredient_boltstake").get()));
        }
        if (random.nextInt(40) == 0) {
            spawnAtLocation(level, new ItemStack(WitcheryItems.ALL.get("ingredient_boltantimagic").get(), 2));
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("HunterType", getHunterType());
        output.putString("HunterTarget", targetPlayer == null ? "" : targetPlayer.toString());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setHunterType(input.getIntOr("HunterType", 0));
        String stored = input.getStringOr("HunterTarget", "");
        targetPlayer = stored.isEmpty() ? null : UUID.fromString(stored);
        setCombatTask();
    }
}
