package com.witcheryport.entity;

import com.witcheryport.brew.Brewing;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Position;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A flung brew (the legacy witch projectile): it shatters where it lands and works its effect on the blocks and
 * creatures around. The brews not listed in {@link #impact} only shatter for now.
 */
public class ThrownBrew extends ThrowableItemProjectile {
    public ThrownBrew(EntityType<? extends ThrownBrew> type, Level level) {
        super(type, level);
    }

    public ThrownBrew(Level level, LivingEntity owner, ItemStack stack) {
        super(WitcheryEntities.BREW.get(), owner, level, stack);
    }

    public ThrownBrew(Level level, Position at, ItemStack stack) {
        super(WitcheryEntities.BREW.get(), at.x(), at.y(), at.z(), level, stack);
    }

    @Override
    protected Item getDefaultItem() {
        return WitcheryItems.ALL.get("ingredient_brewvines").get();
    }

    @Override
    protected double getDefaultGravity() {
        return 0.05;
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 at = hit.getLocation();
        com.witcheryport.brew.BrewData brew = getItem().get(com.witcheryport.registry.WitcheryComponents.BREW.get());
        if (brew != null) {
            LivingEntity struck = hit instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof LivingEntity living ? living : null;
            BlockPos block = hit instanceof net.minecraft.world.phys.BlockHitResult blockHit ? blockHit.getBlockPos() : null;
            Direction side = hit instanceof net.minecraft.world.phys.BlockHitResult blockHit ? blockHit.getDirection() : null;
            com.witcheryport.brew.Brewing.impact(level, brew, at, struck, block, side, getOwner() instanceof Player player ? player : null);
            int color = brew.color() == 0 ? 0x3A6E4F : brew.color();
            level.sendParticles(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0xFF000000 | color),
                    at.x, at.y, at.z, 24, 0.5, 0.5, 0.5, 0.1);
            level.playSound(null, BlockPos.containing(at), SoundEvents.SPLASH_POTION_BREAK, SoundSource.NEUTRAL, 1.0F, 1.0F);
            discard();
            return;
        }
        String name = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(getItem().getItem()).getPath();
        if (name.equals("ingredient_brewraising")) {
            if (hit instanceof BlockHitResult block && block.getDirection() == Direction.UP) {
                Brewing.raiseFromKettle(level, block.getBlockPos(), getOwner() instanceof Player player ? player : null);
            } else if (hit.getType() != HitResult.Type.MISS) {
                Vec3 drop = hit instanceof BlockHitResult block
                        ? Vec3.atCenterOf(block.getBlockPos().relative(block.getDirection())) : at;
                ItemEntity bottle = new ItemEntity(level, drop.x, drop.y, drop.z, getItem().copyWithCount(1));
                bottle.setDefaultPickUpDelay();
                level.addFreshEntity(bottle);
                discard();
                return;
            }
        }
        BlockPos pos = BlockPos.containing(at);
        if (name.equals("ingredient_brewflowingspirit") || name.equals("ingredient_brewhollowtears")) {
            if (hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK) {
                pos = block.getBlockPos();
                if (block.getDirection() != Direction.UP || level.getBlockState(pos).blocksMotion()) {
                    pos = pos.relative(block.getDirection());
                }
            } else if (hit instanceof EntityHitResult entity) {
                pos = entity.getEntity().blockPosition();
            }
        }
        impact(level, name, pos, at, hit instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof LivingEntity living ? living : null,
                getOwner() instanceof LivingEntity owner ? owner : null);
        level.sendParticles(ParticleTypes.WITCH, at.x, at.y, at.z, 24, 0.5, 0.5, 0.5, 0.1);
        level.playSound(null, pos, SoundEvents.SPLASH_POTION_BREAK, SoundSource.NEUTRAL, 1.0F, 1.0F);
        discard();
    }

    /** What the named brew does around {@code pos}; {@code struck} is the creature it hit directly. */
    public static void impact(ServerLevel level, String brew, BlockPos pos, LivingEntity struck, LivingEntity thrower) {
        impact(level, brew, pos, Vec3.atBottomCenterOf(pos), struck, thrower);
    }

    private static void impact(ServerLevel level, String brew, BlockPos pos, Vec3 at, LivingEntity struck, LivingEntity thrower) {
        // legacy EntityWitchProjectile: a thrower with a brew-mastery familiar throws enhanced brews (wider, stronger)
        boolean enhanced = thrower instanceof Player player && com.witcheryport.familiar.Familiar.hasBrewMastery(player);
        int r = enhanced ? 5 : 4;
        switch (brew) {
            case "ingredient_brewflowingspirit", "ingredient_brewhollowtears" -> {
                if (level.getBlockState(pos).canBeReplaced()) {
                    String fluid = brew.equals("ingredient_brewflowingspirit") ? "spiritflowing" : "hollowtears";
                    level.setBlockAndUpdate(pos, com.witcheryport.registry.WitcheryBlocks.ALL.get(fluid).get().defaultBlockState());
                }
            }
            case "ingredient_brewvines" -> vines(level, pos);
            case "ingredient_brewweb" -> area(level, pos, enhanced ? 3 : 2, Blocks.COBWEB, false);
            case "ingredient_brewthorns" -> area(level, pos, enhanced ? 2 : 1, Blocks.SWEET_BERRY_BUSH, true);
            case "ingredient_brewink" -> effect(level, pos, r, thrower, new MobEffectInstance(MobEffects.BLINDNESS, 200, 0));
            case "ingredient_brewwasting" -> effect(level, pos, r, thrower, new MobEffectInstance(MobEffects.WITHER, 100, enhanced ? 2 : 1));
            case "ingredient_brewhitchcock" -> hitchcock(level, pos, struck);
            case "ingredient_brewinfection" -> {
                effect(level, pos, r, thrower, new MobEffectInstance(MobEffects.POISON, 200, 1));
                effect(level, pos, r, thrower, new MobEffectInstance(MobEffects.HUNGER, 300, 1));
            }
            case "ingredient_brewice" -> {
                freeze(level, pos);
                effect(level, pos, 4, thrower, new MobEffectInstance(MobEffects.SLOWNESS, 200, 2));
            }
            case "ingredient_brewsprouting" -> sprout(level, pos);
            case "ingredient_brewlove" -> love(level, pos, enhanced ? 6 : 5);
            case "ingredient_brewbats" -> bats(level, pos, enhanced ? 14 : 10);
            case "sungrenade" -> com.witcheryport.vampire.VampireEvents.sunBurst(level, pos);
            case "ingredient_brewcursedleaping" -> cursedLeaping(level, at, struck, enhanced ? 6 : 5);
            case "ingredient_brewrevealing" -> {
                for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(8))) {
                    living.removeEffect(MobEffects.INVISIBILITY);
                    if (living instanceof Spectre spectre) {
                        spectre.setObscured(false);
                    }
                    living.addEffect(new MobEffectInstance(MobEffects.GLOWING, 600, 0));
                }
            }
            case "ingredient_brewfrogstongue" -> {
                if (thrower != null) {
                    for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(r))) {
                        if (living != thrower) {
                            living.setDeltaMovement(thrower.position().subtract(living.position()).normalize().scale(1.5).add(0, 0.3, 0));
                            living.hurtMarked = true;
                        }
                    }
                }
            }
            case "ingredient_brewsubstitution" -> {
                if (struck != null && thrower != null) {
                    Vec3 a = thrower.position();
                    Vec3 b = struck.position();
                    thrower.teleportTo(b.x, b.y, b.z);
                    struck.teleportTo(a.x, a.y, a.z);
                }
            }
            case "ingredient_brewerosion" -> erode(level, pos);
            default -> {
            }
        }
    }

    /**
     * Brew of Hitchcock (legacy impactHitchcock): three or four owls appear around the creature it struck and attack it for
     * twenty seconds. If it struck no creature the bottle lands unbroken.
     */
    private static void hitchcock(ServerLevel level, BlockPos pos, LivingEntity struck) {
        if (struck == null) {
            level.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    new ItemStack(com.witcheryport.registry.WitcheryItems.ALL.get("ingredient_brewhitchcock").get())));
            return;
        }
        Owl.summonAttackers(level, struck, level.getRandom().nextInt(2) + 3);
    }

    /** Stone crumbles to cobblestone, cobblestone to gravel, gravel to sand, grass to dirt. */
    private static void erode(ServerLevel level, BlockPos centre) {
        for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-3, -3, -3), centre.offset(3, 3, 3))) {
            if (pos.distSqr(centre) > 12) {
                continue;
            }
            var block = level.getBlockState(pos).getBlock();
            net.minecraft.world.level.block.Block to = block == Blocks.STONE ? Blocks.COBBLESTONE
                    : block == Blocks.COBBLESTONE ? Blocks.GRAVEL : block == Blocks.GRAVEL ? Blocks.SAND
                    : block == Blocks.GRASS_BLOCK ? Blocks.DIRT : null;
            if (to != null) {
                level.setBlock(pos.immutable(), to.defaultBlockState(), 3);
            }
        }
    }

    /** Creeping vines on every air block of the area that touches a solid side. */
    private static void vines(ServerLevel level, BlockPos centre) {
        for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-3, -3, -3), centre.offset(3, 3, 3))) {
            if (!level.getBlockState(pos).isAir() || pos.distSqr(centre) > 12) {
                continue;
            }
            BlockState vine = Blocks.VINE.defaultBlockState();
            boolean attached = false;
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                if (level.getBlockState(pos.relative(dir)).isFaceSturdy(level, pos.relative(dir), dir.getOpposite())) {
                    vine = vine.setValue(VineBlock.getPropertyForFace(dir), true);
                    attached = true;
                }
            }
            if (attached) {
                level.setBlock(pos.immutable(), vine, 3);
            }
        }
    }

    /** Fills the air of the area with {@code block}; {@code onGround} limits it to blocks resting on something solid. */
    private static void area(ServerLevel level, BlockPos centre, int radius, net.minecraft.world.level.block.Block block, boolean onGround) {
        for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-radius, -radius, -radius), centre.offset(radius, radius, radius))) {
            if (level.getBlockState(pos).isAir() && pos.distSqr(centre) <= radius * radius + 1
                    && (!onGround || level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP))) {
                level.setBlock(pos.immutable(), block.defaultBlockState(), 3);
            }
        }
    }

    private static void cursedLeaping(ServerLevel level, Vec3 at, LivingEntity struck, double radius) {
        AABB area = new AABB(at, at).inflate(radius, 2, radius);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area)) {
            double distanceSquared = target.distanceToSqr(at);
            if (distanceSquared < radius * radius) {
                double lift = target == struck ? 1.6 : 1.6 * (1 - Math.sqrt(distanceSquared) / (radius * 4));
                target.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 200, 3));
                target.push(0, lift, 0);
                target.hurtMarked = true;
            }
        }
    }

    private static void effect(ServerLevel level, BlockPos pos, double radius, LivingEntity thrower, MobEffectInstance effect) {
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(radius))) {
            if (living != thrower && !(living instanceof Player p && p.isCreative())) {
                living.addEffect(new MobEffectInstance(effect));
            }
        }
    }

    private static void freeze(ServerLevel level, BlockPos centre) {
        for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-3, -2, -3), centre.offset(3, 2, 3))) {
            if (level.getBlockState(pos).is(Blocks.WATER) && pos.distSqr(centre) <= 13) {
                level.setBlock(pos.immutable(), Blocks.ICE.defaultBlockState(), 3);
            } else if (level.getBlockState(pos).isAir() && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                    && pos.distSqr(centre) <= 9) {
                level.setBlock(pos.immutable(), Blocks.SNOW.defaultBlockState(), 3);
            }
        }
    }

    private static void sprout(ServerLevel level, BlockPos centre) {
        for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-3, -2, -3), centre.offset(3, 2, 3))) {
            if (pos.distSqr(centre) <= 13 && level.getRandom().nextInt(2) == 0) {
                BoneMealItem.growCrop(new ItemStack(net.minecraft.world.item.Items.BONE_MEAL), level, pos.immutable());
            }
        }
    }

    private static void love(ServerLevel level, BlockPos pos, double radius) {
        for (Animal animal : level.getEntitiesOfClass(Animal.class, new AABB(pos).inflate(radius))) {
            animal.setInLove(null);
        }
    }

    private static void bats(ServerLevel level, BlockPos pos, int count) {
        for (int i = 0; i < count; i++) {
            var bat = EntityTypes.BAT.create(level, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
            if (bat != null) {
                bat.addTag(com.witcheryport.brew.Brewing.NO_DROPS_TAG);
                bat.snapTo(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5);
                level.addFreshEntity(bat);
            }
        }
    }
}
