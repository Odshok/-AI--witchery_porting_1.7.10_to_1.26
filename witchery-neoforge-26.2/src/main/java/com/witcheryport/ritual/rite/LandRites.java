package com.witcheryport.ritual.rite;

import java.util.List;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.Rite;
import com.witcheryport.ritual.RitualStep;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The rites that reshape the land around the circle: forestation (saplings planted and grown at random spots), the power of
 * nature (bone meal everywhere), the volcano (a mound of stone with a lava core where lava lies below) and hell on earth (the
 * ground blighted to netherrack, with creatures of the nether rising for as long as an altar pays for it). TODO: block
 * protection (spawn protection and area markers), blight effects on fires from the configuration.
 */
public final class LandRites {
    private LandRites() {
    }

    private static boolean solid(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return !state.isAir() && state.isSolidRender() || state.is(BlockTags.SUBSTRATE_OVERWORLD) || state.is(BlockTags.SAND) || state.is(Blocks.STONE) || state.is(BlockTags.BASE_STONE_OVERWORLD);
    }

    private static boolean replaceable(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isAir() || state.canBeReplaced() && state.getFluidState().isEmpty();
    }

    /** Finds a block of ground with free space above it in a column, searching up and down from the circle level. */
    private static int surface(ServerLevel level, int x, int baseY, int z, int height, boolean snowAllowed) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(x, baseY, z);
        if (solid(level, cursor) && replaceable(level, cursor.set(x, baseY + 1, z))) {
            return baseY;
        }
        for (int h = 1; h < height; h++) {
            if (solid(level, cursor.set(x, baseY + h, z)) && replaceable(level, cursor.set(x, baseY + h + 1, z))) {
                return baseY + h;
            }
            if (solid(level, cursor.set(x, baseY - h, z)) && (replaceable(level, cursor.set(x, baseY - h + 1, z))
                    || snowAllowed && level.getBlockState(cursor.set(x, baseY - h + 1, z)).is(Blocks.SNOW))) {
                return baseY - h;
            }
        }
        return Integer.MIN_VALUE;
    }

    /** Plants a sapling a second at a random spot of the circle's neighbourhood and grows it with bone meal. */
    public static class Forestation implements Rite {
        private final int radius;
        private final int height;
        private final int duration;
        private final Supplier<Block> sapling;

        public Forestation(int radius, int height, int duration, Supplier<Block> sapling) {
            this.radius = radius;
            this.height = height;
            this.duration = duration;
            this.sapling = sapling;
        }

        @Override
        public void addSteps(List<RitualStep> steps) {
            steps.add(new RitualStep(true) {
                private int stage;

                @Override
                public int getCurrentStage() {
                    return stage;
                }

                @Override
                protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                    if (ticks % 20 != 0) {
                        return Result.STARTING;
                    }
                    if (++stage >= duration + ritual.covenSize() * 5) {
                        return Result.COMPLETED;
                    }
                    int modRadius = radius + ritual.covenSize() * 2;
                    int x = pos.getX() - modRadius + level.getRandom().nextInt(modRadius * 2);
                    int z = pos.getZ() - modRadius + level.getRandom().nextInt(modRadius * 2);
                    if ((x - pos.getX()) * (x - pos.getX()) + (z - pos.getZ()) * (z - pos.getZ()) > (modRadius + 1) * (modRadius + 1)) {
                        return Result.UPKEEP;
                    }
                    int y = surface(level, x, pos.getY() - 1, z, height, false);
                    if (y != Integer.MIN_VALUE) {
                        BlockPos above = new BlockPos(x, y + 1, z);
                        Block block = sapling.get();
                        BlockState state = block.defaultBlockState();
                        if (state.canSurvive(level, above)) {
                            level.setBlockAndUpdate(above, state);
                            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, x + 0.5, y + 1.2, z + 0.5, 6, 0.3, 0.3, 0.3, 0.0);
                            for (int i = 0; i < 11 && level.getBlockState(above).is(block); i++) {
                                BoneMealItem.applyBonemeal(new ItemStack(Items.BONE_MEAL), level, above, null);
                            }
                        }
                    }
                    return Result.UPKEEP;
                }
            });
        }
    }

    /** Spreads bone meal over the ground around the circle: plants grow, grass spreads, saplings become trees. */
    public static class NaturesPower implements Rite {
        private final int radius;
        private final int height;
        private final int duration;
        private final int expanse;

        public NaturesPower(int radius, int height, int duration, int expanse) {
            this.radius = radius;
            this.height = height;
            this.duration = duration;
            this.expanse = expanse;
        }

        @Override
        public void addSteps(List<RitualStep> steps) {
            steps.add(new RitualStep(false) {
                private int stage;

                @Override
                public int getCurrentStage() {
                    return stage;
                }

                @Override
                protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                    if (ticks % 20 != 0) {
                        return Result.STARTING;
                    }
                    if (++stage >= duration + ritual.covenSize() * 5) {
                        return Result.COMPLETED;
                    }
                    int modRadius = radius + ritual.covenSize() * 2;
                    for (int i = 0; i < expanse * 6; i++) {
                        int x = pos.getX() - modRadius + level.getRandom().nextInt(modRadius * 2);
                        int z = pos.getZ() - modRadius + level.getRandom().nextInt(modRadius * 2);
                        int y = surface(level, x, pos.getY() - 1, z, height, true);
                        if (y == Integer.MIN_VALUE) {
                            continue;
                        }
                        BlockPos target = new BlockPos(x, y, z);
                        BlockPos above = target.above();
                        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, x + 0.5, y + 1.2, z + 0.5, 3, 0.3, 0.3, 0.3, 0.0);
                        if (!BoneMealItem.applyBonemeal(new ItemStack(Items.BONE_MEAL), level, above, null)) {
                            BoneMealItem.applyBonemeal(new ItemStack(Items.BONE_MEAL), level, target, null);
                        }
                    }
                    return Result.UPKEEP;
                }
            });
        }
    }

    /** Raises a stone mound over lava found below the circle, fills its core with lava and cracks it open at the top. */
    public static class Volcano implements Rite {
        private final int radius;
        private final int height;

        public Volcano(int radius, int height) {
            this.radius = radius;
            this.height = height;
        }

        private static boolean surroundedByLava(ServerLevel level, BlockPos pos, int minCount) {
            int count = 0;
            for (BlockPos near : new BlockPos[] { pos.below(), pos.west(), pos.east().below(), pos.north(), pos.south(), pos.south().above() }) {
                if (level.getBlockState(near).is(Blocks.LAVA)) {
                    count++;
                }
            }
            return count >= minCount;
        }

        @Override
        public void addSteps(List<RitualStep> steps) {
            steps.add(new RitualStep(true) {
                private int stage;

                @Override
                public int getCurrentStage() {
                    return stage;
                }

                @Override
                protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                    if (ticks % 15 != 0) {
                        return Result.STARTING;
                    }
                    if (++stage == 1) {
                        boolean lava = false;
                        for (int y = pos.getY(); y > level.getMinY() && !lava; y--) {
                            BlockPos at = new BlockPos(pos.getX(), y, pos.getZ());
                            if (level.getBlockState(at).is(Blocks.LAVA) && surroundedByLava(level, at, 2)) {
                                lava = true;
                            } else if (level.getBlockState(at).is(Blocks.BEDROCK)) {
                                break;
                            }
                        }
                        if (!lava) {
                            ritual.sendMessage(level, "witchery.rite.missinglava");
                            return Result.ABORTED_REFUND;
                        }
                        level.sendParticles(ParticleTypes.PORTAL, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 40, 0.5, 1.0, 0.5, 0.1);
                    }
                    int moundHeight = height + 4 * ritual.covenSize();
                    float baseRadius = radius + 2 * ritual.covenSize();
                    if (stage <= moundHeight) {
                        for (int y = 1; y <= stage; y++) {
                            float r = baseRadius - (moundHeight - stage - 1 + y) * baseRadius / moundHeight;
                            disc(level, pos, y + pos.getY() - 1, Math.max((int) Math.ceil(r), 1), y);
                            if (stage == moundHeight) {
                                for (int down = 1, reduce = 0; down < 5; down++, reduce++) {
                                    disc(level, pos, pos.getY() - 1 - down + 1, Math.max((int) baseRadius - reduce, 2), y);
                                }
                            }
                            AABB bounds = new AABB(pos.getX() - r, y + pos.getY(), pos.getZ() - r, pos.getX() + r + 1, y + pos.getY() + 1, pos.getZ() + r + 1);
                            for (Entity entity : level.getEntitiesOfClass(Entity.class, bounds)) {
                                if (entity.distanceToSqr(pos.getX() + 0.5, entity.getY(), pos.getZ() + 0.5) <= (double) r * r
                                        && !level.getBlockState(entity.blockPosition()).isAir()) {
                                    entity.teleportTo(entity.getX(), entity.getY() + 1.0, entity.getZ());
                                }
                            }
                        }
                    } else if (stage >= moundHeight * 2) {
                        for (int y = pos.getY(); y > level.getMinY(); y--) {
                            BlockPos at = new BlockPos(pos.getX(), y, pos.getZ());
                            BlockState state = level.getBlockState(at);
                            if (state.is(Blocks.LAVA) || state.is(Blocks.BEDROCK)) {
                                while (level.getBlockState(at).is(Blocks.LAVA)) {
                                    for (BlockPos n : new BlockPos[] { at, at.east(), at.west(), at.south(), at.north() }) {
                                        if (level.getBlockState(n).is(Blocks.LAVA)) {
                                            level.removeBlock(n, false);
                                        }
                                    }
                                    at = at.below();
                                }
                                return Result.COMPLETED;
                            }
                            level.removeBlock(at, false);
                        }
                        return Result.COMPLETED;
                    } else if (stage == moundHeight * 2 - 1) {
                        level.setBlockAndUpdate(pos.above(stage - moundHeight), Blocks.LAVA.defaultBlockState());
                        level.setBlockAndUpdate(pos.above(), Blocks.LAVA.defaultBlockState());
                        level.playSound(null, pos, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 2.0F, 0.6F);
                    } else {
                        level.setBlockAndUpdate(pos.above(), Blocks.STONE.defaultBlockState());
                        level.setBlockAndUpdate(pos.above(stage - moundHeight), Blocks.LAVA.defaultBlockState());
                    }
                    return Result.UPKEEP;
                }

                private void disc(ServerLevel level, BlockPos centre, int y, int r, int layer) {
                    for (int dx = -r; dx <= r; dx++) {
                        for (int dz = -r; dz <= r; dz++) {
                            if (dx * dx + dz * dz > r * r + (level.getRandom().nextInt(5) == 0 && r > 1 ? -r : 0) || dx == 0 && dz == 0) {
                                continue;
                            }
                            BlockPos at = new BlockPos(centre.getX() + dx, y, centre.getZ() + dz);
                            BlockState state = level.getBlockState(at);
                            if (state.isAir() || state.getDestroySpeed(level, at) >= 0.0F && !state.is(Blocks.LAVA)) {
                                boolean edge = (dx * dx + dz * dz >= (r - 1) * (r - 1)) && layer < 3;
                                level.setBlockAndUpdate(at, (edge && level.getRandom().nextInt(5) != 0 ? Blocks.GRASS_BLOCK : Blocks.STONE).defaultBlockState());
                            }
                        }
                    }
                }
            });
        }
    }

    /** Wraps the circle in a growing shell of a block (perpetual ice for the ice shell). Needs a coven of two; more witches make it bigger. */
    public static class SphereShell implements Rite {
        private final int maxRadius;
        private final Supplier<Block> block;

        public SphereShell(int radius, Supplier<Block> block) {
            this.maxRadius = radius;
            this.block = block;
        }

        @Override
        public void addSteps(List<RitualStep> steps) {
            steps.add(new RitualStep(false) {
                private int stage;
                private boolean activated;

                @Override
                public int getCurrentStage() {
                    return stage;
                }

                @Override
                protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                    if (!activated) {
                        if (ticks % 20 != 0) {
                            return Result.STARTING;
                        }
                        activated = true;
                        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 1.0F);
                    }
                    if (ticks % 5 != 0) {
                        return Result.UPKEEP;
                    }
                    if (ritual.covenSize() < 2) {
                        ritual.sendMessage(level, "witchery.rite.coventoosmall");
                        return Result.ABORTED_REFUND;
                    }
                    stage++;
                    int max = (int) (ritual.covenSize() <= 2 ? maxRadius : ritual.covenSize() <= 5 ? 1.5 * maxRadius : 2.0 * maxRadius);
                    int radius = stage + 4;
                    if (radius <= max) {
                        if (stage % 2 == 0) {
                            drawShell(level, pos, radius);
                        }
                        return Result.UPKEEP;
                    }
                    return Result.COMPLETED;
                }

                private void drawShell(ServerLevel level, BlockPos centre, int radius) {
                    BlockState state = block.get().defaultBlockState();
                    BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
                    for (int dx = -radius; dx <= radius; dx++) {
                        for (int dy = -radius; dy <= radius; dy++) {
                            for (int dz = -radius; dz <= radius; dz++) {
                                double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
                                if (distance <= radius + 0.5 && distance > radius - 0.5) {
                                    cursor.set(centre.getX() + dx, centre.getY() + dy, centre.getZ() + dz);
                                    if (replaceable(level, cursor)) {
                                        level.setBlockAndUpdate(cursor, state);
                                    }
                                }
                            }
                        }
                    }
                }
            });
        }
    }

    /** Cuts a winding ravine away from the circle: sixty blocks long, some wide, about ten deep. */
    public static class PartEarth implements Rite {
        private static final int[][] HEADINGS = { { 0, -1 }, { 1, -1 }, { 1, 0 }, { 1, 1 }, { 0, 1 }, { -1, 1 }, { -1, 0 }, { -1, -1 } };

        private final int length;
        private final int width;
        private final int depth;

        public PartEarth(int length, int width, int depth) {
            this.length = length;
            this.width = width;
            this.depth = depth;
        }

        @Override
        public void addSteps(List<RitualStep> steps) {
            steps.add(new RitualStep(false) {
                private int stage;
                private final java.util.ArrayList<BlockPos> path = new java.util.ArrayList<>();

                @Override
                public int getCurrentStage() {
                    return stage;
                }

                @Override
                protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                    if (stage == 0 && ticks % 20 != 0) {
                        return Result.STARTING;
                    }
                    int ravineWidth = width + (ritual.covenSize() > 2 ? 2 : 0);
                    if (++stage == 1 || path.isEmpty()) {
                        path.clear();
                        BlockPos cursor = pos.below();
                        path.add(cursor);
                        int heading = 0;
                        if (!ritual.sacrificedItems().isEmpty()) {
                            BlockPos from = ritual.sacrificedItems().get(0).location();
                            heading = Math.floorMod((int) Math.round(Math.atan2(from.getX() - pos.getX(), -(from.getZ() - pos.getZ())) / (Math.PI / 4.0)), 8);
                            heading = (heading + 4) % 8;
                        }
                        for (int l = 0; l < length - 1; l++) {
                            int probability = Math.max(20 - l / 2, 6);
                            int roll = level.getRandom().nextInt(probability);
                            heading = roll == 0 ? (heading + 1) % 8 : roll == 1 ? (heading + 7) % 8 : heading;
                            cursor = cursor.offset(HEADINGS[heading][0], 0, HEADINGS[heading][1]);
                            path.add(cursor);
                        }
                    }
                    if (stage + 4 >= path.size()) {
                        return Result.COMPLETED;
                    }
                    BlockPos at = path.get(stage + 4);
                    int radius = ravineWidth + (level.getRandom().nextInt(3) == 0 ? 1 : 0);
                    int cutDepth = depth - 2 + level.getRandom().nextInt(5);
                    for (int dx = -radius; dx <= radius; dx++) {
                        for (int dz = -radius; dz <= radius; dz++) {
                            if (dx * dx + dz * dz > radius * radius) {
                                continue;
                            }
                            for (int d = 0; d < cutDepth; d++) {
                                BlockPos target = at.offset(dx, -d, dz);
                                BlockState state = level.getBlockState(target);
                                if (!state.isAir() && state.getDestroySpeed(level, target) >= 0.0F && !state.is(Blocks.BEDROCK)) {
                                    level.removeBlock(target, false);
                                }
                            }
                        }
                    }
                    return stage >= path.size() - 4 - 1 ? Result.COMPLETED : Result.UPKEEP;
                }
            });
        }
    }

    /** The ground turns to netherrack ring by ring; afterwards creatures of the nether rise at the circle while an altar pays 200 power every two seconds. */
    public static class HellOnEarth extends ExpandingEffectRite {
        private final float upkeepCost;

        public HellOnEarth(int radius, int height, float upkeepCost) {
            super(radius, height, true);
            this.upkeepCost = upkeepCost;
        }

        @Override
        protected boolean doRadiusAction(ServerLevel level, BlockPos centre, int radius, @Nullable ServerPlayer player) {
            return true;
        }

        @Override
        protected void doBlockAction(ServerLevel level, BlockPos pos, int currentRadius, @Nullable ServerPlayer player) {
            BlockState state = level.getBlockState(pos);
            BlockPos ground = pos;
            if (state.is(Blocks.SHORT_GRASS) || state.is(Blocks.TALL_GRASS) || state.canBeReplaced() && !state.isAir()) {
                ground = pos.below();
                state = level.getBlockState(ground);
            }
            if (state.is(BlockTags.SUBSTRATE_OVERWORLD) || state.is(Blocks.FARMLAND) || state.is(BlockTags.SAND) || state.is(Blocks.STONE) || state.is(Blocks.GRAVEL)) {
                int roll = level.getRandom().nextInt(currentRadius < maxRadius / 3 ? 2 : currentRadius < maxRadius / 2 ? 4 : 6);
                if (roll == 0) {
                    level.setBlockAndUpdate(ground, Blocks.NETHERRACK.defaultBlockState());
                }
            }
        }

        @Override
        public void addSteps(List<RitualStep> steps) {
            super.addSteps(steps);
            steps.add(new RitualStep(false) {
                @Override
                protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                    if (ticks % 40 != 0) {
                        return Result.UPKEEP;
                    }
                    if (!com.witcheryport.power.PowerSources.consume(level, pos, upkeepCost)) {
                        return Result.COMPLETED;
                    }
                    double roll = level.getRandom().nextDouble();
                    EntityType<? extends Mob> type = roll < 0.02 ? com.witcheryport.registry.WitcheryEntities.DEMON.get()
                            : roll < 0.1 ? EntityTypes.GHAST : roll < 0.4 ? EntityTypes.BLAZE : roll < 0.6 ? EntityTypes.MAGMA_CUBE : EntityTypes.ZOMBIFIED_PIGLIN;
                    Mob mob = type.create(level, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
                    if (mob != null) {
                        mob.snapTo(pos.getX() + 0.5, pos.getY() + 2.0, pos.getZ() + 0.5, 0.0F, 0.0F);
                        level.addFreshEntity(mob);
                        level.sendParticles(ParticleTypes.EXPLOSION, mob.getX(), mob.getY(), mob.getZ(), 3, 0.5, 0.5, 0.5, 0.0);
                    }
                    return Result.UPKEEP;
                }
            });
        }
    }
}
