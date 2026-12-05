package com.witcheryport.item;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.witcheryport.entity.SummonedUndead;
import com.witcheryport.infusion.InfernalPowers;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SpellParticleOption;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A charged stone releases the group captured by the binding rite. */
public final class SpectralStoneItem extends Item {
    public static final int MAX_SPIRITS = 3;
    private static final int READY_TICKS = 40;
    private final @Nullable Supplier<? extends EntityType<? extends SummonedUndead>> spirit;

    public SpectralStoneItem(Properties properties,
            @Nullable Supplier<? extends EntityType<? extends SummonedUndead>> spirit) {
        super(properties.stacksTo(16).rarity(Rarity.RARE));
        this.spirit = spirit;
    }

    public static ItemStack filled(EntityType<?> type, int quantity) {
        var holder = WitcheryItems.ALL.get("spectralstone_" + EntityType.getKey(type).getPath());
        if (holder == null || quantity < 1 || quantity > MAX_SPIRITS) return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(holder.get());
        stack.set(WitcheryComponents.SPECTRAL_CHARGES.get(), quantity);
        return stack;
    }

    private static int charges(ItemStack stack) {
        // Earlier versions represented each captured spirit as one filled item.
        return stack.getOrDefault(WitcheryComponents.SPECTRAL_CHARGES.get(), 1);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (spirit == null) return InteractionResult.PASS;
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 400;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.BOW;
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        if (level instanceof ServerLevel && getUseDuration(stack, user) - remaining == READY_TICKS) {
            level.playSound(null, user.blockPosition(), SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS);
        }
    }

    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity user, int remaining) {
        if (!(level instanceof ServerLevel server) || !(user instanceof Player player) || spirit == null) return false;
        if (getUseDuration(stack, user) - remaining < READY_TICKS || server.getDifficulty() == Difficulty.PEACEFUL
                || !releaseSpirits(server, player, stack, spirit.get())) {
            server.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_SNARE.value(), SoundSource.PLAYERS);
            return false;
        }
        if (!player.hasInfiniteMaterials()) {
            ItemStack empty = stack.transmuteCopy(WitcheryItems.ALL.get("spectralstone").get(), 1);
            empty.remove(WitcheryComponents.SPECTRAL_CHARGES.get());
            player.setItemInHand(player.getUsedItemHand(), ItemUtils.createFilledResult(stack, player, empty));
        }
        return true;
    }

    private boolean releaseSpirits(ServerLevel level, Player player, ItemStack stack, EntityType<? extends SummonedUndead> type) {
        Vec3 eye = player.getEyePosition();
        BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(player.getLookAngle().scale(16.0)),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.BLOCK) return false;
        BlockPos pos = hit.getBlockPos().relative(hit.getDirection());
        if (level.isOutsideBuildHeight(pos) || !level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)
                || !level.mayInteract(player, pos) || !player.mayUseItemAt(pos, hit.getDirection(), stack)) return false;

        int quantity = charges(stack);
        List<SummonedUndead> group = new ArrayList<>(quantity);
        Vec3 center = Vec3.atBottomCenterOf(pos);
        for (int i = 0; i < quantity; i++) {
            SummonedUndead ghost = type.create(level, EntitySpawnReason.TRIGGERED);
            if (ghost == null) return false;
            double offset = (i - (quantity - 1) / 2.0) * 0.16;
            ghost.snapTo(center.x + offset, center.y, center.z, player.getYRot(), 0);
            if (!level.noCollision(ghost)) return false;
            ghost.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.TRIGGERED, null);
            ghost.setSummoner(player.getUUID());
            ghost.setData(InfernalPowers.MASTER.get(), Optional.of(player.getUUID()));
            group.add(ghost);
        }
        for (SummonedUndead ghost : group) {
            if (!level.addFreshEntity(ghost)) {
                group.forEach(Entity::discard);
                return false;
            }
        }
        level.sendParticles(SpellParticleOption.create(ParticleTypes.INSTANT_EFFECT, 0xFFFFFF, 1.0F),
                center.x, center.y + 0.7, center.z, 16, 0.35, 0.55, 0.35, 0.04);
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
            Consumer<Component> lines, TooltipFlag flag) {
        if (spirit != null) {
            lines.accept(Component.translatable("item.witchery.spectralstone.charges", charges(stack)));
        }
    }
}
