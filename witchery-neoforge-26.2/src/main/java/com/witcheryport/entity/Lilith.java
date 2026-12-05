package com.witcheryport.entity;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.witcheryport.Witchery;
import com.witcheryport.infusion.BossSpells;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Lilith: the first vampire, a huge winged demoness. 200 health, armour 8, at most 12 damage a hit, and she heals five a second
 * unless chilled or weakened. Under her gaze every player within 32 blocks stops burning, and half of them have a rain of fire
 * called down about them. She cannot be killed: when she would die she heals fully, turns friendly, appears beside the
 * player who beat her and speaks; afterwards she only talks. TODO: her quest for vampire players (the goblet of blood and
 * the vampire levels, not ported).
 */
public class Lilith extends HellBoss {
    private static final SoundEvent TALK = sound("mob.lilith.say");
    private static final SoundEvent SAY = sound("mob.lilith.say");
    private static final SoundEvent HIT = sound("mob.lilith.hit");
    private static final SoundEvent DEATH = sound("mob.lilith.death");

    private boolean friendly;
    private int weaknessTimer;

    public Lilith(EntityType<? extends Monster> type, Level level) {
        super(type, level, BossEvent.BossBarColor.RED);
        this.xpReward = 60;
    }

    private static SoundEvent sound(String name) {
        return SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Witchery.MODID, name));
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 200.0).add(Attributes.MOVEMENT_SPEED, 0.35).add(Attributes.FOLLOW_RANGE, 50.0)
                .add(Attributes.ATTACK_DAMAGE, 7.0).add(Attributes.ARMOR, 8.0).add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    public boolean isFriendly() {
        return friendly;
    }

    @Override
    public void performRangedAttack(LivingEntity target, float power) {
        if (!friendly) super.performRangedAttack(target, power);
    }

    @Override
    protected void castRangedSpell(ServerLevel level, LivingEntity target, float power) {
        BossSpells.lilith(level, this, target, power);
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        super.setTarget(friendly ? null : target);
    }

    @Override
    protected void bossTick(ServerLevel level) {
        if (friendly) {
            return;
        }
        if (tickCount % 20 == 0) {
            if (weaknessTimer > 0) {
                weaknessTimer--;
            }
            if (!hasEffect(effect("chilled")) && !hasEffect(MobEffects.WEAKNESS) && weaknessTimer == 0) {
                heal(5.0F);
            } else if (weaknessTimer == 0) {
                heal(1.0F);
            }
        }
        if (tickCount % 20 == 0 && random.nextInt(5) == 0 && getTarget() != null) {
            List<Player> players = level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(32.0, 16.0, 32.0));
            for (Player player : players) {
                player.clearFire();
                if (random.nextInt(2) != 0) {
                    continue;
                }
                level.playSound(null, player.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 1.0F, 1.0F);
                int count = 3 + random.nextInt(4);
                for (int i = 0; i < count; i++) {
                    SmallFireball fireball = new SmallFireball(level, this, new Vec3(0.0, -1.0, 0.0));
                    fireball.setPos(player.getX() + random.nextDouble() * 4.0 - 2.0, player.getY() + 12.0 + random.nextDouble() * 4.0, player.getZ() + random.nextDouble() * 4.0 - 2.0);
                    level.addFreshEntity(fireball);
                }
            }
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurtServer(level, source, amount);
        }
        if (friendly) {
            return false;
        }
        if (source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball && source.getEntity() instanceof Player) {
            weaknessTimer = 10;
        }
        float capped = Math.min(amount, 12.0F);
        if (invulnerableTicks <= 0 && getHealth() - capped <= 0.0F) {
            becomeFriendly(level, source);
            return true;
        }
        return super.hurtServer(level, source, capped);
    }

    private void becomeFriendly(ServerLevel level, DamageSource source) {
        level.sendParticles(ParticleTypes.PORTAL, getX(), getY() + 1.0, getZ(), 60, 0.4, 1.0, 0.4, 0.3);
        setHealth(getMaxHealth());
        friendly = true;
        setTarget(null);
        hideBossBar();
        removeAllEffects();
        Player player = source.getEntity() instanceof Player p && p.level() == level && p.distanceToSqr(this) <= 4096.0 ? p : level.getNearestPlayer(this, 32.0);
        if (player != null) {
            teleportTo(player.getX() - 1.0 + random.nextDouble() * 2.0, player.getY() + 0.05, player.getZ() - 1.0 + random.nextDouble() * 2.0);
            player.sendSystemMessage(Component.translatable("witchery.lilith.questcomplete").withStyle(net.minecraft.ChatFormatting.DARK_PURPLE));
            level.playSound(null, blockPosition(), TALK, SoundSource.HOSTILE, 1.0F, 1.0F);
        } else {
            discard();
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (friendly) {
            if (!level().isClientSide()) {
                level().playSound(null, blockPosition(), TALK, SoundSource.HOSTILE, 1.0F, 1.0F);
                if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                    if (com.witcheryport.vampire.LilithOffers.offer(serverPlayer)) {
                        discard();
                    }
                } else {
                    player.sendSystemMessage(Component.translatable("witchery.lilith.questcomplete2").withStyle(net.minecraft.ChatFormatting.DARK_PURPLE));
                }
            }
            return InteractionResult.SUCCESS;
        }
        return super.mobInteract(player, hand);
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, net.minecraft.world.entity.Entity target) {
        return !friendly && super.doHurtTarget(level, target);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return friendly ? null : SAY;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return HIT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return friendly ? HIT : DEATH;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Friendly", friendly);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        friendly = input.getBooleanOr("Friendly", false);
        if (friendly) {
            hideBossBar();
        }
    }
}
