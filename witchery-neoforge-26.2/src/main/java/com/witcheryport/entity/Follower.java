package com.witcheryport.entity;

import org.jspecify.annotations.Nullable;

import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.registry.WitcheryEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.component.ResolvableProfile;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * A follower: a person who walks beside the one who called them and vanishes when their time is up. Type 0 is Elle (fire
 * immune), types 1 to 4 are the fairest (skins 1 to 4; they sometimes leave a heart of gold). It follows its owner and
 * wanders when idle, and gives no experience. Type 5 is the duplication grenade's short-lived player decoy.
 */
public class Follower extends TamableAnimal {
    private static final EntityDataAccessor<Integer> DATA_TYPE = SynchedEntityData.defineId(Follower.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<ResolvableProfile> DATA_DECOY_PROFILE =
            SynchedEntityData.defineId(Follower.class, EntityDataSerializers.RESOLVABLE_PROFILE);
    private static final int DECOY_LIFETIME = 200;

    private int ticksToLive = -1;

    public Follower(EntityType<? extends TamableAnimal> type, Level level) {
        super(type, level);
        this.xpReward = 0;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return TamableAnimal.createAnimalAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.MOVEMENT_SPEED, 0.3);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder entityData) {
        super.defineSynchedData(entityData);
        entityData.define(DATA_TYPE, 1);
        entityData.define(DATA_DECOY_PROFILE, ResolvableProfile.Static.EMPTY);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(3, new FollowOwnerGoal(this, 1.0, 4.0F, 2.0F));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F));
    }

    public int getFollowerType() {
        return entityData.get(DATA_TYPE);
    }

    public void setFollowerType(int type) {
        entityData.set(DATA_TYPE, type);
    }

    public void setTimeToLive(int ticks) {
        ticksToLive = ticks;
    }

    public boolean isDecoy() {
        return getFollowerType() == 5;
    }

    public ResolvableProfile decoyProfile() {
        return entityData.get(DATA_DECOY_PROFILE);
    }

    void setUpDecoy(ServerLevel level, ResolvableProfile profile, @Nullable Player thrower) {
        setFollowerType(5);
        entityData.set(DATA_DECOY_PROFILE, profile);
        setTimeToLive(DECOY_LIFETIME);
        setCustomName(net.minecraft.network.chat.Component.literal(profile.partialProfile().name()));
        Player original = thrower != null && thrower.getUUID().equals(profile.partialProfile().id())
                ? thrower : level.getPlayerByUUID(profile.partialProfile().id());
        if (original != null) {
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                if (slot.isArmor() || slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND) {
                    setItemSlot(slot, original.getItemBySlot(slot).copy());
                    setDropChance(slot, 0.0F);
                }
            }
        }
    }

    void attractAttention(ServerLevel level) {
        var original = decoyProfile().partialProfile().id();
        AABB area = getBoundingBox().inflate(16.0, 8.0, 16.0);
        for (Mob mob : level.getEntitiesOfClass(Mob.class, area, e -> e instanceof Enemy)) {
            if (mob.getTarget() instanceof Player target && target.getUUID().equals(original)) {
                mob.setTarget(this);
            }
        }
    }

    private @Nullable BlockPos lavaHome;
    private int transformCount;

    /** Elle's errand (type 0): find a pool of lava, walk to it and, standing there, become Lilith. */
    private void elleAi(ServerLevel level) {
        if (lavaHome != null) {
            Vec3 home = Vec3.atBottomCenterOf(lavaHome);
            if (distanceToSqr(home) <= 25.0) {
                transformCount++;
                if (transformCount == 20) {
                    tell(level, "item.witchery.glassgoblet.lilithquestsummon");
                } else if (transformCount >= 40) {
                    transformCount = 0;
                    Lilith lilith = WitcheryEntities.LILITH.get().create(level, EntitySpawnReason.TRIGGERED);
                    if (lilith != null) {
                        lilith.setPersistenceRequired();
                        lilith.snapTo(getX(), getY(), getZ(), getYRot(), getXRot());
                        discard();
                        level.addFreshEntity(lilith);
                        tell(level, "item.witchery.glassgoblet.lilithquestsummon2");
                        level.explode(lilith, lilith.getX(), lilith.getY(), lilith.getZ(), 6.0F, true, net.minecraft.world.level.Level.ExplosionInteraction.MOB);
                    }
                }
            } else {
                getNavigation().moveTo(home.x, home.y, home.z, 1.2);
            }
        } else {
            for (int i = 0; i < 10; i++) {
                BlockPos pos = BlockPos.containing(getX() + random.nextInt(30) - 15, getBoundingBox().minY + random.nextInt(6) - 3, getZ() + random.nextInt(30) - 15);
                if (isLavaPool(level, pos, 6)) {
                    lavaHome = pos;
                    break;
                }
            }
        }
    }

    private void tell(ServerLevel level, String key) {
        if (getOwner() instanceof net.minecraft.server.level.ServerPlayer owner) {
            owner.sendSystemMessage(net.minecraft.network.chat.Component.translatable(key).withStyle(net.minecraft.ChatFormatting.DARK_PURPLE));
        }
    }

    private static boolean isLavaColumn(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.LAVA) && level.getBlockState(pos.above()).isAir() && level.getBlockState(pos.above(2)).isAir();
    }

    /** A flat lake of lava: the spot and its four neighbours are lava with open air above, and lava fills the circle of the radius around it. */
    private static boolean isLavaPool(ServerLevel level, BlockPos pos, int radius) {
        if (!(isLavaColumn(level, pos) && isLavaColumn(level, pos.east()) && isLavaColumn(level, pos.west()) && isLavaColumn(level, pos.north()) && isLavaColumn(level, pos.south()))) {
            return false;
        }
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz <= radius * radius && !level.getBlockState(pos.offset(dx, 0, dz)).is(net.minecraft.world.level.block.Blocks.LAVA)) {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    public boolean fireImmune() {
        return getFollowerType() == 0 || super.fireImmune();
    }

    @Override
    public @Nullable AgeableMob getBreedOffspring(ServerLevel level, AgeableMob partner) {
        return null;
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return false;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (getFollowerType() == 0 && tickCount % 10 == 1) {
            elleAi(level);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel level && isAlive()) {
            if (ticksToLive >= 0 && --ticksToLive <= 0) {
                discard();
            } else if (isDecoy() && tickCount % 40 == 5) {
                attractAttention(level);
            }
        }
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
        if (getFollowerType() >= 1 && getFollowerType() <= 4) {
            spawnAtLocation(level, new ItemStack(WitcheryItems.ALL.get("ingredient_heartofgold").get()));
        }
    }

    @Override
    protected void dropAllDeathLoot(ServerLevel level, DamageSource source) {
        if (!isDecoy()) super.dropAllDeathLoot(level, source);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("FollowerType", getFollowerType());
        output.putInt("TimeToLive", ticksToLive);
        if (isDecoy()) output.store("DecoyProfile", ResolvableProfile.CODEC, decoyProfile());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setFollowerType(input.getIntOr("FollowerType", 1));
        ticksToLive = input.getIntOr("TimeToLive", isDecoy() ? DECOY_LIFETIME : -1);
        if (isDecoy()) {
            entityData.set(DATA_DECOY_PROFILE, input.read("DecoyProfile", ResolvableProfile.CODEC)
                    .orElse(ResolvableProfile.Static.EMPTY));
        }
    }
}
