package com.witcheryport.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.witcheryport.client.ClientConfig;
import com.witcheryport.client.render.MagicalGlint;
import com.witcheryport.item.CaneSwordItem;
import com.witcheryport.item.HuntsmansSpearItem;
import com.witcheryport.item.MysticBranchItem;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CuboidItemModelWrapper.class)
abstract class WitcheryItemGlintMixin {
    @WrapOperation(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;hasFoil()Z"))
    private boolean witchery$renderItemGlint(ItemStack stack, Operation<Boolean> original,
            @Local(argsOnly = true) ItemDisplayContext context) {
        var item = stack.getItem();
        if (context == ItemDisplayContext.GUI || context == ItemDisplayContext.NONE
                || !(item instanceof MysticBranchItem || item instanceof HuntsmansSpearItem || item instanceof CaneSwordItem)) {
            return original.call(stack);
        }
        return ClientConfig.RENDER_3D_GLINT_EFFECT.get() && original.call(stack);
    }

    @WrapOperation(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState$LayerRenderState;setFoilType(Lnet/minecraft/client/renderer/item/ItemStackRenderState$FoilType;)V"))
    private void witchery$heldGlint(ItemStackRenderState.LayerRenderState layer, ItemStackRenderState.FoilType foil,
            Operation<Void> original, @Local(argsOnly = true) ItemStack stack, @Local(argsOnly = true) ItemDisplayContext context) {
        switch (context) {
            case FIRST_PERSON_LEFT_HAND, FIRST_PERSON_RIGHT_HAND, THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND -> {
                var style = switch (stack.getItem()) {
                    case MysticBranchItem ignored -> MagicalGlint.Style.GREEN;
                    case HuntsmansSpearItem ignored -> MagicalGlint.Style.GREEN;
                    case CaneSwordItem ignored -> MagicalGlint.Style.VIOLET;
                    default -> null;
                };
                if (style != null) {
                    ((MagicalGlint.ItemLayer) layer).witchery$setGlint(style);
                    return;
                }
            }
            default -> {
            }
        }
        original.call(layer, foil);
    }
}
