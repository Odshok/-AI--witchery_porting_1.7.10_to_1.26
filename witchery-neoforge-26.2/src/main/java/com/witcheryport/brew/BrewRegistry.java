package com.witcheryport.brew;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import com.witcheryport.entity.InfernoSplatter;
import com.witcheryport.entity.Owl;
import com.witcheryport.entity.Spectre;
import com.witcheryport.entity.WerewolfVillager;
import com.witcheryport.entity.Wolfman;
import com.witcheryport.familiar.Familiar;
import com.witcheryport.infusion.Infusions;
import com.witcheryport.registry.WitcheryEffects;
import com.witcheryport.vampire.Vampirism;
import com.witcheryport.werewolf.WerewolfPlayer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import com.witcheryport.effect.WitchEffectEvents;

/**
 * The table of cauldron ingredients (the legacy WitcheryBrewRegistry): dispersals, modifiers, colours, potion effects and
 * the effects with their own code. Costs are the altar power the ingredient asks of the brew and the capacity it uses.
 * The actions that change the land are in fillLate().
 */
final class BrewRegistry {
    private static final Set<Block> RAISING_GROUND = Set.of(Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.PODZOL,
            Blocks.GRASS_BLOCK, Blocks.STONE, Blocks.COBBLESTONE, Blocks.SOUL_SAND, Blocks.CLAY, Blocks.GLOWSTONE,
            Blocks.GRAVEL, Blocks.SAND, Blocks.RED_SAND);
    private static final String[] DISPERSAL_KEYS = {"minecraft:gunpowder", "witchery:ingredient_artichoke", "witchery:ingredient_batwool", "witchery:ingredient_wormwood",
        "minecraft:zombie_head"};

    private BrewRegistry() {
    }

    private static String w(String name) {
        return "witchery:" + name;
    }

    private static int secs(int s) {
        return s * 20;
    }

    private static int mins(int m) {
        return m * 1200;
    }

    private static Holder<MobEffect> fx(String name) {
        return WitcheryEffects.ALL.get(name);
    }

    private static BrewAction.Part part(String name) {
        return new BrewAction.Part("witchery.brew." + name);
    }

    private static BrewAction.Part potionPart(String name) {
        return new BrewAction.Part("witchery.potion." + name);
    }

    private static void add(BrewAction action) {
        Brewing.register(action);
    }

    private static void potion(String key, BrewAction.Part name, int power, Holder<MobEffect> effect, int ticks, int level) {
        add(new BrewAction.PotionEffect(key, name.lasting(ticks), power, effect, ticks, level));
    }

    private static void potion(String key, BrewAction.Part name, int power, Holder<MobEffect> effect, int ticks, Holder<MobEffect> inverted, int invertedTicks, int level) {
        add(new BrewAction.PotionEffect(key, name.lasting(ticks, invertedTicks), power, effect, ticks, inverted, invertedTicks, level, false));
    }

    private static void modifier(String key, BrewAction.NameElement name, int power, java.util.function.Predicate<EffectLevels> levels, Consumer<EffectModifiers> modifies, int drinkSpeed) {
        add(new BrewAction.Modifier(key, name, power, levels, modifies, drinkSpeed));
    }

    private static void levelUp(String key, int power, int increment, int ceiling, boolean ceilingless, int yieldPenalty) {
        BrewAction action = new BrewAction.Modifier(key, ceilingless ? new BrewAction.Mod(0, 0, false, 0, 0, true) : null, power, levels -> {
            levels.increaseIf(increment, ceiling);
            return true;
        }, ceilingless ? modifiers -> modifiers.powerCeilingDisabled = true : null, 0);
        action.yieldPenalty(yieldPenalty);
        add(action);
    }

    private static void effect(String key, BrewAction.NameElement name, int power, int level, BrewAction.Effect.OnEntity entity, BrewAction.Effect.OnBlock block) {
        add(new BrewAction.Effect(key, name, power, level, entity, block));
    }

    private static DamageSource magic(ServerLevel level, EffectModifiers modifiers) {
        return modifiers.caster != null ? level.damageSources().indirectMagic(modifiers.caster, modifiers.caster) : level.damageSources().magic();
    }

    private static void circle(ServerLevel level, BlockPos centre, int radius, java.util.function.BiConsumer<Integer, Integer> columns) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz <= radius * radius + 1) {
                    columns.accept(centre.getX() + dx, centre.getZ() + dz);
                }
            }
        }
    }

    /** The topmost non-air block of a column near {@code y}, or null. */
    private static BlockPos surface(ServerLevel level, int x, int z, int y, int reach) {
        for (int dy = reach; dy >= -reach; dy--) {
            BlockPos pos = new BlockPos(x, y + dy, z);
            if (level.getBlockState(pos).isAir() && !level.getBlockState(pos.below()).isAir()) {
                return pos;
            }
        }
        return null;
    }

    static void fill() {
        // ---- dispersals: the last one named is the one the brew keeps
        String[] names = {"witchery.brew.dispersal.splash", "witchery.brew.dispersal.splash", "witchery.brew.dispersal.gas", "witchery.brew.dispersal.liquid",
            "witchery.brew.dispersal.triggered"};
        for (int i = 0; i < DISPERSAL_KEYS.length; i++) {
            final int kind = i;
            BrewAction dispersal = new BrewAction.Dispersal(DISPERSAL_KEYS[i], names[i], 0, impact -> {
                impact.gas = kind == 2;
                impact.liquid = kind == 3;
                impact.triggered = kind == 4;
            });
            for (String other : DISPERSAL_KEYS) {
                dispersal.nullifies(other, false);
            }
            add(dispersal);
        }
        // ---- how far and how long a thrown brew reaches
        add(new BrewAction.Impact(w("ingredient_ashwood"), new BrewAction.Mod(0, 0, false, 1, 0), 50, impact -> impact.extent = Math.max(impact.extent, 1)));
        add(new BrewAction.Impact("minecraft:cocoa_beans", new BrewAction.Mod(0, 0, false, 1, 0), 100, impact -> impact.extent = Math.max(impact.extent, 2)));
        add(new BrewAction.Impact(w("somniancotton"), new BrewAction.Mod(0, 0, false, 1, 0), 150, impact -> impact.extent = Math.max(impact.extent, 3)));
        add(new BrewAction.Impact(w("ingredient_belladonna"), new BrewAction.Mod(0, 0, false, 0, 1), 50, impact -> impact.lifetime = Math.max(impact.lifetime, 1)));
        add(new BrewAction.Impact("minecraft:lapis_lazuli", new BrewAction.Mod(0, 0, false, 0, 1), 100, impact -> impact.lifetime = Math.max(impact.lifetime, 2)));
        add(new BrewAction.Impact("minecraft:end_stone", new BrewAction.Mod(0, 0, false, 0, 1), 150, impact -> impact.lifetime = Math.max(impact.lifetime, 3)));
        // ---- colour (a wool block of the colour)
        for (net.minecraft.world.item.DyeColor dye : net.minecraft.world.item.DyeColor.values()) {
            add(new BrewAction.Dye("minecraft:" + dye.getName() + "_wool", 0, dye.getTextureDiffuseColor() & 0xFFFFFF));
        }
        // ---- modifiers
        modifier("minecraft:gold_nugget", null, 50, null, m -> m.noParticles = true, 0);
        modifier(w("ingredient_berriesrowan"), null, 50, null, null, -8);
        modifier(w("ingredient_exhaleofthehornedone"), null, 0, null, null, -4);
        modifier(w("spanishmoss"), null, 50, null, null, -4);
        levelUp(w("ingredient_mandrakeroot"), 0, 1, 1, false, 0);
        levelUp("minecraft:nether_wart", 50, 2, 2, false, 0);
        levelUp(w("ingredient_tearofthegoddess"), 100, 2, 4, false, 0);
        levelUp(w("ingredient_diamondvapour"), 150, 2, 6, false, 0);
        levelUp("minecraft:diamond", 150, 2, 8, false, 2);
        levelUp("minecraft:nether_star", 150, 4, 10, true, 0);
        levelUp(w("ingredient_pentacle"), 1000, 6, 16, false, 0);
        modifier("minecraft:glowstone_dust", new BrewAction.Mod(1, 0, false, 0, 0), 50, null, m -> {
            if (m.strength < 1) {
                m.increaseStrength(1);
            }
        }, 0);
        modifier("minecraft:blaze_rod", new BrewAction.Mod(1, 0, false, 0, 0), 100, null, m -> {
            if (m.strength < 2) {
                m.increaseStrength(1);
            }
        }, 0);
        modifier(w("ingredient_attunedstonecharged"), new BrewAction.Mod(1, 0, false, 0, 0), 150, null, m -> {
            if (m.strength < 3) {
                m.increaseStrength(1);
            }
        }, 0);
        modifier("minecraft:redstone", new BrewAction.Mod(0, 1, false, 0, 0), 50, null, m -> {
            if (m.duration < 1) {
                m.increaseDuration(1);
            }
        }, 0);
        modifier("minecraft:obsidian", new BrewAction.Mod(0, 1, false, 0, 0), 100, null, m -> {
            if (m.duration < 2) {
                m.increaseDuration(1);
            }
        }, 0);
        modifier(w("seedsmindrake"), new BrewAction.Mod(0, 1, false, 0, 0), 150, null, m -> {
            if (m.duration < 3) {
                m.increaseDuration(1);
            }
        }, 0);
        modifier("minecraft:fermented_spider_eye", new BrewAction.Mod(0, 0, true, 0, 0), 25, null, m -> m.inverted = true, 0);
        modifier("minecraft:nether_brick", null, 50, null, m -> m.disableBlockTarget = true, 0);
        modifier("minecraft:brick", null, 50, null, m -> m.disableEntityTarget = true, 0);
        modifier("minecraft:tropical_fish", null, 200, null, m -> m.strengthCeilingDisabled = true, 0);

        // ---- the effects that are a potion
        potion("minecraft:cod", potionPart("swimming"), 0, fx("swimming"), mins(3), 1);
        potion(w("ingredient_enderdew"), potionPart("enderinhibition"), 200, fx("enderinhibition"), secs(90), 1);
        potion("minecraft:wheat", part("moonshine"), 0, fx("feelnopain"), secs(90), 1);
        potion(w("ingredient_wolfsbane"), potionPart("wolfsbane"), 0, fx("wolfsbane"), secs(60), 1);
        // legacy: repel attacker came from the ender bramble (bramble meta 0), not ported yet; the void bramble stands in
        potion(w("voidbramble"), potionPart("repellattacker"), 250, fx("repellattacker"), secs(90), 2);
        potion("minecraft:gravel", potionPart("gasmask"), 100, fx("gasmask"), secs(90), 2);
        potion("minecraft:spider_eye", part("poison"), 0, MobEffects.POISON, secs(45), 2);
        potion("minecraft:sugar", new BrewAction.Part("witchery.brew.movespeed", "witchery.brew.moveslow"), 100, MobEffects.SPEED, mins(3), MobEffects.SLOWNESS, secs(90), 2);
        potion("minecraft:pufferfish", part("waterbreathing"), 100, MobEffects.WATER_BREATHING, mins(3), 2);
        potion("minecraft:magma_cream", part("resistfire"), 100, MobEffects.FIRE_RESISTANCE, mins(3), 2);
        potion("minecraft:golden_carrot", new BrewAction.Part("witchery.brew.nightvision", "witchery.brew.invisibility"), 200, MobEffects.NIGHT_VISION, mins(3), MobEffects.INVISIBILITY, mins(3), 2);
        potion("minecraft:ghast_tear", new BrewAction.Part("witchery.brew.regeneration", "witchery.brew.poison"), 200, MobEffects.REGENERATION, secs(45), MobEffects.POISON, secs(45), 2);
        potion("minecraft:blaze_powder", new BrewAction.Part("witchery.brew.damageboost", "witchery.brew.weakness"), 200, MobEffects.STRENGTH, mins(3), MobEffects.WEAKNESS, secs(90), 2);
        add(new BrewAction.PotionEffect("minecraft:glistering_melon_slice", new BrewAction.Part("witchery.brew.healing", "witchery.brew.harming"), 200, MobEffects.INSTANT_HEALTH, 0, MobEffects.INSTANT_DAMAGE, 0, 2, false).strengthCeiling(1));
        potion("minecraft:sugar_cane", part("floating"), 250, fx("floating"), secs(90), 2);
        potion("minecraft:leather", part("jump"), 200, MobEffects.JUMP_BOOST, mins(3), 2);
        potion("minecraft:feather", part("featherfall"), 100, fx("featherfall"), mins(1), 2);
        potion("minecraft:red_mushroom", potionPart("poisonweapons"), 200, fx("poisonweapons"), secs(90), 2);
        potion("minecraft:cobweb", new BrewAction.Part("witchery.potion.reflectprojectiles", "witchery.potion.attractprojectiles"), 250, fx("reflectprojectiles"), secs(90), fx("attractprojectiles"), secs(90), 2);
        potion("minecraft:wither_skeleton_skull", part("wither"), 200, MobEffects.WITHER, secs(15), 4);
        potion(w("ingredient_infernalblood"), part("fear"), 500, fx("grotesque"), mins(3), 2);
        potion("minecraft:ink_sac", part("blindness"), 1000, MobEffects.BLINDNESS, secs(15), 4);
        potion("minecraft:poppy", part("love"), 500, fx("love"), secs(10), 4);
        potion(w("ingredient_demonheart"), part("paralysis"), 750, fx("paralysed"), secs(10), 4);
        potion(w("ingredient_dropofluck"), new BrewAction.Part("witchery.brew.potionmaster", "witchery.brew.insanity"), 5000, fx("brewingexpertise"), mins(6), fx("insane"), mins(6), 4);
        potion("minecraft:rotten_flesh", potionPart("diseased"), 2000, fx("diseased"), mins(3), 4);
        potion(w("ingredient_disturbedcotton"), part("sinking"), 3000, fx("sinking"), mins(3), 4);
        potion(w("embermoss"), part("overheating"), 3000, fx("overheating"), mins(3), 4);
        potion(w("ingredient_mellifluoushunger"), part("wakingnightmare"), 10000, fx("wakingnightmare"), mins(3), 4);
        potion(w("ingredient_toeoffrog"), part("frogsleg"), 500, fx("doublejump"), mins(6), 4);
        potion("minecraft:golden_apple", part("absorbsion"), 1000, MobEffects.ABSORPTION, secs(30), 4);
        potion("minecraft:enchanted_golden_apple", part("healthboost"), 1000, MobEffects.HEALTH_BOOST, mins(2), 4);
        potion(w("ingredient_foulfume"), potionPart("stoutbelly"), 1000, fx("stoutbelly"), secs(90), 4);
        potion("minecraft:short_grass", potionPart("volatility"), 1000, fx("volatility"), secs(180), 4);
        potion("minecraft:dead_bush", potionPart("volatility"), 1000, fx("volatility"), secs(180), 4);
        potion("minecraft:soul_sand", part("allergydark"), 4000, fx("allergydark"), mins(2), 4);
        potion(w("ingredient_whiffofmagic"), potionPart("absorbmagic"), 2000, fx("absorbmagic"), secs(60), 4);
        potion(w("ingredient_spectraldust"), potionPart("reflectdamage"), 2000, fx("reflectdamage"), secs(90), 5);
        potion("minecraft:clay_ball", potionPart("fortune"), 1000, fx("fortune"), mins(3), 6);
        potion("minecraft:salmon", part("allergysun"), 1000, fx("allergysun"), secs(60), 6);
        potion(w("bramble"), potionPart("illfitting"), 8000, fx("illfitting"), secs(6), 6);
        potion(w("ingredient_hintofrebirth"), part("reincarnate"), 2500, fx("reincarnate"), mins(3), 6);
        potion("minecraft:emerald", part("resizing"), 2500, fx("resizing"), secs(20), 6);
        potion(w("ingredient_focusedwill"), part("keepinventory"), 10000, fx("keepinventory"), mins(6), 8);
        potion(w("ingredient_redstonesoup"), potionPart("keepeffects"), 10000, fx("keepeffects"), mins(6), 8);

        // ---- the effects with their own code
        effect("minecraft:snowball", part("snow").lasting(mins(3)), 0, 1, (level, target, m) ->
                BrewAction.PotionEffect.apply(target, m, fx("snowtrail"), mins(3)), (level, pos, side, radius, m) -> snow(level, pos, 2 + 2 * m.getStrength()));
        effect("minecraft:coal", part("extinguish"), 0, 1, (level, target, m) -> {
            if (m.getStrength() > 0 && target.getType() == EntityTypes.BLAZE) {
                target.hurtServer(level, magic(level, m), (m.getStrength() + 1) * 4.0F);
            }
            target.clearFire();
        }, (level, pos, side, radius, m) -> circle(level, pos, radius, (x, z) -> {
            for (int y = pos.getY() - radius; y <= pos.getY() + radius; y++) {
                BlockPos at = new BlockPos(x, y, z);
                if (level.getBlockState(at).is(Blocks.FIRE) || level.getBlockState(at).is(Blocks.SOUL_FIRE)) {
                    level.removeBlock(at, false);
                    level.playSound(null, at, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 2.0F);
                }
            }
        }));
        effect("minecraft:stone", part("dissipate"), 0, 1, null, (level, pos, side, radius, m) -> circle(level, pos, radius, (x, z) -> {
            for (int y = pos.getY() - radius; y <= pos.getY() + radius; y++) {
                BlockPos at = new BlockPos(x, y, z);
                BlockState state = level.getBlockState(at);
                if (state.is(Blocks.WATER) || m.getStrength() > 0 && state.is(Blocks.LAVA)) {
                    level.setBlock(at, Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }));
        effect("minecraft:dandelion", part("flowers"), 200, 1, null, (level, pos, side, radius, m) -> circle(level, pos, radius, (x, z) -> {
            BlockPos at = surface(level, x, z, pos.getY(), 2);
            if (at != null && level.getBlockState(at.below()).is(Blocks.GRASS_BLOCK) && level.getRandom().nextInt(3) == 0) {
                level.setBlock(at, (level.getRandom().nextBoolean() ? Blocks.DANDELION : Blocks.POPPY).defaultBlockState(), 3);
            }
        }));
        effect("minecraft:bone_meal", part("fertilization"), 250, 1, null, (level, pos, side, radius, m) -> circle(level, pos, radius, (x, z) -> {
            BlockPos at = surface(level, x, z, pos.getY(), 2);
            if (at != null) {
                BoneMealItem.growCrop(new ItemStack(Items.BONE_MEAL), level, at.below());
                BoneMealItem.growCrop(new ItemStack(Items.BONE_MEAL), level, at);
            }
        }));
        effect("minecraft:apple", part("harvesting"), 0, 1, null, (level, pos, side, radius, m) -> circle(level, pos, radius, (x, z) -> {
            for (int y = pos.getY() - 2; y <= pos.getY() + 2; y++) {
                BlockPos at = new BlockPos(x, y, z);
                if (level.getBlockState(at).getBlock() instanceof CropBlock crop && crop.isMaxAge(level.getBlockState(at))) {
                    level.destroyBlock(at, true, m.caster);
                }
            }
        }));
        effect("minecraft:dirt", part("tilling"), 0, 1, null, (level, pos, side, radius, m) -> circle(level, pos, radius, (x, z) -> {
            for (int y = pos.getY() - 2; y <= pos.getY() + 2; y++) {
                BlockPos at = new BlockPos(x, y, z);
                Block block = level.getBlockState(at).getBlock();
                if ((block == Blocks.DIRT || block == Blocks.GRASS_BLOCK) && level.getBlockState(at.above()).isAir()) {
                    level.setBlock(at, Blocks.FARMLAND.defaultBlockState(), 3);
                }
            }
        }));
        effect("minecraft:wheat_seeds", part("planting"), 0, 1, null, (level, pos, side, radius, m) -> circle(level, pos, radius, (x, z) -> {
            for (int y = pos.getY() - 2; y <= pos.getY() + 2; y++) {
                BlockPos at = new BlockPos(x, y, z);
                if (level.getBlockState(at).is(Blocks.FARMLAND) && level.getBlockState(at.above()).isAir()) {
                    level.setBlock(at.above(), Blocks.WHEAT.defaultBlockState(), 3);
                }
            }
        }));
        // legacy: curable debuffs no stronger than the brew go; disease needs strength 2; strength 3 also dries up the
        // puddles of disease within 9 blocks
        effect(w("ingredient_purifiedmilk"), part("removedebuffs"), 200, 2, (level, target, m) -> {
            for (MobEffectInstance instance : List.copyOf(target.getActiveEffects())) {
                MobEffect effect = instance.getEffect().value();
                if (effect.getCategory() != net.minecraft.world.effect.MobEffectCategory.HARMFUL) {
                    continue;
                }
                boolean disease = effect instanceof com.witcheryport.effect.WitchEffect witch && witch.getName().equals("diseased");
                if (disease ? m.getStrength() >= 2 : !WitchEffectEvents.isIncurable(effect) && instance.getAmplifier() <= m.getStrength()) {
                    target.removeEffect(instance.getEffect());
                }
            }
            if (m.getStrength() >= 3) {
                Block disease = com.witcheryport.registry.WitcheryBlocks.ALL.get("disease").get();
                for (BlockPos at : BlockPos.betweenClosed(target.blockPosition().offset(-9, -9, -9), target.blockPosition().offset(9, 9, 9))) {
                    if (level.getBlockState(at).is(disease)) {
                        level.removeBlock(at, false);
                    }
                }
            }
        }, null);
        effect(w("ingredient_reekofmisfortune"), part("removebuffs"), 250, 2, (level, target, m) -> {
            for (MobEffectInstance instance : List.copyOf(target.getActiveEffects())) {
                if (instance.getEffect().value().getCategory() != net.minecraft.world.effect.MobEffectCategory.HARMFUL) {
                    target.removeEffect(instance.getEffect());
                }
            }
        }, null);
        effect(w("ingredient_batball"), part("batburst"), 1000, 2, (level, target, m) -> {
            if (target.getType() != EntityTypes.BAT && (m.powerScale == 1.0 && !m.glancing || level.getRandom().nextInt(20) == 0)) {
                bats(level, target.blockPosition(), (m.powerScale == 1.0 && !m.glancing ? 10 : 1) + m.getStrength());
            }
        }, (level, pos, side, radius, m) -> bats(level, pos.relative(side), (m.powerScale == 1.0 && !m.glancing ? 10 : 1) + m.getStrength()));
        effect(w("ingredient_owletswing"), part("bodega"), 1000, 2, (level, target, m) -> {
            if (m.caster == null || !Familiar.hasBroomMastery(m.caster) || target instanceof Owl || target instanceof Bat) return;
            boolean direct = m.powerScale == 1.0 && !m.glancing;
            if (direct || level.getRandom().nextInt(20) == 0) {
                Owl.summonAttackers(level, target, m.getStrength() + (direct ? 3 + level.getRandom().nextInt(2) : 1));
            }
        }, null);
        effect(w("ingredient_breathofthegoddess"), part("airhike"), 750, 2, (level, target, m) -> {
            target.fallDistance = 0;
            target.setDeltaMovement(target.getDeltaMovement().x, 0.6 + 0.2 * m.getStrength(), target.getDeltaMovement().z);
            target.hurtMarked = true;
        }, null);
        effect("minecraft:slime_ball", part("frogtongue"), 150, 2, (level, target, m) -> {
            Vec3 to = m.getStrength() > 0 && m.caster != null ? m.caster.position() : m.impact;
            if (to != null) {
                Vec3 pull = to.subtract(target.position()).normalize().scale(1.0 + 0.2 * m.getStrength());
                target.setDeltaMovement(pull.x, 0.3, pull.z);
                target.hurtMarked = true;
            }
        }, null);
        effect("minecraft:carved_pumpkin", part("harmundead"), 200, 2, (level, target, m) -> {
            int strength = Math.min(m.getStrength(), m.strengthCeilingDisabled ? 3 : 1);
            boolean undead = target.is(EntityTypeTags.UNDEAD);
            target.hurtServer(level, magic(level, m), (float) Math.ceil((undead ? 10 << strength : 3 << strength) * m.powerScale));
        }, null);
        effect("minecraft:blue_orchid", part("harminsects"), 200, 2, (level, target, m) -> {
            int strength = Math.min(m.getStrength(), m.strengthCeilingDisabled ? 3 : 1);
            boolean insect = target.is(EntityTypeTags.ARTHROPOD);
            target.hurtServer(level, magic(level, m), (float) Math.ceil((insect ? 10 << strength : 3 << strength) * m.powerScale));
        }, null);
        effect(w("ingredient_oilofvitriol"), part("erosion"), 200, 2, null, (level, pos, side, radius, m) -> circle(level, pos, Math.min(radius, 2 + 2 * m.getStrength()), (x, z) -> {
            for (int y = pos.getY() - 2; y <= pos.getY() + 2; y++) {
                BlockPos at = new BlockPos(x, y, z);
                Block block = level.getBlockState(at).getBlock();
                Block to = block == Blocks.STONE ? Blocks.COBBLESTONE : block == Blocks.COBBLESTONE ? Blocks.GRAVEL : block == Blocks.GRAVEL ? Blocks.SAND
                        : block == Blocks.GRASS_BLOCK ? Blocks.DIRT : null;
                if (to != null) {
                    level.setBlock(at, to.defaultBlockState(), 3);
                }
            }
        }));
        effect(w("ingredient_web"), part("webs"), 200, 2, null, (level, pos, side, radius, m) -> fill(level, pos.relative(side), 2 + m.getStrength(), Blocks.COBWEB));
        effect("minecraft:vine", part("vines").lasting(secs(90)), 150, 2, null, (level, pos, side, radius, m) -> {
            for (BlockPos at : BlockPos.betweenClosed(pos.offset(-3, -3, -3), pos.offset(3, 3, 3))) {
                if (level.getBlockState(at).isAir() && at.distSqr(pos) <= 12) {
                    BlockState vine = Blocks.VINE.defaultBlockState();
                    boolean attached = false;
                    for (Direction dir : Direction.Plane.HORIZONTAL) {
                        if (level.getBlockState(at.relative(dir)).isFaceSturdy(level, at.relative(dir), dir.getOpposite())) {
                            vine = vine.setValue(net.minecraft.world.level.block.VineBlock.getPropertyForFace(dir), true);
                            attached = true;
                        }
                    }
                    if (attached) {
                        level.setBlock(at.immutable(), vine, 3);
                    }
                }
            }
        });
        effect("minecraft:cactus", part("thorns").lasting(secs(90)), 150, 2, (level, target, m) ->
                BrewAction.PotionEffect.apply(target, m, fx("spiked"), secs(90)), (level, pos, side, radius, m) -> {
                    for (BlockPos at : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 2, 1))) {
                        if (level.getBlockState(at).isAir() && level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP) && level.getRandom().nextInt(2) == 0) {
                            level.setBlock(at.immutable(), Blocks.CACTUS.defaultBlockState(), 3);
                        }
                    }
                });
        effect(w("ingredient_entbranch"), part("sprouting").lasting(secs(15)), 350, 2, (level, target, m) ->
                BrewAction.PotionEffect.apply(target, m, fx("sprouting"), secs(15)), (level, pos, side, radius, m) -> circle(level, pos, radius, (x, z) -> {
                    BlockPos at = surface(level, x, z, pos.getY(), 2);
                    if (at != null && level.getRandom().nextInt(2) == 0) {
                        BoneMealItem.growCrop(new ItemStack(Items.BONE_MEAL), level, at.below());
                    }
                }));
        effect(w("ingredient_icyneedle"), part("cold").lasting(mins(3)), 200, 2, (level, target, m) ->
                BrewAction.PotionEffect.apply(target, m, fx("chilled"), mins(3)), (level, pos, side, radius, m) -> {
                    int r = 2 + 2 * m.getStrength();
                    for (BlockPos at : BlockPos.betweenClosed(pos.offset(-r, -r, -r), pos.offset(r, r, r))) {
                        if (at.distSqr(pos) <= r * r && level.getBlockState(at).is(Blocks.WATER)) {
                            level.setBlock(at.immutable(), Blocks.ICE.defaultBlockState(), 3);
                        }
                    }
                });
        effect("minecraft:stick", part("knockback"), 200, 2, (level, target, m) -> {
            Vec3 from = m.impact != null ? m.impact : target.position();
            Vec3 push = target.position().subtract(from).multiply(1, 0, 1);
            push = push.lengthSqr() < 1.0E-4 ? new Vec3(0.5, 0, 0) : push.normalize();
            double force = 1.0 + m.getStrength() * m.powerScale;
            target.setDeltaMovement(push.x * force, 0.5 + m.getStrength() * 0.2, push.z * force);
            target.hurtMarked = true;
        }, null);
        effect(w("ingredient_heartofgold"), new BrewAction.Part("witchery.brew.animalattraction", "witchery.brew.animalrepulsion"), 500, 4, (level, target, m) -> {
            if (target instanceof Animal || target instanceof Player) {
                return;
            }
        }, (level, pos, side, radius, m) -> {
            Vec3 centre = Vec3.atBottomCenterOf(pos);
            for (Animal animal : level.getEntitiesOfClass(Animal.class, new AABB(pos).inflate(12.0))) {
                Vec3 direction = (m.inverted ? animal.position().subtract(centre) : centre.subtract(animal.position())).multiply(1, 0, 1);
                if (direction.lengthSqr() > 1.0E-4) {
                    Vec3 move = direction.normalize().scale(0.8);
                    animal.setDeltaMovement(move.x, 0.3, move.z);
                    animal.hurtMarked = true;
                }
            }
        });
        effect(w("ingredient_silverdust"), part("harmwerewolves"), 1000, 4, (level, target, m) -> {
            boolean werewolf = target instanceof Wolfman || target instanceof WerewolfVillager || target instanceof Player p && WerewolfPlayer.isBeast(p);
            if (werewolf) {
                target.hurtServer(level, magic(level, m), (float) Math.ceil((8 + 4 * m.getStrength()) * m.powerScale));
            }
        }, null);
        effect("witchery:garlic", part("weakenvampires"), 500, 4, (level, target, m) -> {
            boolean vampire = target instanceof Player p && Vampirism.isVampire(p) || target instanceof com.witcheryport.entity.Vampire;
            if (vampire) {
                if (target instanceof Player player) {
                    Vampirism.spendBlood(player, 50 + 20 * m.getStrength(), false);
                }
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, secs(90), 0));
            }
        }, null);
        effect(w("glintweed"), part("inferno"), 750, 3, (level, target, m) -> {
            if (!m.glancing) {
                target.igniteForSeconds(2 + 2 * m.getStrength());
                if (m.powerScale == 1.0) {
                    InfernoSplatter.spray(level, target.blockPosition(), m.getStrength(), m.caster);
                }
            }
        }, (level, pos, side, radius, m) -> {
            if (!m.glancing) {
                InfernoSplatter.spray(level, pos.relative(side), m.getStrength(), m.caster);
            }
        });
        effect(w("ingredient_subduedspirit"), new BrewAction.Part("witchery.brew.wasting", "witchery.brew.fullness"), 500, 4, (level, target, m) -> {
            if (target instanceof Player player) {
                int change = 4 + 2 * m.getStrength();
                player.getFoodData().setFoodLevel(Math.max(0, Math.min(20, player.getFoodData().getFoodLevel() + (m.inverted ? change : -change))));
            } else if (!m.inverted) {
                target.hurtServer(level, magic(level, m), 2.0F + m.getStrength());
            } else {
                target.heal(2.0F + m.getStrength());
            }
        }, null);
        effect(w("ingredient_odourofpurity"), part("revealing"), 100, 4, (level, target, m) -> {
            target.removeEffect(MobEffects.INVISIBILITY);
            if (target instanceof Spectre spectre) {
                spectre.setObscured(false);
            }
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, m.modifiedDuration(secs(30)), 0));
        }, null);
        effect("minecraft:gold_ingot", part("blast"), 500, 5, null, (level, pos, side, radius, m) ->
                level.explode(m.caster, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 2.0F + m.getStrength(), Level.ExplosionInteraction.NONE));
        effect("minecraft:ice", part("harmdemons"), 500, 5, (level, target, m) -> {
            boolean demon = target instanceof com.witcheryport.entity.Demon || target instanceof com.witcheryport.entity.Imp || target.getType() == EntityTypes.BLAZE
                    || target.getType() == EntityTypes.GHAST || target.getType() == EntityTypes.MAGMA_CUBE;
            if (demon) {
                target.hurtServer(level, magic(level, m), (float) Math.ceil((12 + 6 * m.getStrength()) * m.powerScale));
            }
        }, null);
        effect(w("ingredient_condensedfear"), part("drainmagic"), 1000, 6, (level, target, m) -> {
            if (target instanceof Player player && Infusions.charges(player) > 0) {
                Infusions.acquire(player, Infusions.id(player), Math.min(Infusions.charges(player), 10 + 5 * m.getStrength()), false);
            }
        }, null);
        // legacy: the queasy only get sick from it; anyone else has every lasting effect stretched (by up to its remaining
        // time, at most three minutes scaled by power) and is queasy afterwards for 3 to 9 minutes
        effect(w("ingredient_creeperheart"), part("durationboost"), 5000, 6, (level, target, m) -> {
            if (target.hasEffect(fx("queasy"))) {
                if (level.getRandom().nextInt(3) == 0) {
                    target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, mins(2), 0, true, true));
                } else {
                    target.addEffect(new MobEffectInstance(MobEffects.NAUSEA, mins(5), 0, true, true));
                }
                return;
            }
            List<MobEffectInstance> effects = List.copyOf(target.getActiveEffects());
            if (effects.isEmpty()) {
                return;
            }
            int boost = (int) Math.ceil(m.powerScale * mins(3));
            for (MobEffectInstance instance : effects) {
                if (!instance.getEffect().value().isInstantaneous() && !instance.isInfiniteDuration()) {
                    int remaining = instance.getDuration();
                    target.removeEffect(instance.getEffect());
                    target.addEffect(new MobEffectInstance(instance.getEffect(), remaining + Math.min(remaining, boost), instance.getAmplifier(),
                            instance.isAmbient(), instance.isVisible()));
                }
            }
            target.addEffect(new MobEffectInstance(fx("queasy"), mins(3 * Math.max(1, 4 - m.getStrength())), 0, true, true));
        }, null);
        // ---- colourful: a dye colours whoever the brew touches for 90 seconds (amplifier = legacy dye number)
        String[] colorful = {"red", "green", "purple", "cyan", "light_gray", "gray", "pink", "lime", "yellow", "light_blue", "magenta", "orange"};
        String[] legacyNames = {"red", "green", "purple", "cyan", "lightgray", "gray", "pink", "lime", "yellow", "lightblue", "magenta", "orange"};
        for (int i = 0; i < colorful.length; i++) {
            final int legacyDye = 15 - net.minecraft.world.item.DyeColor.byName(colorful[i], net.minecraft.world.item.DyeColor.WHITE).getId();
            effect("minecraft:" + colorful[i] + "_dye", potionPart("colorful." + legacyNames[i]), 0, 1, (level, target, m) ->
                    target.addEffect(new MobEffectInstance(fx("colorful"), secs(90), legacyDye, true, true)), null);
        }
        fillLate();
    }

    /**
     * The cauldron actions that change the land: pruning, felling, pulverising, holding back water and lava, lily pads,
     * levelling, trees, blight, transposing, raising the dead and the land, ice, the hell gate, toads, the buff thieves and
     * the shifting seasons.
     */
    static void fillLate() {
        add(new SeasonsAction(part("seasons")));
        effect("minecraft:brown_mushroom", part("pruning"), 0, 1, null, (level, pos, side, radius, m) -> sphere(pos, radius - 1, at -> {
            BlockState state = level.getBlockState(at);
            boolean plant = state.is(net.minecraft.tags.BlockTags.LEAVES) || state.canBeReplaced() && !state.isAir() && state.getFluidState().isEmpty() && !state.is(Blocks.SNOW);
            if (plant && !isCircle(state) && mayBreak(level, at, m)) {
                level.destroyBlock(at, true, m.caster);
            }
        }));
        effect("minecraft:string", part("felling"), 0, 1, null, (level, pos, side, radius, m) -> sphere(pos, Math.max(radius, 1), at -> {
            if (level.getBlockState(at).is(net.minecraft.tags.BlockTags.LOGS) && mayBreak(level, at, m)) {
                level.destroyBlock(at, true, m.caster);
            }
        }));
        effect("minecraft:flint", part("pulverisation"), 250, 1, null, (level, pos, side, radius, m) -> {
            sphere(pos, Math.max(radius - 1, 1), at -> {
                BlockState state = level.getBlockState(at);
                if (!mayBreak(level, at, m)) {
                    return;
                }
                if (state.is(Blocks.STONE)) {
                    level.setBlock(at, Blocks.COBBLESTONE.defaultBlockState(), 3);
                } else if (state.is(Blocks.COBBLESTONE)) {
                    level.setBlock(at, Blocks.GRAVEL.defaultBlockState(), 3);
                } else if (state.is(Blocks.GRAVEL) || state.is(Blocks.SANDSTONE)) {
                    level.setBlock(at, Blocks.SAND.defaultBlockState(), 3);
                } else if (state.is(Blocks.SAND)) {
                    level.removeBlock(at, false);
                    net.minecraft.world.Containers.dropItemStack(level, at.getX(), at.getY(), at.getZ(), new ItemStack(Blocks.SAND));
                } else {
                    return;
                }
                level.sendParticles(ParticleTypes.SMOKE, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 4, 0.25, 0.25, 0.25, 0.0);
            });
            level.playSound(null, pos, SoundEvents.GHAST_SHOOT, SoundSource.BLOCKS, 0.5F, 2.0F);
        });
        effect("minecraft:sand", part("tidehold"), 0, 1, null, (level, pos, side, radius, m) -> sphere(pos, Math.max(radius + 2, 1), at -> {
            if (level.getBlockState(at).is(Blocks.WATER)) {
                com.witcheryport.block.SlurpBlock.replace(level, at, m.modifiedDuration(secs(10)));
            }
        }));
        effect("minecraft:cobblestone", part("lavahold"), 100, 2, null, (level, pos, side, radius, m) -> sphere(pos, Math.max(radius + 2, 1), at -> {
            if (level.getBlockState(at).is(Blocks.LAVA)) {
                com.witcheryport.block.SlurpBlock.replace(level, at, m.modifiedDuration(secs(10)));
            }
        }));
        effect("minecraft:lily_pad", part("lilify"), 200, 1, (level, target, m) -> lilify(level, target.blockPosition(), Direction.UP),
                (level, pos, side, radius, m) -> lilify(level, pos, side));
        effect("minecraft:netherrack", part("levelling"), 200, 2, null, BrewRegistry::level);
        tree("minecraft:oak_sapling", "treeoak", m -> m.getStrength() > 1 ? TreeFeatures.FANCY_OAK : TreeFeatures.OAK);
        tree("minecraft:spruce_sapling", "treespruce", m -> m.getStrength() > 1 ? TreeFeatures.MEGA_SPRUCE : TreeFeatures.SPRUCE);
        tree("minecraft:birch_sapling", "treebirch", m -> TreeFeatures.BIRCH);
        tree("minecraft:jungle_sapling", "treejungle", m -> m.strength > 2 ? TreeFeatures.MEGA_JUNGLE_TREE : TreeFeatures.JUNGLE_TREE_NO_VINE);
        tree("minecraft:acacia_sapling", "treeacacia", m -> TreeFeatures.ACACIA);
        tree("minecraft:dark_oak_sapling", "treedarkoak", m -> TreeFeatures.DARK_OAK);
        tree(w("witchsapling"), "treerowan", m -> witchTree("rowan"));
        tree(w("witchsapling_alder"), "treealder", m -> witchTree("alder"));
        tree(w("witchsapling_hawthorn"), "treehawthorn", m -> witchTree("hawthorn"));
        effect("minecraft:poisonous_potato", part("blight"), 2000, 4, BrewRegistry::blightCreature, BrewRegistry::blight);
        effect("minecraft:ender_pearl", part("transpose"), 1000, 4, (level, target, m) -> {
            MobEffectInstance inhibition = target.getEffect(fx("enderinhibition"));
            if (inhibition == null || inhibition.getAmplifier() < m.getStrength()) {
                teleportAway(level, m.impact != null ? BlockPos.containing(m.impact) : target.blockPosition(), target, 10 * (m.getStrength() + 1));
            }
        }, null);
        effect("minecraft:iron_ingot", part("transposeore"), 2000, 4, null, (level, pos, side, radius, m) -> {
            Block[][] ores = {{Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE}, {Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE}, {Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE},
                {Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE}};
            int depth = radius + m.strength;
            for (BlockPos at : BlockPos.betweenClosed(pos.offset(-radius, -depth, -radius), pos.offset(radius, radius, radius))) {
                Block block = level.getBlockState(at).getBlock();
                for (int t = 0; t < ores.length && t < m.getStrength(); t++) {
                    if (block == ores[t][0] || block == ores[t][1]) {
                        level.removeBlock(at, false);
                        net.minecraft.world.Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, new ItemStack(block));
                    }
                }
            }
        });
        effect("minecraft:bone", part("raising"), 2000, 4, null, (level, pos, side, radius, m) -> raiseDead(level, pos.relative(side), m.getStrength(), m.caster));
        effect("minecraft:quartz", part("raiseland"), 2000, 4, (level, target, m) -> raiseLand(level, target.blockPosition().below(), m),
                (level, pos, side, radius, m) -> raiseLand(level, pos, m));
        effect(w("ingredient_frozenheart"), part("iceshell"), 500, 5, (level, target, m) -> {
            boolean resistant = target instanceof com.witcheryport.entity.Demon || target.getType() == EntityTypes.BLAZE || target instanceof com.witcheryport.entity.Ent
                    || target.getType() == EntityTypes.IRON_GOLEM || target.getType() == EntityTypes.WITHER || target.getType() == EntityTypes.ENDER_DRAGON
                    || target instanceof com.witcheryport.entity.HellBoss;
            if (!resistant) {
                BrewAction.PotionEffect.apply(target, m, fx("chilled"), secs(10));
                if (!m.glancing) {
                    iceSphere(level, m, target.blockPosition());
                }
            } else if (level.dimension() != Level.NETHER && level.getBlockState(target.blockPosition()).canBeReplaced()) {
                level.setBlock(target.blockPosition(), Blocks.WATER.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL, 1), 3);
            }
        }, (level, pos, side, radius, m) -> {
            BlockPos at = closestPlantable(level, pos, side);
            if (at != null) {
                iceSphere(level, m, at);
            }
        });
        // the hell gate's ritual (demons at an infernal circle) needs the ritual brews; thrown, it binds to the nether
        effect(w("ingredient_refinedevil"), part("hellgate"), 3000, 5, (level, target, m) -> BrewAction.PotionEffect.apply(target, m, fx("hellishaura"), mins(3)), null);
        effect("minecraft:sunflower", part("poisontoad"), 500, 5, (level, target, m) -> {
            if (!(target instanceof com.witcheryport.entity.Toad) && m.powerScale == 1.0 || level.getRandom().nextDouble() < m.powerScale * 0.2) {
                toad(level, target.getX(), target.getY() + target.getBbHeight() + 1.0, target.getZ(), m);
            }
        }, (level, pos, side, radius, m) -> toad(level, pos.getX() + 0.5, pos.getY() + 2.5, pos.getZ() + 0.5, m));
        effect("minecraft:ender_eye", part("iceworld"), 2000, 5, null, BrewRegistry::iceWorld);
        effect("minecraft:skeleton_skull", part("stealbuffs"), 100, 6, BrewRegistry::stealBuffs, null);
        effect("minecraft:creeper_head", part("spreaddebuffs"), 2000, 8, BrewRegistry::spreadDebuffs, null);
    }

    private static boolean isCircle(BlockState state) {
        return state.getBlock() instanceof com.witcheryport.block.CircleBlock || state.getBlock() instanceof com.witcheryport.block.GlyphBlock;
    }

    /** Whether the brew may break or change the block (not bedrock and the like, and the thrower may build there). */
    private static boolean mayBreak(ServerLevel level, BlockPos at, EffectModifiers m) {
        BlockState state = level.getBlockState(at);
        return state.getDestroySpeed(level, at) >= 0 && (m.caster == null || m.caster.mayBuild() && level.mayInteract(m.caster, at));
    }

    private static void sphere(BlockPos centre, int radius, Consumer<BlockPos> action) {
        int r = Math.max(radius, 0);
        for (BlockPos at : BlockPos.betweenClosed(centre.offset(-r, -r, -r), centre.offset(r, r, r))) {
            if (at.distSqr(centre) <= r * r) {
                action.accept(at.immutable());
            }
        }
    }

    /** Legacy BlockUtil.getClosestPlantableBlock: the free spot on top of whatever was struck, or null. */
    private static BlockPos closestPlantable(ServerLevel level, BlockPos pos, Direction side) {
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        boolean found = false;
        if (level.getBlockState(pos).canBeReplaced()) {
            do {
                y--;
            } while (y > level.getMinY() && level.getBlockState(new BlockPos(x, y, z)).canBeReplaced());
            found = true;
        } else if (side != Direction.UP) {
            if (side != Direction.DOWN) {
                x += side.getStepX();
                z += side.getStepZ();
                if (level.getBlockState(new BlockPos(x, y, z)).canBeReplaced()) {
                    y--;
                    found = !level.getBlockState(new BlockPos(x, y, z)).canBeReplaced();
                }
            }
        } else {
            found = true;
        }
        return found ? new BlockPos(x, y + 1, z) : null;
    }

    private static void lilify(ServerLevel level, BlockPos struck, Direction side) {
        BlockPos at = struck.relative(side);
        while ((!level.getFluidState(at).is(net.minecraft.tags.FluidTags.WATER) || !level.isEmptyBlock(at.above())) && at.getY() < level.getMaxY()) {
            at = at.above();
        }
        if (level.getFluidState(at).is(net.minecraft.tags.FluidTags.WATER) && level.isEmptyBlock(at.above())) {
            level.setBlock(at.above(), com.witcheryport.registry.WitcheryBlocks.ALL.get("lilypad").get().defaultBlockState(), 3);
        }
    }

    /** Levelling: the land a few blocks above where it struck is scraped off and laid down in the hollows below. */
    private static void level(ServerLevel level, BlockPos pos, Direction side, int radius, EffectModifiers m) {
        int s = m.getStrength();
        java.util.Map<Block, Integer> counts = new java.util.LinkedHashMap<>();
        Block[] order = {Blocks.END_STONE, Blocks.NETHERRACK, Blocks.SANDSTONE, Blocks.SAND, Blocks.STONE, Blocks.DIRT};
        for (Block block : order) {
            counts.put(block, 0);
        }
        Block hit = level.getBlockState(pos).getBlock();
        if (counts.containsKey(hit)) {
            counts.merge(hit, 16, Integer::sum);
        }
        circle(level, pos, radius, (x, z) -> {
            for (int dy = pos.getY() + 1; dy < pos.getY() + 4 + s; dy++) {
                BlockPos at = new BlockPos(x, dy, z);
                BlockState state = level.getBlockState(at);
                if (!state.isAir() && mayBreak(level, at, m) && !state.hasBlockEntity()) {
                    Block block = state.getBlock();
                    counts.merge(counts.containsKey(block) ? block : Blocks.DIRT, 1, Integer::sum);
                    level.removeBlock(at, false);
                    level.sendParticles(ParticleTypes.SMOKE, x + 0.5, dy + 0.5, z + 0.5, 4, 0.25, 0.25, 0.25, 0.0);
                }
            }
        });
        for (int y = pos.getY(); y >= pos.getY() - (4 + s); y--) {
            final int fy = y;
            circle(level, pos, radius, (x, z) -> {
                BlockPos at = new BlockPos(x, fy, z);
                if (!level.getBlockState(at).canBeReplaced() || m.caster != null && !level.mayInteract(m.caster, at)) {
                    return;
                }
                for (Block block : order) {
                    int left = counts.get(block);
                    if (left > 0) {
                        counts.put(block, left - 1);
                        level.setBlock(at, block.defaultBlockState(), 3);
                        level.sendParticles(ParticleTypes.SMOKE, x + 0.5, fy + 0.5, z + 0.5, 4, 0.25, 0.25, 0.25, 0.0);
                        return;
                    }
                }
            });
        }
    }

    private static void tree(String key, String name, java.util.function.Function<EffectModifiers, ResourceKey<ConfiguredFeature<?, ?>>> feature) {
        effect(key, part(name), 200, 2, null, (level, pos, side, radius, m) -> {
            BlockPos at = closestPlantable(level, pos, side);
            if (at != null) {
                level.registryAccess().lookupOrThrow(Registries.CONFIGURED_FEATURE).get(feature.apply(m))
                        .ifPresent(tree -> tree.value().place(level, level.getChunkSource().getGenerator(), level.getRandom(), at));
            }
        });
    }

    private static ResourceKey<ConfiguredFeature<?, ?>> witchTree(String wood) {
        return ResourceKey.create(Registries.CONFIGURED_FEATURE, net.minecraft.resources.Identifier.fromNamespaceAndPath("witchery", wood + "_tree"));
    }

    private static void blight(ServerLevel level, BlockPos pos, Direction side, int radius, EffectModifiers m) {
        int y = level.getBlockState(pos).canBeReplaced() ? pos.getY() - 1 : pos.getY();
        BlockPos centre = new BlockPos(pos.getX(), y + 1, pos.getZ());
        circle(level, centre, radius, (x, z) -> {
            BlockPos at = new BlockPos(x, centre.getY(), z);
            if (m.caster != null && !level.mayInteract(m.caster, at)) {
                return;
            }
            BlockState state = level.getBlockState(at);
            BlockState below = level.getBlockState(at.below());
            if (state.is(Blocks.SHORT_GRASS) || state.is(Blocks.FERN)) {
                level.removeBlock(at, false);
                blightGround(level, at.below(), below);
            } else if (state.is(net.minecraft.tags.BlockTags.FLOWERS) || state.getBlock() instanceof CropBlock || state.getBlock() instanceof net.minecraft.world.level.block.StemBlock
                    || state.is(Blocks.SUGAR_CANE) || state.is(Blocks.BROWN_MUSHROOM) || state.is(Blocks.RED_MUSHROOM) || state.is(net.minecraft.tags.BlockItemTags.SAPLINGS.block())) {
                level.setBlock(at, Blocks.DEAD_BUSH.defaultBlockState(), 3);
                blightGround(level, at.below(), below);
            } else if (state.is(Blocks.FARMLAND)) {
                level.setBlock(at, Blocks.SAND.defaultBlockState(), 3);
            } else if (state.isSolid()) {
                blightGround(level, at, state);
            } else if (below.isSolid()) {
                blightGround(level, at.below(), below);
            }
        });
    }

    private static void blightGround(ServerLevel level, BlockPos at, BlockState state) {
        if (state.is(Blocks.DIRT) || state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.MYCELIUM) || state.is(Blocks.FARMLAND)) {
            int roll = level.getRandom().nextInt(5);
            if (roll == 0) {
                level.setBlock(at, Blocks.SAND.defaultBlockState(), 3);
            } else if (roll == 1) {
                level.setBlock(at, Blocks.DIRT.defaultBlockState(), 3);
            }
        }
    }

    private static void blightCreature(ServerLevel level, LivingEntity target, EffectModifiers m) {
        int s = m.getStrength();
        if (target instanceof net.minecraft.world.entity.npc.villager.Villager villager && level.getRandom().nextInt(Math.max(10 - s * 2, 1)) == 0) {
            villager.convertTo(EntityTypes.ZOMBIE_VILLAGER, net.minecraft.world.entity.ConversionParams.single(villager, true, true), zombie -> {
                zombie.finalizeSpawn(level, level.getCurrentDifficultyAt(zombie.blockPosition()), EntitySpawnReason.CONVERSION, null);
                level.levelEvent(null, 1026, zombie.blockPosition(), 0);
            });
        } else if (target.getType() == EntityTypes.COW && target instanceof Mob cow && level.getRandom().nextInt(Math.max(20 - s * 3, 1)) == 0) {
            cow.convertTo(EntityTypes.MOOSHROOM, net.minecraft.world.entity.ConversionParams.single(cow, false, false), mooshroom -> level.levelEvent(null, 1026, mooshroom.blockPosition(), 0));
        } else if (target instanceof Animal && level.getRandom().nextInt(s > 1 ? 2 : 3) == 0) {
            target.hurtServer(level, level.damageSources().magic(), 20.0F);
        }
    }

    private static void teleportAway(ServerLevel level, BlockPos from, LivingEntity entity, int range) {
        int x = from.getX();
        int y = from.getY();
        int z = from.getZ();
        for (int attempt = 0; attempt < 3; attempt++) {
            x += level.getRandom().nextInt(range * 2) - range;
            z += level.getRandom().nextInt(range * 2) - range;
            int maxY = Math.min(y + 64, level.getMaxY() - 2);
            int py = y;
            while (py > level.getMinY() && !level.getBlockState(new BlockPos(x, py, z)).isSolid()) {
                py--;
            }
            while (py < maxY && !(level.getBlockState(new BlockPos(x, py, z)).isSolid() && !level.getBlockState(new BlockPos(x, py, z)).is(Blocks.BEDROCK)
                    && level.isEmptyBlock(new BlockPos(x, py + 1, z)) && level.isEmptyBlock(new BlockPos(x, py + 2, z)))) {
                py++;
            }
            if (py > level.getMinY() && py < maxY) {
                com.witcheryport.ritual.rite.MiscRites.teleport(entity, level, new Vec3(x + 0.5, py + 1.0, z + 0.5));
                level.playSound(null, entity.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
                return;
            }
        }
    }

    /** Legacy BrewActionRaising: a zombie (or skeleton, or now and then a zombified piglin) climbs out, bound to the thrower. */
    public static void raiseDead(ServerLevel level, BlockPos at, int strength, Player raiser) {
        raiseUndead(level, at, raiser, true);
        int extra = 0;
        if (strength >= 1 && level.getRandom().nextDouble() < strength * 0.5) {
            extra++;
        }
        if (strength >= 2 && level.getRandom().nextDouble() < strength * 0.25) {
            extra++;
        }
        if (strength >= 3 && level.getRandom().nextDouble() < strength * 0.25) {
            extra++;
        }
        for (int i = 0; i < extra; i++) {
            int x = at.getX() - 3 + level.getRandom().nextInt(6) + 1;
            int z = at.getZ() - 3 + level.getRandom().nextInt(6) + 1;
            for (int y = at.getY() + 6; y >= at.getY() - 6; y--) {
                BlockPos spot = new BlockPos(x, y, z);
                if (level.getBlockState(spot.below()).isSolid() && level.isEmptyBlock(spot)) {
                    raiseUndead(level, spot, raiser, true);
                    break;
                }
            }
        }
    }

    static void raiseFromKettle(ServerLevel level, BlockPos hit, Player raiser) {
        BlockPos ground = level.getBlockState(hit).isSolid() ? hit : hit.below();
        raiseFromGround(level, ground, raiser);
        double chance = level.getRandom().nextDouble();
        int extra = chance < 0.1 ? 2 : chance < 0.4 ? 1 : 0;
        for (int i = 0; i < extra; i++) {
            int dx = level.getRandom().nextInt(6) - 2;
            int dz = level.getRandom().nextInt(6) - 2;
            for (int dy = 6; dy >= -5; dy--) {
                BlockPos candidate = ground.offset(dx, dy, dz);
                if (level.hasChunkAt(candidate) && level.getBlockState(candidate).isSolid()) {
                    raiseFromGround(level, candidate, raiser);
                    break;
                }
            }
        }
    }

    private static void raiseFromGround(ServerLevel level, BlockPos ground, Player raiser) {
        if (!level.hasChunkAt(ground) || !level.getBlockState(ground).isSolid()
                || !level.isInWorldBounds(ground.above(2))
                || !level.isEmptyBlock(ground.above()) || !level.isEmptyBlock(ground.above(2))) {
            return;
        }
        // Only excavate the legacy ground materials. Preserve structures and protected blocks.
        boolean dig = RAISING_GROUND.contains(level.getBlockState(ground).getBlock())
                && (raiser == null || raiser.mayBuild() && level.mayInteract(raiser, ground));
        if (raiseUndead(level, dig ? ground : ground.above(), raiser, false) && dig) {
            level.removeBlock(ground, false);
        }
    }

    private static boolean raiseUndead(ServerLevel level, BlockPos at, Player raiser, boolean noDrops) {
        double roll = level.getRandom().nextDouble();
        net.minecraft.world.entity.EntityType<? extends Mob> type = roll < 0.6 ? EntityTypes.ZOMBIE : roll < 0.97 ? EntityTypes.SKELETON : EntityTypes.ZOMBIFIED_PIGLIN;
        Mob undead = type.create(level, EntitySpawnReason.MOB_SUMMONED);
        if (undead == null) {
            return false;
        }
        undead.snapTo(at.getX() + 0.5, at.getY() + 0.1, at.getZ() + 0.5, 0.0F, 0.0F);
        undead.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.MOB_SUMMONED, null);
        undead.setPersistenceRequired();
        if (noDrops) {
            undead.addTag(NO_DROPS_TAG);
        }
        if (raiser != null) {
            undead.setData(com.witcheryport.infusion.InfernalPowers.MASTER.get(), java.util.Optional.of(raiser.getUUID()));
            undead.addEffect(new MobEffectInstance(WitcheryEffects.ALL.get("enslaved"), MobEffectInstance.INFINITE_DURATION));
        }
        if (!level.addFreshEntity(undead)) {
            return false;
        }
        level.sendParticles(ParticleTypes.LARGE_SMOKE, undead.getX(), undead.getY() + 1.0, undead.getZ(), 16, 0.25, 1.0, 0.25, 0.0);
        return true;
    }

    /** Creatures with this tag drop nothing when they die (legacy EntityUtil.setNoDrops). */
    public static final String NO_DROPS_TAG = "witchery_no_drops";

    private static void raiseLand(ServerLevel level, BlockPos pos, EffectModifiers m) {
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        while (!level.isEmptyBlock(new BlockPos(x, y + 1, z)) && y < level.getMaxY()) {
            y++;
        }
        BlockPos top = new BlockPos(x, y, z);
        if (!mayBreak(level, top, m)) {
            return;
        }
        int height = (m.getStrength() + 1) * 3;
        for (int i = 0; i < height; i++) {
            BlockPos from = new BlockPos(x, y - i, z);
            BlockState state = level.getBlockState(from);
            if (state.hasBlockEntity() || state.getDestroySpeed(level, from) < 0) {
                continue;
            }
            level.removeBlock(from, false);
            level.setBlock(from.above(height), state, 3);
        }
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(x, y, z, x + 1, y + 2, z + 1))) {
            entity.teleportTo(x + 0.5, y + height + 1, z + 0.5);
        }
    }

    /** A hollow ball of perpetual ice around the spot. */
    private static void iceSphere(ServerLevel level, EffectModifiers m, BlockPos centre) {
        int radius = m.getStrength() + (m.getStrength() > 3 ? 2 : 1);
        BlockState ice = com.witcheryport.registry.WitcheryBlocks.ALL.get("perpetualice").get().defaultBlockState();
        for (BlockPos at : BlockPos.betweenClosed(centre.offset(-radius, -radius, -radius), centre.offset(radius, radius, radius))) {
            double d = Math.sqrt(at.distSqr(centre));
            if (d <= radius + 0.5 && d > radius - 0.5 && level.getBlockState(at).canBeReplaced()) {
                level.setBlock(at.immutable(), ice, 3);
            }
        }
    }

    private static void toad(ServerLevel level, double x, double y, double z, EffectModifiers m) {
        com.witcheryport.entity.Toad toad = com.witcheryport.registry.WitcheryEntities.TOAD.get().create(level, EntitySpawnReason.MOB_SUMMONED);
        if (toad != null) {
            toad.snapTo(x, y, z, 0.0F, 0.0F);
            toad.setTimeToLive(60 + m.getStrength() * 40, true);
            level.addFreshEntity(toad);
        }
    }

    /** Ice world: doors turn to ice doors, and the ground, stone, wood and the like to snow, packed ice and perpetual ice. */
    private static void iceWorld(ServerLevel level, BlockPos pos, Direction side, int radius, EffectModifiers m) {
        int r = (int) Math.ceil(Math.max(radius * 1.5, 1.0));
        java.util.function.Function<String, BlockState> ice = name -> com.witcheryport.registry.WitcheryBlocks.ALL.get(name).get().defaultBlockState();
        sphere(pos, r, at -> {
            BlockState state = level.getBlockState(at);
            if (!mayBreak(level, at, m) || state.hasBlockEntity()) {
                return;
            }
            BlockState to = null;
            if (state.is(Blocks.DIRT) || state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.MYCELIUM) || state.is(Blocks.SAND)) {
                to = Blocks.SNOW_BLOCK.defaultBlockState();
            } else if (state.is(Blocks.COBBLESTONE) || state.is(Blocks.MOSSY_COBBLESTONE) || state.is(net.minecraft.tags.BlockTags.LOGS)) {
                to = Blocks.PACKED_ICE.defaultBlockState();
            } else if (state.is(Blocks.STONE) || state.is(Blocks.STONE_BRICKS) || state.is(Blocks.BRICKS) || state.is(net.minecraft.tags.BlockTags.PLANKS)
                    || state.is(net.minecraft.tags.BlockTags.LEAVES) || state.is(Blocks.GLASS)) {
                to = ice.apply("perpetualice");
            } else if (state.is(Blocks.STONE_PRESSURE_PLATE) || state.is(net.minecraft.tags.BlockTags.WOODEN_PRESSURE_PLATES)) {
                to = ice.apply("icepressureplate");
            } else if (state.getBlock() instanceof StairBlock) {
                to = ice.apply("icestairs").setValue(StairBlock.FACING, state.getValue(StairBlock.FACING)).setValue(StairBlock.HALF, state.getValue(StairBlock.HALF))
                        .setValue(StairBlock.SHAPE, state.getValue(StairBlock.SHAPE));
            } else if (state.getBlock() instanceof SlabBlock) {
                to = ice.apply("iceslab").setValue(SlabBlock.TYPE, state.getValue(SlabBlock.TYPE));
            } else if (state.is(net.minecraft.tags.BlockTags.WOODEN_FENCES) || state.is(Blocks.NETHER_BRICK_FENCE)) {
                to = ice.apply("icefence");
            } else if (state.is(net.minecraft.tags.BlockTags.FENCE_GATES)) {
                to = ice.apply("icefencegate");
            } else if (state.is(com.witcheryport.registry.WitcheryBlocks.ALL.get("stockade").get())) {
                to = ice.apply("icestockade");
            } else if (state.is(net.minecraft.tags.BlockTags.WOODEN_DOORS) && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
                BlockState door = ice.apply("icedoor").setValue(DoorBlock.FACING, state.getValue(DoorBlock.FACING)).setValue(DoorBlock.HINGE, state.getValue(DoorBlock.HINGE));
                level.setBlock(at.above(), Blocks.AIR.defaultBlockState(), 18);
                level.setBlock(at, door, 3);
                level.setBlock(at.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 3);
                return;
            }
            if (to != null) {
                level.setBlock(at, to, 3);
                level.sendParticles(ParticleTypes.SMOKE, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 4, 0.25, 0.25, 0.25, 0.0);
            }
        });
        level.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.5F, 2.0F);
    }

    private static void stealBuffs(ServerLevel level, LivingEntity target, EffectModifiers m) {
        double radius = (m.getStrength() + 1) * 8;
        int max = (int) Math.ceil((m.getStrength() + 1.0) * 2.0 * m.powerScale);
        for (LivingEntity other : level.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(radius))) {
            if (other == target || other.distanceToSqr(target) >= radius * radius) {
                continue;
            }
            for (MobEffectInstance effect : List.copyOf(other.getActiveEffects())) {
                if (effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL || WitchEffectEvents.isIncurable(effect.getEffect().value())
                        || effect.getAmplifier() > m.getStrength()) {
                    continue;
                }
                MobEffectInstance mine = target.getEffect(effect.getEffect());
                if (mine == null || mine.getDuration() <= effect.getDuration() && mine.getAmplifier() <= effect.getAmplifier()) {
                    target.addEffect(new MobEffectInstance(effect));
                    other.removeEffect(effect.getEffect());
                    if (--max <= 0) {
                        return;
                    }
                }
            }
        }
    }

    private static void spreadDebuffs(ServerLevel level, LivingEntity target, EffectModifiers m) {
        int strength = m.getStrength();
        double radius = (strength + 1) * 4;
        int max = (int) Math.ceil((strength + 1.0) * m.powerScale);
        List<LivingEntity> others = level.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(radius),
                other -> other != target && other.distanceToSqr(target) < radius * radius);
        for (MobEffectInstance effect : List.copyOf(target.getActiveEffects())) {
            if (effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL && !WitchEffectEvents.isIncurable(effect.getEffect().value())
                    && effect.getAmplifier() <= Math.max(strength - 1, 1)) {
                target.removeEffect(effect.getEffect());
                for (LivingEntity other : others) {
                    other.addEffect(new MobEffectInstance(effect));
                }
                if (--max <= 0) {
                    return;
                }
            }
        }
    }

    private static void snow(ServerLevel level, BlockPos pos, int radius) {
        circle(level, pos, radius, (x, z) -> {
            BlockPos at = surface(level, x, z, pos.getY(), 3);
            if (at != null && Blocks.SNOW.defaultBlockState().canSurvive(level, at)) {
                level.setBlock(at, Blocks.SNOW.defaultBlockState(), 3);
            }
        });
    }

    private static void fill(ServerLevel level, BlockPos centre, int radius, Block block) {
        for (BlockPos at : BlockPos.betweenClosed(centre.offset(-radius, -radius, -radius), centre.offset(radius, radius, radius))) {
            if (level.getBlockState(at).isAir() && at.distSqr(centre) <= radius * radius + 1) {
                level.setBlock(at.immutable(), block.defaultBlockState(), 3);
            }
        }
    }

    private static void bats(ServerLevel level, BlockPos at, int count) {
        for (int i = 0; i < count; i++) {
            var bat = EntityTypes.BAT.create(level, EntitySpawnReason.MOB_SUMMONED);
            if (bat != null) {
                bat.addTag(NO_DROPS_TAG);
                bat.snapTo(at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5);
                level.addFreshEntity(bat);
            }
        }
        level.sendParticles(ParticleTypes.POOF, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 12, 0.5, 0.5, 0.5, 0.05);
    }
}
