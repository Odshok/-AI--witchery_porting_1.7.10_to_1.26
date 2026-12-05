package com.witcheryport.item;

import java.util.function.Consumer;

import com.witcheryport.entity.HornedHuntsman;
import com.witcheryport.registry.WitcheryEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Holds for two seconds to call the Horned Huntsman, as in the legacy hunt horn. */
public final class HornOfTheHuntItem extends Item {
    private static final int MIN_DISTANCE = 2;
    private static final int MAX_DISTANCE = 8;
    private static final int MAX_HEIGHT_OFFSET = 8;
    private static final SoundEvent HORN_SOUND = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("witchery", "random.horn"));

    public HornOfTheHuntItem(Properties properties) {
        super(properties.durability(1));
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.BOW;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 40;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        if (!(level instanceof ServerLevel server) || !(user instanceof ServerPlayer player) || remaining != 1) {
            return;
        }
        server.playSound(null, player.getX(), player.getY(), player.getZ(), HORN_SOUND, SoundSource.PLAYERS, 1.0F, 1.0F);
        if (summon(server, player)) {
            stack.hurtAndBreak(2, player, player.getUsedItemHand());
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
        lines.accept(Component.translatable("item.witchery.hornofthehunt.tip"));
    }

    private static boolean summon(ServerLevel server, ServerPlayer player) {
        if (server.getDifficulty() == Difficulty.PEACEFUL) {
            return false;
        }
        HornedHuntsman huntsman = WitcheryEntities.HORNEDHUNTSMAN.get().create(server, EntitySpawnReason.TRIGGERED);
        if (huntsman == null) {
            return false;
        }
        BlockPos pos = findSpawnPosition(server, player, huntsman);
        if (pos == null) {
            huntsman.discard();
            return false;
        }
        huntsman.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, player.getYRot(), 0);
        huntsman.causeExplosiveEntrance();
        huntsman.startInvulnerability();
        huntsman.huntCaller(player);
        if (!server.addFreshEntity(huntsman)) {
            huntsman.discard();
            return false;
        }
        server.sendParticles(ParticleTypes.EXPLOSION, huntsman.getX(), huntsman.getY() + 1.0,
                huntsman.getZ(), 16, 0.5, 0.8, 0.5, 0.0);
        server.playSound(null, huntsman.blockPosition(), net.minecraft.sounds.SoundEvents.WITHER_SPAWN,
                SoundSource.HOSTILE, 1.0F, 1.0F);
        return true;
    }

    /** Try the entire ring, including nearby ledges, without loading chunks for the summon. */
    private static @Nullable BlockPos findSpawnPosition(ServerLevel level, ServerPlayer player, HornedHuntsman huntsman) {
        Direction start = Direction.from2DDataValue(player.getRandom().nextInt(4));
        for (BlockPos column : BlockPos.spiralAround(player.blockPosition(), MAX_DISTANCE, start, start.getClockWise())) {
            double dx = column.getX() + 0.5 - player.getX();
            double dz = column.getZ() + 0.5 - player.getZ();
            double distanceSqr = dx * dx + dz * dz;
            if (distanceSqr < MIN_DISTANCE * MIN_DISTANCE || distanceSqr > MAX_DISTANCE * MAX_DISTANCE
                    || !level.hasChunksAt(column.offset(-1, 0, -1), column.offset(1, 0, 1))) {
                continue;
            }

            for (int dy = 0; dy <= MAX_HEIGHT_OFFSET; dy++) {
                BlockPos above = column.above(dy);
                if (canSpawnAt(level, huntsman, above)) {
                    return above.immutable();
                }
                if (dy > 0) {
                    BlockPos below = column.below(dy);
                    if (canSpawnAt(level, huntsman, below)) {
                        return below;
                    }
                }
            }
        }
        return null;
    }

    private static boolean canSpawnAt(ServerLevel level, HornedHuntsman huntsman, BlockPos pos) {
        BlockPos support = pos.below();
        if (level.isOutsideBuildHeight(support) || level.isOutsideBuildHeight(pos.above(3))
                || !level.getBlockState(support).isFaceSturdy(level, support, Direction.UP)) {
            return false;
        }
        AABB bounds = huntsman.getDimensions(huntsman.getPose()).makeBoundingBox(Vec3.atBottomCenterOf(pos));
        return level.noCollision(huntsman, bounds, true)
                && level.getEntitiesOfClass(LivingEntity.class, bounds, entity -> entity.isAlive() && !entity.isSpectator()).isEmpty();
    }
}
