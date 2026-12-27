package com.witcheryport.mixin;

import com.witcheryport.Config;
import com.witcheryport.worldgen.VillageWallSelection;
import java.util.function.Predicate;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Structure.class)
public abstract class VillageWallSelectionMixin {
    @Inject(method = "generate", at = @At("RETURN"), cancellable = true)
    private void witchery$attachWallJob(Holder<Structure> selected, ResourceKey<Level> dimension, RegistryAccess registry,
                                       ChunkGenerator generator, BiomeSource biomes, RandomState state, StructureTemplateManager templates,
                                       long seed, ChunkPos chunk, int references, LevelHeightAccessor height, Predicate<Holder<Biome>> validBiome,
                                       CallbackInfoReturnable<StructureStart> result) {
        if (!dimension.equals(Level.OVERWORLD) || Config.TOWN_WALL_MODE.get() == 0 || Config.TOWN_WALL_WEIGHT.get() == 0) return;
        var original = result.getReturnValue();
        var id = selected.unwrapKey().map(key -> key.identifier()).orElse(null);
        var extended = VillageWallSelection.select(original, id, registry, generator, biomes, state, height, seed, chunk, references,
                Config.TOWN_WALL_MODE.get(), Config.TOWN_WALL_WEIGHT.get());
        if (extended != original) result.setReturnValue(extended);
    }
}
