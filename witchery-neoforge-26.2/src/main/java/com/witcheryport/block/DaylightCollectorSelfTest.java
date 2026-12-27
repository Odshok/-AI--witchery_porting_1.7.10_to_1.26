package com.witcheryport.block;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.entity.ThrownBrew;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryItems;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DaylightDetectorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class DaylightCollectorSelfTest {
    private DaylightCollectorSelfTest() {}

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition()).atY(level.getMaxY()-20);
        List<BlockPos> positions = List.of(at, at.north(), at.south(), at.east(), at.west(), at.above());
        if (positions.stream().anyMatch(p -> !level.isPositionEntityTicking(p) || !level.getBlockState(p).isAir())) {
            source.sendFailure(Component.literal("Daylight test requires loaded empty sky at " + at));
            return 0;
        }
        FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "DaylightTest"));
        player.snapTo(at.getX()+0.5, at.getY(), at.getZ()+0.5, 0, 0);
        AABB area = new AABB(at).inflate(2);
        List<String> failures = new ArrayList<>();
        Item sphere = WitcheryItems.ALL.get("ingredient_quartzsphere").get();
        Item grenade = WitcheryItems.ALL.get("sungrenade").get();
        Block collector = WitcheryBlocks.ALL.get("daylightcollector").get();
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false);
        try {
            check(craft(level, Items.GOLD_INGOT, Items.AIR, Items.GOLD_INGOT, Items.AIR, Items.REPEATER, Items.AIR,
                    Items.IRON_INGOT, Items.DAYLIGHT_DETECTOR, Items.IRON_INGOT).is(collector.asItem()), "collector recipe", failures);
            check(craft(level, Items.QUARTZ, Items.QUARTZ_BLOCK, Items.QUARTZ, Items.QUARTZ_BLOCK, Items.GLASS,
                    Items.QUARTZ_BLOCK, Items.QUARTZ, Items.QUARTZ_BLOCK, Items.QUARTZ).is(sphere), "sphere recipe", failures);
            level.setBlock(at, collector.defaultBlockState(), Block.UPDATE_ALL);
            check(charge(level, at) == 0, "empty default", failures);
            ItemStack wrong = new ItemStack(Items.STICK);
            level.getBlockState(at).useItemOn(wrong, level, player, InteractionHand.MAIN_HAND, hit);
            check(charge(level, at) == 0 && wrong.getCount() == 1, "wrong item rejected", failures);
            ItemStack input = new ItemStack(sphere, 2);
            player.setItemInHand(InteractionHand.OFF_HAND, input);
            level.getBlockState(at).useItemOn(input, level, player, InteractionHand.OFF_HAND, hit);
            check(charge(level, at) == 1 && input.getCount() == 1, "offhand consumes one", failures);
            sensor(level, at.above(), 2, false);
            check(charge(level, at) == 1, "vertical sensor ignored", failures);
            sensor(level, at.north(), 3, false);
            check(charge(level, at) == 1, "jump ignored", failures);
            sensor(level, at.south(), 2, false);
            check(charge(level, at) == 1, "first sensor takes precedence", failures);
            level.setBlock(at.south(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            sensor(level, at.north(), 2, true);
            check(charge(level, at) == 1, "inverted first sensor ignored", failures);
            level.setBlock(at.south(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            sensor(level, at.north(), 2, false);
            check(charge(level, at) == 2, "valid increment", failures);
            level.getBlockState(at).useWithoutItem(level, player, hit);
            check(charge(level, at) == 0 && count(level, area, sphere) == 1, "early retrieval", failures);
            level.getBlockState(at).useWithoutItem(level, player, hit);
            check(count(level, area, sphere) == 1, "repeat empty click does not drop", failures);
            clearItems(level, area);
            level.setBlock(at.north(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            player.getAbilities().instabuild = true;
            level.getBlockState(at).useItemOn(input, level, player, InteractionHand.MAIN_HAND, hit);
            check(input.isEmpty() && charge(level, at) == 1, "creative still consumes sphere", failures);
            level.setBlock(at.west(), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
            check(charge(level, at) == 1, "other redstone source ignored", failures);
            for (int power = 2; power <= 15; power++) {
                sensor(level, at.north(), power, false);
                check(charge(level, at) == power, "sequential power " + power, failures);
                level.updateNeighborsAt(at.north(), Blocks.DAYLIGHT_DETECTOR);
                check(charge(level, at) == power, "repeat power " + power, failures);
            }
            sensor(level, at.north(), 0, false);
            check(charge(level, at) == 15, "nightfall retains charge", failures);
            List<ItemStack> drops = level.getBlockState(at).getDrops(new LootParams.Builder(level)
                    .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(at))
                    .withParameter(LootContextParams.TOOL, new ItemStack(Items.DIAMOND_PICKAXE))
                    .withParameter(LootContextParams.BLOCK_STATE, level.getBlockState(at)));
            check(drops.size() == 1 && drops.getFirst().is(collector.asItem()) && drops.getFirst().getCount() == 1,
                    "breaking charged block drops only collector", failures);
            // A full inventory cannot swallow the output; the item is spawned at the player.
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                player.getInventory().setItem(i, new ItemStack(Items.COBBLESTONE, 64));
            }
            level.getBlockState(at).useWithoutItem(level, player, hit);
            check(charge(level, at) == 0 && count(level, area, grenade) == 1, "ready retrieval with full inventory", failures);
            level.getBlockState(at).useWithoutItem(level, player, hit);
            check(count(level, area, grenade) == 1, "no duplicate grenade", failures);
            verifyThrow(level, at, player, grenade, area, failures);
        } catch (RuntimeException error) {
            failures.add(error.toString());
            Witchery.LOGGER.error("Daylight collector test", error);
        } finally {
            clearItems(level, area);
            for (BlockPos p : positions) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        String message = failures.isEmpty() ? "Daylight collector self-test passed" : "Daylight collector self-test FAILED: " + String.join("; ", failures);
        Witchery.LOGGER.info(message);
        source.sendSuccess(() -> Component.literal(message), false);
        return failures.isEmpty() ? 1 : 0;
    }

    private static void verifyThrow(ServerLevel level, BlockPos at, FakePlayer player, Item grenade, AABB area, List<String> failures) {
        var outputs = level.getEntitiesOfClass(ItemEntity.class, area, e -> e.getItem().is(grenade));
        if (outputs.size() != 1) return;
        ItemStack thrown = outputs.getFirst().getItem().copy();
        outputs.getFirst().discard();
        player.getAbilities().instabuild = false;
        player.setItemInHand(InteractionHand.MAIN_HAND, thrown);
        var zombie = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
        zombie.snapTo(at.getX()+1.5, at.getY(), at.getZ()+0.5, 0, 0);
        zombie.setNoAi(true);
        zombie.setNoGravity(true);
        zombie.setPersistenceRequired();
        level.addFreshEntity(zombie);
        try {
            grenade.use(level, player, InteractionHand.MAIN_HAND);
            var projectiles = level.getEntitiesOfClass(ThrownBrew.class, area);
            check(thrown.isEmpty() && projectiles.size() == 1, "grenade use consumes output and spawns projectile", failures);
            for (ThrownBrew projectile : projectiles) {
                try {
                    projectile.setPos(at.getX()+0.5, at.getY()+2, at.getZ()+0.5);
                    projectile.setDeltaMovement(0, -2, 0);
                    projectile.tick();
                    check(projectile.isRemoved() && zombie.isOnFire(), "grenade impact ignites nearby undead", failures);
                } finally {
                    projectile.discard();
                }
            }
        } finally {
            zombie.discard();
            level.getEntitiesOfClass(ThrownBrew.class, area).forEach(ThrownBrew::discard);
        }
    }
    private static void sensor(ServerLevel level, BlockPos pos, int power, boolean inverted) {
        level.setBlock(pos, Blocks.DAYLIGHT_DETECTOR.defaultBlockState().setValue(DaylightDetectorBlock.POWER, power)
                .setValue(DaylightDetectorBlock.INVERTED, inverted), Block.UPDATE_ALL);
    }

    private static int charge(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getValue(DaylightCollectorBlock.CHARGE);
    }

    private static ItemStack craft(ServerLevel level, Item... items) {
        CraftingInput grid = CraftingInput.of(3, 3, java.util.Arrays.stream(items).map(ItemStack::new).toList());
        return level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, grid, level)
                .map(recipe -> recipe.value().assemble(grid)).orElse(ItemStack.EMPTY);
    }

    private static int count(ServerLevel level, AABB area, Item item) {
        return level.getEntitiesOfClass(ItemEntity.class, area, e -> e.getItem().is(item)).stream()
                .mapToInt(e -> e.getItem().getCount()).sum();
    }

    private static void clearItems(ServerLevel level, AABB area) {
        level.getEntitiesOfClass(ItemEntity.class, area).forEach(ItemEntity::discard);
    }

    private static void check(boolean condition, String message, List<String> failures) {
        if (!condition) failures.add(message);
    }
}
