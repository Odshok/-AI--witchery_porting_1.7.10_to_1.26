package com.witcheryport.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.familiar.Familiar;
import com.witcheryport.registry.WitcheryEffects;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.RiteRegistry;
import com.witcheryport.ritual.RitualStep;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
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
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class BroomSelfTest {
    private BroomSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos pad = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 24);
        BlockPos wall = pad.south(4).above();
        BlockPos roof = wall.north().above(4);
        BlockPos min = pad.offset(-2, 0, -2);
        BlockPos max = pad.offset(2, 15, 8);
        AABB area = AABB.encapsulatingFullBlocks(min, max);
        if (!level.hasChunksAt(min, max) || BlockPos.betweenClosedStream(min, max).anyMatch(pos -> !level.isEmptyBlock(pos))
                || !level.getEntities(null, area).isEmpty()) {
            source.sendFailure(Component.literal("Broom self-test needs loaded, empty test space"));
            return 0;
        }

        List<String> failures = new ArrayList<>();
        ServerPlayer rider = player(level, "BroomPilot");
        ServerPlayer other = player(level, "BroomGuest");
        try {
            var ritual = RiteRegistry.all().stream().filter(rite -> rite.id() == 31).findFirst().orElseThrow();
            var steps = ritual.createSteps(area);
            var active = new ActiveRitual(ritual, steps, null, 0);
            check(failures, steps.getLast().run(level, pad, 20, active) == RitualStep.Result.COMPLETED, "rite 31 conjures its reward");
            ItemEntity reward = level.getEntitiesOfClass(ItemEntity.class, area).stream().findFirst().orElseThrow();
            ItemStack enchanted = reward.getItem().copy();
            reward.discard();
            check(failures, enchanted.is(WitcheryItems.ALL.get("ingredient_broomenchanted").get()), "rite 31 gives an enchanted broom");
            Component name = Component.literal("Night Flight");
            enchanted.set(DataComponents.CUSTOM_NAME, name);
            rider.snapTo(Vec3.atBottomCenterOf(pad.north(2).above()));
            rider.setYRot(0);
            level.setBlockAndUpdate(pad, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pad.above(), Blocks.STONE.defaultBlockState());
            rider.setItemInHand(InteractionHand.MAIN_HAND, enchanted);
            check(failures, !place(rider, pad) && enchanted.getCount() == 1 && brooms(level, area).isEmpty(),
                    "blocked placement preserves the item");
            level.removeBlock(pad.above(), false);
            rider.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(WitcheryItems.ALL.get("ingredient_broom").get()));
            check(failures, !place(rider, pad) && brooms(level, area).isEmpty(), "an ordinary broom cannot be ridden");
            rider.setItemInHand(InteractionHand.MAIN_HAND, enchanted);
            boolean placed = place(rider, pad);
            var placedBrooms = brooms(level, area);
            check(failures, placed && rider.getMainHandItem().isEmpty() && placedBrooms.size() == 1,
                    "survival placement consumes one item and creates one vehicle (accepted=" + placed
                            + ", held=" + rider.getMainHandItem() + ", vehicles=" + placedBrooms.size() + ")");
            if (placedBrooms.isEmpty()) throw new IllegalStateException("No broom available for flight checks");
            Broom broom = placedBrooms.getFirst();
            ItemStack secondBroom = broom.getPickResult();
            rider.setItemInHand(InteractionHand.MAIN_HAND, secondBroom);
            check(failures, !place(rider, pad) && secondBroom.getCount() == 1 && brooms(level, area).size() == 1,
                    "an occupied placement cannot stack vehicles");

            ItemStack dye = new ItemStack(Items.DYE.pick(DyeColor.BLUE), 2);
            rider.setItemInHand(InteractionHand.OFF_HAND, dye);
            broom.interact(rider, InteractionHand.OFF_HAND, Vec3.ZERO);
            var blue = broom.getPickResult().get(DataComponents.DYED_COLOR);
            check(failures, dye.getCount() == 1 && blue != null && blue.rgb() == (DyeColor.BLUE.getTextureDiffuseColor() & 0xFFFFFF)
                    && !rider.isPassenger(), "dye changes the brush before mounting and costs one dye");
            broom.interact(rider, InteractionHand.MAIN_HAND, Vec3.ZERO);
            broom.interact(other, InteractionHand.MAIN_HAND, Vec3.ZERO);
            check(failures, rider.getVehicle() == broom && !other.isPassenger(), "the broom has one seat");
            float health = rider.getHealth();
            broom.causeFallDamage(12, 1, level.damageSources().fall());
            check(failures, rider.getHealth() == health, "landing on the broom protects the rider from fall damage");

            rider.setLastClientInput(new Input(true, false, false, false, false, false, false));
            rider.setXRot(-45);
            for (int i = 0; i < 10; i++) broom.tick();
            check(failures, broom.getY() > pad.getY() + 1.5 && broom.getZ() > pad.getZ() + 0.6 && !rider.getAbilities().mayfly,
                    "forward and looking up climb without flight abilities");
            rider.setXRot(45);
            double top = broom.getY();
            for (int i = 0; i < 4; i++) broom.tick();
            check(failures, broom.getY() < top, "looking steeply down while moving descends");

            for (int y = 0; y < 4; y++) level.setBlockAndUpdate(wall.above(y), Blocks.STONE.defaultBlockState());
            rider.setXRot(0);
            for (int i = 0; i < 40; i++) broom.tick();
            check(failures, Math.abs(broom.getBoundingBox().maxZ - wall.getZ()) < 1.0E-6, "forward motion reaches and stops at a wall");
            level.setBlockAndUpdate(roof, Blocks.STONE.defaultBlockState());
            rider.setXRot(-60);
            for (int i = 0; i < 24; i++) broom.tick();
            broom.positionRider(rider);
            check(failures, Math.abs(rider.getBoundingBox().maxY - roof.getY()) < 1.0E-6,
                    "the rider reaches the ceiling without passing through it");
            rider.stopRiding();
            check(failures, level.noBlockCollision(rider, rider.getBoundingBox()), "dismounting under the ceiling leaves enough room");
            double beforeFall = broom.getY();
            broom.tick();
            check(failures, !rider.isPassenger() && broom.getY() < beforeFall, "dismount releases the rider and the unoccupied broom descends");
            boostedFlight(level, pad.above(8), failures);

            TagValueOutput saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
            broom.saveWithoutId(saved);
            broom.discard();
            var tag = saved.buildResult();
            tag.remove("UUID");
            Broom restored = new Broom(WitcheryEntities.BROOM.get(), level);
            restored.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
            level.addFreshEntity(restored);
            check(failures, blue != null && blue.equals(restored.getPickResult().get(DataComponents.DYED_COLOR))
                    && name.equals(restored.getCustomName()), "the brush color and name survive unloading and loading");
            restored.hurtServer(level, level.damageSources().playerAttack(rider), 3);
            check(failures, !restored.isRemoved(), "a single weak hit leaves the broom intact");
            restored.hurtServer(level, level.damageSources().playerAttack(rider), 2);
            restored.hurtServer(level, level.damageSources().playerAttack(rider), 6);
            var drops = level.getEntitiesOfClass(ItemEntity.class, area, item -> item.isAlive()
                    && item.getItem().is(WitcheryItems.ALL.get("ingredient_broomenchanted").get()));
            check(failures, restored.isRemoved() && drops.size() == 1 && drops.getFirst().getItem().getCount() == 1
                    && blue != null && blue.equals(drops.getFirst().getItem().get(DataComponents.DYED_COLOR))
                    && name.equals(drops.getFirst().getItem().get(DataComponents.CUSTOM_NAME)), "survival break returns one named and dyed broom");
            if (drops.size() == 1) {
                rider.setItemInHand(InteractionHand.MAIN_HAND, drops.getFirst().getItem().copy());
                drops.getFirst().discard();
                check(failures, place(rider, pad) && brooms(level, area).size() == 1 && blue != null
                        && blue.rgb() == brooms(level, area).getFirst().brushColor(), "replacing the recovered broom keeps the brush color");
            }
        } catch (RuntimeException exception) {
            Witchery.LOGGER.error("Broom self-test crashed", exception);
            failures.add(exception.toString());
        } finally {
            rider.discard();
            other.discard();
            brooms(level, area).forEach(Broom::discard);
            level.getEntitiesOfClass(ItemEntity.class, area, item -> item.getItem().is(WitcheryItems.ALL.get("ingredient_broomenchanted").get()))
                    .forEach(ItemEntity::discard);
            level.removeBlock(pad, false);
            level.removeBlock(pad.above(), false);
            level.removeBlock(roof, false);
            for (int y = 0; y < 4; y++) level.removeBlock(wall.above(y), false);
        }
        if (!failures.isEmpty()) {
            String message = "Broom self-test FAILED: " + String.join("; ", failures);
            Witchery.LOGGER.error(message);
            source.sendFailure(Component.literal(message));
            return 0;
        }
        Witchery.LOGGER.info("Broom self-test: all checks passed");
        source.sendSuccess(() -> Component.literal("Broom self-test: all checks passed"), false);
        return 1;
    }

    private static ServerPlayer player(ServerLevel level, String name) {
        // NeoForge's FakePlayer always refuses to mount. These players use the normal riding path with no network peers.
        GameProfile profile = new GameProfile(UUID.randomUUID(), name);
        ServerPlayer player = new ServerPlayer(level.getServer(), level, profile, ClientInformation.createDefault());
        new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), player,
                CommonListenerCookie.createInitial(profile, false));
        player.connection.markClientLoaded();
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static void boostedFlight(ServerLevel level, BlockPos start, List<String> failures) {
        ServerPlayer pilot = player(level, "SoaringPilot");
        Broom broom = new Broom(WitcheryEntities.BROOM.get(), level);
        Vec3 origin = Vec3.atBottomCenterOf(start);
        pilot.snapTo(origin);
        broom.snapTo(origin);
        try {
            broom.interact(pilot, InteractionHand.MAIN_HAND, Vec3.ZERO);
            check(failures, pilot.getVehicle() == broom, "pilot can mount before receiving the boosts");
            check(failures, Math.abs(travel(broom, origin, 2) - 0.9) < 1E-6, "unassisted flight caps speed at 0.9");
            check(failures, Math.abs(travel(broom, origin, 0.3) - 0.3) < 1E-6, "unassisted flight coasts on release");

            ItemStack drink = new ItemStack(WitcheryItems.ALL.get("ingredient_brewsoaring").get());
            drink.finishUsingItem(level, pilot);
            var soaring = pilot.getEffect(WitcheryEffects.SOARING);
            check(failures, drink.isEmpty() && soaring != null && soaring.getDuration() == 144000
                    && !pilot.hasEffect(MobEffects.LEVITATION), "drinking Soaring grants two hours without levitation");
            check(failures, Math.abs(travel(broom, origin, 2) - 1.2) < 1E-6, "Soaring raises the speed limit to 1.2");
            check(failures, Math.abs(travel(broom, origin, 0.3) - 0.27) < 1E-6, "Soaring slows horizontal coasting");

            pilot.setData(Familiar.BOND.get(), new Familiar.Bond(java.util.Optional.empty(), Familiar.OWL, "Owl", 0, true));
            check(failures, Math.abs(travel(broom, origin, 2) - 1.5) < 1E-6, "Soaring and owl mastery stack");
            pilot.removeEffect(WitcheryEffects.SOARING);
            check(failures, Math.abs(travel(broom, origin, 2) - 1.2) < 1E-6, "active owl mastery also works without Soaring");
            pilot.setData(Familiar.BOND.get(), new Familiar.Bond(java.util.Optional.empty(), Familiar.OWL, "Owl", 0, false));
            check(failures, Math.abs(travel(broom, origin, 2) - 0.9) < 1E-6, "a dismissed owl no longer boosts a mounted pilot");

            pilot.setYRot(0);
            pilot.setXRot(-45);
            pilot.setLastClientInput(new Input(true, false, false, false, false, false, false));
            double usualThrust = travel(broom, origin, 0);
            pilot.setData(Familiar.BOND.get(), new Familiar.Bond(java.util.Optional.empty(), Familiar.OWL, "Owl", 0, true));
            check(failures, travel(broom, origin, 0) > 2 * usualThrust && broom.getY() > origin.y,
                    "owl mastery accelerates forward flight while the rider looks up");
        } finally {
            pilot.stopRiding();
            pilot.discard();
            broom.discard();
        }
    }

    private static double travel(Broom broom, Vec3 origin, double speed) {
        broom.snapTo(origin);
        broom.setDeltaMovement(0, 0, speed);
        broom.tick();
        return broom.getZ() - origin.z;
    }

    private static boolean place(ServerPlayer player, BlockPos pad) {
        BlockHitResult hit = new BlockHitResult(Vec3.atBottomCenterOf(pad.above()), Direction.UP, pad, false);
        return player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction();
    }

    private static List<Broom> brooms(ServerLevel level, AABB area) {
        return level.getEntitiesOfClass(Broom.class, area, Broom::isAlive);
    }

    private static void check(List<String> failures, boolean passed, String behavior) {
        if (!passed) failures.add(behavior);
    }
}
