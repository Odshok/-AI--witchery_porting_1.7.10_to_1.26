package com.witcheryport.item;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import com.witcheryport.block.CritterSnareBlock;
import com.witcheryport.block.CritterSnareBlock.Critter;
import com.witcheryport.block.WitchWood;
import com.witcheryport.block.WoodTypedBlock;
import com.witcheryport.block.entity.GrassperBlockEntity;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The mutating sprig consumes one use when a complete block pattern is transformed. */
public final class MutatorItem extends Item {
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    public MutatorItem(Properties properties) {
        super(properties.durability(15).rarity(Rarity.UNCOMMON));
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level) || context.getPlayer() == null) {
            return InteractionResult.PASS;
        }
        Player player = context.getPlayer();
        BlockPos center = context.getClickedPos();
        if (!player.mayBuild() || !editable(level, player, center)) {
            return InteractionResult.PASS;
        }

        Pattern pattern = new Pattern(level, center);
        Mutation mutation = pattern.find();
        if (mutation == null) {
            return InteractionResult.PASS;
        }
        if (!mutation.apply(level, player)) {
            return InteractionResult.FAIL;
        }

        stack.hurtAndBreak(1, player, context.getHand());
        Vec3 at = Vec3.atCenterOf(center);
        level.sendParticles(ParticleTypes.WITCH, at.x, at.y, at.z, 24, 0.6, 0.5, 0.6, 0.06);
        level.playSound(null, center, SoundEvents.SLIME_SQUISH, SoundSource.BLOCKS, 1.0F, 1.0F);
        return InteractionResult.SUCCESS_SERVER;
    }

    private static boolean editable(ServerLevel level, Player player, BlockPos pos) {
        return level.isInWorldBounds(pos) && level.isLoaded(pos) && level.getWorldBorder().isWithinBounds(pos)
                && level.mayInteract(player, pos);
    }

    private static Block block(String name) {
        return WitcheryBlocks.ALL.get(name).get();
    }

    private static Item ingredient(String name) {
        return WitcheryItems.ALL.get("ingredient_" + name).get();
    }

    private record Spawn(BlockPos pos, EntityType<? extends Mob> type) {}

    private static final class Mutation {
        private final Map<BlockPos, BlockState> changes = new LinkedHashMap<>();
        private final List<GrassperBlockEntity> ingredients = new ArrayList<>();
        private final List<Mob> sacrifices = new ArrayList<>();
        private final List<Spawn> spawns = new ArrayList<>();

        boolean apply(ServerLevel level, Player player) {
            if (changes.keySet().stream().anyMatch(pos -> !editable(level, player, pos))
                    || ingredients.stream().anyMatch(plant -> !editable(level, player, plant.getBlockPos()))
                    || sacrifices.stream().anyMatch(mob -> !editable(level, player, mob.blockPosition()))) {
                return false;
            }
            var spawned = new ArrayList<Mob>();
            for (Spawn spawn : spawns) {
                Mob mob = spawn.type.create(level, EntitySpawnReason.TRIGGERED);
                if (mob == null) {
                    spawned.forEach(Entity::discard);
                    return false;
                }
                Vec3 at = Vec3.atBottomCenterOf(spawn.pos);
                // Clear the thin lily-pad collision while validating before the input blocks are removed.
                mob.snapTo(at.x, at.y + 0.1, at.z, 0, 0);
                mob.finalizeSpawn(level, level.getCurrentDifficultyAt(spawn.pos), EntitySpawnReason.TRIGGERED, null);
                if (!level.noBlockCollision(mob, mob.getBoundingBox()) || !level.addFreshEntity(mob)) {
                    mob.discard();
                    spawned.forEach(Entity::discard);
                    return false;
                }
                spawned.add(mob);
            }
            changes.forEach((pos, state) -> level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
            changes.forEach((pos, state) -> {
                level.updateNeighborsAt(pos, state.getBlock());
                state.updateNeighbourShapes(level, pos, Block.UPDATE_ALL);
            });
            ingredients.forEach(plant -> plant.setStack(ItemStack.EMPTY));
            sacrifices.forEach(Entity::discard);
            return true;
        }
    }

    private record Pattern(ServerLevel level, BlockPos center, List<BlockPos> sides, List<BlockPos> corners) {
        Pattern(ServerLevel level, BlockPos center) {
            this(level, center, List.of(center.east(), center.west(), center.north(), center.south()),
                    List.of(center.offset(1, 0, 1), center.offset(1, 0, -1), center.offset(-1, 0, 1), center.offset(-1, 0, -1)));
        }

        Mutation find() {
            BlockState state = level.getBlockState(center);
            if (state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.MYCELIUM)) {
                Mutation mutation = new Mutation();
                mutation.changes.put(center, (state.is(Blocks.GRASS_BLOCK) ? Blocks.MYCELIUM : Blocks.GRASS_BLOCK)
                        .defaultBlockState().setValue(BlockStateProperties.SNOWY, state.getValue(BlockStateProperties.SNOWY)));
                return mutation;
            }
            if (state.is(Blocks.DIRT) && water(center.above(), false)) {
                Mutation mutation = new Mutation();
                mutation.changes.put(center, Blocks.CLAY.defaultBlockState());
                for (BlockPos side : sides) {
                    if (loaded(side) && level.getBlockState(side).is(Blocks.DIRT) && water(side.above(), false)) {
                        mutation.changes.put(side, Blocks.CLAY.defaultBlockState());
                    }
                }
                return mutation;
            }
            if (!loaded(center.below()) || sides.stream().anyMatch(pos -> !loaded(pos) || !loaded(pos.below()))
                    || corners.stream().anyMatch(pos -> !loaded(pos) || !loaded(pos.below()))) {
                return null;
            }

            if (state.is(Blocks.TRAPPED_CHEST) && allSides(s -> s.is(Blocks.VINE)) && waterBelow(sides, 4)
                    && emptyChest(state)) {
                Mutation mutation = new Mutation();
                mutation.changes.put(center, block("leechchest").defaultBlockState()
                        .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, state.getValue(ChestBlock.FACING)));
                sides.forEach(p -> mutation.changes.put(p, AIR));
                return mutation;
            }
            if (state.is(Blocks.WHEAT) && ((CropBlock) Blocks.WHEAT).isMaxAge(state)
                    && allSides(s -> s.is(block("somniancotton"))) && waterBelow(corners, 4)) {
                Mutation mutation = new Mutation();
                mutation.changes.put(center, block("wormwood").defaultBlockState());
                sides.forEach(p -> mutation.changes.put(p, AIR));
                return mutation;
            }
            if ((state.is(Blocks.SUGAR_CANE) || state.is(Blocks.CACTUS))
                    && allSides(s -> s.is(block("spanishmoss"))) && waterBelow(sides, 4)) {
                return brambles(state);
            }
            if (state.is(Blocks.CHEST) && allSides(s -> s.is(Blocks.SHORT_GRASS) || s.is(Blocks.FERN)) && water(center.below(), true)
                    && emptyChest(state)) {
                return replaceSides("grassper");
            }
            if (state.is(block("leechchest")) && allSides(MutatorItem::isLegacyRedFlower) && water(center.below(), true)
                    && emptyContainer()) {
                return replaceSides("bloodrose");
            }
            if (state.is(Blocks.LILY_PAD) && water(center.below(), true)) {
                return lilyMutation();
            }
            if (snare(state, Critter.SILVERFISH) && waterBelow(sides, 1)
                    && sides.stream().filter(p -> level.getBlockState(p).is(Blocks.LILY_PAD)).count() >= 2) {
                // The legacy recipe uses lily pads (150392_bi) despite naming the counter vineCount.
                List<GrassperBlockEntity> held = heldByGrasspers(ingredient("mutandis"), ingredient("mutandis"),
                        ingredient("attunedstonecharged"), ingredient("dogtongue"));
                if (held != null) {
                    Mutation mutation = new Mutation();
                    sides.stream().filter(p -> level.getBlockState(p).is(Blocks.LILY_PAD)).forEach(p -> mutation.changes.put(p, AIR));
                    mutation.changes.put(center, AIR);
                    mutation.spawns.add(new Spawn(center, WitcheryEntities.LOUSE.get()));
                    mutation.ingredients.addAll(held);
                    return mutation;
                }
            }
            return null;
        }

        private boolean loaded(BlockPos pos) {
            return level.isInWorldBounds(pos) && level.isLoaded(pos);
        }

        private boolean water(BlockPos pos, boolean source) {
            if (!loaded(pos)) return false;
            var fluid = level.getFluidState(pos);
            return fluid.is(FluidTags.WATER) && (!source || fluid.isSource());
        }

        private boolean waterBelow(List<BlockPos> positions, int minimum) {
            return positions.stream().filter(p -> water(p.below(), true)).count() >= minimum;
        }

        private boolean allSides(Predicate<BlockState> condition) {
            return sides.stream().map(level::getBlockState).allMatch(condition);
        }

        private boolean emptyChest(BlockState state) {
            return state.getValue(ChestBlock.TYPE) == ChestType.SINGLE && emptyContainer()
                    && level.getBlockEntity(center) instanceof Container;
        }

        private boolean emptyContainer() {
            var blockEntity = level.getBlockEntity(center);
            if (blockEntity instanceof BaseContainerBlockEntity container && container.isLocked()) return false;
            if (blockEntity instanceof RandomizableContainerBlockEntity chest && chest.getLootTable() != null) return false;
            return blockEntity == null || blockEntity instanceof Container container && container.isEmpty();
        }

        private Mutation replaceSides(String id) {
            Mutation mutation = new Mutation();
            mutation.changes.put(center, AIR);
            sides.forEach(p -> mutation.changes.put(p, block(id).defaultBlockState()));
            return mutation;
        }

        private Mutation brambles(BlockState state) {
            boolean cactus = state.is(Blocks.CACTUS);
            List<GrassperBlockEntity> held = cactus
                    ? heldByGrasspers(Items.BONE_MEAL, Items.BONE_MEAL, Items.BLAZE_POWDER, Items.BLAZE_POWDER)
                    : heldByGrasspers(Items.ENDER_PEARL, Items.ENDER_PEARL, Items.ENDER_PEARL, Items.ENDER_PEARL);
            if (held == null) return null;
            Mutation mutation = new Mutation();
            sides.forEach(p -> mutation.changes.put(p, AIR));
            for (int dy = 0; dy < (cactus ? 5 : 16); dy++) {
                BlockPos pos = center.above(dy);
                if (!loaded(pos) || !level.getBlockState(pos).is(state.getBlock())) break;
                mutation.changes.put(pos, block("bramble").defaultBlockState().setValue(com.witcheryport.block.BrambleBlock.WILD, cactus));
            }
            mutation.ingredients.addAll(held);
            return mutation;
        }

        private Mutation lilyMutation() {
            if (allSides(s -> s.is(block("witchsapling")) && s.getValue(WoodTypedBlock.WOOD_TYPE) == WitchWood.ALDER)) {
                Mob zombie = subject(EntityTypes.ZOMBIE);
                if (zombie != null) {
                    Mutation mutation = replaceSides("crittersnare");
                    mutation.sacrifices.add(zombie);
                    return mutation;
                }
            }
            List<GrassperBlockEntity> held = heldByGrasspers(ingredient("mutandisextremis"), ingredient("mutandisextremis"),
                    ingredient("mutandisextremis"), ingredient("attunedstonecharged"));
            if (held != null) {
                Mutation owl = fromSnares(held, Critter.BAT, EntityTypes.WOLF, WitcheryEntities.OWL.get());
                if (owl != null) return owl;
                Mutation toad = fromSnares(held, Critter.SLIME, EntityTypes.OCELOT, WitcheryEntities.TOAD.get());
                if (toad != null) return toad;
            }
            if (allSides(s -> s.is(block("mandrake")) && ((CropBlock) s.getBlock()).isMaxAge(s))) {
                return fusion("focusedwill", null, EntityTypes.CREEPER, WitcheryEntities.MANDRAKE.get());
            }
            if (allSides(s -> s.is(Blocks.COCOA) && s.getValue(CocoaBlock.AGE) == CocoaBlock.MAX_AGE)) {
                return fusion(null, WitcheryEntities.WINGEDMONKEY.get(), WitcheryEntities.OWL.get(), EntityTypes.WOLF);
            }
            return null;
        }

        private Mutation fromSnares(List<GrassperBlockEntity> held, Critter critter, EntityType<?> sacrifice, EntityType<? extends Mob> result) {
            List<BlockPos> trapped = sides.stream().filter(p -> snare(level.getBlockState(p), critter)).toList();
            Mob animal = trapped.size() >= 2 ? subject(sacrifice) : null;
            if (animal == null) return null;
            Mutation mutation = new Mutation();
            mutation.changes.put(center, AIR);
            trapped.forEach(p -> {
                mutation.changes.put(p, AIR);
                mutation.spawns.add(new Spawn(p, result));
            });
            mutation.ingredients.addAll(held);
            mutation.sacrifices.add(animal);
            return mutation;
        }

        private Mutation fusion(String catalyst, EntityType<? extends Mob> result, EntityType<?> first, EntityType<?> second) {
            List<GrassperBlockEntity> held = heldByGrasspers(ingredient("mutandisextremis"), ingredient("mutandisextremis"),
                    ingredient("attunedstonecharged"), catalyst == null ? Items.POPPY : ingredient(catalyst));
            if (held == null) return null;
            Mob a = subject(first);
            Mob b = subject(second);
            if (a == null || b == null) return null;
            Mutation mutation = result == null ? replaceSides("mindrake") : new Mutation();
            if (result != null) {
                mutation.changes.put(center, AIR);
                sides.forEach(p -> mutation.changes.put(p, AIR));
                mutation.spawns.add(new Spawn(center, result));
            }
            mutation.ingredients.addAll(held);
            mutation.sacrifices.add(a);
            mutation.sacrifices.add(b);
            return mutation;
        }

        private Mob subject(EntityType<?> type) {
            AABB area = new AABB(center.getX() - 1, center.getY() - 1, center.getZ() - 1,
                    center.getX() + 1, center.getY() + 2, center.getZ() + 1);
            return level.getEntitiesOfClass(Mob.class, area, mob -> mob.getType() == type && mob.isAlive()
                    && (!(mob instanceof TamableAnimal pet) || !pet.isTame()) && !mob.hasCustomName()
                    && !mob.isPassenger() && !mob.isVehicle()).stream().findFirst().orElse(null);
        }

        private List<GrassperBlockEntity> heldByGrasspers(Item... items) {
            var found = new ArrayList<GrassperBlockEntity>(items.length);
            for (Item item : items) {
                GrassperBlockEntity matching = null;
                for (BlockPos pos : corners) {
                    if (level.getBlockEntity(pos) instanceof GrassperBlockEntity plant && plant.getStack().is(item)
                            && !found.contains(plant)) {
                        matching = plant;
                        break;
                    }
                }
                if (matching == null) return null;
                found.add(matching);
            }
            return found;
        }

        private static boolean snare(BlockState state, Critter critter) {
            return state.is(block("crittersnare")) && state.getValue(CritterSnareBlock.CRITTER) == critter;
        }
    }

    private static boolean isLegacyRedFlower(BlockState state) {
        return state.is(Blocks.POPPY) || state.is(Blocks.BLUE_ORCHID) || state.is(Blocks.ALLIUM) || state.is(Blocks.AZURE_BLUET)
                || state.is(Blocks.RED_TULIP) || state.is(Blocks.ORANGE_TULIP) || state.is(Blocks.WHITE_TULIP)
                || state.is(Blocks.PINK_TULIP) || state.is(Blocks.OXEYE_DAISY);
    }
}
