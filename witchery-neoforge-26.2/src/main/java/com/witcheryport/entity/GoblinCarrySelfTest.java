package com.witcheryport.entity;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryEntities;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Exercises real leashed navigation, inventory transfers and component-preserving equipment. */
@EventBusSubscriber(modid = Witchery.MODID)
public final class GoblinCarrySelfTest {
    private static final String TAG = "witchery_carry_fixture";
    private static final Component LABEL = Component.literal("Carry selftest cargo");
    private static final Component PICKAXE = Component.literal("Carry selftest pickaxe");
    private static final List<Run> RUNS = new ArrayList<>();

    private GoblinCarrySelfTest() {}

    public static int run(CommandSourceStack source, String mode) {
        var level = source.getLevel();
        var pad = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 24);
        var from = pad.offset(-8, 0, -6);
        var to = pad.offset(8, 4, 6);
        if (!level.hasChunksAt(from, to) || !level.isPositionEntityTicking(pad)
                || RUNS.stream().anyMatch(run -> run.level == level)) {
            source.sendFailure(Component.literal("Goblin carry needs an isolated loaded ticking area"));
            return 0;
        }
        if (!mode.equals("resume") && BlockPos.betweenClosedStream(from, to).anyMatch(pos -> !level.isEmptyBlock(pos))) {
            source.sendFailure(Component.literal("Goblin carry needs an empty sky fixture"));
            return 0;
        }
        Run run = new Run(source, pad, from, to, mode);
        try {
            run.setup();
            RUNS.add(run);
            source.sendSuccess(() -> Component.literal("Goblin carry " + mode + " scheduled"), true);
            return 1;
        } catch (RuntimeException error) {
            run.finish(error);
            return 0;
        }
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        var iterator = RUNS.iterator();
        while (iterator.hasNext()) {
            Run run = iterator.next();
            if (run.source.getServer() != event.getServer()) continue;
            try {
                if (!run.tick()) continue;
                run.finish(null);
            } catch (RuntimeException error) {
                run.finish(error);
            }
            iterator.remove();
        }
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent event) {
        RUNS.removeIf(run -> run.source.getServer() == event.getServer());
    }

    private static final class Run {
        final CommandSourceStack source;
        final ServerLevel level;
        final BlockPos pad, from, to, knotPos;
        BlockPos chestPos;
        final AABB area;
        final String mode;
        final List<Goblin> goblins = new ArrayList<>();
        LeashFenceKnotEntity knot;
        ChestBlockEntity chest;
        Goblin carrier;
        Vec3 departure;
        int phase, ticks;
        boolean saved;

        Run(CommandSourceStack source, BlockPos pad, BlockPos from, BlockPos to, String mode) {
            this.source = source;
            level = source.getLevel();
            this.pad = pad;
            this.from = from;
            this.to = to;
            this.mode = mode;
            area = AABB.encapsulatingFullBlocks(from, to).inflate(1);
            chestPos = pad.offset(4, 1, 0);
            knotPos = pad.offset(0, 1, 1);
        }

        void setup() {
            if (mode.equals("resume")) {
                goblins.addAll(level.getEntitiesOfClass(Goblin.class, area, g -> g.entityTags().contains(TAG)));
                check(goblins.size() == 1, "saved goblin missing or duplicated");
                carrier = goblins.getFirst();
                check(named(carrier.getMainHandItem(), LABEL) && carrier.getMainHandItem().getCount() == 12, "cargo lost or changed during restart");
                check(level.getBlockState(knotPos).is(Blocks.OAK_FENCE), "saved knot missing");
                knot = LeashFenceKnotEntity.getOrCreateKnot(level, knotPos);
                check(carrier.getLeashHolder() == knot, "saved leash missing");
                source.sendSuccess(() -> Component.literal("Goblin carry resumed UUID=" + carrier.getUUID()), true);
                chest = (ChestBlockEntity)level.getBlockEntity(chestPos);
                check(chest != null && chestCount() == 0, "saved destination is missing or already filled");
                carrier.setNoAi(false);
                phase = 7;
                return;
            }
            for (BlockPos pos : BlockPos.betweenClosed(from, to.atY(pad.getY()))) level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(knotPos, Blocks.OAK_FENCE.defaultBlockState());
            knot = LeashFenceKnotEntity.getOrCreateKnot(level, knotPos);
            Goblin first = spawn(pad.offset(-1, 1, 0));
            if (mode.equals("save")) {
                placeChest(false);
                dropCargo(pad.offset(-4, 1, 0), 12);
                phase = 6;
                return;
            }
            spawn(pad.offset(1, 1, 0));
            exerciseInteraction(first);
            placeChest(false);
            first.holdCargo(new ItemStack(Items.IRON_PICKAXE));
            phase = -1;
        }

        Goblin spawn(BlockPos pos) {
            Goblin goblin = new Goblin(WitcheryEntities.GOBLIN.get(), level);
            goblin.snapTo(Vec3.atBottomCenterOf(pos));
            goblin.setPersistenceRequired();
            goblin.addTag(TAG);
            check(level.addFreshEntity(goblin), "goblin spawn failed");
            goblin.setLeashedTo(knot, true);
            goblins.add(goblin);
            return goblin;
        }

        void exerciseInteraction(Goblin goblin) {
            FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "CarryTester"));
            player.snapTo(goblin.position());
            try {
                goblin.setLeashedTo(player, true);
                ItemStack pick = new ItemStack(Items.IRON_PICKAXE);
                pick.set(DataComponents.CUSTOM_NAME, PICKAXE);
                pick.setDamageValue(7);
                player.setItemInHand(InteractionHand.MAIN_HAND, pick);
                goblin.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
                check(player.getMainHandItem().isEmpty() && named(goblin.getMainHandItem(), PICKAXE)
                        && goblin.getMainHandItem().getDamageValue() == 7 && goblin.getLeashHolder() == player, "pickaxe handover or leash failed");
                goblin.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
                check(goblin.getMainHandItem().isEmpty() && named(player.getMainHandItem(), PICKAXE), "pickaxe return failed");
                goblin.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
                for (int i = 0; i < player.getInventory().getContainerSize(); i++) player.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
                goblin.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
                var tools = drops().stream().filter(e -> named(e.getItem(), PICKAXE)).toList();
                check(goblin.getMainHandItem().isEmpty() && tools.size() == 1 && tools.getFirst().getItem().getDamageValue() == 7, "full inventory lost or duplicated pickaxe");
                tools.forEach(ItemEntity::discard);
            } finally {
                goblin.setLeashedTo(knot, true);
                player.discard();
            }
        }

        void placeChest(boolean partial) {
            level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
            chest = (ChestBlockEntity)level.getBlockEntity(chestPos);
            check(chest != null, "no chest");
            if (partial) {
                for (int i = 0; i < chest.getContainerSize(); i++) chest.setItem(i, new ItemStack(Items.DIRT, 64));
                chest.setItem(0, cargo(60));
            }
        }

        void dropCargo(BlockPos pos, int count) {
            ItemEntity item = new ItemEntity(level, pos.getX() + .5, pos.getY(), pos.getZ() + .5, cargo(count));
            item.setNoGravity(true);
            item.setDeltaMovement(Vec3.ZERO);
            item.setNeverPickUp();
            check(level.addFreshEntity(item), "cargo spawn failed");
        }

        boolean tick() {
            ticks++;
            check(ticks <= 600, "timeout in phase " + phase + " held=" + heldCount() + " chest=" + chestCount() + " ground=" + groundCount());
            if (phase == -1 && ticks >= 60) {
                check(goblins.getFirst().getMainHandItem().is(Items.IRON_PICKAXE) && chest.isEmpty(), "goblin deposited its pickaxe");
                goblins.getFirst().holdCargo(ItemStack.EMPTY);
                for (int i = 0; i < chest.getContainerSize(); i++) chest.setItem(i, new ItemStack(Items.DIRT, 64));
                chest.setItem(0, cargo(60));
                dropCargo(pad.offset(-4, 1, 0), 12);
                phase = 0; ticks = 0;
            } else if (phase == 0) {
                check(heldCount() + chestCount() + groundCount() == 72, "cargo changed during pickup/delivery");
                if (chestCount() != 64 || heldCount() != 8) return false;
                carrier = goblins.stream().filter(g -> named(g.getMainHandItem(), LABEL)).findFirst().orElseThrow();
                check(groundCount() == 0 && goblins.stream().filter(g -> !g.getMainHandItem().isEmpty()).count() == 1, "two goblins duplicated cargo");
                phase = 1; ticks = 0;
            } else if (phase == 1 && ticks >= 40) {
                check(chestCount() == 64 && heldCount() == 8, "full storage lost the remainder");
                carrier.removeLeash();
                chest.clearContent();
                phase = 2; ticks = 0;
            } else if (phase == 2 && ticks >= 50) {
                check(heldCount() == 8 && chestCount() == 0, "unleashed goblin delivered cargo");
                carrier.setLeashedTo(knot, true);
                level.setBlockAndUpdate(chestPos, Blocks.AIR.defaultBlockState());
                chestPos = pad.offset(carrier.getX() >= pad.getX() + .5 ? -4 : 4, 1, 0);
                placeChest(false);
                departure = carrier.position();
                phase = 3; ticks = 0;
            } else if (phase == 3) {
                check(heldCount() == 8 && chestCount() == 0, "cargo arrived before target disappearance check");
                if (carrier.position().distanceToSqr(departure) < .36) return false;
                level.setBlockAndUpdate(chestPos, Blocks.AIR.defaultBlockState());
                chest = null;
                phase = 31; ticks = 0;
            } else if (phase == 31 && ticks >= 40) {
                check(heldCount() == 8, "removed destination lost cargo");
                placeChest(false);
                phase = 4; ticks = 0;
            } else if (phase == 4 && chestCount() == 8) {
                check(heldCount() == 0 && groundCount() == 0, "cargo duplicated on retry");
                chest.clearContent();
                level.setBlockAndUpdate(chestPos, Blocks.AIR.defaultBlockState());
                chest = null;
                dropCargo(pad.offset(-4, 1, 0), 5);
                phase = 5; ticks = 0;
            } else if (phase == 5 && heldCount() == 5) {
                Goblin dying = goblins.stream().filter(g -> named(g.getMainHandItem(), LABEL)).findFirst().orElseThrow();
                dying.hurtServer(level, dying.damageSources().genericKill(), 1000);
                check(groundCount() == 5, "death did not drop exactly the carried stack");
                return true;
            } else if (phase == 6 && heldCount() == 12) {
                check(groundCount() == 0, "saved pickup duplicated cargo");
                carrier = goblins.getFirst();
                check(chestCount() == 0, "cargo already arrived before save");
                carrier.setNoAi(true);
                saved = true;
                source.sendSuccess(() -> Component.literal("Goblin carry save ready UUID=" + carrier.getUUID() + " cargo=12"), true);
                return true;
            } else if (phase == 7 && chestCount() == 12) {
                check(heldCount() == 0 && groundCount() == 0, "resumed delivery duplicated cargo");
                return true;
            }
            return false;
        }

        int heldCount() { return goblins.stream().filter(g -> g.isAlive() && named(g.getMainHandItem(), LABEL)).mapToInt(g -> g.getMainHandItem().getCount()).sum(); }
        int groundCount() { return drops().stream().filter(e -> named(e.getItem(), LABEL)).mapToInt(e -> e.getItem().getCount()).sum(); }
        int chestCount() {
            if (chest == null || chest.isRemoved()) return 0;
            int count = 0;
            for (int i = 0; i < chest.getContainerSize(); i++) if (named(chest.getItem(i), LABEL)) count += chest.getItem(i).getCount();
            return count;
        }
        List<ItemEntity> drops() { return level.getEntitiesOfClass(ItemEntity.class, area); }

        void finish(RuntimeException error) {
            if (!saved) {
                for (Goblin goblin : goblins) { goblin.removeLeash(); goblin.discard(); }
                if (knot != null) knot.discard();
                for (BlockPos pos : BlockPos.betweenClosed(from, to)) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                drops().forEach(ItemEntity::discard);
            }
            if (error == null) source.sendSuccess(() -> Component.literal("Goblin carry " + mode + " PASSED"), true);
            else {
                Witchery.LOGGER.error("Goblin carry " + mode + " FAILED", error);
                source.sendFailure(Component.literal("Goblin carry " + mode + " FAILED: " + error.getMessage()));
            }
        }
    }

    private static ItemStack cargo(int count) {
        ItemStack stack = new ItemStack(Items.COBBLESTONE, count);
        stack.set(DataComponents.CUSTOM_NAME, LABEL);
        return stack;
    }

    private static boolean named(ItemStack stack, Component name) { return !stack.isEmpty() && name.equals(stack.get(DataComponents.CUSTOM_NAME)); }
    private static void check(boolean condition, String reason) { if (!condition) throw new IllegalStateException(reason); }
}
