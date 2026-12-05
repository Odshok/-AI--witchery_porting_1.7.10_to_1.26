package com.witcheryport.item;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.entity.HornedHuntsman;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.vampire.Vampirism;
import com.witcheryport.werewolf.WerewolfPlayer;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

/** {@code /witchery hunt selftest}: activates both items through their held-use ticks. */
public final class HuntSelfTest {
    private HuntSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos origin = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 24);
        AABB area = new AABB(origin).inflate(12);
        if (!level.hasChunksAt(origin.offset(-10, 0, -10), origin.offset(10, 0, 10))
                || !level.getEntitiesOfClass(ServerPlayer.class, area).isEmpty()
                || !level.getEntitiesOfClass(HornedHuntsman.class, area).isEmpty()) {
            source.sendFailure(Component.literal("Hunt self-test needs loaded chunks and an empty area near the top of the world"));
            return 0;
        }

        List<String> failures = new ArrayList<>();
        TestPlayer caller = new TestPlayer(level, "hunt_caller", origin);
        testToken(level, caller, failures);
        testHorn(level, origin, caller, area, failures);
        if (failures.isEmpty()) {
            Witchery.LOGGER.info("Hunt self-test: all checks passed");
            source.sendSuccess(() -> Component.literal("Hunt self-test: all checks passed"), false);
            return 1;
        }
        for (String failure : failures) {
            Witchery.LOGGER.error("Hunt self-test FAILED: {}", failure);
            source.sendFailure(Component.literal("Hunt self-test FAILED: " + failure));
        }
        return 0;
    }

    private static void testToken(ServerLevel level, TestPlayer player, List<String> failures) {
        Item token = WitcheryItems.ALL.get("wolftoken").get();
        ItemStack stack = new ItemStack(token);
        check(failures, "the wolf token uses a bow pose for 20 ticks and is a reusable epic item",
                token.getUseDuration(stack, player) == 20 && token.getUseAnimation(stack) == ItemUseAnimation.BOW
                        && stack.getRarity() == Rarity.EPIC && !stack.isDamageableItem() && stack.getMaxStackSize() == 1);
        player.begin(level, stack);
        player.hold(19);
        player.releaseUsingItem();
        check(failures, "releasing the token early changes neither level and sends no feedback",
                WerewolfPlayer.level(player) == 0 && Vampirism.level(player) == 0 && player.messages.isEmpty());
        player.begin(level, stack);
        player.hold(21);
        check(failures, "one completed hold raises only werewolf level once and sends feedback",
                WerewolfPlayer.level(player) == 1 && Vampirism.level(player) == 0 && player.messages.size() == 1);
        WerewolfPlayer.setLevel(player, 9);
        finishUse(level, player, stack, 20);
        check(failures, "the token raises werewolf level 9 to 10", WerewolfPlayer.level(player) == 10);
        finishUse(level, player, stack, 20);
        check(failures, "the token wraps werewolf level 10 to 0", WerewolfPlayer.level(player) == 0);

        WerewolfPlayer.setLevel(player, 3);
        player.setShiftKeyDown(true);
        player.messages.clear();
        finishUse(level, player, stack, 20);
        check(failures, "crouching raises only vampire level and sends feedback",
                Vampirism.level(player) == 1 && WerewolfPlayer.level(player) == 3 && player.messages.size() == 1);
        Vampirism.setLevel(player, 9);
        finishUse(level, player, stack, 20);
        check(failures, "the crouched token raises vampire level 9 to 10", Vampirism.level(player) == 10);
        finishUse(level, player, stack, 20);
        check(failures, "crouching wraps vampire level 10 to 0 and leaves the token intact",
                Vampirism.level(player) == 0 && WerewolfPlayer.level(player) == 3 && stack.is(token) && stack.getCount() == 1);
        WerewolfPlayer.setLevel(player, 0);
        player.setShiftKeyDown(false);
    }

    private static void testHorn(ServerLevel level, BlockPos origin, TestPlayer caller, AABB area, List<String> failures) {
        Item horn = WitcheryItems.ALL.get("hornofthehunt").get();
        ItemStack stack = new ItemStack(horn);
        check(failures, "the one-use horn uses a bow pose for 40 ticks",
                horn.getUseDuration(stack, caller) == 40 && horn.getUseAnimation(stack) == ItemUseAnimation.BOW
                        && stack.getMaxDamage() == 1);

        Map<BlockPos, BlockState> originals = new LinkedHashMap<>();
        GameRules rules = level.getGameRules();
        boolean oldGriefing = rules.get(GameRules.MOB_GRIEFING);
        TestPlayer bystander = new TestPlayer(level, "hunt_bystander", origin.offset(3, 1, 0));
        try {
            rules.set(GameRules.MOB_GRIEFING, false, level.getServer());
            finishUse(level, caller, stack, 40);
            check(failures, "a full hold with no valid ground spawns nothing and keeps the horn intact",
                    stack.is(horn) && stack.getDamageValue() == 0 && level.getEntitiesOfClass(HornedHuntsman.class, area).isEmpty());

            BlockPos callerSupport = origin.below();
            BlockPos occupiedSupport = origin.offset(3, 0, 0);
            BlockPos spawnSupport = origin.offset(5, 0, 0);
            for (BlockPos pos : List.of(callerSupport, occupiedSupport, spawnSupport)) {
                originals.put(pos, level.getBlockState(pos));
            }
            level.setBlockAndUpdate(callerSupport, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(occupiedSupport, Blocks.STONE.defaultBlockState());
            level.addNewPlayer(caller);
            level.addNewPlayer(bystander);
            finishUse(level, caller, stack, 40);
            boolean refused = stack.is(horn) && stack.getDamageValue() == 0 && level.getEntitiesOfClass(HornedHuntsman.class, area).isEmpty();
            check(failures, "an occupied platform cannot receive the huntsman", refused);
            if (!refused) {
                return;
            }

            level.setBlockAndUpdate(spawnSupport, Blocks.STONE.defaultBlockState());
            caller.begin(level, stack);
            caller.hold(39);
            caller.releaseUsingItem();
            check(failures, "releasing the horn early spawns nothing and keeps the horn",
                    stack.is(horn) && level.getEntitiesOfClass(HornedHuntsman.class, area).isEmpty());

            finishUse(level, caller, stack, 40);
            List<HornedHuntsman> summoned = level.getEntitiesOfClass(HornedHuntsman.class, area);
            check(failures, "the horn finds the only clear raised platform and breaks after spawning one persistent huntsman",
                    summoned.size() == 1 && stack.isEmpty() && summoned.getFirst().isPersistenceRequired()
                            && summoned.getFirst().blockPosition().equals(spawnSupport.above()));
            if (summoned.size() != 1) {
                return;
            }

            HornedHuntsman huntsman = summoned.getFirst();
            Vec3 spawn = huntsman.position();
            check(failures, "the huntsman initially targets the caller", huntsman.getTarget() == caller);
            check(failures, "the huntsman starts at a quarter health and resists hits",
                    huntsman.getHealth() == huntsman.getMaxHealth() / 4.0F
                            && !huntsman.hurtServer(level, huntsman.damageSources().generic(), 5.0F));
            for (int tick = 0; tick < 149; tick++) {
                huntsman.tick();
            }
            check(failures, "the huntsman keeps the caller over a closer player", huntsman.getTarget() == caller);
            check(failures, "the protected huntsman stays still, resists hits and does not attack the bystander",
                    huntsman.position().distanceToSqr(spawn) < 0.01
                            && !huntsman.hurtServer(level, huntsman.damageSources().generic(), 5.0F)
                            && bystander.getHealth() == bystander.getMaxHealth());

            huntsman.tick();
            check(failures, "the 150th tick ends protection against hits",
                    huntsman.hurtServer(level, huntsman.damageSources().generic(), 5.0F));
            check(failures, "the entrance explosion harms nearby players and honors mob griefing",
                    bystander.getHealth() < bystander.getMaxHealth() && level.getBlockState(spawnSupport).is(Blocks.STONE));
        } finally {
            level.getEntitiesOfClass(HornedHuntsman.class, area).forEach(Entity::discard);
            caller.discard();
            bystander.discard();
            originals.forEach(level::setBlockAndUpdate);
            rules.set(GameRules.MOB_GRIEFING, oldGriefing, level.getServer());
        }
    }

    private static void finishUse(ServerLevel level, TestPlayer player, ItemStack stack, int ticks) {
        player.begin(level, stack);
        player.hold(ticks);
    }

    private static void check(List<String> failures, String what, boolean ok) {
        if (!ok) {
            failures.add(what);
        }
    }

    private static final class TestPlayer extends FakePlayer {
        private final List<Component> messages = new ArrayList<>();

        private TestPlayer(ServerLevel level, String name, BlockPos pos) {
            super(level, new GameProfile(UUID.randomUUID(), name));
            snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0F, 0.0F);
            setInvulnerable(false);
            connection.markClientLoaded();
            setNoGravity(true);
        }

        @Override
        public void sendSystemMessage(Component message, boolean overlay) {
            messages.add(message);
        }

        private void begin(ServerLevel level, ItemStack stack) {
            setItemInHand(InteractionHand.MAIN_HAND, stack);
            stack.use(level, this, InteractionHand.MAIN_HAND);
        }

        private void hold(int ticks) {
            for (int tick = 0; tick < ticks && isUsingItem(); tick++) {
                updateUsingItem(getUseItem());
            }
        }
    }
}
