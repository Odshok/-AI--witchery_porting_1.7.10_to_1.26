package com.witcheryport.ritual.rite;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The curse of blight: plants wither and the soil turns to sand and dirt in an expanding ring, players in the ring
 * get nauseous, villagers turn into zombies, cows into mooshrooms and other animals die.
 * A player in the ring with anti-voodoo poppets (six protections) stops the whole rite and lightning strikes its caster.
 */
public class BlightRite extends ExpandingEffectRite {
    /** Anti-voodoo protections a victim needs to stop the rite (legacy 6). */
    public static final int VOODOO_STRENGTH = 6;

    public BlightRite(int radius, int height) {
        super(radius, height, true);
    }

    @Override
    protected boolean doRadiusAction(ServerLevel level, BlockPos centre, int radius, @Nullable ServerPlayer player) {
        double radiusSq = (double) radius * radius;
        double minSq = Math.max(0, (radius - 1) * (radius - 1));
        Vec3 middle = Vec3.atCenterOf(centre);
        for (ServerPlayer victim : level.players()) {
            double distanceSq = victim.distanceToSqr(middle);
            if (distanceSq > minSq && distanceSq <= radiusSq) {
                if (com.witcheryport.poppet.Poppets.voodooProtection(player, null, victim, VOODOO_STRENGTH)) {
                    return false;
                }
                if (!victim.hasEffect(MobEffects.NAUSEA)) {
                    victim.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 2400, 1));
                }
            }
        }
        AABB area = new AABB(middle.x - radius, middle.y - 32, middle.z - radius, middle.x + radius, middle.y + 32, middle.z + radius);
        List<Villager> villagers = new ArrayList<>();
        List<Cow> cows = new ArrayList<>();
        List<Animal> doomed = new ArrayList<>();
        for (Animal animal : level.getEntitiesOfClass(Animal.class, area)) {
            double distanceSq = animal.distanceToSqr(middle);
            if (distanceSq > minSq && distanceSq <= radiusSq) {
                if (animal.getType() == EntityTypes.COW) {
                    if (level.getRandom().nextInt(20) == 0) {
                        cows.add((Cow) animal);
                    } else if (level.getRandom().nextInt(3) == 0) {
                        doomed.add(animal);
                    }
                } else if (level.getRandom().nextInt(3) == 0) {
                    doomed.add(animal);
                }
            }
        }
        for (Villager villager : level.getEntitiesOfClass(Villager.class, area)) {
            double distanceSq = villager.distanceToSqr(middle);
            if (distanceSq > minSq && distanceSq <= radiusSq && level.getRandom().nextInt(10) == 0) {
                villagers.add(villager);
            }
        }
        for (Villager villager : villagers) {
            replace(level, villager, EntityTypes.ZOMBIE_VILLAGER);
        }
        for (Cow cow : cows) {
            replace(level, cow, EntityTypes.MOOSHROOM);
        }
        for (Animal animal : doomed) {
            animal.hurtServer(level, level.damageSources().magic(), 20.0F);
        }
        return true;
    }

    private static void replace(ServerLevel level, Mob old, EntityType<? extends Mob> type) {
        Mob replacement = type.create(level, EntitySpawnReason.MOB_SUMMONED);
        if (replacement == null) {
            return;
        }
        replacement.setPos(old.getX(), old.getY(), old.getZ());
        replacement.setYRot(old.getYRot());
        replacement.setXRot(old.getXRot());
        replacement.setBaby(old.isBaby());
        old.discard();
        level.addFreshEntity(replacement);
    }

    @Override
    protected void doBlockAction(ServerLevel level, BlockPos pos, int currentRadius, @Nullable ServerPlayer player) {
        BlockState state = level.getBlockState(pos);
        BlockState below = level.getBlockState(pos.below());
        Block block = state.getBlock();
        if (block == Blocks.SHORT_GRASS) {
            level.removeBlock(pos, false);
            blightGround(level, pos.below(), below);
        } else if (state.is(BlockTags.SMALL_FLOWERS) || block instanceof CropBlock || block instanceof StemBlock || block == Blocks.MELON || block == Blocks.PUMPKIN) {
            level.setBlock(pos, Blocks.DEAD_BUSH.defaultBlockState(), 3);
            blightGround(level, pos.below(), below);
        } else if (block == Blocks.FARMLAND) {
            level.setBlock(pos, Blocks.SAND.defaultBlockState(), 3);
        } else if (state.blocksMotion()) {
            blightGround(level, pos, state);
        } else if (below.blocksMotion()) {
            blightGround(level, pos.below(), below);
        }
    }

    private static void blightGround(ServerLevel level, BlockPos pos, BlockState ground) {
        if (ground.is(Blocks.DIRT) || ground.is(Blocks.GRASS_BLOCK) || ground.is(Blocks.MYCELIUM) || ground.is(Blocks.FARMLAND)) {
            int roll = level.getRandom().nextInt(5);
            if (roll == 0) {
                level.setBlock(pos, Blocks.SAND.defaultBlockState(), 3);
            } else if (roll == 1) {
                level.setBlock(pos, Blocks.DIRT.defaultBlockState(), 3);
            }
        }
    }
}
