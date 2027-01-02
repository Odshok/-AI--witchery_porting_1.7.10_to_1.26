package com.witcheryport.brewing;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.witcheryport.block.entity.BrazierBlockEntity;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SpellParticleOption;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * What the brazier burns (legacy {@code BrazierRecipes}): three ingredients, in any order, burnt for a while with power
 * from an altar (except Drain Growth). While they burn they give off an effect; when they are spent some burn into a
 * creature.
 */
public final class BrazierRecipes {
    private static final double POLTERGEIST_CHANCE = 0.05;
    private static final List<Recipe> RECIPES = new ArrayList<>();

    public static final Recipe SPECTRES = add(new Summoning("spectre", 30 * 20, () -> WitcheryEntities.SPECTRE.get(),
            item("ingredient_wormwood"), item("ingredient_batwool"), item("ingredient_graveyarddust")));
    public static final Recipe BANSHEES = add(new Summoning("banshee", 30 * 20, () -> WitcheryEntities.BANSHEE.get(),
            item("ingredient_wormwood"), item("ingredient_condensedfear"), item("ingredient_graveyarddust")));
    public static final Recipe POLTERGEIST = add(new Summoning("poltergeist", 45 * 20, () -> WitcheryEntities.POLTERGEIST.get(),
            item("ingredient_wormwood"), item("ingredient_refinedevil"), item("ingredient_focusedwill")));
    public static final Recipe SMOKE = add(new Recipe("smoke", 5 * 60 * 20, () -> Items.GUNPOWDER, item("ingredient_quicklime"), () -> Items.GLOWSTONE_DUST) {
        @Override
        public int onBurning(ServerLevel level, BlockPos pos, long ticks, BrazierBlockEntity brazier) {
            particles(level, ParticleTypes.EXPLOSION, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 16.0, 4.0, 64);
            return 0;
        }
    });
    public static final Recipe STRONG = add(new Aura("strong", 5 * 60 * 20, MobEffects.STRENGTH, 4,
            item("ingredient_tearofthegoddess"), () -> Items.BONE, () -> Items.BLAZE_POWDER));
    public static final Recipe TOUGH = add(new Aura("tough", 5 * 60 * 20, MobEffects.RESISTANCE, 4,
            item("ingredient_tearofthegoddess"), () -> Items.ROTTEN_FLESH, () -> Items.BLAZE_POWDER));
    public static final Recipe INVISIBLE = add(new Aura("invisible", 10 * 60 * 20, MobEffects.INVISIBILITY, 6,
            () -> Items.ENDER_PEARL, () -> Items.SPIDER_EYE, () -> Items.BLAZE_ROD));
    public static final Recipe WILTING = add(new Recipe("wilting", 60 * 20, item("ingredient_condensedfear"), item("ingredient_applewormy"),
            item("ingredient_graveyarddust")) {
        @Override
        public boolean needsPower() {
            return false;
        }

        /** Every quarter second a crop near the brazier loses a stage of growth; each one feeds the fire 40 seconds more. */
        @Override
        public int onBurning(ServerLevel level, BlockPos pos, long ticks, BrazierBlockEntity brazier) {
            if (ticks % 5 != 0) {
                return 0;
            }
            RandomSource random = level.getRandom();
            int offsetY = (int) (ticks % 30) / 5;
            BlockPos crop = new BlockPos(pos.getX() - 3 + random.nextInt(7), pos.getY() - 2 + offsetY, pos.getZ() - 3 + random.nextInt(7));
            if (wilt(level, crop)) {
                particles(level, SpellParticleOption.create(ParticleTypes.EFFECT, 0x80A040, 1.0F), pos.getX() + 0.5, pos.getY() + 1.0,
                        pos.getZ() + 0.5, 0.3, 0.5, 8);
                for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(3))) {
                    if (entity.is(EntityTypeTags.UNDEAD) && entity.getHealth() < entity.getMaxHealth()) {
                        entity.heal(entity.getMaxHealth() * 0.1F);
                        particles(level, ParticleTypes.HEART, entity.getX(), entity.getY() + 1.0, entity.getZ(), 0.5, 1.0, 8);
                    }
                }
                return 2;
            }
            return 0;
        }
    });

    private BrazierRecipes() {
    }

    private static Recipe add(Recipe recipe) {
        RECIPES.add(recipe);
        return recipe;
    }

    private static Supplier<Item> item(String id) {
        return () -> WitcheryItems.ALL.get(id).get();
    }

    public static List<Recipe> all() {
        return RECIPES;
    }

    /** The recipe the three ingredients make, in any order, or null. */
    public static @Nullable Recipe find(List<ItemStack> ingredients) {
        for (Recipe recipe : RECIPES) {
            if (recipe.matches(ingredients)) {
                return recipe;
            }
        }
        return null;
    }

    /** Takes a crop at {@code pos} one stage back; false if there is none, or it has not grown yet. */
    public static boolean wilt(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof CropBlock crop) {
            int age = crop.getAge(state);
            if (age > 0) {
                level.setBlock(pos, crop.getStateForAge(age - 1), 2);
                return true;
            }
        } else if (state.getBlock() instanceof StemBlock && state.getValue(StemBlock.AGE) > 0) {
            level.setBlock(pos, state.setValue(StemBlock.AGE, state.getValue(StemBlock.AGE) - 1), 2);
            return true;
        }
        return false;
    }

    public static void particles(ServerLevel level, ParticleOptions particle, double x, double y, double z, double width, double height, int count) {
        level.sendParticles(particle, x, y + height * 0.5, z, count, width * 0.5, height * 0.5, width * 0.5, 0.0);
    }

    public static class Recipe {
        public final String name;
        public final int burnTicks;
        private final List<Supplier<Item>> items;

        @SafeVarargs
        Recipe(String name, int burnTicks, Supplier<Item>... items) {
            this.name = name;
            this.burnTicks = burnTicks;
            this.items = List.of(items);
        }

        public String translationKey() {
            return "witchery.brazier." + name + ".name";
        }

        /** The poltergeist mix is deliberately undisclosed, but remains a working recipe. */
        public boolean inBook() {
            return this != POLTERGEIST;
        }

        public List<Item> items() {
            return items.stream().map(Supplier::get).toList();
        }

        public boolean needsPower() {
            return true;
        }

        public boolean matches(List<ItemStack> available) {
            List<ItemStack> left = new ArrayList<>();
            for (ItemStack stack : available) {
                if (!stack.isEmpty()) {
                    left.add(stack);
                }
            }
            for (Supplier<Item> needed : items) {
                int index = -1;
                for (int i = 0; i < left.size(); i++) {
                    if (left.get(i).is(needed.get())) {
                        index = i;
                        break;
                    }
                }
                if (index < 0) {
                    return false;
                }
                left.remove(index);
            }
            return true;
        }

        public boolean uses(ItemStack stack) {
            return items.stream().anyMatch(item -> stack.is(item.get()));
        }

        /** Called each tick while burning; returns how many more 20-second spells the fire should last. */
        public int onBurning(ServerLevel level, BlockPos pos, long ticks, BrazierBlockEntity brazier) {
            return 0;
        }

        public void onBurnt(ServerLevel level, BlockPos pos, long ticks, BrazierBlockEntity brazier) {
        }
    }

    /** Smoke that gives everyone close to the brazier an effect, renewed every three seconds. */
    private static final class Aura extends Recipe {
        private final Holder<MobEffect> effect;
        private final int radius;

        @SafeVarargs
        Aura(String name, int burnTicks, Holder<MobEffect> effect, int radius, Supplier<Item>... items) {
            super(name, burnTicks, items);
            this.effect = effect;
            this.radius = radius;
        }

        @Override
        public int onBurning(ServerLevel level, BlockPos pos, long ticks, BrazierBlockEntity brazier) {
            if (ticks % 60 == 0) {
                Vec3 centre = new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(centre, centre).inflate(radius))) {
                    if (entity.distanceToSqr(centre) <= radius * radius) {
                        entity.addEffect(new MobEffectInstance(effect, 6 * 20, 0));
                    }
                }
            }
            return 0;
        }
    }

    /** Burns into a creature from beyond; now and then a poltergeist comes through with it. */
    private static final class Summoning extends Recipe {
        private final Supplier<? extends EntityType<? extends Mob>> type;

        @SafeVarargs
        Summoning(String name, int burnTicks, Supplier<? extends EntityType<? extends Mob>> type, Supplier<Item>... items) {
            super(name, burnTicks, items);
            this.type = type;
        }

        @Override
        public int onBurning(ServerLevel level, BlockPos pos, long ticks, BrazierBlockEntity brazier) {
            if (ticks % 100 == 0) {
                particles(level, SpellParticleOption.create(ParticleTypes.INSTANT_EFFECT, 0xFFFFFF, 1.0F), pos.getX() + 0.5, pos.getY() + 1.0,
                        pos.getZ() + 0.5, 0.5, 1.0, 16);
            }
            return 0;
        }

        @Override
        public void onBurnt(ServerLevel level, BlockPos pos, long ticks, BrazierBlockEntity brazier) {
            if (spawnNear(level, type.get(), pos, 1, 2) != null) {
                level.playSound(null, pos, SoundEvents.NOTE_BLOCK_HARP.value(), SoundSource.BLOCKS, 1.0F, 1.0F);
            }
            if (level.getRandom().nextDouble() < POLTERGEIST_CHANCE) {
                spawnNear(level, WitcheryEntities.POLTERGEIST.get(), pos, 6, 10);
            }
        }
    }

    /**
     * Spawns a creature at a free spot between {@code min} and {@code max} blocks from {@code pos} (legacy
     * {@code Infusion.spawnCreature} + {@code spawnWithEgg}): it is a lasting creature, not a temporary one.
     */
    public static @Nullable Mob spawnNear(ServerLevel level, EntityType<? extends Mob> type, BlockPos pos, int min, int max) {
        RandomSource random = level.getRandom();
        for (int attempt = 0; attempt < 24; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double distance = min + random.nextDouble() * (max - min);
            int x = pos.getX() + (int) Math.round(Math.cos(angle) * distance);
            int z = pos.getZ() + (int) Math.round(Math.sin(angle) * distance);
            for (int dy = 2; dy >= -2; dy--) {
                BlockPos spot = new BlockPos(x, pos.getY() + dy, z);
                Mob mob = type.create(level, EntitySpawnReason.MOB_SUMMONED);
                if (mob == null) {
                    return null;
                }
                mob.snapTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, random.nextFloat() * 360.0F, 0.0F);
                if (level.getBlockState(spot.below()).isFaceSturdy(level, spot.below(), net.minecraft.core.Direction.UP) && level.noCollision(mob)) {
                    mob.finalizeSpawn(level, level.getCurrentDifficultyAt(spot), EntitySpawnReason.MOB_SUMMONED, null);
                    mob.setPersistenceRequired();
                    level.addFreshEntity(mob);
                    particles(level, SpellParticleOption.create(ParticleTypes.INSTANT_EFFECT, 0xFFFFFF, 1.0F), mob.getX(), mob.getY(), mob.getZ(),
                            1.0, 2.0, 16);
                    return mob;
                }
            }
        }
        return null;
    }
}
