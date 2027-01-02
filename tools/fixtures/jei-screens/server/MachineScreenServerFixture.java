package com.witcheryport.client.jei;

import com.witcheryport.Witchery;
import com.witcheryport.block.entity.AltarBlockEntity;
import com.witcheryport.block.entity.WitchesOvenBlockEntity;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryItems;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = Witchery.MODID, value = Dist.DEDICATED_SERVER)
public final class MachineScreenServerFixture {
    private static ServerLevel active;
    private static final BlockPos FLOOR_FROM = new BlockPos(7, 199, 5);
    private static final BlockPos FLOOR_TO = new BlockPos(15, 199, 12);

    @SubscribeEvent
    static void join(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !MachineScreens.testPlayer(player.getGameProfile().name())) return;
        active = player.level();
        for (var pos : BlockPos.betweenClosed(FLOOR_FROM, FLOOR_TO)) active.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        for (var machine : MachineScreens.values()) {
            for (boolean working : new boolean[]{false, true}) {
                active.setBlockAndUpdate(machine.position(working), WitcheryBlocks.ALL.get(machine.block).get().defaultBlockState());
            }
        }
        active.setBlockAndUpdate(MachineScreens.ALTAR, WitcheryBlocks.ALL.get("altar").get().defaultBlockState());
        player.getInventory().clearContent();
        player.getInventory().setItem(8, new ItemStack(Items.STICK, 3));
        player.teleportTo(11.5, 200, 8.5);
        Witchery.LOGGER.info("Machine screens fixture ready for {}", player.getGameProfile().name());
    }

    @SubscribeEvent
    static void prepare(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !MachineScreens.testPlayer(player.getGameProfile().name())) return;
        for (var machine : MachineScreens.values()) {
            if (!event.getPos().equals(machine.position(true))) continue;
            if (!(player.level().getBlockEntity(event.getPos()) instanceof Container container)) {
                throw new IllegalStateException("Missing machine fixture " + machine);
            }
            switch (machine) {
                case OVEN -> {
                    container.setItem(WitchesOvenBlockEntity.SLOT_INPUT, new ItemStack(Items.PORKCHOP, 16));
                    container.setItem(WitchesOvenBlockEntity.SLOT_FUEL, new ItemStack(Items.COAL, 4));
                }
                case DISTILLERY -> {
                    container.setItem(0, new ItemStack(Items.ENDER_PEARL, 16));
                    container.setItem(2, new ItemStack(WitcheryItems.ALL.get("ingredient_clayjar").get(), 48));
                }
                case WHEEL -> container.setItem(0, new ItemStack(Items.STRING, 64));
            }
        }
    }

    @SubscribeEvent
    static void charge(ServerTickEvent.Post event) {
        if (active != null && active.getBlockEntity(MachineScreens.ALTAR) instanceof AltarBlockEntity altar) {
            altar.chargeForTest(5000);
        }
    }

    @SubscribeEvent
    static void leave(PlayerEvent.PlayerLoggedOutEvent event) {
        if (active == null || !MachineScreens.testPlayer(event.getEntity().getGameProfile().name())) return;
        for (var machine : MachineScreens.values()) {
            for (boolean working : new boolean[]{false, true}) {
                var pos = machine.position(working);
                if (active.getBlockEntity(pos) instanceof Container container) container.clearContent();
                active.removeBlock(pos, false);
            }
        }
        active.removeBlock(MachineScreens.ALTAR, false);
        for (var pos : BlockPos.betweenClosed(FLOOR_FROM, FLOOR_TO)) active.removeBlock(pos, false);
        active = null;
        Witchery.LOGGER.info("Machine screens fixtures removed");
    }
}
