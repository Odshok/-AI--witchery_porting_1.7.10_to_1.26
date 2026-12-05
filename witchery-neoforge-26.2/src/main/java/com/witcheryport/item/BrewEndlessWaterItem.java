package com.witcheryport.item;

import java.util.function.Consumer;

import com.witcheryport.block.entity.CauldronBlockEntity;
import com.witcheryport.block.entity.KettleBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Brew of Endless Water (legacy ItemBrewEndlessWater): a hundred pourings of water. It fills a vanilla cauldron, the witch's
 * cauldron (a whole potful) or the kettle (a bucketful), or puts water where it is used.
 */
public class BrewEndlessWaterItem extends Item {
    public BrewEndlessWaterItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
        builder.accept(Component.translatable("item.witchery.brew.water.tip", stack.getMaxDamage() - stack.getDamageValue(), stack.getMaxDamage()));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();
        ItemStack stack = context.getItemInHand();
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        BlockState state = level.getBlockState(pos);
        boolean used = false;
        if (level.getBlockEntity(pos) instanceof CauldronBlockEntity cauldron) {
            used = cauldron.fill(CauldronBlockEntity.CAPACITY) > 0;
        } else if (level.getBlockEntity(pos) instanceof KettleBlockEntity kettle) {
            used = kettle.fillWater();
        } else if (state.is(Blocks.CAULDRON) || state.is(Blocks.WATER_CAULDRON) && state.getValue(LayeredCauldronBlock.LEVEL) < 3) {
            level.setBlock(pos, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3), 3);
            used = true;
        } else {
            BlockPos at = pos.relative(context.getClickedFace());
            if (level.getBlockState(at).canBeReplaced() && (player == null || level.mayInteract(player, at))) {
                level.setBlock(at, Blocks.WATER.defaultBlockState(), 3);
                used = true;
            }
        }
        if (used) {
            level.playSound(null, pos, SoundEvents.PLAYER_SPLASH, SoundSource.BLOCKS, 0.5F, 1.0F);
            if (player == null || !player.isCreative()) {
                stack.hurtAndBreak(1, (net.minecraft.server.level.ServerLevel) level, player, item -> {
                });
            }
        }
        return InteractionResult.SUCCESS;
    }
}
