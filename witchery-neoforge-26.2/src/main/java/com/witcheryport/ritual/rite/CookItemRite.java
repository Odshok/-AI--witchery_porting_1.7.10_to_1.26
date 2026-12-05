package com.witcheryport.ritual.rite;

import java.util.List;
import java.util.Optional;

import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.Rite;
import com.witcheryport.ritual.RitualStep;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.phys.AABB;

/** Cooks every smeltable food lying near the circle; some of it burns to charcoal. Fails if there is nothing to cook. */
public class CookItemRite implements Rite {
    private final float radius;
    private final double burnChance;

    public CookItemRite(float radius, double burnChance) {
        this.radius = radius;
        this.burnChance = burnChance;
    }

    @Override
    public void addSteps(List<RitualStep> steps) {
        steps.add(new RitualStep(false) {
            @Override
            protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                if (ticks % 20 != 0) {
                    return Result.STARTING;
                }
                AABB bounds = new AABB(pos.getX() + 0.5 - radius, pos.getY(), pos.getZ() + 0.5 - radius, pos.getX() + 0.5 + radius, pos.getY() + 1,
                        pos.getZ() + 0.5 + radius);
                int cooked = 0;
                for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, bounds)) {
                    ItemStack stack = entity.getItem();
                    ItemStack result = smeltFood(level, stack);
                    if (result.isEmpty() || stack.isEmpty()) {
                        continue;
                    }
                    int size = stack.getCount();
                    int burnt = 0;
                    for (int i = 0; i < size; i++) {
                        if (level.getRandom().nextDouble() < burnChance) {
                            burnt++;
                        }
                    }
                    entity.discard();
                    if (size - burnt > 0) {
                        spawn(level, pos, result.copyWithCount((size - burnt) * result.getCount()));
                    }
                    if (burnt > 0) {
                        spawn(level, pos, new ItemStack(Items.CHARCOAL, burnt));
                    }
                    cooked++;
                }
                if (cooked == 0) {
                    return Result.ABORTED_REFUND;
                }
                level.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 30, 1.5, 0.5, 1.5, 0.02);
                level.playSound(null, pos, SoundEvents.GHAST_SHOOT, SoundSource.BLOCKS, 1.0F, 1.0F);
                return Result.COMPLETED;
            }
        });
    }

    private static ItemStack smeltFood(ServerLevel level, ItemStack stack) {
        Optional<RecipeHolder<SmeltingRecipe>> recipe = level.recipeAccess().getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(stack), level);
        if (recipe.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack result = recipe.get().value().assemble(new SingleRecipeInput(stack));
        return result.get(DataComponents.FOOD) != null ? result : ItemStack.EMPTY;
    }

    private static void spawn(ServerLevel level, BlockPos pos, ItemStack stack) {
        level.addFreshEntity(new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, stack, 0.0, 0.1, 0.0));
    }
}
