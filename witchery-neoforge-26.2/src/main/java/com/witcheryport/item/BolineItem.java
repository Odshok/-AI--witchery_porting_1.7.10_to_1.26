package com.witcheryport.item;

import com.witcheryport.Witchery;
import com.witcheryport.block.PlantMineBlock;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

/** An iron-durability harvesting knife with the damage of a wooden sword. */
@EventBusSubscriber(modid = Witchery.MODID)
public final class BolineItem extends ShearsItem {
    public BolineItem(Properties properties) {
        super(properties.sword(ToolMaterial.IRON, 1.0F, -2.4F).rarity(Rarity.UNCOMMON));
    }

    @Override
    public float getDestroySpeed(ItemStack stack, BlockState state) {
        if (state.is(Blocks.COBWEB) || state.is(WitcheryBlocks.ALL.get("web").get()) || state.is(BlockTags.LEAVES)) {
            return 15.0F;
        }
        if (state.getBlock() instanceof PlantMineBlock || state.is(BlockTags.WOOL)) {
            return 5.0F;
        }
        return super.getDestroySpeed(stack, state);
    }

    @Override
    public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity miner) {
        if (!level.isClientSide() && !state.is(Blocks.COBWEB) && !state.is(BlockTags.LEAVES)
                && !state.is(BlockTags.SWORD_INSTANTLY_MINES) && state.getDestroySpeed(level, pos) != 0.0F) {
            stack.hurtAndBreak(2, miner, EquipmentSlot.MAINHAND);
        }
        return true;
    }

    @SubscribeEvent
    static void onBlockDrops(BlockDropsEvent event) {
        if (!event.getTool().is(WitcheryItems.ALL.get("boline").get())) {
            return;
        }
        BlockState state = event.getState();
        ItemStack harvested;
        if (state.getBlock() instanceof PlantMineBlock) {
            harvested = PlantMineBlock.stackOf(state);
        } else if (state.is(Blocks.COBWEB) || state.is(WitcheryBlocks.ALL.get("bloodrose").get()) || state.is(BlockTags.LEAVES)) {
            harvested = new ItemStack(state.getBlock());
        } else {
            return;
        }
        event.getDrops().clear();
        BlockPos pos = event.getPos();
        ItemEntity drop = new ItemEntity(event.getLevel(), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, harvested);
        drop.setDefaultPickUpDelay();
        event.getDrops().add(drop);
    }
}
