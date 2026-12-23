package com.witcheryport.block.entity;

import com.witcheryport.registry.WitcheryBlockEntities;
import com.witcheryport.entity.Goblin;
import com.witcheryport.entity.GoblinBoss;
import com.witcheryport.Config;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import com.witcheryport.infusion.Infusions;
import com.witcheryport.registry.WitcheryEffects;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryComponents.BoundEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

public final class WorshipStatueBlockEntity extends BlockEntity {
    private @Nullable BoundEntity owner;
    private int ticks;

    public WorshipStatueBlockEntity(BlockPos pos, BlockState state) {
        super(WitcheryBlockEntities.WORSHIP_STATUE.get(), pos, state);
    }

    public @Nullable BoundEntity owner() {
        return owner;
    }

    public static void serverTick(Level world, BlockPos pos, BlockState state, WorshipStatueBlockEntity tile) {
        if (!(world instanceof ServerLevel level) || tile.owner == null || ++tile.ticks < 100) return;
        tile.ticks = 0;
        int count = tile.updateWorshippersAndGetLevel(level);
        if (count < 5) return;
        for (ServerLevel dimension : level.getServer().getAllLevels()) {
            if (!(dimension.getPlayerByUUID(tile.owner.id()) instanceof ServerPlayer player)) continue;
            if (dimension == level && player.distanceToSqr(Vec3.atCenterOf(pos)) <= 64 * 64) {
                Infusions.recharge(player, 30);
            }
            if (count >= 10) {
                player.addEffect(new MobEffectInstance(WitcheryEffects.ALL.get("worship"), 1200, count >= 15 ? 1 : 0, true, true));
            }
            if (count >= 15 && Config.HOBGOBLIN_GOD_SPAWN_CHANCE.get() > 0) {
                tile.tryAutomaticSummon(level, player, count, level.getRandom().nextDouble());
            }
            break;
        }
    }

    public boolean tryManualSummon(ServerLevel level, Player player, ItemStack stack) {
        boolean success = owner != null && owner.id().equals(player.getUUID()) && stack.is(Items.NETHER_STAR)
                && updateWorshippersAndGetLevel(level) >= 5 && GoblinBoss.summonPair(level, worldPosition, player, 16, 8);
        if (success && !player.isCreative()) {
            stack.shrink(1);
            for (Goblin goblin : nearbyGoblins(level).stream().limit(5).toList()) {
                goblin.hurtServer(level, goblin.damageSources().genericKill(), goblin.getMaxHealth());
            }
        }
        ritualFeedback(level, success);
        return success;
    }

    public boolean tryAutomaticSummon(ServerLevel level, ServerPlayer player, int worshippers, double roll) {
        return owner != null && owner.id().equals(player.getUUID()) && !player.isRemoved() && worshippers >= 15
                && roll < Config.HOBGOBLIN_GOD_SPAWN_CHANCE.get() / 10000.0
                && GoblinBoss.summonPair(level, worldPosition, player, 64, 16);
    }

    public void ritualFeedback(ServerLevel level, boolean success) {
        Vec3 center = Vec3.atCenterOf(worldPosition);
        level.sendParticles(success ? ParticleTypes.FLAME : ParticleTypes.SMOKE, center.x, center.y, center.z, 16, 0.5, 0.5, 0.5, 0.05);
        level.playSound(null, worldPosition, success ? SoundEvents.ENDER_DRAGON_GROWL : SoundEvents.NOTE_BLOCK_SNARE.value(), SoundSource.BLOCKS, 1, 1);
    }

    private List<Goblin> nearbyGoblins(ServerLevel level) {
        Vec3 center = Vec3.atCenterOf(worldPosition);
        return level.getEntitiesOfClass(Goblin.class, new AABB(center, center).inflate(8), Goblin::isAlive);
    }

    public int updateWorshippersAndGetLevel(ServerLevel level) {

        int count = 0;
        for (Goblin goblin : nearbyGoblins(level)) {
            if (goblin.isWorshipping()) count++;
            else goblin.beginWorship(worldPosition);
        }
        return count;
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        owner = components.get(WitcheryComponents.BOUND_ENTITY.get());
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (owner != null) components.set(WitcheryComponents.BOUND_ENTITY.get(), owner);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.storeNullable("owner", BoundEntity.CODEC, owner);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        owner = input.read("owner", BoundEntity.CODEC).orElse(null);
    }

    @Override
    public void removeComponentsFromTag(ValueOutput output) {
        super.removeComponentsFromTag(output);
        output.discard("owner");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
