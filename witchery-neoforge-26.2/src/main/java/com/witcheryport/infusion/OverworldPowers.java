package com.witcheryport.infusion;

import java.util.regex.Pattern;

import com.witcheryport.Witchery;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;

/**
 * The powers of the overworld (earth) infusion, used through the Witch's Hand: shove metal-clad creatures, pull metal
 * items, smelt ore, raise a pillar of earth, fling a block from a wall, shake the ground, and land softly on soil.
 */
@EventBusSubscriber(modid = Witchery.MODID)
public final class OverworldPowers {
    private static final Pattern METAL = Pattern.compile("^(iron|golden|gold|chainmail|copper)_.*");
    private static final int ORE_COST = 2;

    private OverworldPowers() {
    }

    public static boolean isMetal(ItemStack stack) {
        return !stack.isEmpty() && METAL.matcher(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath()).matches();
    }

    private static boolean wearsMetal(LivingEntity entity) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (isMetal(entity.getItemBySlot(slot))) {
                return true;
            }
        }
        return false;
    }

    /** Land softly: on soil, 5 charges take the block under you as an item; sneaking, 10 charges blast a crater instead. */
    @SubscribeEvent
    static void onFall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || Infusions.id(player) != Infusions.OVERWORLD || event.getDistance() <= 3.0F) {
            return;
        }
        ServerLevel level = player.level();
        BlockPos below = BlockPos.containing(player.getX(), player.getY() - 0.5, player.getZ());
        BlockState state = level.getBlockState(below);
        if (!(state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.MYCELIUM) || state.is(Blocks.GRAVEL) || state.is(Blocks.SAND) || state.is(Blocks.SNOW_BLOCK)
                || state.is(Blocks.DIRT))) {
            return;
        }
        if (player.isShiftKeyDown()) {
            if (Infusions.acquire(player, Infusions.OVERWORLD, 10, true)) {
                event.setDistance(0);
                level.explode(player, player.getX(), below.getY() + 0.5, player.getZ(), 3.0F, Level.ExplosionInteraction.NONE);
            }
        } else if (Infusions.acquire(player, Infusions.OVERWORLD, 5, true)) {
            event.setDistance(0);
            level.destroyBlock(below, true, player);
        }
    }

    public static void onUseTick(ServerPlayer player, int elapsed) {
        ServerLevel level = player.level();
        int seconds = elapsed / 20;
        if (player.isShiftKeyDown()) {
            if (seconds >= 2 && elapsed % 4 == 0 && Infusions.acquire(player, Infusions.OVERWORLD, 1, true)) {
                for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(6.0))) {
                    if (isMetal(item.getItem())) {
                        Vec3 pull = player.getEyePosition().subtract(item.position()).normalize().scale(0.4);
                        item.setDeltaMovement(pull);
                        item.hurtMarked = true;
                    }
                }
                smeltNearby(player);
            }
        } else if (seconds >= 2 && elapsed % 20 == 0) {
            level.playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.5F, 1.0F);
        }
    }

    public static void onRelease(ServerPlayer player, int elapsed) {
        ServerLevel level = player.level();
        HitResult hit = OtherwherePowers.trace(player, 4.0);
        if (hit instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof Mob mob) {
            if (!player.isShiftKeyDown() && Infusions.acquire(player, Infusions.OVERWORLD, 2, true)) {
                ItemStack held = mob.getMainHandItem();
                if (isMetal(held)) {
                    mob.spawnAtLocation(level, held.copy());
                    mob.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                }
            }
            return;
        }
        if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = blockHit.getBlockPos();
            Direction face = blockHit.getDirection();
            if (player.isShiftKeyDown()) {
                // The original charges for aiming at a block before looking up its ingot.
                if (Infusions.acquire(player, Infusions.OVERWORLD, ORE_COST, true)) {
                    smeltOre(player, pos, 2, 0);
                }
            } else if (face == Direction.UP) {
                if (level.getBlockState(pos.below(9)).isSolidRender() && Infusions.acquire(player, Infusions.OVERWORLD, 2, true)) {
                    raisePillar(level, pos);
                }
            } else if (face != Direction.DOWN) {
                if (throwable(level.getBlockState(pos)) && level.getBlockState(pos.relative(face)).isAir() && Infusions.acquire(player, Infusions.OVERWORLD, 3, true)) {
                    flingBlock(level, player, pos);
                }
            }
            return;
        }
        int seconds = elapsed / 20;
        if (seconds >= 2 && !player.isShiftKeyDown() && Infusions.acquire(player, Infusions.OVERWORLD, 6 * seconds, true)) {
            shockwave(level, player, 2 * seconds + 2);
        } else {
            level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_SNARE.value(), SoundSource.PLAYERS, 0.5F, 1.0F);
        }
    }

    private static void smeltNearby(ServerPlayer player) {
        if (!player.mayBuild()) {
            return;
        }
        BlockPos origin = player.blockPosition();
        BlockPos.MutableBlockPos pos = origin.mutable();
        for (int dx = -6; dx <= 6; dx++) {
            for (int dy = -3; dy <= 3; dy++) {
                for (int dz = -6; dz <= 6; dz++) {
                    pos.setWithOffset(origin, dx, dy, dz);
                    if (!smeltOre(player, pos, 1, ORE_COST)) {
                        return;
                    }
                }
            }
        }
    }

    /** Returns false when a valid ore costs more than the remaining pulse budget. */
    private static boolean smeltOre(ServerPlayer player, BlockPos pos, int outputCount, int additionalCost) {
        ServerLevel level = player.level();
        if (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos)) {
            return true;
        }
        BlockState state = level.getBlockState(pos);
        if (!state.is(Tags.Blocks.ORES) || state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0
                || !player.mayBuild() || !level.mayInteract(player, pos)) {
            return true;
        }
        SingleRecipeInput input = new SingleRecipeInput(new ItemStack(state.getBlock()));
        ItemStack ingot = level.recipeAccess().getRecipeFor(RecipeType.SMELTING, input, level)
                .map(recipe -> recipe.value().assemble(input)).orElse(ItemStack.EMPTY);
        if (!ingot.is(Tags.Items.INGOTS)) {
            return true;
        }
        BlockPos target = pos.immutable();
        if (CommonHooks.fireBlockBreak(level, player.gameMode.getGameModeForPlayer(), player, target, state).isCanceled()
                || level.getBlockState(target) != state) {
            return true;
        }
        if (additionalCost > 0 && !Infusions.acquire(player, Infusions.OVERWORLD, additionalCost, true)) {
            return false;
        }
        if (level.setBlockAndUpdate(target, Blocks.STONE.defaultBlockState())) {
            Vec3 center = Vec3.atCenterOf(target);
            level.addFreshEntity(new ItemEntity(level, center.x, center.y, center.z, ingot.copyWithCount(outputCount)));
        }
        return true;
    }

    /** Lifts the six blocks of the column up by three, with whatever stands on them. */
    private static void raisePillar(ServerLevel level, BlockPos top) {
        for (int h = 0; h < 6; h++) {
            BlockPos from = top.below(h);
            BlockState state = level.getBlockState(from);
            BlockPos to = from.above(3);
            if (state.isAir() || state.getDestroySpeed(level, from) < 0 || level.getBlockEntity(from) != null || !level.getBlockState(to).canBeReplaced() && h == 0) {
                continue;
            }
            level.removeBlock(from, false);
            if (level.getBlockState(to).canBeReplaced()) {
                level.setBlock(to, state, 3);
            }
        }
        for (var entity : level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, new AABB(top).expandTowards(0, 2, 0))) {
            entity.teleportTo(entity.getX(), entity.getY() + 3.0, entity.getZ());
        }
    }

    private static boolean throwable(BlockState state) {
        return state.is(BlockTags.SUBSTRATE_OVERWORLD) || state.is(BlockTags.SAND) || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(Blocks.COBBLESTONE)
                || state.is(Blocks.GRAVEL) || state.is(Blocks.SANDSTONE) || state.is(Blocks.NETHERRACK) || state.is(Blocks.STONE_BRICKS);
    }

    private static void flingBlock(ServerLevel level, ServerPlayer player, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        FallingBlockEntity rock = FallingBlockEntity.fall(level, pos, state);
        rock.setHurtsEntities(4.0F, 40);
        rock.dropItem = false;
        rock.setDeltaMovement(player.getLookAngle().scale(1.6));
        rock.hurtMarked = true;
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 8, 0.3, 0.3, 0.3, 0.02);
    }

    /** Everything around you within the radius is struck for 8 damage and thrown outward. */
    private static void shockwave(ServerLevel level, ServerPlayer player, int radius) {
        level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.0F, 0.8F);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION, player.getX(), player.getY() + 0.2, player.getZ(), radius, radius / 2.0, 0.1, radius / 2.0, 0.0);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(radius, 2, radius))) {
            if (entity != player && entity.distanceTo(player) <= radius) {
                entity.hurtServer(level, level.damageSources().playerAttack(player), 8.0F);
                Vec3 away = entity.position().subtract(player.position()).multiply(1, 0, 1).normalize().scale(1.2).add(0, 0.4, 0);
                entity.setDeltaMovement(away);
                entity.hurtMarked = true;
            }
        }
    }

    /** Left-click a metal-clad creature to shove it (2 charges), or sneaking to hurl it up and away (4). */
    public static void onLeftClick(ServerPlayer player, LivingEntity target) {
        if (!wearsMetal(target)) {
            return;
        }
        boolean hurl = player.isShiftKeyDown();
        if (Infusions.acquire(player, Infusions.OVERWORLD, hurl ? 4 : 2, true)) {
            Vec3 look = player.getLookAngle();
            target.setDeltaMovement(look.x * 2.4, hurl ? 1.5 : 0.3, look.z * 2.4);
            target.hurtMarked = true;
        }
    }
}
