package com.witcheryport.brew;

import org.jspecify.annotations.Nullable;

import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.ritual.BiomePainter;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;

/**
 * Shifting seasons (legacy BrewActionBiomeChange): a biome note in the brew turns the land where it lands into the note's
 * biome, and a biome without rain melts the snow there. A thrown brew changes a circle of 1 + strength blocks, a cauldron
 * ritual one of 16 + 16 x strength. The brew only ever splashes: gas, liquid and triggered dispersals are ignored.
 * The biome is remembered with the ingredient ("witchery:biomenote#minecraft:desert"); a note without a biome does nothing.
 */
final class SeasonsAction extends BrewAction.Effect {
    static final String KEY = "witchery:biomenote";

    SeasonsAction(BrewAction.NameElement name) {
        super(KEY, name, 5000, 8, null, SeasonsAction::change);
    }

    @Override
    public @Nullable String dataOf(ItemStack stack) {
        ResourceKey<Biome> biome = stack.get(WitcheryComponents.BIOME.get());
        return biome == null ? null : biome.identifier().toString();
    }

    @Override
    public void prepareImpact(ImpactModifiers modifiers) {
        modifiers.onlyInstant = true;
    }

    private static void change(ServerLevel level, BlockPos pos, Direction side, int radius, EffectModifiers modifiers) {
        Identifier id = modifiers.data == null ? null : Identifier.tryParse(modifiers.data);
        if (id == null) {
            return;
        }
        level.registryAccess().lookupOrThrow(Registries.BIOME).get(ResourceKey.create(Registries.BIOME, id)).ifPresent(biome -> {
            int legacyRadius = modifiers.ritualised ? 16 + modifiers.getStrength() * 16 : 1 + modifiers.getStrength();
            // the legacy filled circle of radius r reached r - 1 blocks out (radius 1 = the struck column)
            BiomePainter.paint(level, pos, legacyRadius - 1, biome, true);
        });
    }
}
