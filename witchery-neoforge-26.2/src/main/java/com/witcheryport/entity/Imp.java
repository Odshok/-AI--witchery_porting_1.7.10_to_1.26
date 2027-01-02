package com.witcheryport.entity;

import com.witcheryport.registry.WitcherySounds;

import java.util.List;
import java.util.Map;

import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LeapAtTargetGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * An imp: a small, tough, fire-proof demon that trades gifts for soul brews and takes at most 15 damage from a hit.
 */
public class Imp extends PathfinderMob {
    private static final SoundEvent AMBIENT = WitcherySounds.event("mob.imp.laugh");
    private static final SoundEvent HURT = WitcherySounds.event("mob.imp.hit");
    private static final SoundEvent DEATH = WitcherySounds.event("mob.imp.death");

    private static final int GIFT_DELAY = 3 * 60 * 20;
    private static final Map<Item, Integer> GIFTS = Map.ofEntries(
            Map.entry(Items.DIAMOND, 8), Map.entry(Items.DIAMOND_AXE, 24), Map.entry(Items.DIAMOND_HOE, 16),
            Map.entry(Items.DIAMOND_SWORD, 16), Map.entry(Items.DIAMOND_SHOVEL, 8), Map.entry(Items.DIAMOND_PICKAXE, 24),
            Map.entry(Items.EMERALD, 3), Map.entry(Items.GOLD_INGOT, 1), Map.entry(Items.NETHER_STAR, 16),
            Map.entry(Items.BLAZE_ROD, 1), Map.entry(Items.GHAST_TEAR, 4), Map.entry(Items.GOLDEN_AXE, 3),
            Map.entry(Items.GOLDEN_SWORD, 2), Map.entry(Items.GOLDEN_HOE, 2), Map.entry(Items.GOLDEN_SHOVEL, 1),
            Map.entry(Items.GOLDEN_PICKAXE, 3), Map.entry(Items.GOLD_BLOCK, 9), Map.entry(Items.EMERALD_BLOCK, 27),
            Map.entry(Items.DIAMOND_BLOCK, 72), Map.entry(Items.LAPIS_BLOCK, 7), Map.entry(Items.REDSTONE_BLOCK, 5));
    private static final List<String> SECRETS = List.of("brewsoulhunger", "brewsoulfear", "brewsoulanguish", "contracttorment");
    private static final List<String> EXTRA_GIFTS = List.of("batwool", "dogtongue", "toeoffrog", "owletswing", "entbranch", "infernalblood", "creeperheart");
    private static final int[] EXTRA_COUNTS = {5, 5, 2, 2, 1, 2, 2};
    private int affection;
    private int secretsShared;
    private long lastGiftTime;

    public Imp(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 50.0).add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.ATTACK_DAMAGE, 3.0)
                .add(Attributes.FOLLOW_RANGE, 24.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(2, new LeapAtTargetGoal(this, 0.4F));
        goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.0, true));
        goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack offered = player.getItemInHand(hand);
        Integer boost = GIFTS.get(offered.getItem());
        if (boost == null || offered.isDamaged()) {
            return super.mobInteract(player, hand);
        }
        if (level() instanceof ServerLevel level) {
            if (!player.isCreative()) {
                offered.shrink(1);
            }
            affection = Math.min(29, affection + boost);
            long now = level.getServer().overworld().getGameTime();
            if (!player.isCreative() && now <= lastGiftTime + GIFT_DELAY) {
                player.sendSystemMessage(Component.translatable("entity.witchery.imp.gift.toomany", getName()));
            } else if (affection >= 20 && getRandom().nextInt(30 - affection) == 0) {
                giveReward(level);
                lastGiftTime = now;
                affection = 0;
                player.sendSystemMessage(Component.translatable("entity.witchery.imp.gift.reciprocate", getName()));
            } else {
                player.sendSystemMessage(Component.translatable("entity.witchery.imp.gift.like", getName()));
            }
        }
        return InteractionResult.SUCCESS;
    }

    private void giveReward(ServerLevel level) {
        ItemStack gift;
        if (secretsShared < SECRETS.size()) {
            gift = new ItemStack(WitcheryItems.ALL.get("ingredient_" + SECRETS.get(secretsShared++)).get());
        } else {
            int choice = getRandom().nextInt(EXTRA_GIFTS.size());
            gift = new ItemStack(WitcheryItems.ALL.get("ingredient_" + EXTRA_GIFTS.get(choice)).get(), EXTRA_COUNTS[choice]);
        }
        spawnAtLocation(level, gift);
        level.sendParticles(ParticleTypes.WITCH, getX(), getY() + 0.5, getZ(), 16, 0.4, 0.6, 0.4, 0.1);
        level.playSound(null, blockPosition(), SoundEvents.NOTE_BLOCK_HARP.value(), SoundSource.NEUTRAL);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Affection", affection);
        output.putInt("SecretsShared", secretsShared);
        output.putLong("LastGiftTime", lastGiftTime);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        affection = input.getIntOr("Affection", 0);
        secretsShared = input.getIntOr("SecretsShared", 0);
        lastGiftTime = input.getLongOr("LastGiftTime", 0);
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
}
