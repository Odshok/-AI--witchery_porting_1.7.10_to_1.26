package com.witcheryport.mixin;

import com.witcheryport.ritual.RiteState;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntity.class)
abstract class DeathDropMergeMixin {
    // Legacy owner NBT prevented stacking across owners. Keep the marker off inventory stacks.
    @Inject(method = "tryToMerge", at = @At("HEAD"), cancellable = true)
    private void witchery$checkOwner(ItemEntity other, CallbackInfo callback) {
        ItemEntity self = (ItemEntity) (Object) this;
        boolean marked = self.hasData(RiteState.DROP_OWNER);
        if (marked != other.hasData(RiteState.DROP_OWNER)
                || marked && !self.getData(RiteState.DROP_OWNER).equals(other.getData(RiteState.DROP_OWNER))) {
            callback.cancel();
        }
    }
}
