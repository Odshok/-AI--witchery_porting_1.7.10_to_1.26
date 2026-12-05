package com.witcheryport.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Observes delivery and the return on real world ticks, including a save/load during travel. */
@EventBusSubscriber(modid = Witchery.MODID)
public final class OwlDeliverySelfTest {
    private static final List<Run> RUNS = new ArrayList<>();
    private static final Component LABEL = Component.literal("Owl delivery cargo");
    private static final Component RECOVERED = Component.literal("Owl delivery recovered cargo");

    private OwlDeliverySelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos pad = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 24);
        BlockPos from = pad.offset(-3, 0, -3);
        BlockPos to = pad.offset(17, 0, 3);
        AABB area = AABB.encapsulatingFullBlocks(from, to.above(8));
        if (!level.hasChunksAt(from, to) || !level.isPositionEntityTicking(pad.east(15))
                || BlockPos.betweenClosedStream(from, to.above(8)).anyMatch(pos -> !level.isEmptyBlock(pos))
                || RUNS.stream().anyMatch(run -> run.source.getLevel() == level)) {
            source.sendFailure(Component.literal("Owl delivery self-test needs its own loaded open area"));
            return 0;
        }
        Run run = new Run(source, pad, from, to, area);
        RUNS.add(run);
        try {
            run.setup();
        } catch (RuntimeException error) {
            run.failures.add(error.toString());
            run.finish();
            RUNS.remove(run);
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Owl delivery self-test scheduled"), false);
        return 1;
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        var iterator = RUNS.iterator();
        while (iterator.hasNext()) {
            Run run = iterator.next();
            if (run.source.getServer() != event.getServer()) continue;
            try {
                if (!run.tick()) continue;
            } catch (RuntimeException error) {
                Witchery.LOGGER.error("Owl delivery self-test exception", error);
                run.failures.add(error.toString());
            }
            run.finish();
            iterator.remove();
        }
    }

    @SubscribeEvent
    static void serverStopped(ServerStoppedEvent event) {
        RUNS.removeIf(run -> run.source.getServer() == event.getServer());
    }

    private static final class Run {
        private final CommandSourceStack source;
        private final ServerLevel level;
        private final BlockPos pad;
        private final BlockPos from;
        private final BlockPos to;
        private final AABB area;
        private final BlockPos destination;
        private final FakePlayer owner;
        private final List<String> failures = new ArrayList<>();
        private Owl owl;
        private int ticks;
        private int phase;
        private boolean ownerLoaded;
        private Mob recipient;
        private Vec3 departure;

        private Run(CommandSourceStack source, BlockPos pad, BlockPos from, BlockPos to, AABB area) {
            this.source = source;
            this.level = source.getLevel();
            this.pad = pad;
            this.from = from;
            this.to = to;
            this.area = area;
            this.destination = pad.east(12).above();
            this.owner = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "OwlKeeper"));
        }

        private void setup() {
            for (BlockPos pos : BlockPos.betweenClosed(from, to)) level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            owner.snapTo(Vec3.atBottomCenterOf(pad.west().above()));
            owner.connection.markClientLoaded();
            level.addNewPlayer(owner);
            ownerLoaded = true;
            owl = new Owl(WitcheryEntities.OWL.get(), level);
            owl.snapTo(Vec3.atBottomCenterOf(pad.above()));
            owl.tame(owner);
            owl.setPersistenceRequired();
            level.addFreshEntity(owl);
            var cargo = new ItemStack(Items.DIAMOND, 3);
            cargo.set(DataComponents.CUSTOM_NAME, LABEL);
            var stranger = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "OwlStranger"));
            try {
                stranger.setItemInHand(InteractionHand.MAIN_HAND, cargo.copy());
                owl.mobInteract(stranger, InteractionHand.MAIN_HAND);
                check(owl.getMainHandItem().isEmpty() && stranger.getMainHandItem().getCount() == 3, "a stranger cannot give cargo");
            } finally {
                stranger.discard();
            }
            interact(cargo);
            check(cargo.getCount() == 2 && owl.getMainHandItem().getCount() == 1, "one item accepted from the stack");
            interact(ItemStack.EMPTY);
            check(owl.getMainHandItem().isEmpty() && drops().size() == 1, "the owner can retrieve cargo before sending");
            drops().forEach(ItemEntity::discard);
            interact(cargo);
            var address = stone(destination);
            owl.setOrderedToSit(true);
            owl.setInSittingPose(true);
            send(address);
            check(address.getCount() == 1 && owl.hasDeliveryRoute(), "a seated owl accepts the address without taking the waystone");
        }

        private boolean tick() {
            if (++ticks == 10 && owl.hasDeliveryRoute()) {
                TagValueOutput data = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
                owl.saveWithoutId(data);
                var tag = data.buildResult();
                tag.remove("UUID");
                owl.discard();
                owl = new Owl(WitcheryEntities.OWL.get(), level);
                owl.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
                level.addFreshEntity(owl);
            }
            if (ticks > 900 || !owl.isAlive()) {
                failures.add("delivery or return timed out at " + owl.position());
                return true;
            }
            if (ticks < 10 || owl.hasDeliveryRoute()) return false;
            check(owl.isOrderedToSit() && owl.distanceToSqr(departure) < 3, "the owl returns and sits near departure");
            if (phase == 0) {
                var delivered = drops();
                check(delivered.size() == 1 && delivered.getFirst().getItem().getCount() == 1 && owl.getMainHandItem().isEmpty()
                        && delivered.getFirst().distanceToSqr(Vec3.atCenterOf(destination)) < 5, "one named item was delivered after load");
                var gold = new ItemStack(Items.GOLD_INGOT);
                gold.set(DataComponents.CUSTOM_NAME, RECOVERED);
                interact(gold);
                send(stone(pad.east(10000)));
                check(owl.hasDeliveryRoute(), "unloaded destination was queued");
                phase = 1;
                return false;
            }
            if (phase == 1) {
                check(owl.getMainHandItem().is(Items.GOLD_INGOT) && drops().size() == 1, "an unloaded target returns the undelivered cargo without another drop");
                recipient = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
                recipient.snapTo(Vec3.atBottomCenterOf(pad.east(7).above()));
                recipient.setNoAi(true);
                recipient.setNoGravity(true);
                recipient.setPersistenceRequired();
                level.addFreshEntity(recipient);
                var address = new ItemStack(WitcheryItems.ALL.get("ingredient_waystonecreaturebound").get());
                address.set(WitcheryComponents.BOUND_ENTITY, new WitcheryComponents.BoundEntity(recipient.getUUID(), "Recipient"));
                send(address);
                phase = 2;
                return false;
            }
            var gold = goldDrops();
            check(gold.size() == 1 && gold.getFirst().getItem().getCount() == 1 && owl.getMainHandItem().isEmpty()
                    && gold.getFirst().distanceToSqr(recipient) < 4, "the entity-bound address receives the recovered cargo once");
            return true;
        }

        private void send(ItemStack address) {
            departure = owl.position();
            interact(address);
        }

        private void interact(ItemStack stack) {
            owner.setItemInHand(InteractionHand.MAIN_HAND, stack);
            owl.mobInteract(owner, InteractionHand.MAIN_HAND);
        }

        private ItemStack stone(BlockPos destination) {
            ItemStack stack = new ItemStack(WitcheryItems.ALL.get("ingredient_waystonebound").get());
            stack.set(WitcheryComponents.BOUND_LOCATION, GlobalPos.of(level.dimension(), destination));
            return stack;
        }

        private List<ItemEntity> drops() {
            return level.getEntitiesOfClass(ItemEntity.class, area,
                    drop -> drop.isAlive() && LABEL.equals(drop.getItem().get(DataComponents.CUSTOM_NAME)));
        }

        private List<ItemEntity> goldDrops() {
            return level.getEntitiesOfClass(ItemEntity.class, area,
                    drop -> drop.isAlive() && RECOVERED.equals(drop.getItem().get(DataComponents.CUSTOM_NAME)));
        }

        private void check(boolean passed, String behavior) {
            if (!passed) failures.add(behavior);
        }

        private void finish() {
            if (owl != null) owl.discard();
            if (recipient != null) recipient.discard();
            if (ownerLoaded) level.removePlayerImmediately(owner, Entity.RemovalReason.DISCARDED);
            else owner.discard();
            drops().forEach(ItemEntity::discard);
            goldDrops().forEach(ItemEntity::discard);
            for (BlockPos pos : BlockPos.betweenClosed(from, to)) level.removeBlock(pos, false);
            if (failures.isEmpty()) {
                Witchery.LOGGER.info("Owl delivery self-test: all checks passed");
                source.sendSuccess(() -> Component.literal("Owl delivery self-test: all checks passed"), false);
            } else {
                String result = "Owl delivery self-test FAILED: " + String.join("; ", failures);
                Witchery.LOGGER.error(result);
                source.sendFailure(Component.literal(result));
            }
        }
    }
}
