package com.witcheryport.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;

import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Runs transport through the normal interact and tick paths with no connected clients. */
@EventBusSubscriber(modid = Witchery.MODID)
public final class MonkeyTransportSelfTest {
    private static final List<Run> RUNS = new ArrayList<>();

    private MonkeyTransportSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos pad = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 24);
        BlockPos min = pad.offset(-3, 0, -3);
        BlockPos max = pad.offset(19, 0, 3);
        if (!level.hasChunksAt(min, max) || !level.isPositionEntityTicking(min) || !level.isPositionEntityTicking(max)
                || BlockPos.betweenClosedStream(min, max.above(8)).anyMatch(pos -> !level.isEmptyBlock(pos))
                || RUNS.stream().anyMatch(run -> run.level == level)) {
            source.sendFailure(Component.literal("Monkey transport self-test needs its own loaded open area"));
            return 0;
        }
        Run run = new Run(source, pad, min, max);
        try {
            run.setup();
            RUNS.add(run);
        } catch (RuntimeException error) {
            run.fail(error);
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Monkey transport self-test scheduled"), false);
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
                run.cleanup();
                Witchery.LOGGER.info("Monkey transport self-test: all checks passed");
                run.source.sendSuccess(() -> Component.literal("Monkey transport self-test: all checks passed"), false);
            } catch (RuntimeException error) {
                run.fail(error);
            }
            iterator.remove();
        }
    }

    @SubscribeEvent
    static void serverStopped(ServerStoppedEvent event) {
        RUNS.removeIf(run -> run.source.getServer() == event.getServer());
    }

    private enum Phase {
        STONE, ENTITY_STONE, SEEK, CARRY, LOST_TARGET, DISMOUNT, DAMAGE, REMOVAL
    }

    private static final class Run {
        private final CommandSourceStack source;
        private final ServerLevel level;
        private final BlockPos pad;
        private final BlockPos min;
        private final BlockPos max;
        private final Vec3 departure;
        private final Vec3 destination;
        private WingedMonkey monkey;
        private ServerPlayer owner;
        private Mob target;
        private Mob bystander;
        private Phase phase = Phase.STONE;
        private int ticks;

        private Run(CommandSourceStack source, BlockPos pad, BlockPos min, BlockPos max) {
            this.source = source;
            this.level = source.getLevel();
            this.pad = pad;
            this.min = min;
            this.max = max;
            departure = Vec3.atBottomCenterOf(pad.above());
            destination = departure.add(13, 0, 0);
        }

        private void setup() {
            for (BlockPos pos : BlockPos.betweenClosed(min, max)) level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            resetMonkey();
            ItemStack stone = stone(pad.east(13));
            ServerPlayer guest = player("MonkeyGuest");
            try {
                guest.snapTo(owner.position());
                guest.setItemInHand(InteractionHand.MAIN_HAND, stone);
                monkey.mobInteract(guest, InteractionHand.MAIN_HAND);
                check(!guest.isPassenger() && monkey.isOrderedToSit() && stone.getCount() == 1, "a stranger cannot send the monkey");
            } finally {
                guest.discard();
                closeConnection(guest);
            }
            interact(stone(pad.east(10000)));
            check(!owner.isPassenger() && monkey.isOrderedToSit(), "unloaded stone leaves owner and monkey on the ground");
            ItemStack foreign = stone(pad.east(13));
            foreign.set(WitcheryComponents.BOUND_LOCATION, GlobalPos.of(level.dimension() == Level.NETHER
                    ? Level.OVERWORLD : Level.NETHER, pad.east(13)));
            interact(foreign);
            check(!owner.isPassenger() && monkey.isOrderedToSit(), "stone for another dimension cannot mount the owner");
            BlockPos wall = pad.east(13).above();
            level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
            try {
                interact(stone);
                check(!owner.isPassenger(), "an obstructed landing cannot mount the owner");
            } finally {
                level.removeBlock(wall, false);
            }
            interact(stone);
            check(owner.getVehicle() == monkey && stone.getCount() == 1, "waystone boards the owner without consuming the stone");
        }

        private boolean tick() {
            if (++ticks > 500) throw new IllegalStateException("timed out in " + phase + " at " + monkey.position()
                    + ", passenger=" + monkey.getFirstPassenger() + ", target=" + (target == null ? null : target.position()));
            switch (phase) {
                case STONE -> {
                    if (owner.isPassenger()) break;
                    check(owner.distanceToSqr(destination) < 1 && monkey.isOrderedToSit(), "the owner dismounts at the stone and the monkey sits");
                    resetMonkey();
                    target = pig(destination);
                    ItemStack address = bound("ingredient_waystonecreaturebound", target);
                    interact(address);
                    check(owner.getVehicle() == monkey && address.getCount() == 1, "entity waystone also boards the owner");
                    target.snapTo(destination.add(-3, 0, 0));
                    next(Phase.ENTITY_STONE);
                }
                case ENTITY_STONE -> {
                    if (owner.isPassenger()) break;
                    check(owner.distanceToSqr(target) < 2 && owner.distanceToSqr(destination) > 4,
                            "entity waystone follows the live position");
                    resetMonkey();
                    target.snapTo(destination);
                    bystander = pig(destination.add(0, 0, 1));
                    ItemStack missing = new ItemStack(WitcheryItems.ALL.get("taglockkit").get());
                    missing.set(WitcheryComponents.BOUND_ENTITY, new WitcheryComponents.BoundEntity(UUID.randomUUID(), "Missing"));
                    interact(missing);
                    check(missing.getCount() == 1 && monkey.isOrderedToSit(), "missing taglock target leaves the kit and monkey in place");
                    ItemStack kit = bound("taglockkit", target);
                    interact(kit);
                    check(kit.isEmpty() && !owner.isPassenger(), "valid taglock consumes one kit and leaves the owner on the ground");
                    next(Phase.SEEK);
                }
                case SEEK -> {
                    if (ticks == 10) reloadMonkey();
                    if (target.getVehicle() != monkey) break;
                    check(!bystander.isPassenger(), "the nearby unbound creature is not grabbed");
                    UUID targetId = target.getUUID();
                    reloadMonkey();
                    check(monkey.getFirstPassenger() instanceof Mob mob && mob.getUUID().equals(targetId), "the passenger reloads with the return route");
                    target = (Mob) monkey.getFirstPassenger();
                    next(Phase.CARRY);
                }
                case CARRY -> {
                    if (target.isPassenger()) break;
                    check(target.distanceToSqr(departure) < 1 && monkey.isOrderedToSit() && bystander.distanceToSqr(destination) < 3,
                            "the loaded route releases only its target at departure and sits (rider=" + target.position()
                            + ", monkey=" + monkey.position() + ", bystander=" + bystander.position() + ")");
                    resetMonkey();
                    target.snapTo(destination);
                    interact(bound("taglockkit", target));
                    next(Phase.LOST_TARGET);
                }
                case LOST_TARGET -> {
                    if (ticks == 10) target.discard();
                    if (ticks < 10 || !monkey.isOrderedToSit()) break;
                    check(monkey.distanceToSqr(departure) < 2 && !monkey.isVehicle(), "the monkey returns empty when its target disappears");
                    resetMonkey();
                    interact(stone(pad.east(13)));
                    check(owner.getVehicle() == monkey, "owner boards for manual dismount");
                    next(Phase.DISMOUNT);
                }
                case DISMOUNT -> {
                    if (ticks == 8) owner.setShiftKeyDown(true);
                    if (ticks < 8 || owner.isPassenger() || !monkey.isOrderedToSit()) break;
                    check(owner.distanceToSqr(destination) > 4, "sneak releases the owner before arrival");
                    resetMonkey();
                    interact(stone(pad.east(13)));
                    check(owner.getVehicle() == monkey, "owner boards for damage interruption");
                    next(Phase.DAMAGE);
                }
                case DAMAGE -> {
                    if (ticks < 8) break;
                    monkey.hurtServer(level, level.damageSources().generic(), 1);
                    check(!owner.isPassenger() && !monkey.isVehicle() && monkey.isOrderedToSit(), "damage interrupts the route and dismounts the rider");
                    resetMonkey();
                    interact(stone(pad.east(13)));
                    check(owner.getVehicle() == monkey, "owner boards for removal interruption");
                    next(Phase.REMOVAL);
                }
                case REMOVAL -> {
                    if (ticks < 8) break;
                    monkey.discard();
                    check(!owner.isPassenger(), "removal releases the passenger");
                    return true;
                }
            }
            return false;
        }

        private void next(Phase next) {
            phase = next;
            ticks = 0;
        }

        private void resetMonkey() {
            if (monkey != null) monkey.discard();
            removeOwner();
            owner = player("MonkeyKeeper");
            owner.snapTo(departure.add(-1, 0, 0));
            level.addNewPlayer(owner);
            monkey = new WingedMonkey(WitcheryEntities.WINGEDMONKEY.get(), level);
            monkey.snapTo(departure);
            monkey.tame(owner);
            monkey.setPersistenceRequired();
            monkey.setOrderedToSit(true);
            monkey.setInSittingPose(true);
            level.addFreshEntity(monkey);
        }

        private void reloadMonkey() {
            TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
            check(monkey.save(output), "the transport can be saved");
            Entity passenger = monkey.getFirstPassenger();
            monkey.discard();
            if (passenger != null) passenger.discard();
            var input = TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), output.buildResult());
            monkey = (WingedMonkey) EntityType.loadEntityRecursive(input, level, EntitySpawnReason.LOAD, entity -> entity);
            check(monkey != null, "the saved monkey loads");
            level.addFreshEntityWithPassengers(monkey);
        }

        private Mob pig(Vec3 position) {
            Mob pig = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
            pig.snapTo(position);
            pig.setNoAi(true);
            pig.setNoGravity(true);
            pig.setPersistenceRequired();
            level.addFreshEntity(pig);
            return pig;
        }

        private ServerPlayer player(String name) {
            GameProfile profile = new GameProfile(UUID.randomUUID(), name);
            ServerPlayer player = new ServerPlayer(level.getServer(), level, profile, ClientInformation.createDefault());
            // A real ServerPlayer can mount, and attachment sync needs a channel even without a client.
            Connection connection = new Connection(PacketFlow.SERVERBOUND);
            new EmbeddedChannel(connection);
            new ServerGamePacketListenerImpl(level.getServer(), connection, player,
                    CommonListenerCookie.createInitial(profile, false));
            player.connection.markClientLoaded();
            return player;
        }

        private ItemStack stone(BlockPos pos) {
            ItemStack stone = new ItemStack(WitcheryItems.ALL.get("ingredient_waystonebound").get());
            stone.set(WitcheryComponents.BOUND_LOCATION, GlobalPos.of(level.dimension(), pos));
            return stone;
        }

        private ItemStack bound(String item, LivingEntity entity) {
            ItemStack stack = new ItemStack(WitcheryItems.ALL.get(item).get());
            stack.set(WitcheryComponents.BOUND_ENTITY, new WitcheryComponents.BoundEntity(entity.getUUID(), entity.getName().getString()));
            return stack;
        }

        private void interact(ItemStack stack) {
            owner.setItemInHand(InteractionHand.MAIN_HAND, stack);
            monkey.mobInteract(owner, InteractionHand.MAIN_HAND);
        }

        private void check(boolean passed, String behavior) {
            if (!passed) throw new IllegalStateException(behavior);
        }

        private void fail(RuntimeException error) {
            cleanup();
            Witchery.LOGGER.error("Monkey transport self-test FAILED in " + phase, error);
            source.sendFailure(Component.literal("Monkey transport self-test FAILED in " + phase + ": " + error.getMessage()));
        }

        private void cleanup() {
            if (monkey != null) {
                Entity passenger = monkey.getFirstPassenger();
                monkey.discard();
                if (passenger instanceof Mob mob) mob.discard();
            }
            if (target != null) target.discard();
            if (bystander != null) bystander.discard();
            removeOwner();
            for (BlockPos pos : BlockPos.betweenClosed(min, max)) level.removeBlock(pos, false);
        }

        private void removeOwner() {
            if (owner == null) return;
            level.removePlayerImmediately(owner, Entity.RemovalReason.DISCARDED);
            closeConnection(owner);
            owner = null;
        }

        private static void closeConnection(ServerPlayer player) {
            ((EmbeddedChannel) player.connection.getConnection().channel()).finishAndReleaseAll();
        }
    }
}
