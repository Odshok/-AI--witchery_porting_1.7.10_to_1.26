package com.witcheryport.infusion;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.witcheryport.entity.Illusions;
import com.witcheryport.entity.Spirit;
import com.witcheryport.entity.WitchCat;
import com.witcheryport.familiar.Familiar;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.ritual.RiteState;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SpellParticleOption;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class FetishEffects {
    private static final SoundEvent SHRIEK = sound("mob.spectre.spectre_hit");
    private static final SoundEvent SENTINEL_SPAWN = sound("mob.spectre.spectre_say");

    public record Alarm(boolean triggered, List<LivingEntity> targets) {
    }

    private FetishEffects() {
    }

    public static Alarm scan(ServerLevel level, BlockPos pos, FetishEffect effect, FetishAlarm settings) {
        FetishAlarm.Mode mode = settings.mode();
        if (mode == FetishAlarm.Mode.OFF || effect.radius == 0) return new Alarm(false, List.of());
        Vec3 center = Vec3.atCenterOf(pos);
        AABB area = new AABB(center, center).inflate(effect.radius);
        boolean playersOnly = mode == FetishAlarm.Mode.PLAYER_WHITELIST || mode == FetishAlarm.Mode.PLAYER_BLACKLIST;
        Class<? extends LivingEntity> candidateType = playersOnly ? ServerPlayer.class : LivingEntity.class;
        List<LivingEntity> targets = new ArrayList<>();
        Set<FetishAlarm.Binding> present = new HashSet<>();
        for (LivingEntity entity : level.getEntitiesOfClass(candidateType, area)) {
            if (!eligible(entity)) continue;
            boolean known = false;
            for (FetishAlarm.Binding binding : settings.bindings()) {
                if (binding.matches(entity)) {
                    present.add(binding);
                    known = true;
                }
            }
            switch (mode) {
                case PLAYER_WHITELIST, MOB_WHITELIST -> {
                    if (!known) targets.add(entity);
                }
                case PLAYER_BLACKLIST -> {
                    if (known) targets.add(entity);
                }
                default -> {
                }
            }
        }
        boolean triggered = switch (mode) {
            case MISSING_ANY -> present.size() < settings.bindings().size();
            case MISSING_ALL -> present.isEmpty();
            default -> !targets.isEmpty();
        };
        return new Alarm(triggered, targets);
    }

    private static boolean eligible(LivingEntity entity) {
        if (!entity.isAlive() || entity.isSpectator()) return false;
        return entity instanceof Player || entity instanceof Mob && !(entity instanceof Spirit)
                && !(entity instanceof Illusions.Illusion) && !(entity instanceof WitchCat cat && cat.isFamiliar())
                && !(entity.hasData(Familiar.FLAG) && Familiar.isFamiliar(entity));
    }

    public static void activate(ServerLevel level, BlockPos pos, BlockState state, FetishEffect effect, List<LivingEntity> targets) {
        switch (effect) {
            case SCREAMER -> {
                level.sendParticles(DustParticleOptions.REDSTONE, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5,
                        16, 0.2, 0.5, 0.2, 0.0);
                if (!state.is(WitcheryBlocks.ALL.get("witchsladder").get())) {
                    level.playSound(null, pos, SHRIEK, SoundSource.BLOCKS, 1, 1);
                }
            }
            case SENTINEL -> {
                int count = targets.size() == 1 ? 2 : 1;
                for (LivingEntity target : targets) {
                    for (int i = 0; i < count; i++) spawnSentinel(level, target);
                }
            }
            case TWISTER -> twist(level, pos, targets);
            case GHOST_WALKER -> {
                for (LivingEntity target : targets) {
                    if (target instanceof ServerPlayer player) RiteState.keepManifestation(player);
                }
            }
            default -> {
            }
        }
    }

    private static void spawnSentinel(ServerLevel level, LivingEntity target) {
        // Legacy spawnCreature with both ranges set to one uses the northwest column.
        BlockPos.MutableBlockPos spawn = target.blockPosition().mutable().move(-1, 0, -1);
        if (!level.hasChunkAt(spawn)) return;
        int top = Math.min(level.getMaxY() - 1, spawn.getY() + 8);
        while (!level.isEmptyBlock(spawn) && spawn.getY() < top) spawn.move(0, 1, 0);
        while (level.isEmptyBlock(spawn) && spawn.getY() > level.getMinY()) spawn.move(0, -1, 0);
        spawn.move(0, 1, 0);
        if (!level.isEmptyBlock(spawn) || !level.isEmptyBlock(spawn.above()) || level.isEmptyBlock(spawn.below())
                || level.isOutsideBuildHeight(spawn.above())) {
            return;
        }
        var spectre = WitcheryEntities.SPECTRE.get().create(level, EntitySpawnReason.MOB_SUMMONED);
        if (spectre == null) return;
        spectre.snapTo(Vec3.atBottomCenterOf(spawn).add(0, 0.05, 0));
        if (!level.noCollision(spectre)) return;
        spectre.guardAgainst(target);
        if (level.addFreshEntity(spectre)) {
            level.sendParticles(SpellParticleOption.create(ParticleTypes.INSTANT_EFFECT, 0xFFFFFF, 1.0F),
                    spectre.getX(), spectre.getY() + 1, spectre.getZ(), 16, 0.4, 0.8, 0.4, 0.05);
            level.playSound(null, spectre.blockPosition(), SENTINEL_SPAWN, SoundSource.HOSTILE, 1, 1);
        }
    }

    private static void twist(ServerLevel level, BlockPos pos, List<LivingEntity> targets) {
        for (LivingEntity target : targets) {
            if (target instanceof ServerPlayer player) {
                if (player.getMainHandItem().isEmpty() && Arrays.stream(EquipmentSlot.values())
                        .filter(EquipmentSlot::isArmor).allMatch(slot -> player.getItemBySlot(slot).isEmpty())) continue;
                Vec3 offset = player.position().subtract(Vec3.atCenterOf(pos));
                float toward = (float) Math.toDegrees(Math.atan2(offset.z, offset.x)) + 90;
                if (Math.abs(Mth.wrapDegrees(player.getYRot() - toward)) < 45) {
                    player.forceSetRotation(Mth.wrapDegrees(toward + 180), false, 0, true);
                }
            } else if (target instanceof Mob mob && mob.getMaxHealth() < 50) {
                LivingEntity next = null;
                if (targets.size() > 1) {
                    next = targets.get(level.getRandom().nextInt(targets.size() - 1));
                    if (next == mob) next = targets.getLast();
                }
                mob.getNavigation().stop();
                mob.setLastHurtByMob(null);
                mob.setTarget(next);
                mob.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, next);
            }
        }
    }

    private static SoundEvent sound(String name) {
        return SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("witchery", name));
    }
}
