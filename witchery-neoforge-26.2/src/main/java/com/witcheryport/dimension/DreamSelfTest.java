package com.witcheryport.dimension;

import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.entity.SleepingBody;
import com.witcheryport.registry.WitcheryDimensions;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.ritual.RiteState;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Optional save/resume pair exercises the world's entity storage across a dedicated server restart. */
public final class DreamSelfTest {
    private static final BlockPos BED = new BlockPos(104, 291, 8);
    private static final List<String> EXPORTS = List.of("somniancotton", "ingredient_mellifluoushunger",
            "ingredient_brewflowingspirit", "ingredient_subduedspirit");
    private static final Identifier FIXTURE = Identifier.fromNamespaceAndPath(Witchery.MODID, "dream_selftest");
    private static final GameProfile PROFILE = new GameProfile(UUID.fromString("288d23b7-c2f7-40f3-aa95-e31a11a67ea4"), "DreamTester");

    private DreamSelfTest() {}

    public static int run(CommandSourceStack source, String mode) {
        ServerLevel home = source.getServer().overworld();
        ServerLevel spirit = source.getServer().getLevel(WitcheryDimensions.SPIRIT_WORLD);
        var storage = source.getServer().getCommandStorage();
        boolean resume = "resume".equals(mode);
        if (spirit == null || !ready(home) || !ready(spirit) || resume == storage.get(FIXTURE).isEmpty()
                || home.getEntity(PROFILE.id()) != null || spirit.getEntity(PROFILE.id()) != null) {
            source.sendFailure(Component.literal("Dream test requires loaded empty 104 290 8 in both worlds and matching save/resume state"));
            return 0;
        }
        FakePlayer user = null;
        boolean leaveBody = resume;
        try {
            home.setBlockAndUpdate(BED.below(), Blocks.STONE.defaultBlockState());
            spirit.setBlockAndUpdate(BED.below(), Blocks.STONE.defaultBlockState());
            CompoundTag saved;
            if (resume) {
                saved = storage.get(FIXTURE);
            } else {
                check(bodies(home).isEmpty(), "body already present");
                user = player(home);
                user.getInventory().setItem(3, new ItemStack(Items.DIAMOND, 7));
                user.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                user.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
                user.getInventory().setItem(4, new ItemStack(item("icyneedle"), 3));
                user.getInventory().setItem(5, new ItemStack(item("mutandis"), 2));
                user.getInventory().setItem(6, new ItemStack(item("mutandisextremis")));
                user.setHealth(14);
                user.getFoodData().setFoodLevel(12);
                consume(user, "brewsleep");
                check(user.level() == spirit && bodies(home).size() == 1, "brew did not leave one body");
                check(bodies(home).getFirst().getHealth() == 14 && bodies(home).getFirst().belongsTo(user), "owner and body health");
                check(count(user, Items.DIAMOND) == 0 && count(user, Items.IRON_HELMET) == 0 && count(user, Items.SHIELD) == 0
                        && count(user, item("mutandisextremis")) == 0 && count(user, item("mutandis")) == 2
                        && count(user, item("icyneedle")) == 3, "items crossing into dream");
                user.getInventory().setItem(8, new ItemStack(Items.EMERALD, 9));
                user.getInventory().setItem(9, new ItemStack(item("disturbedcotton"), 4));
                for (int i = 0; i < EXPORTS.size(); i++) {
                    user.getInventory().setItem(10 + i, new ItemStack(WitcheryItems.ALL.get(EXPORTS.get(i)).get()));
                }
                consume(user, "brewsleep");
                check(user.level() == spirit && bodies(home).size() == 1, "nested dream");
                user.setHealth(6);
                user.getFoodData().setFoodLevel(2);
                var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, spirit.registryAccess());
                user.saveWithoutId(out);
                saved = out.buildResult();
                disconnect(user);
                user = null;
                var body = bodies(home).getFirst();
                body.hurtServer(home, home.damageSources().generic(), 100);
                check(body.isAlive() && body.getHealth() == 14, "offline body damage");
                if ("save".equals(mode)) {
                    storage.set(FIXTURE, saved);
                    leaveBody = true;
                    source.sendSuccess(() -> Component.literal("Dream fixture saved; restart and run dreamtest resume"), true);
                    return 1;
                }
            }

            user = player(spirit);
            user.load(TagValueInput.create(ProblemReporter.DISCARDING, spirit.registryAccess(), saved));
            spirit.addNewPlayer(user);
            NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(user));
            tick(user);
            check(user.level() == spirit && count(user, Items.EMERALD) == 9 && bodies(home).size() == 1
                    && bodies(home).getFirst().belongsTo(user), "reconnected dreamer and body");
            if (resume) {
                storage.set(FIXTURE, new CompoundTag());
                leaveBody = false;
            }
            int slot = user.getInventory().findSlotMatchingItem(new ItemStack(item("icyneedle")));
            check(slot >= 0, "missing needle");
            user.getInventory().setSelectedSlot(slot);
            user.getMainHandItem().use(spirit, user, InteractionHand.MAIN_HAND);
            tick(user);
            user.getInventory().setSelectedSlot(0);
            check(user.level() == home && bodies(home).isEmpty() && user.blockPosition().equals(BED), "needle awakening");
            check(user.getHealth() == 14 && user.getFoodData().getFoodLevel() == 12, "waking health and hunger");
            exports(user, 1);
            check(count(user, Items.DIAMOND) == 7 && count(user, Items.EMERALD) == 0 && count(user, item("icyneedle")) == 2
                    && count(user, item("disturbedcotton")) == 4 && count(user, item("mutandis")) == 0
                    && user.getOffhandItem().is(Items.SHIELD) && user.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET)
                    && count(user, item("brewsleep")) == 0, "waking slots and transfer counts");
            consume(user, "sleepingapple");
            exports(user, 0);
            check(user.level() == spirit && user.getHealth() == 10 && user.getFoodData().getFoodLevel() == 18
                    && count(user, Items.EMERALD) == 9 && count(user, item("mutandis")) == 2
                    && count(user, item("disturbedcotton")) == 0, "apple and second dream");
            user.hasChangedDimension();
            user.connection.markClientLoaded();
            user.setInvulnerable(false);
            user.hurtServer(spirit, spirit.damageSources().generic(), 2);
            tick(user);
            check(user.getHealth() == 8 && user.level() == spirit, "nonlethal dream damage");
            user.invulnerableTime = 0;
            user.hurtServer(spirit, spirit.damageSources().generic(), 1000);
            tick(user);
            check(user.isAlive() && user.level() == home && count(user, Items.DIAMOND) == 7 && bodies(home).isEmpty(), "lethal dream damage");
            consume(user, "brewsleep");
            check(count(user, Items.EMERALD) == 9 && bodies(home).size() == 1, "dream inventory after lethal damage");
            bodies(home).getFirst().hurtServer(home, home.damageSources().generic(), 1000);
            tick(user);
            check(user.isAlive() && user.level() == home && bodies(home).isEmpty(), "body death did not wake owner");
            check(count(user, Items.DIAMOND) == 7, "diamonds after body death");
            check(count(user, item("icyneedle")) == 2, "needles after body death");
            check(count(user, item("disturbedcotton")) == 4, "cotton after body death");
            exports(user, 1);
            consume(user, "brewsleep");
            user.setData(RiteState.MANIFEST, 150);
            SpiritManifestation.enter(user);
            check(user.level() == home && Dreaming.ghost(user) && count(user, Items.EMERALD) == 0, "manifested dreamer");
            consume(user, "brewsleep");
            check(user.level() == home && bodies(home).size() == 1 && Dreaming.ghost(user), "ghost fell asleep");
            bodies(home).getFirst().hurtServer(home, home.damageSources().generic(), 1000);
            tick(user);
            check(user.level() == home && !Dreaming.ghost(user) && bodies(home).isEmpty()
                    && count(user, Items.DIAMOND) == 7 && count(user, item("icyneedle")) == 2, "ghost body death");
            consume(user, "brewsleep");
            check(user.level() == spirit && count(user, Items.EMERALD) == 9, "inventory after manifestation");
            bodies(home).getFirst().hurtServer(home, home.damageSources().generic(), 1000);
            tick(user);
            exports(user, 1);
            source.sendSuccess(() -> Component.literal("Dream self-test passed (" + mode + ")"), true);
            return 1;
        } catch (RuntimeException ex) {
            Witchery.LOGGER.error("Dream self-test", ex);
            source.sendFailure(Component.literal("Dream self-test failed: " + ex));
            return 0;
        } finally {
            if (user != null) disconnect(user);
            if (!leaveBody) bodies(home).forEach(Entity::discard);
            home.setBlockAndUpdate(BED.below(), Blocks.AIR.defaultBlockState());
            spirit.setBlockAndUpdate(BED.below(), Blocks.AIR.defaultBlockState());
        }
    }

    private static boolean ready(ServerLevel level) {
        return level.isPositionEntityTicking(BED) && level.isEmptyBlock(BED.below())
                && level.isEmptyBlock(BED) && level.isEmptyBlock(BED.above());
    }

    private static FakePlayer player(ServerLevel level) {
        FakePlayer user = new FakePlayer(level, PROFILE);
        user.setInvulnerable(false);
        user.setPos(Vec3.atBottomCenterOf(BED));
        user.connection.markClientLoaded();
        user.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        return user;
    }

    private static List<SleepingBody> bodies(ServerLevel home) {
        return home.getEntitiesOfClass(SleepingBody.class, new AABB(BED).inflate(2), body -> PROFILE.id().equals(body.owner()));
    }

    private static void disconnect(FakePlayer user) {
        user.level().removePlayerImmediately(user, Entity.RemovalReason.UNLOADED_WITH_PLAYER);
    }

    static void tick(FakePlayer user) {
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(user));
    }

    static void consume(FakePlayer user, String name) {
        ItemStack stack = new ItemStack(item(name));
        // A transfer can put a needle or cotton in the previously selected slot.
        user.getInventory().addAndPickItem(stack);
        user.setItemInHand(InteractionHand.MAIN_HAND, stack.finishUsingItem(user.level(), user));
        tick(user);
    }

    private static void exports(FakePlayer user, int expected) {
        for (String id : EXPORTS) check(count(user, WitcheryItems.ALL.get(id).get()) == expected, "transfer " + id);
    }

    private static Item item(String name) {
        return WitcheryItems.ALL.get("ingredient_" + name).get();
    }

    private static int count(FakePlayer user, Item item) {
        return user.getInventory().countItem(item);
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new IllegalStateException(message);
    }
}
