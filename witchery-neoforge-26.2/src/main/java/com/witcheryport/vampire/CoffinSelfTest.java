package com.witcheryport.vampire;

import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class CoffinSelfTest {
    private CoffinSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 28);
        BlockPos min = at.offset(-3, -1, -3);
        BlockPos max = at.offset(3, 2, 3);
        AABB area = AABB.encapsulatingFullBlocks(min, max);
        if (!level.hasChunksAt(min, max) || BlockPos.betweenClosedStream(min, max).anyMatch(pos -> !level.isEmptyBlock(pos))
                || !level.getEntities(null, area).isEmpty()) {
            source.sendFailure(Component.literal("Coffin self-test needs empty, loaded sky at " + at.toShortString()));
            return 0;
        }
        var coffin = WitcheryBlocks.ALL.get("coffinblock").get();
        var item = WitcheryItems.ALL.get("coffin").get();
        FakePlayer user = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "CoffinTest"));
        FakePlayer guest = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "CoffinGuest"));
        try {
            var bed = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace("blue_bed"));
            var recipe = CraftingInput.of(3, 3, List.of(new ItemStack(Items.OAK_PLANKS), new ItemStack(Items.BIRCH_PLANKS),
                    new ItemStack(Items.OAK_PLANKS), new ItemStack(Items.BIRCH_LOG), new ItemStack(bed),
                    new ItemStack(Items.OAK_LOG), new ItemStack(Items.OAK_LOG), new ItemStack(Items.BIRCH_LOG), new ItemStack(Items.OAK_LOG)));
            check(level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, recipe, level)
                    .map(result -> result.value().assemble(recipe).is(item)).orElse(false), "a bed, planks and logs craft a coffin");
            BlockPos head = at.north();
            user.snapTo(at.getX() - 0.5, at.getY(), at.getZ() + 0.5, 180, 0);
            guest.snapTo(at.getX() + 1.5, at.getY(), at.getZ() + 0.5, 180, 0);
            level.setBlockAndUpdate(at.below(), Blocks.STONE.defaultBlockState());
            ItemStack stack = new ItemStack(item, 3);
            user.setItemInHand(InteractionHand.MAIN_HAND, stack);
            check(!place(user, at).consumesAction() && level.isEmptyBlock(at) && stack.getCount() == 3,
                    "the far half needs its own support");
            level.setBlockAndUpdate(head.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(head, Blocks.STONE.defaultBlockState());
            check(!place(user, at).consumesAction() && level.isEmptyBlock(at) && stack.getCount() == 3,
                    "an occupied far cell leaves both the world and item in place");
            level.setBlockAndUpdate(head, Blocks.AIR.defaultBlockState());
            check(place(user, at).consumesAction() && stack.getCount() == 2 && level.getBlockState(at).is(coffin)
                    && level.getBlockState(head).is(coffin) && level.getBlockState(head).getValue(BedBlock.PART) == BedPart.HEAD,
                    "placement consumes one coffin and places the two halves in the facing direction");

            Vampirism.setLevel(user, 1);
            boolean daytime = level.dimension() == Level.OVERWORLD && level.isBrightOutside();
            if (daytime) {
                click(user, at, false);
                check(!user.isSleeping(), "a closed coffin refuses sleep");
            }
            level.setBlockAndUpdate(head.above(), Blocks.STONE.defaultBlockState());
            click(user, at, true);
            check(!level.getBlockState(at).getValue(CoffinBlock.OPEN), "an overhead block prevents opening");
            level.setBlockAndUpdate(head.above(), Blocks.AIR.defaultBlockState());
            click(user, head, true);
            check(level.getBlockState(at).getValue(CoffinBlock.OPEN) && level.getBlockState(head).getValue(CoffinBlock.OPEN),
                    "using the head opens both halves");
            if (daytime) {
                click(guest, head, false);
                check(!guest.isSleeping(), "an ordinary player cannot sleep there in daylight");
                click(user, at, false);
                check(user.getSleepingPos().filter(head::equals).isPresent()
                        && level.getBlockState(head).getValue(BedBlock.OCCUPIED) && !Vampirism.isInSunlight(user),
                        "the foot sends a vampire to the head to sleep safely");
                Vampirism.setLevel(guest, 1);
                click(guest, head, false);
                click(guest, at, true);
                check(!guest.isSleeping() && level.getBlockState(head).getValue(CoffinBlock.OPEN),
                        "an occupied coffin refuses a second sleeper and cannot be closed");
                user.stopSleepInBed(true, true);
                check(!level.getBlockState(head).getValue(BedBlock.OCCUPIED), "leaving the coffin clears occupancy");
                click(guest, head, false);
                check(guest.getSleepingPos().filter(head::equals).isPresent(), "the head starts sleep after the first vampire leaves");
                guest.stopSleepInBed(true, true);
            }

            level.destroyBlock(head, true);
            check(level.isEmptyBlock(at) && level.isEmptyBlock(head) && drops(level, area) == 1,
                    "breaking the head removes the pair and drops one coffin");
            user.snapTo(at.getX() - 0.5, at.getY(), at.getZ() + 0.5, 180, 0);
            user.setShiftKeyDown(false);
            user.setItemInHand(InteractionHand.MAIN_HAND, stack);
            check(place(user, at).consumesAction(), "the coffin can be placed again");
            level.destroyBlock(at, true);
            check(level.isEmptyBlock(at) && level.isEmptyBlock(head) && drops(level, area) == 2,
                    "breaking the foot also removes the pair and drops one coffin");
            String result = "Coffin self-test passed in " + level.dimension().identifier() + " (vampire daytime sleep: " + daytime + ")";
            Witchery.LOGGER.info(result);
            source.sendSuccess(() -> Component.literal(result), false);
            return 1;
        } catch (RuntimeException error) {
            Witchery.LOGGER.error("Coffin self-test FAILED", error);
            source.sendFailure(Component.literal("Coffin self-test FAILED: " + error.getMessage()));
            return 0;
        } finally {
            for (FakePlayer player : List.of(user, guest)) {
                if (player.isSleeping()) player.stopSleepInBed(true, true);
                player.discard();
            }
            BlockPos.betweenClosedStream(min, max).filter(pos -> !level.isEmptyBlock(pos))
                    .forEach(pos -> level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState()));
            level.getEntitiesOfClass(ItemEntity.class, area).forEach(ItemEntity::discard);
        }
    }

    private static net.minecraft.world.InteractionResult place(FakePlayer user, BlockPos pos) {
        var support = pos.below();
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, support, false);
        return user.getMainHandItem().useOn(new UseOnContext(user, InteractionHand.MAIN_HAND, hit));
    }

    private static void click(FakePlayer user, BlockPos pos, boolean sneaking) {
        user.setShiftKeyDown(sneaking);
        user.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        user.level().getBlockState(pos).useWithoutItem(user.level(), user,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
    }

    private static int drops(ServerLevel level, AABB area) {
        return level.getEntitiesOfClass(ItemEntity.class, area,
                drop -> drop.getItem().is(WitcheryItems.ALL.get("coffin").get())).size();
    }

    private static void check(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }
}
