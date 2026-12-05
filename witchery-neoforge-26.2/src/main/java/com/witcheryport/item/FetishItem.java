package com.witcheryport.item;

import com.witcheryport.infusion.FetishEffect;
import com.witcheryport.registry.WitcheryComponents;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

public final class FetishItem extends BlockItem {
    public FetishItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        Component name = super.getName(stack);
        FetishEffect effect = FetishEffect.byId(stack.getOrDefault(WitcheryComponents.SPIRIT_EFFECT.get(), 0));
        return effect == null ? name : Component.translatable("witchery.fetish.named", name, effect.displayName());
    }
}
