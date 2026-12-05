package com.witcheryport.entity;

import java.util.EnumSet;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.witcheryport.registry.WitcheryItems;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LeapAtTargetGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.SitWhenOrderedToGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * The spectral familiar a ritual calls: a ghostly pig that belongs to the one who summoned it. Hand it a diamond,
 * emerald, gold or iron ingot, redstone, a dye or coal and it will look about for that treasure (the first search
 * is certain; each later one has a growing chance that it vanishes). When it finds something it sits down and tells
 * its master where. Without anything to look for, a click makes it sit or stand.
 */
public class SpectralFamiliar extends TamableAnimal {
    private static final EntityDataAccessor<Integer> DATA_TO_FIND = SynchedEntityData.defineId(SpectralFamiliar.class, EntityDataSerializers.INT);

    /** What the familiar is given, in the legacy order; the blocks it looks for and how deep (as a world height) it looks. */
    private static final List<Item> ITEMS = List.of(Items.DIAMOND, Items.EMERALD, Items.GOLD_INGOT, Items.IRON_INGOT, Items.REDSTONE, Items.LAPIS_LAZULI, Items.COAL);
    private static final List<List<Block>> TARGETS = List.of(
            List.of(Blocks.DIAMOND_BLOCK, Blocks.EMERALD_BLOCK),
            List.of(Blocks.EMERALD_BLOCK, Blocks.DIAMOND_BLOCK),
            List.of(Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE, Blocks.NETHER_GOLD_ORE),
            List.of(Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE),
            List.of(Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE),
            List.of(Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE),
            List.of(Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE));
    private static final int[] DEPTHS = {14, 14, 30, 64, 16, 30, 64};
    private static final double[] GIVE_UP = {0.0, 0.6, 0.75, 0.85, 0.95};

    private int searches;

    public SpectralFamiliar(EntityType<? extends SpectralFamiliar> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes().add(Attributes.MAX_HEALTH, 40.0).add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.ATTACK_DAMAGE, 0.5);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder entityData) {
        super.defineSynchedData(entityData);
        entityData.define(DATA_TO_FIND, -1);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(2, new SitWhenOrderedToGoal(this));
        goalSelector.addGoal(3, new FollowOwnerGoal(this, 1.0, 10.0F, 5.0F));
        goalSelector.addGoal(4, new FindOreGoal(this, 1.33));
        goalSelector.addGoal(5, new LeapAtTargetGoal(this, 0.3F));
        goalSelector.addGoal(6, new MeleeAttackGoal(this, 1.0, true));
        goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 10.0F));
    }

    /** Index of the treasure being looked for, or -1. */
    public int itemToFind() {
        return entityData.get(DATA_TO_FIND);
    }

    public boolean isSearching() {
        return itemToFind() != -1;
    }

    void clearItemToFind() {
        entityData.set(DATA_TO_FIND, -1);
    }

    private boolean isTreasure(BlockState state) {
        int index = itemToFind();
        return index != -1 && TARGETS.get(index).contains(state.getBlock());
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        return target.hurtServer(level, damageSources().mobAttack(this), 0.5F);
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!isTame() || !isOwnedBy(player)) {
            return InteractionResult.PASS;
        }
        ItemStack stack = player.getItemInHand(hand);
        int index = ITEMS.indexOf(stack.getItem());
        if (index != -1) {
            if (!level().isClientSide() && level() instanceof ServerLevel serverLevel) {
                entityData.set(DATA_TO_FIND, index);
                searches++;
                stack.consume(1, player);
                boolean vanishes = searches > 5 || (searches > 1 && random.nextDouble() < GIVE_UP[Math.min(searches - 1, GIVE_UP.length - 1)]);
                if (vanishes) {
                    serverLevel.sendParticles(ParticleTypes.PORTAL, getX(), getY() + 0.5, getZ(), 30, 0.5, 0.8, 0.5, 0.1);
                    serverLevel.playSound(null, blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.NEUTRAL, 1.0F, 1.0F);
                    discard();
                } else {
                    serverLevel.playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.5F, 1.0F);
                    setOrderedToSit(false);
                    setInSittingPose(false);
                }
            }
        } else if (!level().isClientSide()) {
            setOrderedToSit(!isOrderedToSit());
            setInSittingPose(isOrderedToSit());
            navigation.stop();
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return false;
    }

    @Override
    public boolean canMate(Animal partner) {
        return false;
    }

    @Override
    public @Nullable AgeableMob getBreedOffspring(ServerLevel level, AgeableMob partner) {
        return null;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
        super.dropCustomDeathLoot(level, source, killedByPlayer);
        spawnAtLocation(level, new ItemStack(WitcheryItems.ALL.get("ingredient_spectraldust").get()));
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.PIG_AMBIENT_BABY.value();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.PIG_AMBIENT_BABY.value();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PIG_AMBIENT_BABY.value();
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.PIG_STEP.value(), 0.15F, 1.0F);
    }

    @Override
    protected float getSoundVolume() {
        return 0.4F;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("ItemToFind", itemToFind());
        output.putInt("Searches", searches);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        entityData.set(DATA_TO_FIND, input.getIntOr("ItemToFind", -1));
        searches = input.getIntOr("Searches", 0);
    }

    /** Wanders off to the nearest block it was asked to find, close to its master, then sits there and says where it is. */
    private static class FindOreGoal extends Goal {
        private final SpectralFamiliar familiar;
        private final double speed;
        private int tick;
        private int stuck;
        private int maxTicks;
        private BlockPos found = BlockPos.ZERO;

        FindOreGoal(SpectralFamiliar familiar, double speed) {
            this.familiar = familiar;
            this.speed = speed;
            setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            LivingEntity owner = familiar.getOwner();
            return familiar.isTame() && !familiar.isOrderedToSit() && familiar.isSearching() && owner != null && familiar.distanceToSqr(owner) < 100.0
                    && familiar.getRandom().nextDouble() <= 0.1 && findNearby();
        }

        @Override
        public boolean canContinueToUse() {
            LivingEntity owner = familiar.getOwner();
            return tick <= maxTicks && stuck <= 60 && owner != null && familiar.distanceToSqr(owner) < 100.0 && familiar.isTreasure(familiar.level().getBlockState(found));
        }

        @Override
        public void start() {
            moveToTreasure();
            tick = 0;
            stuck = 0;
            maxTicks = familiar.getRandom().nextInt(familiar.getRandom().nextInt(1200) + 1200) + 1200;
            familiar.setOrderedToSit(false);
            familiar.setInSittingPose(false);
        }

        @Override
        public void tick() {
            tick++;
            double dx = found.getX() + 0.5 - familiar.getX();
            double dz = found.getZ() + 0.5 - familiar.getZ();
            if (dx * dx + dz * dz > 2.0) {
                moveToTreasure();
                stuck++;
                return;
            }
            if (familiar.getOwner() instanceof Player player && familiar.level() instanceof ServerLevel level) {
                level.playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.5F, 1.0F);
                player.sendSystemMessage(Component.translatable("witchery.familiar.foundsomething", coordinate(familiar.getX()), coordinate(familiar.getY()),
                        coordinate(familiar.getZ())).withStyle(ChatFormatting.LIGHT_PURPLE));
            }
            familiar.clearItemToFind();
            familiar.setOrderedToSit(true);
            familiar.setInSittingPose(true);
        }

        private static String coordinate(double value) {
            return Integer.toString(net.minecraft.util.Mth.floor(value));
        }

        private void moveToTreasure() {
            if (!familiar.getNavigation().moveTo(found.getX() + 0.5, found.getY() + 1, found.getZ() + 0.5, speed)) {
                familiar.getNavigation().moveTo(found.getX() + 0.5, familiar.getY() + 1, found.getZ() + 0.5, speed);
            }
        }

        /** The first matching block within four blocks sideways of the familiar, between the world floor and the search depth. */
        private boolean findNearby() {
            int index = familiar.itemToFind();
            Level level = familiar.level();
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            int top = Math.min(DEPTHS[index], level.getMaxY());
            for (int y = level.getMinY(); y < top; y++) {
                for (int x = familiar.blockPosition().getX() - 4; x < familiar.blockPosition().getX() + 4; x++) {
                    for (int z = familiar.blockPosition().getZ() - 4; z < familiar.blockPosition().getZ() + 4; z++) {
                        if (familiar.isTreasure(level.getBlockState(cursor.set(x, y, z)))) {
                            found = cursor.immutable();
                            return true;
                        }
                    }
                }
            }
            return false;
        }
    }
}
