package com.witcheryport.vampire;

import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;

public final class GarlicGarlandSelfTest {
    private GarlicGarlandSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 28);
        BlockPos min = at.offset(-2, -1, -2);
        BlockPos max = at.offset(2, 2, 2);
        AABB area = AABB.encapsulatingFullBlocks(min, max);
        if (!level.hasChunksAt(min, max) || BlockPos.betweenClosedStream(min, max).anyMatch(pos -> !level.isEmptyBlock(pos))
                || !level.getEntities(null, area).isEmpty()) {
            source.sendFailure(Component.literal("Garlic Garland self-test needs empty, loaded sky at " + at.toShortString()));
            return 0;
        }
        var garland = WitcheryBlocks.ALL.get("garlicgarland").get();
        var item = WitcheryItems.ALL.get("garlicgarland").get();
        var garlic = new ItemStack(WitcheryItems.ALL.get("garlic").get());
        var string = new ItemStack(Items.STRING);
        FakePlayer user = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "GarlandTest"));
        var vampire = WitcheryEntities.VAMPIRE.get().create(level, EntitySpawnReason.COMMAND);
        var villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
        try {
            var recipe = CraftingInput.of(3, 3, List.of(string, ItemStack.EMPTY, string, garlic, string, garlic, garlic, garlic, garlic));
            check(level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, recipe, level)
                    .map(result -> result.value().assemble(recipe).is(item)).orElse(false), "three string and five garlic craft a garland");
            user.setGameMode(GameType.SURVIVAL);
            user.snapTo(at.getX() - 2, at.getY(), at.getZ() - 2, 0, 0);
            ItemStack stack = new ItemStack(item, 6);
            user.setItemInHand(InteractionHand.MAIN_HAND, stack);
            level.setBlockAndUpdate(at.below(), Blocks.STONE.defaultBlockState());
            check(!place(user, at, Direction.UP) && stack.getCount() == 6, "a floor does not support a garland");
            level.removeBlock(at.below(), false);
            level.setBlockAndUpdate(at.south(), Blocks.GLASS_PANE.defaultBlockState());
            check(!place(user, at, Direction.NORTH) && level.isEmptyBlock(at) && stack.getCount() == 6,
                    "a pane without a sturdy face does not support a garland");
            level.removeBlock(at.south(), false);
            for (Direction side : Direction.Plane.HORIZONTAL) {
                var support = at.relative(side.getOpposite());
                level.setBlockAndUpdate(support, Blocks.STONE.defaultBlockState());
                check(place(user, at, side) && level.getBlockState(at).getValue(HorizontalDirectionalBlock.FACING) == side,
                        "the garland faces away from the clicked wall for " + side);
                level.destroyBlock(support, false);
                check(level.isEmptyBlock(at), "removing the wall drops the garland for " + side);
            }
            check(stack.getCount() == 2 && level.getEntitiesOfClass(ItemEntity.class, area,
                    drop -> drop.getItem().is(item)).size() == 4, "each attachment consumes one item and each support releases one");

            level.setBlockAndUpdate(at.south(), Blocks.STONE.defaultBlockState());
            check(place(user, at, Direction.NORTH), "the north-facing garland can be placed again");
            check(enter(villager, at).equals(Vec3.ZERO) && enter(user, at).equals(Vec3.ZERO),
                    "a villager and a human can enter without being pushed");
            check(enter(vampire, at).z < 0 && vampire.getDeltaMovement().y > 0, "a vampire mob is pushed back by the garland");
            Vampirism.setLevel(user, 1);
            check(enter(user, at).z < 0, "a survival vampire is pushed back");
            check(NeoForge.EVENT_BUS.post(new LeftClickBlock(user, at, Direction.NORTH, LeftClickBlock.Action.START)).isCanceled()
                    && user.isOnFire() && level.getBlockState(at).is(garland), "a survival vampire ignites when trying to break the garland");
            user.setGameMode(GameType.CREATIVE);
            check(enter(user, at).equals(Vec3.ZERO), "a creative vampire can enter");
            level.destroyBlock(at, false);
            check(enter(vampire, at).equals(Vec3.ZERO), "breaking the garland opens the passage");
            check(place(user, at, Direction.NORTH), "the garland can be rehung");
            level.destroyBlock(at.south(), false);
            check(level.isEmptyBlock(at) && enter(vampire, at).equals(Vec3.ZERO), "breaking the support opens the passage");
            String result = "Garlic Garland self-test passed in " + level.dimension().identifier();
            Witchery.LOGGER.info(result);
            source.sendSuccess(() -> Component.literal(result), false);
            return 1;
        } catch (RuntimeException error) {
            Witchery.LOGGER.error("Garlic Garland self-test FAILED", error);
            source.sendFailure(Component.literal("Garlic Garland self-test FAILED: " + error.getMessage()));
            return 0;
        } finally {
            user.discard();
            vampire.discard();
            villager.discard();
            BlockPos.betweenClosedStream(min, max).filter(pos -> !level.isEmptyBlock(pos)).forEach(pos -> level.removeBlock(pos, false));
            level.getEntitiesOfClass(ItemEntity.class, area).forEach(ItemEntity::discard);
        }
    }

    private static Vec3 enter(Entity entity, BlockPos pos) {
        Vec3 start = Vec3.atBottomCenterOf(pos).add(0, -0.5, -0.9);
        Vec3 movement = new Vec3(0, 0, 0.6);
        entity.setPos(start);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.move(MoverType.SELF, movement);
        check(entity.position().distanceToSqr(start.add(movement)) < 0.0001, "the garland has no solid collision");
        entity.applyEffectsFromBlocks(start, entity.position());
        return entity.getDeltaMovement();
    }

    private static boolean place(FakePlayer user, BlockPos at, Direction face) {
        BlockPos support = at.relative(face.getOpposite());
        var hit = new BlockHitResult(Vec3.atCenterOf(support).relative(face, 0.5), face, support, false);
        return user.getMainHandItem().useOn(new UseOnContext(user, InteractionHand.MAIN_HAND, hit)).consumesAction();
    }

    private static void check(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }
}
