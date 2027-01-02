package com.witcheryport;

import com.witcheryport.block.entity.KettleBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public final class PlainKettleFixture {
    private static final BlockPos POT = new BlockPos(0, 200, 1);
    private static int ticks;
    private static boolean used;

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        var player = client.player;
        if (player == null || !player.getGameProfile().name().equals("PlainKettle")) return;
        if (++ticks > 1200) throw new IllegalStateException("Plain kettle client did not fill its kettle");
        if (ModList.get().isLoaded("jei")) throw new IllegalStateException("JEI loaded in plain kettle client");
        if (!(client.level.getBlockEntity(POT) instanceof KettleBlockEntity kettle)) return;
        if (kettle.isFilled() && used) {
            Witchery.LOGGER.info("Plain kettle profile passed: client filled a kettle on the server without JEI");
            client.stop();
        } else if (!used && player.getMainHandItem().is(Items.WATER_BUCKET)
                && player.distanceToSqr(Vec3.atCenterOf(POT)) < 9) {
            used = true;
            client.gameMode.useItemOn(player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(POT).add(0, 0.5, 0), Direction.UP, POT, false));
        }
    }
}
