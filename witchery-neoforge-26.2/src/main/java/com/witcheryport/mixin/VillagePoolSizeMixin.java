package com.witcheryport.mixin;

import com.witcheryport.worldgen.VillageBuilding;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Streets reserve vertical space for the tallest house that can connect inside their bounding box. */
@Mixin(StructureTemplatePool.class)
public abstract class VillagePoolSizeMixin {
    @Inject(method = "getMaxSize", at = @At("RETURN"), cancellable = true)
    private void witchery$reserveFortificationHeight(StructureTemplateManager manager, CallbackInfoReturnable<Integer> result) {
        var pool = (StructureTemplatePool)(Object)this;
        boolean ordinaryHouses = pool.getTemplates().stream().anyMatch(entry -> {
            var id = VillageBuilding.location(entry.getFirst());
            if (id == null || !id.getNamespace().equals("minecraft")) return false;
            int houses = id.getPath().indexOf("/houses/");
            return houses >= 0 && id.getPath().startsWith("village/") && !id.getPath().contains("/zombie/");
        });
        if (ordinaryHouses) {
            int height = VillageBuilding.KEEP.enabled() ? 26 : 23;
            result.setReturnValue(Math.max(height, result.getReturnValue()));
        }
    }
}
