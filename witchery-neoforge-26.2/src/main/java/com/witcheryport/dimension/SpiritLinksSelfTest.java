package com.witcheryport.dimension;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Config;
import com.witcheryport.Witchery;
import com.witcheryport.block.entity.PoppetShelfBlockEntity;
import com.witcheryport.infusion.Infusions;
import com.witcheryport.infusion.OtherwherePowers;
import com.witcheryport.item.PlayerCompassItem;
import com.witcheryport.item.PoppetItem;
import com.witcheryport.item.Taglocks;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryComponents.BoundEntity;
import com.witcheryport.registry.WitcheryDimensions;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.RiteRegistry;
import com.witcheryport.ritual.RitualStep;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.ServerChatEvent;

public final class SpiritLinksSelfTest {
    private static final BlockPos BASE = new BlockPos(104, 285, 8);
    private static final Vec3 START = Vec3.atBottomCenterOf(BASE);

    public static int run(CommandSourceStack source) {
        var home = source.getServer().overworld();
        var spirit = source.getServer().getLevel(WitcheryDimensions.SPIRIT_WORLD);
        var extra = source.getLevel();
        boolean custom = extra != spirit && extra != home && extra.dimension() != Level.END && extra.dimension() != Level.NETHER;
        if (spirit == null || !ready(home) || !ready(spirit) || custom && !ready(extra)) {
            source.sendFailure(Component.literal("Load and clear the test area around 104 285 8 in each world"));
            return 0;
        }
        boolean restricted = Config.RESTRICT_POPPET_SHELVES_TO_VANILLA_AND_SPIRIT_DIMENSIONS.get();
        shelf(spirit, home, true);
        if (custom) shelf(extra, home, !restricted);
        cotton(home, false);
        cotton(spirit, true);
        FakePlayer dreamer = player(spirit, "LinkDreamer");
        FakePlayer awake = player(home, "LinkAwake");
        try {
            dreamer.snapTo(START);
            awake.snapTo(START.add(8, 0, 0));
            spirit.addNewPlayer(dreamer);
            home.addNewPlayer(awake);
            compass(dreamer, awake);
            travel(dreamer, awake);
        } finally {
            for (var user : List.of(dreamer, awake)) {
                user.level().removePlayerImmediately(user, Entity.RemovalReason.DISCARDED);
            }
        }
        String result = "Spirit links self-test passed (restricted=" + restricted + ", custom shelf=" + custom + ")";
        Witchery.LOGGER.info(result);
        source.sendSuccess(() -> Component.literal(result), false);
        return 1;
    }

    private static boolean ready(ServerLevel level) {
        if (!level.hasChunksAt(BASE.offset(-6, 0, -6), BASE.offset(6, 0, 6))
                || !level.getEntitiesOfClass(Entity.class, new AABB(BASE).inflate(10)).isEmpty()) return false;
        for (var pos : BlockPos.betweenClosed(BASE.offset(-5, -2, -5), BASE.offset(5, 2, 5))) {
            if (!level.isEmptyBlock(pos)) return false;
        }
        return true;
    }

    private static FakePlayer player(ServerLevel level, String name) {
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), name)) {
            @Override
            public ServerPlayer teleport(TeleportTransition transition) {
                var result = super.teleport(transition);
                // A fake connection discards the position packet for same-level teleports.
                if (result == this && transition.newLevel() == level()) snapTo(transition.position());
                return result;
            }
        };
        player.setInvulnerable(false);
        player.connection.markClientLoaded();
        player.snapTo(START);
        return player;
    }

    private static void shelf(ServerLevel level, ServerLevel home, boolean protects) {
        var victim = player(home, "LinkOwner");
        try {
            level.setBlockAndUpdate(BASE, block("poppetshelf"));
            var shelf = (PoppetShelfBlockEntity) level.getBlockEntity(BASE);
            ItemStack fire = item(PoppetItem.Type.FIRE.id);
            Taglocks.set(fire, 1, binding(victim));
            shelf.setItem(0, fire);
            victim.setHealth(4);
            victim.hurtServer(home, home.damageSources().inFire(), 1);
            check(victim.getHealth() == 3 && !shelf.getItem(0).isEmpty(), "nonlethal fire");
            victim.invulnerableTime = 0;
            victim.hurtServer(home, home.damageSources().inFire(), 100);
            check(shelf.getItem(0).isEmpty() == protects && (protects
                    ? victim.getHealth() == 10 && victim.hasEffect(MobEffects.FIRE_RESISTANCE)
                    : !victim.isAlive()), "shelf in " + level.dimension());
        } finally {
            if (level.getBlockEntity(BASE) instanceof PoppetShelfBlockEntity shelf) shelf.clearContent();
            level.removeBlock(BASE, false);
        }
    }

    private static void cotton(ServerLevel level, boolean grows) {
        BlockState cotton = block("somniancotton");
        BlockState fluid = block("spiritflowing");
        var soil = BASE.below();
        var water = soil.east();
        var target = BASE.west();
        try {
            level.setBlockAndUpdate(soil, Blocks.DIRT.defaultBlockState());
            level.setBlockAndUpdate(BASE, cotton);
            level.setBlockAndUpdate(target.below(), Blocks.GRASS_BLOCK.defaultBlockState());
            level.setBlockAndUpdate(water.north(), fluid);
            ticks(level, cotton);
            check(level.isEmptyBlock(target), "diagonal source");
            level.setBlockAndUpdate(water.north(), Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(water, fluid.setValue(LiquidBlock.LEVEL, 1));
            ticks(level, cotton);
            check(level.isEmptyBlock(target), "flow without source");
            level.setBlockAndUpdate(water, fluid);
            ticks(level, cotton);
            check(level.getBlockState(target).is(cotton.getBlock()) == grows, "spread on grass in " + level.dimension());
            if (!grows) return;
            level.removeBlock(target, false);
            level.setBlockAndUpdate(target.below(), Blocks.FARMLAND.defaultBlockState());
            ticks(level, cotton);
            check(level.isEmptyBlock(target), "farmland");
            level.setBlockAndUpdate(target.below(), Blocks.DIRT.defaultBlockState());
            for (int i = 1; i <= 4; i++) {
                level.setBlockAndUpdate(soil.south(i), Blocks.DIRT.defaultBlockState());
                level.setBlockAndUpdate(BASE.south(i), cotton);
            }
            ticks(level, cotton);
            check(level.isEmptyBlock(target), "five plants including one four blocks away");
            level.removeBlock(BASE.south(4), false);
            level.removeBlock(soil.south(4), false);
            ticks(level, cotton);
            check(level.getBlockState(target).is(cotton.getBlock()), "fifth plant on dirt");
        } finally {
            // Clear plants before soil, and explicitly replace fluids (removeBlock preserves them).
            for (var origin : List.of(BASE, soil)) {
                for (var pos : BlockPos.betweenClosed(origin.offset(-1, 0, -1), origin.offset(1, 0, 4))) {
                    level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                }
            }
        }
    }

    private static void ticks(ServerLevel level, BlockState plant) {
        check(plant.isRandomlyTicking(), "cotton receives random ticks");
        var random = RandomSource.create(817);
        for (int i = 0; i < 512; i++) plant.randomTick(level, BASE, random);
    }

    private static void compass(FakePlayer dreamer, FakePlayer awake) {
        var compass = item("playercompass");
        Taglocks.set(compass, 1, binding(awake));
        dreamer.getInventory().setItem(0, compass);
        var ids = PlayerCompassItem.boundIn(dreamer);
        var targets = PlayerCompassItem.locate(dreamer, ids, 8);
        check(targets.size() == 1 && targets.getFirst().id().equals(awake.getUUID())
                && targets.getFirst().x() == awake.getX() && targets.getFirst().z() == awake.getZ(), "1:1 compass at range");
        check(PlayerCompassItem.locate(dreamer, ids, 7).isEmpty(), "range limit");
        check(PlayerCompassItem.locate(awake, Set.of(dreamer.getUUID()), 512).isEmpty(), "reverse compass");
    }

    private static void travel(FakePlayer dreamer, FakePlayer awake) {
        for (var user : List.of(dreamer, awake)) {
            var other = user == dreamer ? awake : dreamer;
            var point = GlobalPos.of(other.level().dimension(), BASE.south(4));
            var stone = item("ingredient_waystonebound");
            stone.set(WitcheryComponents.BOUND_LOCATION.get(), point);
            var linked = item("ingredient_waystonecreaturebound");
            Taglocks.set(linked, 1, binding(other));
            var kit = item("taglockkit");
            Taglocks.set(kit, 1, binding(other));
            var before = user.position();
            check(rite(user, 5, stone) == RitualStep.Result.ABORTED_REFUND, "coordinate stone");
            check(rite(user, 91, linked) == RitualStep.Result.ABORTED_REFUND, "creature stone");
            check(rite(user, 6, kit) == RitualStep.Result.ABORTED_REFUND, "summoning across worlds");
            Infusions.infuse(user, Infusions.OTHERWHERE, 100);
            user.setShiftKeyDown(true);
            user.setData(OtherwherePowers.RECALL, Optional.of(point));
            check(!OtherwherePowers.onRelease(user, 1), "solo recall");
            OtherwherePowers.onLeftClick(user, player(user.level(), "LinkGuest"));
            user.setShiftKeyDown(false);
            user.setItemSlot(EquipmentSlot.FEET, item("rubyslippers"));
            var drop = new ItemEntity(user.level(), user.getX(), user.getY(), user.getZ(), stone);
            try {
                check(user.level().addFreshEntity(drop), "waystone drop");
                String words = "There's no place like home";
                NeoForge.EVENT_BUS.post(new ServerChatEvent(user, words, Component.literal(words)));
                check(drop.isAlive() && Infusions.charges(user) == 100 && user.position().equals(before), "travel costs");
            } finally {
                drop.discard();
            }
        }
        var destination = GlobalPos.of(dreamer.level().dimension(), BASE.south(4));
        dreamer.setShiftKeyDown(true);
        dreamer.setData(OtherwherePowers.RECALL, Optional.of(destination));
        check(!OtherwherePowers.onRelease(dreamer, 1) && Infusions.charges(dreamer) == 100,
                "recall inside the Spirit World");
        dreamer.setShiftKeyDown(false);
        var kit = item("taglockkit");
        Taglocks.set(kit, 1, binding(dreamer));
        check(rite(dreamer, 6, kit) == RitualStep.Result.ABORTED_REFUND, "summoning inside the Spirit World");
        var local = item("ingredient_waystonebound");
        local.set(WitcheryComponents.BOUND_LOCATION.get(), destination);
        check(rite(dreamer, 5, local) == RitualStep.Result.COMPLETED
                && dreamer.blockPosition().equals(destination.pos()), "local stone");
    }

    private static RitualStep.Result rite(FakePlayer player, int id, ItemStack stack) {
        var recipe = RiteRegistry.all().stream().filter(r -> r.id() == id).findFirst().orElseThrow();
        var pos = player.blockPosition();
        var steps = recipe.createSteps(new AABB(pos).inflate(3));
        var ritual = new ActiveRitual(recipe, steps, player.getUUID(), 0);
        ritual.sacrificedItems().add(new RitualStep.SacrificedItem(stack, pos));
        return steps.getLast().run(player.level(), pos, 20, ritual);
    }

    private static BoundEntity binding(FakePlayer player) {
        return new BoundEntity(player.getUUID(), player.getGameProfile().name());
    }

    private static BlockState block(String id) {
        return WitcheryBlocks.ALL.get(id).get().defaultBlockState();
    }

    private static ItemStack item(String id) {
        return new ItemStack(WitcheryItems.ALL.get(id).get());
    }

    private static void check(boolean passed, String label) {
        if (!passed) throw new IllegalStateException("Spirit links failed: " + label);
    }
}
