package com.witcheryport.entity;

import java.util.EnumSet;

import org.jspecify.annotations.Nullable;

import com.witcheryport.item.PolynesiaCharmItem;
import com.witcheryport.registry.WitcheryDimensions;
import com.witcheryport.trade.CreatureMerchant;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A greater demon: huge, fire-proof, 100 health, hits for 7 to 21 and throws the target into the air, and spits small
 * fireballs from afar. Hunts players and villagers, but stops to bargain with players who approach it.
 */
public class Demon extends PathfinderMob implements RangedAttackMob {
    private int attackTimer;
    private int bargainFuse;

    public Demon(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 100.0).add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.ATTACK_DAMAGE, 14.0)
                .add(Attributes.FOLLOW_RANGE, 32.0).add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new Goal() {
            {
                setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
            }

            @Override
            public boolean canUse() {
                return CreatureMerchant.isTrading(Demon.this);
            }

            @Override
            public void start() {
                getNavigation().stop();
            }
        });
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.0, true) {
            @Override
            public boolean canUse() {
                return !holdsDevilsTongue(getTarget()) && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return !holdsDevilsTongue(getTarget()) && super.canContinueToUse();
            }
        });
        goalSelector.addGoal(2, new RangedAttackGoal(this, 1.0, 20, 60, 15.0F));
        goalSelector.addGoal(8, new WaterAvoidingRandomStrollGoal(this, 0.6));
        goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 6.0F));
        goalSelector.addGoal(10, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Villager.class, true));
    }

    /** Client animation: ticks left of the swing. */
    public int getAttackTimer() {
        return attackTimer;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level() instanceof ServerLevel level && level.dimension() == WitcheryDimensions.SPIRIT_WORLD
                && com.witcheryport.dimension.Nightmares.sky(level) != com.witcheryport.dimension.Nightmares.DEMONIC) {
            discard();
            return;
        }
        if (attackTimer > 0) {
            attackTimer--;
        }
        if (level() instanceof ServerLevel server && bargainFuse > 0 && --bargainFuse == 0) {
            server.explode(this, getX(), getY(), getZ(), 3.0F, true, Level.ExplosionInteraction.MOB);
        }
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return super.hurtServer(level, source, Math.min(damage, 15.0F));
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        if (CreatureMerchant.isTrading(this) || target instanceof LivingEntity living && holdsDevilsTongue(living)) {
            return false;
        }
        attackTimer = 10;
        level.broadcastEntityEvent(this, (byte) 4);
        boolean hit = target.hurtServer(level, damageSources().mobAttack(this), 7.0F + random.nextInt(15));
        if (hit) {
            target.setDeltaMovement(target.getDeltaMovement().add(0.0, 0.4, 0.0));
        }
        playSound(SoundEvents.IRON_GOLEM_ATTACK, 1.0F, 1.0F);
        return hit;
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == 4) {
            attackTimer = 10;
        } else {
            super.handleEntityEvent(id);
        }
    }

    @Override
    public void performRangedAttack(LivingEntity target, float power) {
        if (CreatureMerchant.isTrading(this) || holdsDevilsTongue(target) && random.nextFloat() >= 0.05F) {
            return;
        }
        Vec3 direction = new Vec3(target.getX() - getX(), target.getY(0.5) - getY(0.7), target.getZ() - getZ());
        SmallFireball fireball = new SmallFireball(level(), this, direction.normalize());
        fireball.setPos(getX(), getY(0.7), getZ());
        level().addFreshEntity(fireball);
        playSound(SoundEvents.BLAZE_SHOOT, 1.0F, 1.0F);
    }

    private static boolean holdsDevilsTongue(@Nullable LivingEntity target) {
        return target != null && PolynesiaCharmItem.isDevilsTongue(target.getMainHandItem());
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level().dimension().equals(WitcheryDimensions.SPIRIT_WORLD) || !isAlive() || isBaby()
                || stack.getItem() instanceof SpawnEggItem || stack.is(Items.NAME_TAG)) {
            return super.mobInteract(player, hand);
        }
        if (player instanceof ServerPlayer serverPlayer) {
            return CreatureMerchant.open(this, serverPlayer) ? InteractionResult.SUCCESS_SERVER : InteractionResult.FAIL;
        }
        return InteractionResult.SUCCESS_SERVER;
    }

    /** Demons react to blaze rods and magma cream with a delayed fiery explosion. */
    public void onBargain(ItemStack payment) {
        if (payment.is(Items.BLAZE_ROD) || payment.is(Items.MAGMA_CREAM)) {
            playSound(SoundEvents.WITHER_SHOOT, 1.0F, 1.0F);
            bargainFuse = 50;
        } else {
            playAmbientSound();
        }
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
        super.dropCustomDeathLoot(level, source, killedByPlayer);
        if (killedByPlayer) {
            spawnAtLocation(level, new net.minecraft.world.item.ItemStack(Items.MAGMA_CREAM, random.nextInt(3)));
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.BLAZE_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.WITHER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.WITHER_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.IRON_GOLEM_STEP, 1.0F, 1.0F);
    }
}
