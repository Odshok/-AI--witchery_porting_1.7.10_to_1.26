package com.witcheryport.ritual.rite;

import java.util.List;
import java.util.function.Supplier;

import com.witcheryport.prediction.Predictions;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.Rite;
import com.witcheryport.ritual.RitualStep;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Conjures an item above the circle, optionally binding it to the circle position or copying another bound item. */
public class SummonItemRite implements Rite {
    public enum Binding {
        /** nothing special */
        NONE,
        /** bound to the position of this circle */
        LOCATION,
        /** gets the location of a bound item that was sacrificed */
        COPY_LOCATION,
        /** bound to whoever started the ritual (a waystone that leads to them) */
        ENTITY,
        PLAYER
    }

    private final Supplier<Item> item;
    private final int count;
    private final Binding binding;

    public SummonItemRite(Supplier<Item> item, int count, Binding binding) {
        this.item = item;
        this.count = count;
        this.binding = binding;
    }

    @Override
    public void addSteps(List<RitualStep> steps) {
        steps.add(new RitualStep(false) {
            @Override
            protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                if (ticks % 20 != 0) {
                    return Result.STARTING;
                }
                ItemStack stack = new ItemStack(item.get(), count);
                if (binding == Binding.LOCATION) {
                    stack.set(WitcheryComponents.BOUND_LOCATION.get(), GlobalPos.of(level.dimension(), pos));
                } else if (binding == Binding.ENTITY) {
                    net.minecraft.server.level.ServerPlayer player = ritual.getInitiatingPlayer(level);
                    if (player != null) {
                        stack.set(WitcheryComponents.BOUND_ENTITY.get(), new WitcheryComponents.BoundEntity(player.getUUID(), player.getGameProfile().name()));
                    }
                } else if (binding == Binding.PLAYER) {
                    net.minecraft.world.entity.player.Player target = null;
                    var bounds = new net.minecraft.world.phys.AABB(pos.getX()-4, pos.getY(), pos.getZ()-4,
                            pos.getX()+4, pos.getY()+1, pos.getZ()+4);
                    for (var player : level.getEntitiesOfClass(net.minecraft.world.entity.player.Player.class, bounds)) {
                        if (player.distanceToSqr(pos.getX(), pos.getY(), pos.getZ()) <= 16.0) {
                            target = player;
                        }
                    }
                    if (target == null) return Result.ABORTED_REFUND;
                    stack.set(WitcheryComponents.BOUND_ENTITY.get(),
                            new WitcheryComponents.BoundEntity(target.getUUID(), target.getGameProfile().name()));
                } else if (binding == Binding.COPY_LOCATION) {
                    for (SacrificedItem sacrificed : ritual.sacrificedItems()) {
                        GlobalPos bound = sacrificed.stack().get(WitcheryComponents.BOUND_LOCATION.get());
                        if (bound != null) {
                            stack.set(WitcheryComponents.BOUND_LOCATION.get(), bound);
                            break;
                        }
                    }
                }
                if (stack.is(WitcheryBlocks.ALL.get("crystalball").get().asItem())) {
                    // conjuring a crystal ball teaches its maker to tell fortunes (legacy RiteSummonItem)
                    net.minecraft.server.level.ServerPlayer player = ritual.getInitiatingPlayer(level);
                    if (player != null) {
                        Predictions.setFortuneTeller(player, true);
                    }
                }
                ItemEntity entity = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5, stack, 0.0, 0.3, 0.0);
                level.addFreshEntity(entity);
                level.sendParticles(ParticleTypes.WITCH, entity.getX(), entity.getY(), entity.getZ(), 12, 0.3, 0.3, 0.3, 0.05);
                return Result.COMPLETED;
            }
        });
    }
}
