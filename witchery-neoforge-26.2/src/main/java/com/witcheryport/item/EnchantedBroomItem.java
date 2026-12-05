package com.witcheryport.item;

import com.witcheryport.entity.Broom;
import com.witcheryport.registry.WitcheryEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;

public final class EnchantedBroomItem extends Item {
    public EnchantedBroomItem(Properties properties) {
        super(properties.rarity(Rarity.EPIC).component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        Level level = context.getLevel();
        BlockPos position = context.getClickedPos().above();
        ItemStack stack = context.getItemInHand();
        if (player == null || !level.isInWorldBounds(position) || !level.getWorldBorder().isWithinBounds(position)
                || !level.mayInteract(player, position) || !player.mayUseItemAt(position, Direction.UP, stack)) {
            return InteractionResult.FAIL;
        }

        Broom broom = new Broom(WitcheryEntities.BROOM.get(), level);
        broom.snapTo(Vec3.atBottomCenterOf(position), player.getYRot(), 0);
        if (!level.noCollision(broom) || !level.getEntities(broom, broom.getBoundingBox(), entity -> entity.isAlive() && entity.isPickable()).isEmpty()) {
            return InteractionResult.FAIL;
        }

        if (level instanceof ServerLevel server) {
            broom.setCustomName(stack.get(DataComponents.CUSTOM_NAME));
            DyedItemColor color = stack.get(DataComponents.DYED_COLOR);
            if (color != null) broom.setBrushColor(color.rgb());
            if (!server.addFreshEntity(broom)) return InteractionResult.FAIL;
            stack.consume(1, player);
            server.gameEvent(player, GameEvent.ENTITY_PLACE, broom.position());
        }
        return InteractionResult.SUCCESS;
    }
}
