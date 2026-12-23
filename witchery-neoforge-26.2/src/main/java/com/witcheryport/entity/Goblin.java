package com.witcheryport.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.witcheryport.Witchery;
import com.witcheryport.Config;
import com.witcheryport.registry.WitcheryEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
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
import net.minecraft.world.entity.monster.Enemy;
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
 * three goblins stand together. Leashed goblins carry items and mine with pickaxes. Goblins worship bound statues.
 */
public class Goblin extends AbstractVillager {
    private final GoblinVillage.Tracker villageTracker = new GoblinVillage.Tracker();
    private GoblinMateGoal mateGoal;
    private GoblinWorshipGoal worshipGoal;
    private @Nullable UUID pendingTradePlayer;
    private @Nullable BlockPos pendingTradeCenter;
    private int tradeDelay;
    private static final EntityDataAccessor<Boolean> WORSHIPPING = SynchedEntityData.defineId(Goblin.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> IN_VILLAGE = SynchedEntityData.defineId(Goblin.class, EntityDataSerializers.BOOLEAN);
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
        getNavigation().setRequiredPathLength(32);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return AbstractVillager.createMobAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.MOVEMENT_SPEED, 0.4).add(Attributes.ATTACK_DAMAGE, 2.0)
                .add(Attributes.FOLLOW_RANGE, 16.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder entityData) {
        super.defineSynchedData(entityData);
        entityData.define(PROFESSION, 0);
        entityData.define(IN_VILLAGE, false);
        entityData.define(WORSHIPPING, false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        worshipGoal = new GoblinWorshipGoal(this);
        goalSelector.addGoal(1, worshipGoal);
        goalSelector.addGoal(2, new GoblinCarryGoal(this));
        goalSelector.addGoal(2, new GoblinDigGoal(this));
        goalSelector.addGoal(3, new AvoidEntityGoal<>(this, Player.class, 8.0F, 0.6, 0.6, player -> !isTrading() && !isLeashed()));
        goalSelector.addGoal(3, new AvoidEntityGoal<>(this, VillageGuard.class, 12.0F, 0.8, 0.8, guard -> !crowded()));
        goalSelector.addGoal(4, new MeleeAttackGoal(this, 1.0, true));
        goalSelector.addGoal(4, new TradeWithPlayerGoal(this));
        goalSelector.addGoal(4, new LookAtTradingPlayerGoal(this));
        goalSelector.addGoal(5, new GoblinShelterGoal(this));
        goalSelector.addGoal(6, new OpenDoorGoal(this, true));
        goalSelector.addGoal(7, new MoveTowardsRestrictionGoal(this,0.6));
        mateGoal = new GoblinMateGoal(this);
        goalSelector.addGoal(8, mateGoal);
        goalSelector.addGoal(9, new WaterAvoidingRandomStrollGoal(this, 0.6));
        goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 3.0F, 1.0F));
        goalSelector.addGoal(9, new LookAtPlayerGoal(this, Goblin.class, 5.0F, 0.02F));
        goalSelector.addGoal(10, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this).setAlertOthers());
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Villager.class, 0, true, true, (target, level) -> crowded()) {
            @Override public boolean canContinueToUse() { return crowded() && super.canContinueToUse(); }
        });
    }

    /** Three goblins within 8 blocks (counting this one) are brave enough to attack villagers. */
    boolean crowded() {
        return level().getEntitiesOfClass(Goblin.class, getBoundingBox().inflate(8.0), Goblin::isAlive).size() >= 3;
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
    public boolean canBeLeashed() {
        return true;
    }

    private boolean working;

    boolean isWorking() { return working; }
    GoblinMateGoal mateGoal() { return mateGoal; }
    GoblinWorshipGoal worshipGoal() { return worshipGoal; }
    public boolean isWorshipping() { return entityData.get(WORSHIPPING); }
    void setWorshipping(boolean value) { entityData.set(WORSHIPPING, value); }
    public void beginWorship(BlockPos pos) { worshipGoal.invite(pos); }
    @Nullable GoblinVillage village() { return villageTracker.get(this); }

    void setWorking(boolean working) {
        this.working = working;
    }

    @Override
    protected boolean shouldStayCloseToLeashHolder() {
        return !working && !isWorshipping();
    }

    void holdCargo(ItemStack stack) {
        setItemSlot(EquipmentSlot.MAINHAND, stack);
        if (!stack.isEmpty()) {
            setGuaranteedDrop(EquipmentSlot.MAINHAND);
            setPersistenceRequired();
        }
    }

    private boolean canExchangeCargo(Player player, InteractionHand hand) {
        var held = player.getItemInHand(hand);
        return isAlive() && !isBaby() && !isTrading() && isLeashed() && !player.isShiftKeyDown()
                && !held.is(Items.LEAD) && !held.is(Items.NAME_TAG) && !held.is(Items.SHEARS) && !(held.getItem() instanceof SpawnEggItem)
                && (!getMainHandItem().isEmpty() || held.is(ItemTags.PICKAXES));
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
        // Vanilla clicking a mob attached to the player releases its lead. Exchange cargo first;
        // sneaking, shears, and an empty-handed idle goblin retain the normal lead interactions.
        if (canExchangeCargo(player, hand)) return mobInteract(player, hand);
        return super.interact(player, hand, location);
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (canExchangeCargo(player, hand)) {
            if (level() instanceof ServerLevel serverLevel) {
                if (getMainHandItem().isEmpty()) {
                    holdCargo(player.getItemInHand(hand).split(1));
                } else {
                    ItemStack remainder = getMainHandItem().copy();
                    returnToInventory(player, remainder);
                    if (!remainder.isEmpty() && spawnAtLocation(serverLevel, remainder, 1.0F) != null) remainder = ItemStack.EMPTY;
                    holdCargo(remainder);
                }
            }
            return InteractionResult.SUCCESS;
        }
        if (isLeashed()) return InteractionResult.PASS;
        if (isAlive() && !isTrading() && !isBaby() && !working && !isWorshipping() && !player.isShiftKeyDown() && !(player.getItemInHand(hand).getItem() instanceof SpawnEggItem)
                && (level().isClientSide() ? entityData.get(IN_VILLAGE) : visitVillage() != null)) {
            if (!level().isClientSide() && !getOffers().isEmpty()) {
                setTradingPlayer(player);
                openTradingScreen(player, getDisplayName(), 1);
            }
            return InteractionResult.SUCCESS;
        }
        return super.mobInteract(player, hand);
    }

    private static void returnToInventory(Player player, ItemStack remainder) {
        var inventory = player.getInventory();
        while (!remainder.isEmpty()) {
            int slot = inventory.getSlotWithRemainingSpace(remainder);
            if (slot < 0) slot = inventory.getFreeSlot();
            if (slot < 0) break;
            ItemStack existing = inventory.getItem(slot);
            int count = Math.min(remainder.getCount(), inventory.getMaxStackSize(remainder) - existing.getCount());
            if (count <= 0) break;
            ItemStack combined = remainder.copyWithCount(existing.getCount() + count);
            combined.setPopTime(5);
            inventory.setItem(slot, combined);
            remainder.shrink(count);
        }
        inventory.setChanged();
    }

    @Override
    public void aiStep() {
        updateSwingTime();
        super.aiStep();
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) {
            setClimbing(horizontalCollision);
            if (isNoAi() && isWorshipping()) worshipGoal.stop();
            visitVillage();
            if (isLeashed() && !isPersistenceRequired()) setPersistenceRequired();
            if (!isTrading() && tradeDelay > 0 && --tradeDelay == 0) {
                if (pendingTradePlayer != null && pendingTradeCenter != null)
                    GoblinVillageData.get((ServerLevel)level()).adjust(pendingTradeCenter,pendingTradePlayer,1);
                pendingTradePlayer=null; pendingTradeCenter=null;
            }
        }
    }

    private @Nullable GoblinVillage visitVillage() {
        var village=village();
        entityData.set(IN_VILLAGE,village!=null);
        if(village!=null) {
            if(!isPersistenceRequired()) setPersistenceRequired();
            if(!isLeashed() && (!hasHome() || !getHomePosition().equals(village.center()))) setHomeTo(village.center(),village.homeRadius());
        } else if(!isLeashed() && hasHome()) clearHome();
        return village;
    }

    @Override public boolean removeWhenFarAway(double distanceSquared) {
        return !Config.HOBGOBLIN_DESPAWN_BLOCK.get() && !isPersistenceRequired() && !isLeashed() && !isWorshipping() && village()==null;
    }

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount) {
        var village=village();
        boolean child=isBaby();
        boolean hurt=super.hurtServer(level,source,amount);
        if(hurt && village!=null && source.getEntity() instanceof LivingEntity attacker) {
            var data=GoblinVillageData.get(level);
            data.attacked(village.center(),attacker.getUUID(),level.getGameTime());
            if(child && attacker instanceof Player) data.adjust(village.center(),attacker.getUUID(),-3);
        }
        return hurt;
    }

    @Override public void die(DamageSource source) {
        var village=village();
        if(village!=null && level() instanceof ServerLevel level
                && (source.getEntity() instanceof Enemy || (source.getEntity()==null && level.getNearestPlayer(this,16)!=null))) {
            GoblinVillageData.get(level).blockBreeding(village.center(),level.getGameTime());
        }
        super.die(source);
    }

    @Override public void notifyTrade(MerchantOffer offer) {
        super.notifyTrade(offer);
        var village=village();
        if(village!=null && getTradingPlayer()!=null && !getOffers().isEmpty() && offer==getOffers().getLast()) {
            pendingTradePlayer=getTradingPlayer().getUUID();
            pendingTradeCenter=village.center();
            tradeDelay=40;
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
        Goblin child=WitcheryEntities.GOBLIN.get().create(level,EntitySpawnReason.BREEDING);
        if(child!=null) child.setProfession(random.nextInt(5));
        return child;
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
        if(pendingTradePlayer!=null && pendingTradeCenter!=null && tradeDelay>0) {
            output.store("PendingTradePlayer",UUIDUtil.CODEC,pendingTradePlayer);
            output.store("PendingTradeCenter",BlockPos.CODEC,pendingTradeCenter);
            output.putInt("TradeDelay",tradeDelay);
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setProfession(input.getIntOr("Profession", 0));
        if(input.getBooleanOr("PreventDespawn",false)) setPersistenceRequired();
        pendingTradePlayer=input.read("PendingTradePlayer",UUIDUtil.CODEC).orElse(null);
        pendingTradeCenter=input.read("PendingTradeCenter",BlockPos.CODEC).orElse(null);
        tradeDelay=input.getIntOr("TradeDelay",0);
    }
}
