package com.witcheryport.werewolf;

import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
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
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public final class WolfAltarSelfTest {
    private WolfAltarSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 28);
        AABB area = new AABB(at).inflate(3);
        if (!level.hasChunksAt(at.offset(-3, 0, -3), at.offset(3, 0, 3)) || !level.isEmptyBlock(at)
                || !level.getEntitiesOfClass(ItemEntity.class, area).isEmpty()) {
            source.sendFailure(Component.literal("Wolf altar self-test needs empty, loaded sky at " + at.toShortString()));
            return 0;
        }
        var altar = WitcheryBlocks.ALL.get("wolfaltar").get().defaultBlockState();
        FakePlayer user = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "WolfAltarTest"));
        user.snapTo(Vec3.atBottomCenterOf(at.south(2)));
        try {
            level.setBlockAndUpdate(at, altar);
            var gold = new ItemStack(Items.GOLD_INGOT, 4);
            click(user, at, gold);
            check(user.hasEffect(MobEffects.SLOWNESS) && gold.getCount() == 4 && drops(level, area, "mooncharm") == 0,
                    "the altar rebukes a human and leaves their gold");
            WerewolfPlayer.setLevel(user, 1);
            var shortOffer = new ItemStack(Items.GOLD_INGOT, 2);
            click(user, at, shortOffer);
            check(shortOffer.getCount() == 2 && WerewolfPlayer.level(user) == 1, "an incomplete offering preserves the items and level");
            click(user, at, gold);
            check(gold.getCount() == 1 && WerewolfPlayer.level(user) == 2 && drops(level, area, "mooncharm") == 1,
                    "three gold grant the first charm and level two");
            click(user, at, new ItemStack(Items.GOLD_INGOT, 3));
            check(WerewolfPlayer.level(user) == 2 && drops(level, area, "mooncharm") == 2, "repeat gold buys a charm and leaves the level");
            click(user, at, new ItemStack(Items.COOKED_MUTTON, 30));
            check(WerewolfPlayer.level(user) == 2, "cooked meat does not count towards the raw mutton offering");
            var meat = new ItemStack(Items.MUTTON, 31);
            click(user, at, meat);
            check(meat.getCount() == 1 && WerewolfPlayer.level(user) == 3, "thirty raw mutton advance to level three");
            var tongues = new ItemStack(WitcheryItems.ALL.get("ingredient_dogtongue").get(), 11);
            click(user, at, tongues);
            check(tongues.getCount() == 1 && WerewolfPlayer.level(user) == 4, "ten tongues advance to level four");
            var huntsman = WitcheryEntities.HORNEDHUNTSMAN.get().create(level, EntitySpawnReason.COMMAND);
            check(huntsman != null, "the Huntsman fixture is available");
            kill(user, huntsman);
            click(user, at, ItemStack.EMPTY);
            var codec = WerewolfPlayer.State.CODEC.codec();
            var saved = codec.encodeStart(JsonOps.INSTANCE, WerewolfPlayer.get(user)).getOrThrow();
            user.removeData(WerewolfPlayer.STATE.get());
            user.setData(WerewolfPlayer.STATE.get(), codec.parse(JsonOps.INSTANCE, saved).getOrThrow());
            click(user, at, ItemStack.EMPTY);
            check(drops(level, area, "hornofthehunt") == 1 && WerewolfPlayer.level(user) == 4,
                    "starting the trial grants one horn, and saving its state preserves the trial without another horn");
            kill(user, huntsman);
            click(user, at, ItemStack.EMPTY);
            check(WerewolfPlayer.level(user) == 5, "returning after the Huntsman's defeat unlocks level five");
            huntsman.discard();

            var zombie = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
            check(zombie != null, "the hostile creature fixture is available");
            click(user, at, ItemStack.EMPTY);
            for (int i = 0; i < 10; i++) kill(user, zombie);
            WerewolfPlayer.setForm(user, WerewolfPlayer.FORM_WOLF);
            user.setOnGround(true);
            kill(user, zombie);
            user.setOnGround(false);
            for (int i = 0; i < 9; i++) kill(user, zombie);
            click(user, at, ItemStack.EMPTY);
            check(WerewolfPlayer.level(user) == 5, "human and grounded kills do not count for the ten jumping kills");
            kill(user, zombie);
            click(user, at, ItemStack.EMPTY);
            check(WerewolfPlayer.level(user) == 6, "ten hostile kills in midair in wolf form unlock level six");
            zombie.discard();

            boolean night = level.isDarkOutside();
            if (night) {
                click(user, at, ItemStack.EMPTY);
                for (int i = 0; i < 15; i++) {
                    user.snapTo(at.getX() + i * 16.0, at.getY(), at.getZ(), 0, 0);
                    WerewolfEvents.howl(user);
                    WerewolfEvents.howl(user);
                }
                click(user, at, ItemStack.EMPTY);
                check(WerewolfPlayer.level(user) == 6, "howling twice in the same chunk gives only one visit");
                user.snapTo(at.getX() + 240.0, at.getY(), at.getZ(), 0, 0);
                WerewolfEvents.howl(user);
                click(user, at, ItemStack.EMPTY);
                check(WerewolfPlayer.level(user) == 7, "the sixteenth distinct nighttime howl unlocks level seven");
            } else {
                WerewolfPlayer.setLevel(user, 7);
            }
            user.snapTo(Vec3.atBottomCenterOf(at.south(2)));
            click(user, at, ItemStack.EMPTY);
            int tamed = 0;
            for (int i = 0; i < 100 && tamed < 6; i++) {
                Wolf wolf = EntityTypes.WOLF.create(level, EntitySpawnReason.COMMAND);
                check(wolf != null, "the wild wolf fixture is available");
                wolf.getRandom().setSeed(i);
                wolf.snapTo(Vec3.atBottomCenterOf(at.east()));
                NeoForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(user, InteractionHand.MAIN_HAND, wolf, Vec3.ZERO));
                if (wolf.isOwnedBy(user)) tamed++;
                wolf.discard();
            }
            click(user, at, ItemStack.EMPTY);
            check(tamed == 6 && WerewolfPlayer.level(user) == 8, "befriending six wild wolves by hand unlocks level eight");

            var piglin = EntityTypes.ZOMBIFIED_PIGLIN.create(level, EntitySpawnReason.COMMAND);
            check(piglin != null, "the zombified piglin fixture is available");
            click(user, at, ItemStack.EMPTY);
            kill(user, piglin);
            WerewolfPlayer.setForm(user, WerewolfPlayer.FORM_WOLFMAN);
            for (int i = 0; i < 29; i++) kill(user, piglin);
            click(user, at, ItemStack.EMPTY);
            check(WerewolfPlayer.level(user) == 8, "a wolf-form piglin kill does not count");
            kill(user, piglin);
            click(user, at, ItemStack.EMPTY);
            check(WerewolfPlayer.level(user) == 9, "thirty zombified piglins in wolfman form unlock level nine");
            piglin.discard();

            var villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
            check(villager != null, "the villager fixture is available");
            click(user, at, ItemStack.EMPTY);
            kill(user, villager);
            click(user, at, ItemStack.EMPTY);
            check(WerewolfPlayer.level(user) == 9, "the final trial requires wolf form");
            WerewolfPlayer.setForm(user, WerewolfPlayer.FORM_WOLF);
            kill(user, villager);
            click(user, at, ItemStack.EMPTY);
            check(WerewolfPlayer.level(user) == 10, "a villager killed as a wolf fulfills the final trial");
            villager.discard();

            String result = "Wolf altar self-test passed in " + level.dimension().identifier() + " (nighttime howl trial: " + night + ")";
            Witchery.LOGGER.info(result);
            source.sendSuccess(() -> Component.literal(result), false);
            return 1;
        } catch (RuntimeException error) {
            Witchery.LOGGER.error("Wolf altar self-test FAILED", error);
            source.sendFailure(Component.literal("Wolf altar self-test FAILED: " + error.getMessage()));
            return 0;
        } finally {
            user.discard();
            level.getEntitiesOfClass(ItemEntity.class, area).forEach(ItemEntity::discard);
            level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        }
    }

    private static void click(FakePlayer user, BlockPos pos, ItemStack stack) {
        user.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var level = user.level();
        var state = level.getBlockState(pos);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        if (stack.isEmpty()) state.useWithoutItem(level, user, hit);
        else state.useItemOn(stack, level, user, InteractionHand.MAIN_HAND, hit);
    }

    private static void kill(FakePlayer user, LivingEntity target) {
        NeoForge.EVENT_BUS.post(new LivingDeathEvent(target, user.damageSources().playerAttack(user)));
    }

    private static int drops(ServerLevel level, AABB area, String item) {
        return level.getEntitiesOfClass(ItemEntity.class, area, drop -> drop.getItem().is(WitcheryItems.ALL.get(item).get())).size();
    }

    private static void check(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }
}
