package com.witcheryport.ritual.rite;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import com.witcheryport.block.AreaMarkers;
import com.witcheryport.entity.Death;
import com.witcheryport.entity.Demon;
import com.witcheryport.entity.Imp;
import com.witcheryport.entity.LordOfTorment;
import com.witcheryport.entity.Reflection;
import com.witcheryport.entity.SummonedUndead;
import com.witcheryport.item.SpectralStoneItem;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryComponents.BoundEntity;
import com.witcheryport.registry.WitcheryEffects;
import com.witcheryport.registry.WitcheryDimensions;
import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.Rite;
import com.witcheryport.ritual.RitualStep;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The smaller rites: teleporting to a bound waystone (or to a player the waystone is bound to) and teleporting a creature to
 * the circle, banishing demons, transposing ores to the surface, calling animals from far away, and capturing summoned undead
 * in a spectral stone.
 */
public final class MiscRites {
    private MiscRites() {
    }

    /** Teleports an entity to a place, in the same or another dimension. */
    public static boolean teleport(Entity entity, ServerLevel target, Vec3 pos) {
        if (entity.teleport(new TeleportTransition(target, pos, Vec3.ZERO, entity.getYRot(), entity.getXRot(), TeleportTransition.DO_NOTHING)) == null) {
            return false;
        }
        if (target.getServer() != null) {
            target.sendParticles(ParticleTypes.PORTAL, pos.x, pos.y + 1.0, pos.z, 30, 0.4, 0.8, 0.4, 0.2);
            target.playSound(null, BlockPos.containing(pos), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
        }
        return true;
    }

    private static boolean inhibited(LivingEntity entity) {
        net.minecraft.core.Holder<MobEffect> effect = WitcheryEffects.ALL.get("enderinhibition");
        return effect != null && entity.hasEffect(effect);
    }

    private static boolean isInhibited(Entity entity) {
        return entity instanceof LivingEntity living && inhibited(living);
    }

    /** Teleports everything near the circle to where the sacrificed waystone is bound (a place, or a player). */
    public static class TeleportToWaystone implements Rite {
        private final int radius;

        public TeleportToWaystone(int radius) {
            this.radius = radius;
        }

        @Override
        public void addSteps(List<RitualStep> steps) {
            steps.add(new RitualStep(false) {
                @Override
                protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                    if (ticks % 20 != 0) {
                        return Result.STARTING;
                    }
                    ServerLevel destinationLevel = null;
                    Vec3 destination = null;
                    for (SacrificedItem sacrificed : ritual.sacrificedItems()) {
                        GlobalPos bound = sacrificed.stack().get(WitcheryComponents.BOUND_LOCATION.get());
                        if (bound != null) {
                            destinationLevel = level.getServer().getLevel(bound.dimension());
                            destination = Vec3.atBottomCenterOf(bound.pos());
                            break;
                        }
                        BoundEntity boundEntity = sacrificed.stack().get(WitcheryComponents.BOUND_ENTITY.get());
                        if (boundEntity != null) {
                            LivingEntity target = com.witcheryport.item.Taglocks.find(level.getServer(), boundEntity.id());
                            if (target != null && target.level() instanceof ServerLevel targetLevel) {
                                destinationLevel = targetLevel;
                                destination = target.position();
                            }
                            break;
                        }
                    }
                    if (destinationLevel == null || destination == null || WitcheryDimensions.blocksWaystone(level, destinationLevel)) {
                        return Result.ABORTED_REFUND;
                    }
                    boolean sent = false;
                    AABB area = new AABB(pos).inflate(radius);
                    for (Entity entity : level.getEntitiesOfClass(Entity.class, area, e -> e.position().distanceTo(Vec3.atCenterOf(pos)) < radius)) {
                        if (!isInhibited(entity)) {
                            sent |= teleport(entity, destinationLevel, destination);
                        }
                    }
                    return sent ? Result.COMPLETED : Result.ABORTED_REFUND;
                }
            });
        }
    }

    /**
     * Pulls the creature whose hair is in the taglock kit to the circle. Only anti-voodoo poppets the victim carries
     * next to a fetish of enhanced poppets stop it (legacy onlyBoosted).
     */
    public static class TeleportEntity implements Rite {
        public TeleportEntity(int radius) {
        }

        @Override
        public void addSteps(List<RitualStep> steps) {
            steps.add(new RitualStep(false) {
                @Override
                protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                    if (ticks % 20 != 0) {
                        return Result.STARTING;
                    }
                    for (SacrificedItem sacrificed : ritual.sacrificedItems()) {
                        BoundEntity bound = sacrificed.stack().get(WitcheryComponents.BOUND_ENTITY.get());
                        if (bound == null) {
                            continue;
                        }
                        LivingEntity victim = com.witcheryport.item.Taglocks.find(level.getServer(), bound.id());
                        if (victim == null || level.dimension() == WitcheryDimensions.SPIRIT_WORLD
                                || victim.level().dimension() == WitcheryDimensions.SPIRIT_WORLD) {
                            ritual.sendMessage(level, "witchery.rite.victimnotfound");
                            return Result.ABORTED_REFUND;
                        }
                        if (com.witcheryport.poppet.Poppets.hunterCurseProtection(victim)
                                || AreaMarkers.isProtected(victim, AreaMarkers.Cause.TELEPORT_PULL)) {
                            ritual.sendMessage(level, "witchery.rite.blackmagicdampening");
                            return Result.ABORTED_REFUND;
                        }
                        if (com.witcheryport.poppet.Poppets.voodooProtection(ritual.getInitiatingPlayer(level), null, victim, true, true)) {
                            ritual.sendMessage(level, "witchery.rite.voodooprotectionactivated");
                            return Result.ABORTED_REFUND;
                        }
                        if (inhibited(victim)) {
                            return Result.ABORTED_REFUND;
                        }
                        teleport(victim, level, Vec3.atBottomCenterOf(pos.above()));
                        return Result.COMPLETED;
                    }
                    return Result.ABORTED_REFUND;
                }
            });
        }
    }

    /** Sends away every demon, Death, Lord of Torment, imp and reflection near the circle. */
    public static class BanishDemon implements Rite {
        private final int radius;

        public BanishDemon(int radius) {
            this.radius = radius;
        }

        @Override
        public void addSteps(List<RitualStep> steps) {
            steps.add(new RitualStep(false) {
                @Override
                protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                    if (ticks % 20 != 0) {
                        return Result.STARTING;
                    }
                    level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 1.0F);
                    AABB area = new AABB(pos).inflate(radius);
                    for (net.minecraft.world.entity.Mob mob : level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, area)) {
                        if ((mob instanceof Demon || mob instanceof Death || mob instanceof LordOfTorment || mob instanceof Imp || mob instanceof Reflection)
                                && mob.distanceToSqr(Vec3.atCenterOf(pos)) < (double) radius * radius) {
                            level.sendParticles(ParticleTypes.EXPLOSION, mob.getX(), mob.getY() + 1.0, mob.getZ(), 3, 0.5, 1.0, 0.5, 0.0);
                            mob.discard();
                        }
                    }
                    return Result.COMPLETED;
                }
            });
        }
    }

    /** Digs the named ores out of the ground below the circle layer by layer and drops them at the surface. */
    public static class TransposeOres implements Rite {
        private final int radius;
        private final int pulses;
        private final Block[] blocks;

        public TransposeOres(int radius, int pulses, Block... blocks) {
            this.radius = radius;
            this.pulses = pulses;
            this.blocks = blocks;
        }

        @Override
        public void addSteps(List<RitualStep> steps) {
            steps.add(new RitualStep(false) {
                private int step;

                @Override
                public int getCurrentStage() {
                    return step;
                }

                @Override
                protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                    if (ticks % 10 != 0) {
                        return Result.STARTING;
                    }
                    step++;
                    int y = pos.getY() - step;
                    int types = ritual.covenSize() == 6 ? 2 : 1;
                    for (int x = pos.getX() - radius; x <= pos.getX() + radius; x++) {
                        for (int z = pos.getZ() - radius; z <= pos.getZ() + radius; z++) {
                            BlockPos at = new BlockPos(x, y, z);
                            Block block = level.getBlockState(at).getBlock();
                            for (int t = 0; t < Math.min(types, blocks.length); t++) {
                                if (block == blocks[t]) {
                                    level.removeBlock(at, false);
                                    level.addFreshEntity(new ItemEntity(level, pos.getX() - radius + level.getRandom().nextInt(2 * radius + 1) + 0.5, pos.getY() + 2.0,
                                            pos.getZ() - radius + level.getRandom().nextInt(2 * radius + 1) + 0.5, new ItemStack(blocks[t])));
                                }
                            }
                        }
                    }
                    return step < pulses + 5 * ritual.covenSize() && y > level.getMinY() + 2 ? Result.UPKEEP : Result.COMPLETED;
                }
            });
        }
    }

    /** Draws farm animals from far away to the circle, two at a time, for a quarter of an hour. Needs a coven of three. */
    public static class CallCreatures implements Rite {
        private static final Set<EntityType<?>> TYPES = Set.of(EntityTypes.PIG, EntityTypes.CHICKEN, EntityTypes.COW, EntityTypes.SHEEP, EntityTypes.MOOSHROOM,
                EntityTypes.WOLF, EntityTypes.OCELOT);

        public CallCreatures(float radius) {
        }

        @Override
        public void addSteps(List<RitualStep> steps) {
            steps.add(new RitualStep(false) {
                private int stage;

                @Override
                public int getCurrentStage() {
                    return stage;
                }

                @Override
                protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                    if (ticks % 60 != 0) {
                        return Result.STARTING;
                    }
                    if (ritual.covenSize() < 3) {
                        ritual.sendMessage(level, "witchery.rite.coventoosmall");
                        return Result.ABORTED_REFUND;
                    }
                    allure(level, pos, ++stage % 8);
                    return stage < 250 ? Result.UPKEEP : Result.COMPLETED;
                }

                private void allure(ServerLevel level, BlockPos pos, int quad) {
                    double x = pos.getX();
                    double y = pos.getY();
                    double z = pos.getZ();
                    double r = 128.0;
                    boolean east = (quad & 1) == 0;
                    boolean south = (quad & 2) != 0;
                    boolean above = quad >= 4;
                    AABB bounds = new AABB(east ? x : x - r, above ? y + 1.0 : y - 10.0, south ? z : z - r, east ? x + r : x, above ? y + 10.0 : y, south ? z + r : z);
                    int count = 0;
                    for (net.minecraft.world.entity.PathfinderMob creature : level.getEntitiesOfClass(net.minecraft.world.entity.PathfinderMob.class, bounds,
                            c -> TYPES.contains(c.getType()))) {
                        if (creature.distanceToSqr(x, y, z) > 32.0 && !isInhibited(creature)) {
                            teleport(creature, level, new Vec3(x - 2.0 + level.getRandom().nextInt(5) + 0.5, y, z - 2.0 + level.getRandom().nextInt(5) + 0.5));
                            if (++count >= 2) {
                                break;
                            }
                        }
                    }
                }
            });
        }
    }

    /** Captures up to three summoned undead of one kind near the circle in a spectral stone of that kind. */
    public static class SummonSpectralStone implements Rite {
        private final int radius;

        public SummonSpectralStone(int radius) {
            this.radius = radius;
        }

        @Override
        public void addSteps(List<RitualStep> steps) {
            steps.add(new RitualStep(false) {
                @Override
                protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                    if (ticks % 20 != 0) {
                        return Result.STARTING;
                    }
                    AABB area = new AABB(pos).inflate(radius);
                    EntityType<?> kind = null;
                    List<SummonedUndead> captured = new ArrayList<>(SpectralStoneItem.MAX_SPIRITS);
                    for (SummonedUndead undead : level.getEntitiesOfClass(SummonedUndead.class, area)) {
                        if (!undead.isAlive() || undead.distanceToSqr(Vec3.atCenterOf(pos)) > (double) radius * radius) {
                            continue;
                        }
                        if (kind == null) {
                            kind = undead.getType();
                        }
                        if (undead.getType() == kind) {
                            captured.add(undead);
                            if (captured.size() == SpectralStoneItem.MAX_SPIRITS) {
                                break;
                            }
                        }
                    }
                    if (kind == null) {
                        ritual.sendMessage(level, "witchery.rite.missinglivingsacrifice");
                        return Result.ABORTED_REFUND;
                    }
                    ItemStack stack = SpectralStoneItem.filled(kind, captured.size());
                    if (stack.isEmpty() || !level.addFreshEntity(new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.5,
                            pos.getZ() + 0.5, stack, 0.0, 0.3, 0.0))) return Result.ABORTED_REFUND;
                    for (SummonedUndead undead : captured) {
                        level.sendParticles(ParticleTypes.PORTAL, undead.getX(), undead.getY() + 1.0, undead.getZ(), 20, 0.3, 0.6, 0.3, 0.2);
                        undead.discard();
                    }
                    level.sendParticles(ParticleTypes.WITCH, pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5, 12, 0.3, 0.3, 0.3, 0.05);
                    return Result.COMPLETED;
                }
            });
        }
    }
}
