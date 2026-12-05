package com.witcheryport.prediction;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.witcheryport.entity.BabaYaga;
import com.witcheryport.entity.Owl;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

/** The kinds of prediction the crystal ball tells (legacy predictions.Prediction subclasses). */
public final class PredictionKinds {
    private PredictionKinds() {
    }

    /**
     * A free spot near the player (legacy search): x and z each {@code near - 2} to {@code near} blocks away on the negative
     * side or {@code near - 1} to {@code near} on the positive side, standing on the highest block found from the player's
     * height up to 8 above, with {@code height} blocks of air (at most 6 counted). Null when there is not room.
     */
    static @Nullable BlockPos spot(ServerPlayer player, int near, float height) {
        ServerLevel level = player.level();
        int x = player.getBlockX();
        int y = player.getBlockY();
        int z = player.getBlockZ();
        int nx = x + offset(player, near);
        int nz = z + offset(player, near);
        int ny = y;
        while (!level.getBlockState(new BlockPos(nx, ny, nz)).isAir() && ny < y + 8) {
            ny++;
        }
        while (level.getBlockState(new BlockPos(nx, ny, nz)).isAir() && ny > level.getMinY()) {
            ny--;
        }
        int room = 0;
        while (room < 6 && level.getBlockState(new BlockPos(nx, ny + room + 1, nz)).isAir()) {
            room++;
        }
        return room >= height ? new BlockPos(nx, ny + 1, nz) : null;
    }

    /** -near..-near+2 or near-1..near (legacy: rand(5), the upper two shifted past a gap). */
    private static int offset(ServerPlayer player, int near) {
        int roll = player.getRandom().nextInt(5);
        return roll <= 2 ? roll - near : near - 4 + roll;
    }

    /** Spawns a creature at a free spot near the player with a puff of smoke; null when it found no room. */
    static <T extends Mob> @Nullable T spawnNear(ServerPlayer player, EntityType<T> type, int near) {
        ServerLevel level = player.level();
        T mob = type.create(level, EntitySpawnReason.EVENT);
        if (mob == null) {
            return null;
        }
        BlockPos at = spot(player, near, mob.getBbHeight());
        if (at == null) {
            mob.discard();
            return null;
        }
        mob.snapTo(at.getX() + 0.5, at.getY() + 0.05, at.getZ() + 0.5, 0.0F, 0.0F);
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.EVENT, null);
        level.addFreshEntity(mob);
        level.sendParticles(ParticleTypes.SMOKE, mob.getX(), mob.getY() + mob.getBbHeight() * 0.5, mob.getZ(), 16, 0.5, 1.0, 0.5, 0.0);
        return mob;
    }

    /** What the legacy BlockProtect.canBreak spares: block entities and unbreakable blocks (bedrock, barriers). */
    static boolean canBreak(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return !state.hasBlockEntity() && state.getDestroySpeed(level, pos) >= 0.0F && !state.is(Blocks.DRAGON_EGG);
    }

    /** The 3x3 under the player is all dirt, grass or farmland (legacy materials ground and grass). */
    private static boolean onDirt(ServerLevel level, int x0, int y0, int z0) {
        for (int x = x0 - 1; x <= x0 + 1; x++) {
            for (int z = z0 - 1; z <= z0 + 1; z++) {
                BlockState state = level.getBlockState(new BlockPos(x, y0, z));
                if (!state.is(BlockTags.DIRT) && !state.is(BlockTags.GRASS_BLOCKS) && !state.is(Blocks.FARMLAND)) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Attacked by a kind of creature (legacy PredictionFight): comes true on a blow from that kind; once past due, calls
     * one 2 to 4 blocks away that hunts the player — or, when {@code befriend}, one tamed to (or owned by) the player.
     */
    public static class Fight extends Prediction {
        private final Supplier<? extends EntityType<? extends Mob>> type;
        private final Predicate<Entity> kind;
        private final boolean befriend;

        public Fight(int id, int weight, double selfFulfilChance, String translationKey, Supplier<? extends EntityType<? extends Mob>> type,
                Predicate<Entity> kind, boolean befriend) {
            super(id, weight, selfFulfilChance, translationKey);
            this.type = type;
            this.kind = kind;
            this.befriend = befriend;
        }

        @Override
        public boolean selfFulfil(ServerPlayer player) {
            Mob mob = spawnNear(player, type.get(), 4);
            if (mob == null) {
                return false;
            }
            boolean bound = false;
            if (befriend && mob instanceof TamableAnimal pet) {
                pet.tame(player);
                bound = true;
            } else if (befriend && mob instanceof BabaYaga crone) {
                crone.setOwner(player.getUUID());
                bound = true;
            }
            if (!bound) {
                mob.setTarget(player);
            }
            return true;
        }

        @Override
        public boolean onHurt(ServerPlayer player, LivingIncomingDamageEvent event, boolean pastDue, boolean veryOld) {
            Entity attacker = event.getSource().getEntity();
            return attacker != null && kind.test(attacker);
        }
    }

    /** Hit by an arrow (legacy PredictionArrow): any arrow blow counts; once past due, a skeleton comes for the player. */
    public static class Arrow extends Fight {
        public Arrow(int id, int weight, double selfFulfilChance, String translationKey) {
            super(id, weight, selfFulfilChance, translationKey, () -> EntityTypes.SKELETON, e -> false, false);
        }

        @Override
        public boolean onHurt(ServerPlayer player, LivingIncomingDamageEvent event, boolean pastDue, boolean veryOld) {
            return event.getSource().is(DamageTypes.ARROW);
        }
    }

    /**
     * A fall (legacy PredictionFall): comes true on fall damage; once past due, the 3x3 of dirt under the player turns to
     * gravel over a 5-block pit.
     */
    public static class Fall extends Prediction {
        public Fall(int id, int weight, double selfFulfilChance, String translationKey) {
            super(id, weight, selfFulfilChance, translationKey);
        }

        @Override
        public boolean selfFulfil(ServerPlayer player) {
            ServerLevel level = player.level();
            int x0 = player.getBlockX();
            int y0 = player.getBlockY() - 1;
            int z0 = player.getBlockZ();
            if (y0 <= level.getMinY() + 8 || !onDirt(level, x0, y0, z0)) {
                return false;
            }
            for (int x = x0 - 1; x <= x0 + 1; x++) {
                for (int z = z0 - 1; z <= z0 + 1; z++) {
                    level.setBlock(new BlockPos(x, y0, z), Blocks.GRAVEL.defaultBlockState(), Block.UPDATE_ALL);
                    for (int y = y0 - 1; y > y0 - 6; y--) {
                        BlockPos pos = new BlockPos(x, y, z);
                        if (canBreak(level, pos)) {
                            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                        }
                    }
                }
            }
            return true;
        }

        @Override
        public boolean onHurt(ServerPlayer player, LivingIncomingDamageEvent event, boolean pastDue, boolean veryOld) {
            return event.getSource().is(DamageTypes.FALL);
        }
    }

    /**
     * Getting wet (legacy PredictionWet): comes true in water or rain; once past due, the 3x3 of dirt under the player
     * turns to gravel over two blocks of water (not where water boils away).
     */
    public static class Wet extends Prediction {
        public Wet(int id, int weight, double selfFulfilChance, String translationKey) {
            super(id, weight, selfFulfilChance, translationKey);
        }

        @Override
        public boolean selfFulfil(ServerPlayer player) {
            ServerLevel level = player.level();
            int x0 = player.getBlockX();
            int y0 = player.getBlockY() - 1;
            int z0 = player.getBlockZ();
            BlockPos under = new BlockPos(x0, y0, z0);
            if (y0 <= level.getMinY() + 5 || level.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, under)
                    || !onDirt(level, x0, y0, z0)) {
                return false;
            }
            for (int x = x0 - 1; x <= x0 + 1; x++) {
                for (int z = z0 - 1; z <= z0 + 1; z++) {
                    level.setBlock(new BlockPos(x, y0, z), Blocks.GRAVEL.defaultBlockState(), Block.UPDATE_ALL);
                    for (int y = y0 - 1; y > y0 - 3; y--) {
                        BlockPos pos = new BlockPos(x, y, z);
                        if (canBreak(level, pos)) {
                            level.setBlock(pos, Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
                        }
                    }
                }
            }
            return true;
        }

        @Override
        public boolean onTick(ServerPlayer player, boolean pastDue, boolean veryOld) {
            return player.isInWaterOrRain();
        }
    }

    /**
     * A trip to the Nether (legacy PredictionNetherTrip), told only to players who have been there and are not there now;
     * comes true on arrival. Once past due, a demon sends the player there and a blaze stays behind.
     * DEVIATION (agreed 2026-11-16): the legacy put the player in a portal for one tick, which in survival almost never
     * moved them; here they really go, to an 8x8 cobblestone platform with a lit portal home in its middle.
     */
    public static class NetherTrip extends Prediction {
        public NetherTrip(int id, int weight, double selfFulfilChance, String translationKey) {
            super(id, weight, selfFulfilChance, translationKey);
        }

        @Override
        public boolean isPossible(ServerPlayer player) {
            return Predictions.state(player).visitedNether() && player.level().dimension() != Level.NETHER;
        }

        @Override
        public boolean selfFulfil(ServerPlayer player) {
            ServerLevel from = player.level();
            ServerLevel nether = from.getServer().getLevel(Level.NETHER);
            if (from.dimension() == Level.NETHER || nether == null) {
                return false;
            }
            player.sendSystemMessage(Component.translatable("witchery.prediction.tothenether.summoned").withStyle(ChatFormatting.LIGHT_PURPLE));
            spawnNear(player, EntityTypes.BLAZE, 4);
            BlockPos platform = netherPlatform(player, from, nether);
            buildPlatform(nether, platform);
            player.teleport(new TeleportTransition(nether, new Vec3(platform.getX() + 0.5, platform.getY() + 1, platform.getZ() + 2.5),
                    Vec3.ZERO, player.getYRot(), player.getXRot(), TeleportTransition.PLAY_PORTAL_SOUND.then(e -> e.placePortalTicket(platform))));
            return true;
        }

        @Override
        public boolean onTick(ServerPlayer player, boolean pastDue, boolean veryOld) {
            return player.level().dimension() == Level.NETHER;
        }

        /** Where the platform goes: the player's position scaled like a portal trip, inside the border, below the roof. */
        static BlockPos netherPlatform(ServerPlayer player, ServerLevel from, ServerLevel nether) {
            double scale = DimensionType.getTeleportationScale(from.dimensionType(), nether.dimensionType());
            BlockPos flat = nether.getWorldBorder().clampToBounds(player.getX() * scale, 0.0, player.getZ() * scale);
            int y = Math.clamp(player.getBlockY(), nether.getMinY() + 32, nether.getMinY() + 100);
            return new BlockPos(flat.getX(), y, flat.getZ());
        }

        /**
         * An 8x8 cobblestone floor at {@code centre} with 6 blocks of air over it, the walls around that room sealed
         * against lava, and an obsidian frame (4 wide, 5 high, along x) with a lit portal standing in the middle.
         * Bedrock and other unbreakable blocks are left alone.
         */
        static void buildPlatform(ServerLevel level, BlockPos centre) {
            int x0 = centre.getX() - 3;
            int z0 = centre.getZ() - 3;
            int y0 = centre.getY();
            for (int x = x0 - 1; x <= x0 + 8; x++) {
                for (int z = z0 - 1; z <= z0 + 8; z++) {
                    boolean edge = x < x0 || x > x0 + 7 || z < z0 || z > z0 + 7;
                    for (int y = y0; y <= y0 + 7; y++) {
                        BlockPos pos = new BlockPos(x, y, z);
                        if (!canBreak(level, pos)) {
                            continue;
                        }
                        if (edge || y == y0 + 7) {
                            if (!level.getFluidState(pos).isEmpty()) {
                                level.setBlock(pos, Blocks.NETHERRACK.defaultBlockState(), Block.UPDATE_CLIENTS);
                            }
                        } else {
                            level.setBlock(pos, (y == y0 ? Blocks.COBBLESTONE : Blocks.AIR).defaultBlockState(), Block.UPDATE_CLIENTS);
                        }
                    }
                }
            }
            int fx = centre.getX() - 1;
            int fz = centre.getZ();
            BlockState portal = Blocks.NETHER_PORTAL.defaultBlockState().setValue(NetherPortalBlock.AXIS, Direction.Axis.X);
            // the whole frame first: a portal block next to an unfinished frame breaks on the next shape update
            for (int dx = 0; dx < 4; dx++) {
                for (int dy = 1; dy <= 5; dy++) {
                    if (dx == 0 || dx == 3 || dy == 1 || dy == 5) {
                        level.setBlock(new BlockPos(fx + dx, y0 + dy, fz), Blocks.OBSIDIAN.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                }
            }
            for (int dx = 1; dx <= 2; dx++) {
                for (int dy = 2; dy <= 4; dy++) {
                    level.setBlock(new BlockPos(fx + dx, y0 + dy, fz), portal, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
        }
    }

    /**
     * Rich pickings (legacy PredictionMultiMine): breaking one of {@code blocks} drops {@code min} to {@code max} extra
     * of {@code item}, rolled as an always-forced prediction; once very old, plain stone and deepslate count too.
     * Ore variants: the deepslate ores count as well (agreed 2026-11-16).
     */
    public static class MultiMine extends Prediction.AlwaysForced {
        // package-private for DivinationSelfTest, which checks the registered ore entries
        final List<Block> blocks;
        final Supplier<Item> item;
        final int min;
        final int max;

        public MultiMine(int id, int weight, double selfFulfilChance, String translationKey, int regularDurationTicks, double regularChance,
                List<Block> blocks, Supplier<Item> item, int min, int max) {
            super(id, weight, selfFulfilChance, translationKey, regularDurationTicks, regularChance);
            this.blocks = blocks;
            this.item = item;
            this.min = min;
            this.max = max;
        }

        @Override
        public boolean onBlockDrops(ServerPlayer player, BlockDropsEvent event, boolean pastDue, boolean veryOld) {
            BlockState state = event.getState();
            boolean match = blocks.stream().anyMatch(state::is) || veryOld && (state.is(Blocks.STONE) || state.is(Blocks.DEEPSLATE));
            if (!match || !shouldActivate(player, pastDue)) {
                return false;
            }
            int optional = max - min;
            int extra = min + (optional > 1 ? player.getRandom().nextInt(optional) + 1 : optional);
            BlockPos pos = event.getPos();
            ServerLevel level = event.getLevel();
            for (int i = 0; i < extra; i++) {
                ItemEntity drop = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, new ItemStack(item.get()));
                drop.setDefaultPickUpDelay();
                event.getDrops().add(drop);
            }
            return true;
        }
    }

    /**
     * Buried treasure (legacy PredictionBuriedTreasure): digging grass, dirt, sand or mycelium with ground all round
     * below may reveal a chest of mineshaft loot underneath. Never forced.
     */
    public static class BuriedTreasure extends Prediction.AlwaysForced {
        public BuriedTreasure(int id, int weight, double selfFulfilChance, String translationKey, int regularDurationTicks, double regularChance) {
            super(id, weight, selfFulfilChance, translationKey, regularDurationTicks, regularChance);
        }

        @Override
        public boolean shouldTrySelfFulfil(ServerPlayer player) {
            return false;
        }

        @Override
        public boolean onBlockDrops(ServerPlayer player, BlockDropsEvent event, boolean pastDue, boolean veryOld) {
            BlockState state = event.getState();
            ServerLevel level = event.getLevel();
            BlockPos pos = event.getPos();
            BlockPos below = pos.below();
            if (!(state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT) || state.is(Blocks.SAND) || state.is(Blocks.MYCELIUM))
                    || pos.getY() <= level.getMinY() + 6 || !shouldActivate(player, pastDue)
                    || level.isEmptyBlock(below.east()) || level.isEmptyBlock(below.west()) || level.isEmptyBlock(below.south())
                    || level.isEmptyBlock(below.north()) || level.isEmptyBlock(below.below()) || !canBreak(level, below)) {
                return false;
            }
            level.setBlock(below, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
            RandomizableContainer.setBlockEntityLootTable(level, player.getRandom(), below, BuiltInLootTables.ABANDONED_MINESHAFT);
            return true;
        }
    }

    /**
     * A dark and handsome stranger (legacy PredictionFallInLove): rolled every 100 ticks as an always-forced prediction, a
     * villager turns up 4 to 6 blocks away, walks to the player and, once close, has a baby.
     * Villagers think with a brain in 26.2, so instead of the legacy AI task the villager gets a {@link Predictions#LOVER}
     * mark that {@link #tickLover} steers each tick.
     */
    public static class FallInLove extends Prediction.AlwaysForced {
        /** Ticks the villager tries to reach the player (legacy matingTimeout). */
        public static final int TIMEOUT = 1000;
        private static final SoundEvent LOVED = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("witchery", "random.loved"));

        public FallInLove(int id, int weight, double selfFulfilChance, String translationKey, int regularDurationTicks, double regularChance) {
            super(id, weight, selfFulfilChance, translationKey, regularDurationTicks, regularChance);
        }

        @Override
        public boolean onTick(ServerPlayer player, boolean pastDue, boolean veryOld) {
            if (!shouldActivate(player, pastDue)) {
                return false;
            }
            ServerLevel level = player.level();
            BlockPos at = spot(player, 6, EntityTypes.VILLAGER.getHeight());
            if (at == null || !level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP)) {
                return false;
            }
            Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.EVENT);
            if (villager == null) {
                return false;
            }
            villager.snapTo(at.getX() + 0.5, at.getY() + 0.05, at.getZ() + 0.5, 0.0F, 0.0F);
            villager.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.EVENT, null);
            level.addFreshEntity(villager);
            villager.setData(Predictions.LOVER.get(), new Predictions.Lover(player.getUUID(), TIMEOUT));
            level.sendParticles(ParticleTypes.SMOKE, villager.getX(), villager.getY() + 1.0, villager.getZ(), 16, 0.5, 1.0, 0.5, 0.0);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), LOVED, SoundSource.PLAYERS, 1.0F, 1.0F);
            return true;
        }

        /**
         * One tick of a villager on its way to its lover (legacy EntityAIMateWithPlayer): walks and looks at the player,
         * shows hearts now and then, and within 1.5 blocks has a baby; gives up after the timeout, when it is not a rested
         * adult (age not 0) or when the player is gone.
         */
        public static void tickLover(Villager villager) {
            Predictions.Lover lover = villager.getData(Predictions.LOVER.get());
            ServerLevel level = (ServerLevel) villager.level();
            Entity mate = level.getEntity(lover.mate());
            if (lover.ticksLeft() <= 0 || villager.getAge() != 0 || !(mate instanceof ServerPlayer player) || !player.isAlive()) {
                villager.removeData(Predictions.LOVER.get());
                return;
            }
            villager.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new EntityTracker(player, true));
            if (villager.distanceToSqr(player) > 2.25) {
                villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(player, 0.6F, 1));
                villager.setData(Predictions.LOVER.get(), new Predictions.Lover(lover.mate(), lover.ticksLeft() - 1));
            } else {
                Villager baby = villager.getBreedOffspring(level, villager);
                villager.setAge(6000);
                if (baby != null) {
                    baby.setAge(-24000);
                    baby.snapTo(villager.getX(), villager.getY(), villager.getZ(), 0.0F, 0.0F);
                    level.addFreshEntity(baby);
                    level.broadcastEntityEvent(baby, (byte) 12);
                }
                villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
                villager.removeData(Predictions.LOVER.get());
            }
            if (villager.getRandom().nextInt(20) == 0) {
                level.broadcastEntityEvent(villager, (byte) 12);
            }
        }
    }

    /**
     * Saved by a stranger (legacy PredictionRescue): the first time a creature hits the player, a rescuer appears 2 to 4
     * blocks away and turns on the attacker (an owl only stays for 300 ticks). Never forced.
     */
    public static class Rescue extends Prediction.AlwaysForced {
        private final Supplier<? extends EntityType<? extends Mob>> rescuer;

        public Rescue(int id, int weight, double selfFulfilChance, String translationKey, int regularDurationTicks, double regularChance,
                Supplier<? extends EntityType<? extends Mob>> rescuer) {
            super(id, weight, selfFulfilChance, translationKey, regularDurationTicks, regularChance);
            this.rescuer = rescuer;
        }

        @Override
        public boolean onHurt(ServerPlayer player, LivingIncomingDamageEvent event, boolean pastDue, boolean veryOld) {
            if (!(event.getSource().getEntity() instanceof LivingEntity attacker) || attacker == player) {
                return false;
            }
            Mob mob = spawnNear(player, rescuer.get(), 4);
            if (mob == null) {
                return false;
            }
            if (mob instanceof Owl owl) {
                owl.setTimeToLive(300);
            }
            mob.setTarget(attacker);
            mob.setLastHurtByMob(attacker);
            return true;
        }
    }
}
