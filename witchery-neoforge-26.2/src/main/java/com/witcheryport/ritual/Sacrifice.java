package com.witcheryport.ritual;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * What a ritual asks for. {@link #isMatch} decides whether the circle can start the ritual (and removes what it
 * would use from the lists so later sacrifices do not count the same item twice); {@link #addSteps} adds the
 * steps that really take the items or power once the ritual runs.
 */
public abstract class Sacrifice {

    /** Everything lying on the circle, in one place for matching. */
    public record Offering(ServerLevel level, BlockPos circle, int maxDistance, List<ItemEntity> items) {
    }

    public abstract boolean isMatch(Offering offering);

    public void addSteps(List<RitualStep> steps, AABB bounds, int maxDistance) {
    }

    /** True when the item entity is close enough to the circle's centre to be offered. */
    protected static boolean inRange(ItemEntity entity, BlockPos circle, int maxDistance) {
        Vec3 centre = Vec3.atCenterOf(circle);
        return entity.position().distanceTo(centre) <= maxDistance + 0.5;
    }

    /** An offered item counts if it is the wanted item; a taglock kit only counts once it holds a creature's hair. */
    protected static boolean matches(ItemStack stack, Item wanted) {
        if (!stack.is(wanted)) {
            return false;
        }
        return !(wanted instanceof com.witcheryport.item.TaglockKitItem) || stack.has(com.witcheryport.registry.WitcheryComponents.BOUND_ENTITY.get());
    }

    // --- living sacrifices ---

    /** A living creature of this type standing at the circle is consumed. */
    public static class Living extends Sacrifice {
        final net.minecraft.world.entity.EntityType<?> type;

        public net.minecraft.world.entity.EntityType<?> type() { return type; }

        public Living(net.minecraft.world.entity.EntityType<?> type) {
            this.type = type;
        }

        @Override
        public boolean isMatch(Offering offering) {
            return true;
        }

        @Override
        public void addSteps(List<RitualStep> steps, AABB bounds, int maxDistance) {
            steps.add(new RitualStep(false) {
                @Override
                protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                    if (ticks % 20 != 0) {
                        return Result.STARTING;
                    }
                    Vec3 centre = Vec3.atCenterOf(pos);
                    for (net.minecraft.world.entity.Entity entity : level.getEntities(type, bounds, e -> true)) {
                        if (entity.position().distanceTo(centre) <= maxDistance + 1.5) {
                            entity.discard();
                            level.sendParticles(net.minecraft.core.particles.ParticleTypes.PORTAL, entity.getX(), entity.getY() + 1.0, entity.getZ(), 16, 0.5, 1.0, 0.5, 0.1);
                            return Result.COMPLETED;
                        }
                    }
                    ritual.sendMessage(level, "witchery.rite.missinglivingsacrifice");
                    return Result.ABORTED_REFUND;
                }
            });
        }
    }

    // --- items ---

    /** All of these items (one each) must be on the circle. */
    public static class Items extends Sacrifice {
        final List<Item> items;

        public List<Item> items() { return List.copyOf(items); }

        public Items(List<Item> items) {
            this.items = items;
        }

        @Override
        public boolean isMatch(Offering offering) {
            List<ItemEntity> used = new java.util.ArrayList<>();
            for (Item wanted : items) {
                ItemEntity found = null;
                for (ItemEntity entity : offering.items()) {
                    if (!used.contains(entity) && matches(entity.getItem(), wanted) && inRange(entity, offering.circle(), offering.maxDistance())) {
                        found = entity;
                        break;
                    }
                }
                if (found == null) {
                    return false;
                }
                used.add(found);
            }
            offering.items().removeAll(used);
            return true;
        }

        @Override
        public void addSteps(List<RitualStep> steps, AABB bounds, int maxDistance) {
            for (Item item : items) {
                steps.add(new TakeItemStep(item, bounds, maxDistance, false));
            }
        }
    }

    /** An item that is used if it is there but is not needed to start the ritual (e.g. a waystone to aim it). */
    public static class OptionalItem extends Sacrifice {
        final Item item;

        public Item item() { return item; }

        public OptionalItem(Item item) {
            this.item = item;
        }

        @Override
        public boolean isMatch(Offering offering) {
            for (ItemEntity entity : offering.items()) {
                if (matches(entity.getItem(), item) && inRange(entity, offering.circle(), offering.maxDistance())) {
                    offering.items().remove(entity);
                    break;
                }
            }
            return true;
        }

        @Override
        public void addSteps(List<RitualStep> steps, AABB bounds, int maxDistance) {
            steps.add(new TakeItemStep(item, bounds, maxDistance, true));
        }
    }

    /** Altar power drawn from the nearest altar in range, checked every {@code frequency} ticks. */
    public static class Power extends Sacrifice {
        final float power;
        final int frequency;

        public float amount() { return power; }

        public Power(float power, int frequency) {
            this.power = power;
            this.frequency = frequency;
        }

        @Override
        public boolean isMatch(Offering offering) {
            return true;
        }

        @Override
        public void addSteps(List<RitualStep> steps, AABB bounds, int maxDistance) {
            steps.add(new PowerStep(power, frequency));
        }
    }

    /** Every part must match. */
    public static class All extends Sacrifice {
        final List<Sacrifice> parts;

        public List<Sacrifice> parts() { return List.copyOf(parts); }

        public All(List<Sacrifice> parts) {
            this.parts = parts;
        }

        @Override
        public boolean isMatch(Offering offering) {
            for (Sacrifice part : parts) {
                if (!part.isMatch(offering)) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public void addSteps(List<RitualStep> steps, AABB bounds, int maxDistance) {
            for (Sacrifice part : parts) {
                part.addSteps(steps, bounds, maxDistance);
            }
        }
    }

    // --- steps ---

    /** Takes one matching item off the circle (once a second). Required items abort the ritual if they have gone. */
    private static class TakeItemStep extends RitualStep {
        private final Item item;
        private final AABB bounds;
        private final int maxDistance;
        private final boolean optional;

        TakeItemStep(Item item, AABB bounds, int maxDistance, boolean optional) {
            super(false);
            this.item = item;
            this.bounds = bounds;
            this.maxDistance = maxDistance;
            this.optional = optional;
        }

        @Override
        protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
            if (ticks % 20 != 0) {
                return Result.STARTING;
            }
            for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, bounds)) {
                if (matches(entity.getItem(), item) && inRange(entity, pos, maxDistance)) {
                    ItemStack stack = entity.getItem();
                    ritual.sacrificedItems().add(new SacrificedItem(stack.copyWithCount(1), entity.blockPosition()));
                    if (stack.getCount() > 1) {
                        entity.setItem(stack.copyWithCount(stack.getCount() - 1));
                    } else {
                        entity.discard();
                    }
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION, entity.getX(), entity.getY() + 0.3, entity.getZ(), 1, 0, 0, 0, 0);
                    return Result.COMPLETED;
                }
            }
            for (com.witcheryport.block.entity.GrassperBlockEntity grassper : com.witcheryport.block.entity.GrassperBlockEntity.around(level, pos)) {
                if (matches(grassper.getStack(), item)) {
                    BlockPos at = grassper.getBlockPos();
                    ritual.sacrificedItems().add(new SacrificedItem(grassper.getStack().copyWithCount(1), at));
                    grassper.setStack(ItemStack.EMPTY);
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION, at.getX() + 0.5, at.getY() + 0.8, at.getZ() + 0.5, 1, 0, 0, 0, 0);
                    return Result.COMPLETED;
                }
            }
            if (optional) {
                return Result.COMPLETED;
            }
            ritual.sendMessage(level, "witchery.rite.missingitem");
            return Result.ABORTED_REFUND;
        }
    }

    private static class PowerStep extends RitualStep {
        private final float power;
        private final int frequency;

        PowerStep(float power, int frequency) {
            super(false);
            this.power = power;
            this.frequency = frequency;
        }

        @Override
        protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
            if (ticks % frequency != 0) {
                return Result.STARTING;
            }
            if (com.witcheryport.power.PowerSources.inRange(level, pos).isEmpty()) {
                ritual.sendMessage(level, "witchery.rite.missingpowersource");
                return Result.ABORTED_REFUND;
            }
            if (com.witcheryport.power.PowerSources.consume(level, pos, power)) {
                return Result.COMPLETED;
            }
            ritual.sendMessage(level, "witchery.rite.insufficientpower");
            return Result.ABORTED_REFUND;
        }
    }
}
