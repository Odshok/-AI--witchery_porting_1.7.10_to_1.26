package com.witcheryport.prediction;

import java.util.HashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.witcheryport.Witchery;
import com.witcheryport.block.CrystalBallBlock;
import com.witcheryport.entity.ScryingEye;
import com.witcheryport.item.TaglockKitItem;
import com.witcheryport.item.Taglocks;
import com.witcheryport.network.RemoteViewPayload;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Server ownership of crystal-ball views. The player's body and chunk tickets stay with the player. */
@EventBusSubscriber(modid = Witchery.MODID)
public final class RemoteViewing {
    private static final double WAYSTONE_RANGE_SQR = 150 * 150;
    private static final int REFRESH_TICKS = 10;
    private static final Map<ServerPlayer, View> VIEWS = new HashMap<>();

    private record View(Entity camera, ItemStack address, InteractionHand hand, int startedAt) {
    }

    private RemoteViewing() {
    }

    public static boolean begin(ServerPlayer viewer, BlockPos ball, InteractionHand hand) {
        if (viewer.isUsingItem() || viewer.isSpectator() || !viewer.isAlive()) return false;
        ServerLevel level = viewer.level();
        ItemStack stack = viewer.getItemInHand(hand);
        boolean taglock = stack.getItem() instanceof TaglockKitItem;
        var bound = stack.get(WitcheryComponents.BOUND_LOCATION);
        if (taglock ? !Taglocks.has(stack, 1) : bound == null) {
            CrystalBallBlock.snare(level, viewer);
            return false;
        }
        if (!CrystalBallBlock.tryConsumePower(level, ball, viewer)) return false;

        Entity camera = taglock ? taglockCamera(viewer, stack) : waystoneCamera(viewer, bound);
        if (camera == null) {
            CrystalBallBlock.snare(level, viewer);
            return false;
        }
        viewer.startUsingItem(hand);
        if (!viewer.isUsingItem()) {
            if (camera instanceof ScryingEye) camera.discard();
            return false;
        }
        stop(viewer);
        VIEWS.put(viewer, new View(camera, stack.copy(), hand, viewer.tickCount));
        return true;
    }

    private static @Nullable Entity taglockCamera(ServerPlayer viewer, ItemStack stack) {
        if (Taglocks.isBoundTo(stack, viewer, 1)) return spawnEye(viewer, viewer.position());
        var target = Taglocks.find(viewer.level().getServer(), stack, 1);
        return target != null && available(viewer, target) && tracked(viewer, target) ? target : null;
    }

    private static @Nullable Entity waystoneCamera(ServerPlayer viewer, GlobalPos bound) {
        Vec3 at = Vec3.atBottomCenterOf(bound.pos()).add(0, 0.5, 0);
        if (!viewer.level().dimension().equals(bound.dimension()) || viewer.distanceToSqr(at) > WAYSTONE_RANGE_SQR) return null;
        return spawnEye(viewer, at);
    }

    private static @Nullable ScryingEye spawnEye(ServerPlayer viewer, Vec3 at) {
        ServerLevel level = viewer.level();
        BlockPos pos = BlockPos.containing(at);
        if (!level.isInWorldBounds(pos) || !canSeeChunk(viewer, pos)) return null;
        ScryingEye eye = new ScryingEye(WitcheryEntities.EYE.get(), level);
        eye.snapTo(at.x, at.y, at.z, viewer.getYRot(), 90);
        return level.addFreshEntity(eye) ? eye : null;
    }

    private static boolean canSeeChunk(ServerPlayer viewer, BlockPos pos) {
        ServerLevel level = viewer.level();
        return level.hasChunkAt(pos) && level.getChunkSource().chunkMap.isChunkTracked(viewer, pos.getX() >> 4, pos.getZ() >> 4);
    }

    private static boolean available(ServerPlayer viewer, Entity camera) {
        return camera.isAlive() && camera.level() == viewer.level() && camera.broadcastToPlayer(viewer)
                && canSeeChunk(viewer, camera.blockPosition());
    }

    private static boolean tracked(ServerPlayer viewer, Entity camera) {
        boolean[] found = {false};
        viewer.level().getChunkSource().chunkMap.forEachEntityTrackedBy(viewer, entity -> {
            if (entity == camera) found[0] = true;
        });
        return found[0];
    }

    @SubscribeEvent
    static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer viewer)) return;
        View view = VIEWS.get(viewer);
        if (view == null) return;
        if (!viewer.isAlive() || viewer.isSpectator() || !viewer.isUsingItem() || viewer.getUsedItemHand() != view.hand()
                || !ItemStack.isSameItemSameComponents(viewer.getItemInHand(view.hand()), view.address()) || !available(viewer, view.camera())) {
            stop(viewer);
            return;
        }
        int elapsed = viewer.tickCount - view.startedAt();
        if (elapsed % REFRESH_TICKS == 1) {
            if (tracked(viewer, view.camera())) PacketDistributor.sendToPlayer(viewer, new RemoteViewPayload(view.camera().getId()));
            else if (elapsed > REFRESH_TICKS) stop(viewer);
        }
    }

    public static void stop(ServerPlayer viewer) {
        if (remove(viewer) && viewer.connection != null && viewer.connection.getConnection().isConnected()) {
            PacketDistributor.sendToPlayer(viewer, new RemoteViewPayload(0));
        }
    }

    private static boolean remove(ServerPlayer viewer) {
        View view = VIEWS.remove(viewer);
        if (view == null) return false;
        if (view.camera() instanceof ScryingEye) view.camera().discard();
        return true;
    }

    @SubscribeEvent
    static void changedLevel(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer viewer) stop(viewer);
    }

    @SubscribeEvent
    static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer viewer) remove(viewer);
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent event) {
        VIEWS.keySet().removeIf(viewer -> viewer.level().getServer() == event.getServer());
    }
}
