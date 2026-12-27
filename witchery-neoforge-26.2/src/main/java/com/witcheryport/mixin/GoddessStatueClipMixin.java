package com.witcheryport.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.witcheryport.block.GoddessStatueBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A horizontal ray through the head never visits the cell containing the statue's base. */
@Mixin(BlockGetter.class)
public interface GoddessStatueClipMixin {
    @ModifyReturnValue(method = "lambda$clip$0", at = @At("RETURN"))
    private BlockHitResult witchery$clipStatueTop(BlockHitResult result, ClipContext context, BlockPos pos) {
        if (result != null || ((ClipContextAccessor) context).witchery$blockMode() != ClipContext.Block.OUTLINE) {
            return result;
        }
        BlockGetter level = (BlockGetter) this;
        BlockPos base = pos.below();
        var state = level.getBlockState(base);
        if (state.getBlock() instanceof GoddessStatueBlock) {
            var hit = context.getBlockShape(state, level, base).clip(context.getFrom(), context.getTo(), base);
            if (hit != null && hit.getLocation().y >= pos.getY()) return hit;
        }
        return null;
    }
}
