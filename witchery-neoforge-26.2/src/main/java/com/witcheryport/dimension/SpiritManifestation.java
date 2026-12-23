package com.witcheryport.dimension;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.witcheryport.item.FetishItem;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryDimensions;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.ritual.RiteState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public final class SpiritManifestation {
    private SpiritManifestation() {}

    private static boolean needle(ItemStack stack) {
        return stack.is(WitcheryItems.ALL.get("ingredient_icyneedle").get());
    }

    public static void enter(ServerPlayer player) {
        if (!player.hasData(RiteState.MANIFEST) || player.getData(RiteState.MANIFEST) < 5
                || player.hasData(RiteState.SPIRIT_INVENTORY)) return;
        ServerLevel overworld = player.level().getServer().overworld();
        if (!move(player, overworld, player.blockPosition())) return;
        var inventory = player.getInventory();
        List<ItemStack> stored = new ArrayList<>();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            stored.add(needle(stack) ? ItemStack.EMPTY : inventory.removeItemNoUpdate(i));
        }
        player.setData(RiteState.SPIRIT_INVENTORY, stored);
        player.setData(RiteState.MANIFEST_GHOST, true);
        player.inventoryMenu.broadcastChanges();
    }

    public static void returnToSpirit(ServerPlayer player) {
        ServerLevel origin = player.level();
        Vec3 at = player.position();
        ServerLevel spirit = origin.getServer().getLevel(WitcheryDimensions.SPIRIT_WORLD);
        if (spirit == null || !move(player, spirit, player.blockPosition())) {
            player.setData(RiteState.MANIFEST, 5);
            return;
        }
        var inventory = player.getInventory();
        List<ItemStack> carried = new ArrayList<>();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.removeItemNoUpdate(i);
            if (stack.isEmpty()) continue;
            if (needle(stack) || stack.getItem() instanceof FetishItem && stack.getOrDefault(WitcheryComponents.SPIRIT_EFFECT.get(), 0) > 0) {
                carried.add(stack);
            } else {
                origin.addFreshEntity(new ItemEntity(origin, at.x, at.y, at.z, stack));
            }
        }
        restore(player);
        carried.forEach(inventory::placeItemBackInInventory);
        player.inventoryMenu.broadcastChanges();
    }

    /** Also recover the stored slots after death, without overwriting items kept on respawn. */
    public static void restore(ServerPlayer player) {
        List<ItemStack> stored = player.removeData(RiteState.SPIRIT_INVENTORY);
        RiteState.endManifestation(player);
        if (stored == null) return;
        var inventory = player.getInventory();
        for (int i = 0; i < stored.size(); i++) {
            ItemStack stack = stored.get(i);
            if (stack.isEmpty()) continue;
            if (inventory.getItem(i).isEmpty()) inventory.setItem(i, stack);
            else inventory.placeItemBackInInventory(stack);
        }
    }

    static boolean move(ServerPlayer player, ServerLevel target, BlockPos start) {
        if (!target.getWorldBorder().isWithinBounds(start)) return false;
        for (int offset = 0; offset < target.getHeight(); offset++) {
            for (int sign : new int[]{1, -1}) {
                BlockPos pos = start.above(sign * offset);
                if (pos.getY() <= target.getMinY() || pos.getY() >= target.getMaxY()) continue;
                if (!target.isEmptyBlock(pos.below()) && !target.getFluidState(pos.below()).is(FluidTags.LAVA)
                        && target.isEmptyBlock(pos) && target.isEmptyBlock(pos.above())) {
                    double x = start.getX() == player.getBlockX() ? player.getX() : start.getX() + 0.5;
                    double z = start.getZ() == player.getBlockZ() ? player.getZ() : start.getZ() + 0.5;
                    return player.teleportTo(target, x, pos.getY(), z, Set.of(),
                            player.getYRot(), player.getXRot(), true);
                }
            }
        }
        return false;
    }
}
