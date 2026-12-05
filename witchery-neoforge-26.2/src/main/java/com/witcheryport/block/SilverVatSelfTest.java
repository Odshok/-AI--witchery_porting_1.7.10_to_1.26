package com.witcheryport.block;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.block.entity.SilverVatBlockEntity;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class SilverVatSelfTest {
    private SilverVatSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 24);
        BlockPos min = at.offset(-3, -2, -3);
        BlockPos max = at.offset(8, 2, 3);
        AABB area = AABB.encapsulatingFullBlocks(min, max);
        if (!level.hasChunksAt(min, max) || BlockPos.betweenClosedStream(min, max).anyMatch(pos -> !level.isEmptyBlock(pos))
                || !level.getEntities(null, area).isEmpty()) {
            source.sendFailure(Component.literal("Silver vat self-test needs loaded, empty sky at " + at.toShortString()));
            return 0;
        }
        var vatBlock = WitcheryBlocks.ALL.get("silvervat").get();
        var dust = WitcheryItems.ALL.get("ingredient_silverdust").get();
        FakePlayer user = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "SilverVatTest"));
        try {
            var vatRecipe = CraftingInput.of(3, 2, List.of(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.IRON_INGOT),
                    new ItemStack(Items.IRON_INGOT), new ItemStack(Items.FURNACE), new ItemStack(Items.IRON_INGOT)));
            check(craft(level, vatRecipe).is(vatBlock.asItem()), "the existing vat recipe still crafts a vat");

            var furnace = furnace(level, at.east());
            furnace.setItem(2, new ItemStack(Items.GOLD_INGOT, 32));
            level.setBlockAndUpdate(at, vatBlock.defaultBlockState());
            level.getBlockState(at).tick(level, at, level.getRandom());
            var vat = (SilverVatBlockEntity) level.getBlockEntity(at);
            for (int i = 0; i < 32; i++) furnace.setChanged();
            check(vat.isEmpty() && signal(level, at) == 0, "placing the vat by old gold or notifying repeatedly produces no dust");
            check(level.getBlockState(at).getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(Direction.EAST)), "the vat shows a spout toward the furnace");
            furnace.setItem(2, ItemStack.EMPTY);
            smelt(level, furnace, new ItemStack(Items.RAW_IRON, 4));
            check(furnace.getItem(2).is(Items.IRON_INGOT) && vat.isEmpty(), "new iron output is ignored");

            var above = furnace(level, at.above());
            smelt(level, above, new ItemStack(Items.RAW_GOLD, 16));
            check(above.getItem(2).getCount() == 16 && vat.isEmpty(), "gold above the vat is ignored");

            furnace.setItem(2, ItemStack.EMPTY);
            for (int batch = 0; batch < 4; batch++) {
                smelt(level, furnace, new ItemStack(Items.RAW_GOLD, 48));
                check(furnace.getItem(2).is(Items.GOLD_INGOT) && furnace.getItem(2).getCount() == 48, "the vat leaves all the smelted gold in the furnace");
                if (batch < 3) furnace.setItem(2, ItemStack.EMPTY);
            }
            int amount = vat.getItem(0).getCount();
            check(vat.getItem(0).is(dust) && amount >= 8 && amount <= 64 && signal(level, at) == 1 + 14 * amount / 64,
                    "repeated smelting collects usable silver dust and drives the comparator");
            for (int i = 0; i < 32; i++) furnace.setChanged();
            check(vat.getItem(0).getCount() == amount, "unchanged gold is never counted again");

            var swordGrid = new ArrayList<ItemStack>();
            for (int slot = 0; slot < 9; slot++) swordGrid.add(new ItemStack(slot == 4 ? Items.GOLDEN_SWORD : dust));
            check(craft(level, CraftingInput.of(3, 3, swordGrid)).is(WitcheryItems.ALL.get("silversword").get()),
                    "the collected item is the ingredient of the existing silver sword recipe");

            level.setBlockAndUpdate(at.east(), Blocks.AIR.defaultBlockState());
            check(!level.getBlockState(at).getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(Direction.EAST)), "removing the furnace removes the spout");

            level.setBlockAndUpdate(at.above(), Blocks.HOPPER.defaultBlockState());
            var inputHopper = (HopperBlockEntity) level.getBlockEntity(at.above());
            inputHopper.setItem(0, new ItemStack(Items.GOLD_INGOT));
            HopperBlockEntity.pushItemsTick(level, at.above(), level.getBlockState(at.above()), inputHopper);
            check(inputHopper.getItem(0).is(Items.GOLD_INGOT) && vat.getItem(0).getCount() == amount,
                    "a hopper cannot insert an ingot into the vat");

            BlockPos hopperPos = at.below();
            level.setBlockAndUpdate(hopperPos, Blocks.HOPPER.defaultBlockState());
            var hopper = (HopperBlockEntity) level.getBlockEntity(hopperPos);
            HopperBlockEntity.pushItemsTick(level, hopperPos, level.getBlockState(hopperPos), hopper);
            check(hopper.getItem(0).is(dust) && hopper.getItem(0).getCount() == 1 && vat.getItem(0).getCount() == amount - 1,
                    "a hopper beneath the vat extracts one dust");

            user.snapTo(Vec3.atBottomCenterOf(at.south()));
            var held = new ItemStack(Items.STICK);
            user.setItemInHand(InteractionHand.MAIN_HAND, held);
            var hit = new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false);
            level.getBlockState(at).useItemOn(held, level, user, InteractionHand.MAIN_HAND, hit);
            level.getBlockState(at).useItemOn(held, level, user, InteractionHand.MAIN_HAND, hit);
            check(vat.isEmpty() && signal(level, at) == 0 && held.getCount() == 1 && dustDrops(level, area) == amount - 1,
                    "a click ejects the whole remaining stack once and the comparator resets");

            vat.setItem(0, new ItemStack(dust, 64));
            var westFurnace = furnace(level, at.west());
            smelt(level, westFurnace, new ItemStack(Items.RAW_GOLD, 48));
            check(signal(level, at) == 15 && level.getBlockState(at).getValue(SilverVatBlock.DUST_PILES) == 8,
                    "more gold leaves the full vat at all eight piles and a full comparator signal");
            level.destroyBlock(at, true);
            check(dustDrops(level, area) == amount - 1 + 64, "breaking the full vat drops its inventory exactly once");
            String result = "Silver vat self-test passed in " + level.dimension().identifier();
            Witchery.LOGGER.info(result);
            source.sendSuccess(() -> Component.literal(result), false);
            return 1;
        } catch (RuntimeException error) {
            Witchery.LOGGER.error("Silver vat self-test FAILED", error);
            source.sendFailure(Component.literal("Silver vat self-test FAILED: " + error.getMessage()));
            return 0;
        } finally {
            user.discard();
            BlockPos.betweenClosedStream(min, max).filter(pos -> !level.isEmptyBlock(pos))
                    .forEach(pos -> level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState()));
            level.getEntitiesOfClass(ItemEntity.class, area).forEach(Entity::discard);
        }
    }

    private static AbstractFurnaceBlockEntity furnace(ServerLevel level, BlockPos pos) {
        level.setBlockAndUpdate(pos, Blocks.FURNACE.defaultBlockState());
        return (AbstractFurnaceBlockEntity) level.getBlockEntity(pos);
    }

    private static void smelt(ServerLevel level, AbstractFurnaceBlockEntity furnace, ItemStack ore) {
        int ticks = ore.getCount() * 200 + 1;
        furnace.setItem(0, ore);
        furnace.setItem(1, new ItemStack(Items.COAL, 8));
        BlockPos pos = furnace.getBlockPos();
        for (int tick = 0; tick < ticks; tick++) {
            AbstractFurnaceBlockEntity.serverTick(level, pos, level.getBlockState(pos), furnace);
        }
    }

    private static int signal(ServerLevel level, BlockPos at) {
        return level.getBlockState(at).getAnalogOutputSignal(level, at, Direction.NORTH);
    }

    private static int dustDrops(ServerLevel level, AABB area) {
        var dust = WitcheryItems.ALL.get("ingredient_silverdust").get();
        return level.getEntitiesOfClass(ItemEntity.class, area, item -> item.getItem().is(dust)).stream()
                .mapToInt(drop -> drop.getItem().getCount()).sum();
    }

    private static ItemStack craft(ServerLevel level, CraftingInput input) {
        return level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level)
                .map(recipe -> recipe.value().assemble(input)).orElse(ItemStack.EMPTY);
    }

    private static void check(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }
}
