package com.witcheryport.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.witcheryport.worldgen.VillageBuilding;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** A placer belongs to one jigsaw start. Merge the house candidates for that start only. */
@Mixin(targets = "net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement$Placer")
public abstract class VillageJigsawMixin {
    @Shadow @Final private Registry<StructureTemplatePool> pools;
    @Shadow @Final private List<? super PoolElementStructurePiece> pieces;
    @Shadow @Final private int maxDepth;
    @Unique private final EnumMap<VillageBuilding, Integer> witchery$limits = new EnumMap<>(VillageBuilding.class);

    @WrapOperation(method = "tryPlacingChildren", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/structure/pools/StructureTemplatePool;getShuffledTemplates(Lnet/minecraft/util/RandomSource;)Ljava/util/List;", ordinal = 0))
    private List<StructurePoolElement> witchery$mergeVillageBuildings(StructureTemplatePool pool, RandomSource random,
                                                                      Operation<List<StructurePoolElement>> original) {
        List<StructurePoolElement> candidates = original.call(pool, random);
        if (!(pieces.getFirst() instanceof PoolElementStructurePiece center)
                || !VillageBuilding.isVillageCenter(center.getElement())) return candidates;

        boolean ordinaryHouses = VillageBuilding.isOrdinaryCenter(center.getElement()) && VillageBuilding.isHousePool(pools.getKey(pool));
        for (VillageBuilding building : VillageBuilding.values()) {
            boolean eligible = ordinaryHouses && building.enabled();
            int used = (int)pieces.stream().filter(piece -> piece instanceof PoolElementStructurePiece p
                    && building.matches(p.getElement())).count();
            int remaining = eligible ? witchery$limits.computeIfAbsent(building, b -> b.limit(random, maxDepth)) - used : 0;
            boolean allowed = remaining > 0;
            boolean present = candidates.stream().anyMatch(building::matches);
            if (!allowed) {
                // Honour configuration and the cap even if a datapack contributed this same template.
                if (present) candidates = candidates.stream().filter(element -> !building.matches(element)).toList();
            } else if (!present) {
                StructureTemplatePool addition = pools.getValue(building.template);
                if (addition == null) continue;
                // Inserting each weighted entry at a uniform position shuffles the combined list.
                List<StructurePoolElement> merged = new ArrayList<>(candidates);
                int weight = building.candidateWeight(remaining);
                List<StructurePoolElement> added = weight > 0
                        ? java.util.Collections.nCopies(weight, addition.getTemplates().getFirst().getFirst())
                        : addition.getShuffledTemplates(random);
                for (StructurePoolElement element : added) {
                    if (building.matches(element)) merged.add(random.nextInt(merged.size() + 1), element);
                }
                candidates = merged;
            }
        }
        return candidates;
    }
}
