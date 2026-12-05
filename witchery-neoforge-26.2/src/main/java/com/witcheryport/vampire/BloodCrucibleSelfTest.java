package com.witcheryport.vampire;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.block.BloodCrucibleBlock;
import com.witcheryport.entity.Vampire;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class BloodCrucibleSelfTest {
    private BloodCrucibleSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos bowl = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 36);
        BlockPos min = bowl.offset(-3, -1, -3);
        BlockPos max = bowl.offset(24, 2, 3);
        if (!level.hasChunksAt(min, max) || BlockPos.betweenClosedStream(min, max).anyMatch(pos -> !level.isEmptyBlock(pos))) {
            source.sendFailure(Component.literal("Blood crucible self-test needs loaded, empty sky at " + bowl.toShortString()));
            return 0;
        }

        var fixtures = new ArrayList<Entity>();
        FakePlayer user = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "CrucibleTest"));
        BlockPos bell = bowl.east(20);
        var clock = level.dimensionType().defaultClock().orElse(null);
        try {
            craft(level);
            level.setBlockAndUpdate(bowl, WitcheryBlocks.ALL.get("bloodcrucible").get().defaultBlockState());
            Vampirism.setLevel(user, 10);
            Vampirism.setBlood(user, 800);
            ItemStack bone = new ItemStack(Items.BONE, 2);
            use(level, bowl, user, bone);
            check(bone.getCount() == 2 && Vampirism.blood(user) == 800 && Vampirism.ultimateCharges(user) == 0,
                    "an empty crucible rejects the offer even with plenty of player blood");

            if (clock != null && level.dimensionType().hasSkyLight()) {
                var bellType = level.registryAccess().lookupOrThrow(Registries.POINT_OF_INTEREST_TYPE).getOrThrow(PoiTypes.MEETING);
                for (BlockPos floor : BlockPos.betweenClosed(min.atY(bowl.getY() - 1), max.atY(bowl.getY() - 1))) {
                    level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
                }
                level.setBlockAndUpdate(bell, Blocks.BELL.defaultBlockState());
                BlockPos distantBowl = bowl.east(5);
                level.setBlockAndUpdate(distantBowl, WitcheryBlocks.ALL.get("bloodcrucible").get().defaultBlockState());
                level.getPoiManager().add(bell, bellType);
                long oldTime = level.clockManager().getTotalTicks(clock);
                try {
                    level.clockManager().setTotalTicks(clock, oldTime - Math.floorMod(oldTime, 24000L) + 18000L);
                    hunt(level, bowl, bell, fixtures, 1);
                    use(level, bowl, user, bone);
                    check(bone.getCount() == 2 && Vampirism.ultimateCharges(user) == 0, "a quarter-full crucible rejects the offer");
                    for (int fill = 2; fill <= 4; fill++) hunt(level, bowl, bell, fixtures, fill);
                    hunt(level, bowl, bell, fixtures, 4);
                    check(fill(level, distantBowl) == 0, "a crucible seven blocks from the coffin receives nothing");
                } finally {
                    level.clockManager().setTotalTicks(clock, oldTime);
                }
            } else {
                level.setBlockAndUpdate(bowl, level.getBlockState(bowl).setValue(BloodCrucibleBlock.FILL, 4));
            }

            Vampirism.setLevel(user, 9);
            use(level, bowl, user, bone);
            check(bone.getCount() == 2 && fill(level, bowl) == 4 && Vampirism.ultimateCharges(user) == 0, "a level 9 vampire cannot use a full crucible");
            Vampirism.setLevel(user, 10);
            Vampirism.setBlood(user, 0);
            ItemStack stick = new ItemStack(Items.STICK);
            use(level, bowl, user, stick);
            check(stick.getCount() == 1 && fill(level, bowl) == 4 && Vampirism.ultimateCharges(user) == 0, "an unrelated offering leaves the full crucible intact");

            use(level, bowl, user, bone);
            check(bone.getCount() == 1 && fill(level, bowl) == 0 && Vampirism.blood(user) == 0
                    && Vampirism.ultimate(user) == Vampirism.ULTIMATE_FARM && Vampirism.ultimateCharges(user) == 5,
                    "a bone empties the crucible for five return charges even with zero personal blood");
            offerFull(level, bowl, user, "ingredient_artichoke", Vampirism.ULTIMATE_STORM);
            offerFull(level, bowl, user, "ingredient_batwool", Vampirism.ULTIMATE_SWARM);

            user.setGameMode(GameType.CREATIVE);
            ItemStack creativeOffering = new ItemStack(Items.BONE, 2);
            use(level, bowl, user, creativeOffering);
            check(creativeOffering.getCount() == 1 && fill(level, bowl) == 0
                    && Vampirism.ultimate(user) == Vampirism.ULTIMATE_FARM && Vampirism.ultimateCharges(user) == 5,
                    "a creative level 10 vampire can charge from an empty crucible with one offering");

            String result = "Blood crucible self-test passed in " + level.dimension().identifier();
            Witchery.LOGGER.info(result);
            source.sendSuccess(() -> Component.literal(result), false);
            return 1;
        } catch (RuntimeException error) {
            Witchery.LOGGER.error("Blood crucible self-test FAILED", error);
            source.sendFailure(Component.literal("Blood crucible self-test FAILED: " + error.getMessage()));
            return 0;
        } finally {
            fixtures.forEach(Entity::discard);
            user.discard();
            level.getPoiManager().remove(bell);
            BlockPos.betweenClosedStream(min, max).filter(pos -> !level.isEmptyBlock(pos))
                    .forEach(pos -> level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState()));
        }
    }

    private static void hunt(ServerLevel level, BlockPos bowl, BlockPos bell, List<Entity> fixtures, int expectedFill) {
        BlockPos home = bowl.west(2);
        Vampire vampire = WitcheryEntities.VAMPIRE.get().create(level, EntitySpawnReason.COMMAND);
        vampire.snapTo(Vec3.atBottomCenterOf(home));
        vampire.setCoffin(home);
        vampire.setNoAi(true);
        vampire.setNoGravity(true);
        vampire.setPersistenceRequired();
        fixtures.add(vampire);
        check(level.addFreshEntity(vampire), "spawn vampire fixture");

        var villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
        villager.snapTo(Vec3.atBottomCenterOf(bell.east(2)));
        villager.setNoAi(true);
        villager.setNoGravity(true);
        villager.setPersistenceRequired();
        fixtures.add(villager);
        check(level.addFreshEntity(villager), "spawn villager fixture");

        for (int tick = 0; tick < 510 && vampire.blockPosition().distSqr(bell) > 16; tick++) level.tickNonPassenger(vampire);
        check(vampire.blockPosition().distSqr(bell) <= 16, "the vampire visits a loaded village at night");
        int before = fill(level, bowl);
        for (int swing = 0; swing < 512 && vampire.blockPosition().distSqr(home) > 16; swing++) {
            vampire.doHurtTarget(level, villager);
            level.tickNonPassenger(vampire);
        }
        check(vampire.blockPosition().distSqr(home) <= 16 && fill(level, bowl) == expectedFill
                && Vampirism.villagerBlood(villager) == 150 && villager.getHealth() == villager.getMaxHealth(),
                "five nonlethal feeds empty 150 villager blood and return the vampire to fill one quarter (from " + before + ")");
        for (int tick = 0; tick < 15; tick++) level.tickNonPassenger(vampire);
        check(fill(level, bowl) == expectedFill, "remaining at home does not deposit the same hunt twice");
        vampire.discard();
        villager.discard();
    }

    private static int fill(ServerLevel level, BlockPos bowl) {
        return level.getBlockState(bowl).getValue(BloodCrucibleBlock.FILL);
    }

    private static void offerFull(ServerLevel level, BlockPos bowl, FakePlayer user, String item, int kind) {
        level.setBlockAndUpdate(bowl, level.getBlockState(bowl).setValue(BloodCrucibleBlock.FILL, 4));
        ItemStack offering = new ItemStack(WitcheryItems.ALL.get(item).get(), 2);
        use(level, bowl, user, offering);
        check(offering.getCount() == 1 && fill(level, bowl) == 0 && Vampirism.ultimate(user) == kind
                && Vampirism.ultimateCharges(user) == 5 && Vampirism.blood(user) == 0, item + " grants its matching ultimate");
    }

    private static void use(ServerLevel level, BlockPos bowl, FakePlayer user, ItemStack offering) {
        user.setItemInHand(InteractionHand.MAIN_HAND, offering);
        level.getBlockState(bowl).useItemOn(offering, level, user, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(bowl), Direction.UP, bowl, false));
    }

    private static void craft(ServerLevel level) {
        var input = CraftingInput.of(3, 2, List.of(new ItemStack(Items.STONE_BRICK_STAIRS), ItemStack.EMPTY, new ItemStack(Items.STONE_BRICK_STAIRS),
                new ItemStack(Items.STONE_BRICKS), new ItemStack(Items.STONE_BRICK_SLAB), new ItemStack(Items.STONE_BRICKS)));
        var result = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level)
                .map(recipe -> recipe.value().assemble(input)).orElse(ItemStack.EMPTY);
        check(result.is(WitcheryBlocks.ALL.get("bloodcrucible").get().asItem()) && result.getCount() == 1, "the stone brick recipe crafts one crucible");
    }

    private static void check(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }
}
