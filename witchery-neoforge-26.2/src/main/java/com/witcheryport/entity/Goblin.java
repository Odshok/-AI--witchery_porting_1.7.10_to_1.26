package com.witcheryport.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.LookAtTradingPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TradeWithPlayerGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;

import org.jspecify.annotations.Nullable;

/**
 * A goblin: a small, shy trader in five trades (0 farmer, 1 and 2 kobolddite miners, 3 smith, 4 cook) whose wares are
 * paid in emeralds or kobolddite. It runs from players, but stays to trade when right-clicked, and hunts villagers once
 * three goblins stand together. TODO: the worship / dig / carry block goals around the statue of worship, goblin
 * mating, villages, wearing a pickaxe.
 */
public class Goblin extends AbstractVillager {
    private static final EntityDataAccessor<Integer> PROFESSION = SynchedEntityData.defineId(Goblin.class, EntityDataSerializers.INT);
    private static final SoundEvent IDLE = sound("mob.goblin.idle");
    private static final SoundEvent HAGGLE = sound("mob.goblin.haggle");
    private static final SoundEvent HIT = sound("mob.goblin.hit");
    private static final SoundEvent DEATH = sound("mob.goblin.death");
    private static final SoundEvent YES = sound("mob.goblin.yes");
    private static final SoundEvent NO = sound("mob.goblin.no");

    /** Items traded by weight: negative counts mean "that many items for one nugget", positive "that many nuggets for one item". */
    private record Ware(Item item, int min, int max) {
    }

    private static SoundEvent sound(String name) {
        return SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Witchery.MODID, name));
    }

    public Goblin(EntityType<? extends AbstractVillager> type, Level level) {
        super(type, level);
        getNavigation().setCanOpenDoors(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return AbstractVillager.createMobAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.MOVEMENT_SPEED, 0.4).add(Attributes.ATTACK_DAMAGE, 2.0)
                .add(Attributes.FOLLOW_RANGE, 16.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder entityData) {
        super.defineSynchedData(entityData);
        entityData.define(PROFESSION, 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(3, new AvoidEntityGoal<>(this, Player.class, 8.0F, 0.6, 0.6, player -> !isTrading()));
        goalSelector.addGoal(4, new MeleeAttackGoal(this, 1.0, true));
        goalSelector.addGoal(4, new TradeWithPlayerGoal(this));
        goalSelector.addGoal(4, new LookAtTradingPlayerGoal(this));
        goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.6));
        goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 3.0F, 1.0F));
        goalSelector.addGoal(9, new LookAtPlayerGoal(this, Goblin.class, 5.0F, 0.02F));
        goalSelector.addGoal(10, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Villager.class, 0, true, true, (target, level) -> crowded()));
    }

    /** Three goblins within 8 blocks (counting this one) are brave enough to attack villagers. */
    private boolean crowded() {
        return level().getEntitiesOfClass(Goblin.class, getBoundingBox().inflate(8.0)).size() >= 3;
    }

    public int getProfession() {
        return entityData.get(PROFESSION);
    }

    public void setProfession(int profession) {
        entityData.set(PROFESSION, profession);
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, @Nullable SpawnGroupData data) {
        setProfession(random.nextInt(5));
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    public static boolean checkGoblinSpawnRules(EntityType<Goblin> type, LevelAccessor level, EntitySpawnReason reason, net.minecraft.core.BlockPos pos,
            net.minecraft.util.RandomSource random) {
        return level.getBlockState(pos.below()).is(Blocks.GRASS_BLOCK) && level.getRawBrightness(pos, 0) > 8;
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (isAlive() && !isTrading() && !isBaby() && !player.isShiftKeyDown() && !player.getItemInHand(hand).is(Items.VILLAGER_SPAWN_EGG)) {
            if (!level().isClientSide() && !getOffers().isEmpty()) {
                setTradingPlayer(player);
                openTradingScreen(player, getDisplayName(), 1);
            }
            return InteractionResult.SUCCESS;
        }
        return super.mobInteract(player, hand);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) {
            setClimbing(horizontalCollision);
        }
    }

    private boolean climbing;

    private void setClimbing(boolean value) {
        climbing = value;
    }

    @Override
    public boolean onClimbable() {
        return climbing;
    }

    @Override
    public @Nullable AgeableMob getBreedOffspring(ServerLevel level, AgeableMob partner) {
        return null;
    }

    @Override
    protected void rewardTradeXp(MerchantOffer offer) {
        if (offer.shouldRewardExp() && level() instanceof ServerLevel serverLevel) {
            ExperienceOrb.award(serverLevel, position().add(0.0, 0.5, 0.0), 3 + random.nextInt(4));
        }
    }

    @Override
    protected void updateTrades(ServerLevel level) {
        MerchantOffers list = this.offers;
        switch (getProfession()) {
            case 0 -> {
                swap(list, Items.WHEAT, 18, 22, 0.9F);
                swap(list, Items.WOOL.white(), 14, 22, 0.5F);
                swap(list, Items.ROTTEN_FLESH, 14, 18, 0.5F);
                swap(list, Items.BOOK, 9, 13, 0.4F);
                sell(list, Items.BREAD, -4, -2, 0.9F);
                sell(list, Items.MELON_SLICE, -8, -4, 0.3F);
                sell(list, Items.APPLE, -8, -4, 0.3F);
                sell(list, Items.COOKIE, -10, -7, 0.3F);
                sell(list, Items.FLINT_AND_STEEL, 3, 4, 0.3F);
                sell(list, Items.SHEARS, 3, 4, 0.3F);
                sell(list, Items.ARROW, -12, -8, 0.5F);
                if (random.nextFloat() < 0.5F) {
                    list.add(new MerchantOffer(new ItemCost(Items.GRAVEL, 10), Optional.of(new ItemCost(Items.EMERALD)), new ItemStack(Items.FLINT, 4 + random.nextInt(2)), 8, 2,
                            0.05F));
                }
            }
            case 1, 2 -> {
                list.add(new MerchantOffer(new ItemCost(kobold("ingredient_kobolditedust"), 9), Optional.of(new ItemCost(Items.GOLD_NUGGET, 5)),
                        new ItemStack(kobold("ingredient_kobolditenugget")), 8, 3, 0.05F));
                list.add(new MerchantOffer(new ItemCost(kobold("ingredient_kobolditedust"), 16), Optional.of(new ItemCost(Items.GOLD_INGOT)),
                        new ItemStack(kobold("ingredient_kobolditenugget"), 2), 8, 3, 0.05F));
                list.add(new MerchantOffer(new ItemCost(kobold("ingredient_kobolditenugget"), 9), Optional.of(new ItemCost(Items.EMERALD)),
                        new ItemStack(kobold("ingredient_kobolditeingot")), 4, 6, 0.05F));
            }
            case 3 -> {
                swap(list, Items.COAL, 16, 24, 0.7F);
                swap(list, Items.IRON_INGOT, 8, 10, 0.5F);
                swap(list, Items.GOLD_INGOT, 8, 10, 0.5F);
                swap(list, Items.DIAMOND, 4, 6, 0.5F);
                sell(list, Items.IRON_SWORD, 7, 11, 0.5F);
                sell(list, Items.DIAMOND_SWORD, 12, 14, 0.5F);
                sell(list, Items.IRON_PICKAXE, 6, 8, 0.3F);
                sell(list, Items.DIAMOND_PICKAXE, 10, 12, 0.5F);
                sell(list, Items.IRON_AXE, 7, 9, 0.5F);
                sell(list, Items.IRON_SHOVEL, 4, 6, 0.2F);
                sell(list, Items.IRON_HOE, 4, 6, 0.2F);
                sell(list, Items.LEATHER_HELMET, 4, 6, 0.2F);
                sell(list, Items.LEATHER_CHESTPLATE, 10, 14, 0.2F);
                sell(list, Items.CHAINMAIL_HELMET, 7, 8, 0.2F);
                sell(list, Items.IRON_HELMET, 5, 7, 0.1F);
                sell(list, Items.IRON_CHESTPLATE, 11, 15, 0.1F);
                sell(list, Items.IRON_LEGGINGS, 9, 11, 0.1F);
                sell(list, Items.IRON_BOOTS, 5, 7, 0.1F);
            }
            default -> {
                swap(list, Items.COAL, 16, 24, 0.7F);
                swap(list, Items.PORKCHOP, 14, 18, 0.5F);
                swap(list, Items.BEEF, 14, 18, 0.5F);
                sell(list, Items.GOLDEN_APPLE, 6, 8, 0.1F);
                sell(list, Items.COOKED_PORKCHOP, -7, -5, 0.3F);
                sell(list, Items.COOKED_BEEF, -7, -5, 0.3F);
                sell(list, Items.COOKED_CHICKEN, -8, -6, 0.3F);
                sell(list, Items.COOKED_MUTTON, -8, -6, 0.3F);
            }
        }
        if (list.isEmpty()) {
            list.add(new MerchantOffer(new ItemCost(Items.GOLD_INGOT, 8), new ItemStack(Items.EMERALD), 8, 2, 0.05F));
        }
        if (getProfession() != 1 && getProfession() != 2) {
            List<MerchantOffer> shuffled = new ArrayList<>(list);
            java.util.Collections.shuffle(shuffled, new java.util.Random(random.nextLong()));
            list.clear();
            list.addAll(shuffled.subList(0, Math.min(6, shuffled.size())));
        }
    }

    private static Item kobold(String name) {
        return WitcheryItems.ALL.get(name).get();
    }

    /** The goblin buys a stack of goods for an emerald (a third of the time for a pinch of kobolddite dust instead). */
    private void swap(MerchantOffers list, Item item, int min, int max, float chance) {
        if (random.nextFloat() < chance) {
            int count = min >= max ? min : min + random.nextInt(max - min);
            ItemLike reward = random.nextInt(3) == 0 ? kobold("ingredient_kobolditedust") : Items.EMERALD;
            list.add(new MerchantOffer(new ItemCost(item, count), new ItemStack(reward), 16, 2, 0.05F));
        }
    }

    /** The goblin sells goods, paid in kobolddite nuggets. */
    private void sell(MerchantOffers list, Item item, int min, int max, float chance) {
        if (random.nextFloat() < chance) {
            int amount = min >= max ? min : min + random.nextInt(max - min);
            ItemStack nugget = new ItemStack(kobold("ingredient_kobolditenugget"), amount < 0 ? 1 : amount);
            ItemStack goods = new ItemStack(item, amount < 0 ? -amount : 1);
            list.add(new MerchantOffer(new ItemCost(nugget.getItem(), nugget.getCount()), goods, 12, 1, 0.05F));
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return isTrading() ? HAGGLE : IDLE;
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
    public SoundEvent getNotifyTradeSound() {
        return YES;
    }

    @Override
    protected SoundEvent getTradeUpdatedSound(boolean validTrade) {
        return validTrade ? YES : NO;
    }

    @Override
    public float getVoicePitch() {
        return 1.2F;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Profession", getProfession());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setProfession(input.getIntOr("Profession", 0));
    }
}
