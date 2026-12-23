package com.witcheryport.block;

import com.witcheryport.effect.WitchEffectEvents;
import com.witcheryport.entity.Nightmare;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.vampire.Vampirism;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;

public final class SpiritLiquidBlock extends LiquidBlock {
    private final boolean spirit;

    public SpiritLiquidBlock(FlowingFluid fluid, Properties properties, boolean spirit) {
        super(fluid, properties);
        this.spirit = spirit;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        if (spirit && level instanceof ServerLevel server && state.getFluidState().isSource() && SpiritPortalBlock.open(server, pos)) return;
        super.onPlace(state, level, pos, old, moved);
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects, boolean precise) {
        super.entityInside(state, level, pos, entity, effects, precise);
        if (level.isClientSide()) return;
        if (entity instanceof LivingEntity living) {
            boolean hostile = living.is(EntityTypeTags.UNDEAD) || WitchEffectEvents.isDemonic(living)
                    || living instanceof Player player && Vampirism.isVampire(player)
                    || spirit && living instanceof Nightmare;
            var effect = spirit == hostile ? MobEffects.WEAKNESS : MobEffects.REGENERATION;
            if (!living.hasEffect(effect)) {
                living.addEffect(new MobEffectInstance(effect, spirit && hostile ? 300 : 100, 1));
            }
        } else if (spirit && entity instanceof ItemEntity item && item.getItem().is(WitcheryItems.ALL.get("ingredient_disturbedcotton").get())) {
            item.setItem(new ItemStack(WitcheryItems.ALL.get("somniancotton").get(), item.getItem().getCount()));
        }
    }
}
