package com.witcheryport.brew;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.witcheryport.block.AreaMarkers;
import com.witcheryport.entity.BrewDroplet;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.ritual.CircleConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Ritual brews (legacy BrewActionRitual, BrewActionRitualEntityTarget, BrewActionRitualRecipe, BrewActionRitualSummonMob and
 * the dispersals' onUpdateRitual): ingredients added to a full, boiling, powered cauldron that make the cauldron itself work
 * the brew. After ten seconds it draws the brew's power from the altar (less inside ritual circles) and then:
 * <ul>
 * <li>a recipe ingredient turns the brew into an item (endless water, brew fuel, mutandis, chalks, cooked food...) or calls
 * Leonard;</li>
 * <li>a dog's tongue casts a splash brew at the target - the cauldron, or the place a bound waystone in the brew points to:
 * splash at once, gas as rings spreading out over several pulses, liquid as rain, triggered onto an item lying on the
 * cauldron;</li>
 * <li>a taglock casts the brew on the creature it was taken from.</li>
 * </ul>
 */
public final class BrewRitual {
    public enum Kind { TRIGGER, ENTITY_TARGET, RECIPE, SUMMON }

    public enum Status { ONGOING, COMPLETE, FAILED, FAILED_DISTANCE, FAILED_INVALID_CIRCLES }

    /** What a recipe makes: an item, or (for SUMMON) a creature. */
    public record Recipe(@Nullable Supplier<ItemStack> result, @Nullable Supplier<EntityType<? extends Mob>> creature, List<String> needed) {
    }

    private BrewRitual() {
    }

    public static class Action extends BrewAction {
        public final Kind kind;
        private final List<Recipe> recipes;
        private final boolean aoeOnly;

        public Action(String key, int power, Kind kind, boolean aoeOnly, List<Recipe> recipes) {
            super(key, null, power);
            this.kind = kind;
            this.aoeOnly = aoeOnly;
            this.recipes = recipes;
        }

        public List<Recipe> recipes() {
            return recipes;
        }

        /** The recipe the brew's other ingredients make, or null. */
        public @Nullable Recipe recipeFor(List<String> items) {
            for (Recipe recipe : recipes) {
                List<String> needed = new ArrayList<>(recipe.needed());
                for (String item : items) {
                    needed.remove(item);
                }
                if (needed.isEmpty()) {
                    return recipe;
                }
            }
            return null;
        }

        /** Legacy canAdd: only into a full cauldron, and only when there is something for the ritual to do. */
        public boolean canAdd(List<String> items, boolean full) {
            if (!full) {
                return false;
            }
            return switch (kind) {
                case TRIGGER -> Brewing.levels(items).hasEffects() && (!aoeOnly || Brewing.isSplash(items));
                case ENTITY_TARGET -> Brewing.levels(items).hasEffects();
                case RECIPE, SUMMON -> recipeFor(items) != null;
            };
        }
    }

    /** The ritual ingredient at the end of the brew, if the brew was ended with one. */
    public static @Nullable Action pending(List<String> items) {
        if (items.isEmpty()) {
            return null;
        }
        return Brewing.actionFor(items.get(items.size() - 1)) instanceof Action action ? action : null;
    }

    private static Supplier<ItemStack> item(String id, int count, int damage) {
        return () -> {
            ItemStack stack = new ItemStack(id.contains(":") ? net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(id))
                    : WitcheryItems.ALL.get(id).get(), count);
            if (damage > 0 && stack.isDamageableItem()) {
                stack.setDamageValue(damage);
            } else if (damage > 0) {
                stack.set(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA, new net.minecraft.world.item.component.CustomModelData(List.of((float) damage),
                        List.of(), List.of(), List.of()));
            }
            return stack;
        };
    }

    private static Recipe makes(String id, int count, String... needed) {
        return new Recipe(item(id, count, 0), null, List.of(needed));
    }

    private static Recipe makesUses(String id, int damage, String... needed) {
        return new Recipe(item(id, 1, damage), null, List.of(needed));
    }

    private static void recipe(String key, int power, Recipe... recipes) {
        Brewing.register(new Action(key, power, Kind.RECIPE, false, List.of(recipes)));
    }

    private static String w(String name) {
        return "witchery:" + name;
    }

    /** Registers the ritual ingredients (legacy WitcheryBrewRegistry lines 1857-1879). */
    static void fill() {
        final String wart = "minecraft:nether_wart";
        final String root = w("ingredient_mandrakeroot");
        final String tear = w("ingredient_tearofthegoddess");
        final String vapour = w("ingredient_diamondvapour");
        Brewing.register(new Action(w("witchhat"), 10000, Kind.SUMMON, false, List.of(new Recipe(null,
                () -> com.witcheryport.registry.WitcheryEntities.LEONARD.get(), List.of(wart, tear, vapour, "minecraft:diamond", "minecraft:nether_star")))));
        // a bound waystone in the brew points the ritual at its place (the cauldron remembers where; see CauldronBlockEntity)
        Brewing.register(new BrewAction.Modifier(w("ingredient_waystonebound"), null, 100, null, null, 0));
        Brewing.register(new Action(w("ingredient_dogtongue"), 250, Kind.TRIGGER, true, List.of()));
        Brewing.register(new Action(w("taglockkit"), 1000, Kind.ENTITY_TARGET, false, List.of()));
        recipe(w("chalkritual"), 2000, makes(w("chalkotherwhere"), 1, wart, tear, "minecraft:ender_pearl"), makes(w("chalkheart"), 1, root, "minecraft:gold_nugget"),
                makes(w("chalkinfernal"), 1, wart, "minecraft:blaze_powder"));
        recipe("minecraft:egg", 0, makes(w("ingredient_mutandis"), 6, root, w("ingredient_exhaleofthehornedone")));
        recipe(w("ingredient_mutandis"), 0, makes(wart, 1, root, tear, vapour, "minecraft:ender_pearl", "minecraft:wheat"),
                makes(w("ingredient_mutandisextremis"), 1, wart));
        recipe(w("ingredient_mutandisextremis"), 1800, makes("minecraft:end_stone", 2, root, "minecraft:stone", "minecraft:end_stone"),
                makes(w("mutator"), 1, wart, w("ingredient_entbranch")), makes(w("ingredient_dropofluck"), 1, root, wart, tear, w("ingredient_refinedevil")));
        // endless water: the item's damage is how much of its 100 uses are gone
        recipe("minecraft:snow_block", 3000, makesUses(w("brew.water"), 0, wart, "minecraft:glowstone_dust", "minecraft:blaze_rod", w("ingredient_attunedstonecharged")),
                makesUses(w("brew.water"), 50, wart, "minecraft:glowstone_dust", "minecraft:blaze_rod"), makesUses(w("brew.water"), 80, wart, "minecraft:glowstone_dust"),
                makesUses(w("brew.water"), 95, wart));
        // brew fuel: the tier (0..3) is carried in the custom model data, as the legacy damage value was
        recipe("minecraft:charcoal", 0, new Recipe(fuel(3), null, List.of(root, "minecraft:glowstone_dust", "minecraft:blaze_rod", w("ingredient_attunedstonecharged"))),
                new Recipe(fuel(2), null, List.of(root, "minecraft:glowstone_dust", "minecraft:blaze_rod")), new Recipe(fuel(1), null, List.of(root, "minecraft:glowstone_dust")),
                new Recipe(fuel(0), null, List.of(root)));
        recipe("minecraft:porkchop", 0, makes("minecraft:cooked_porkchop", 1));
        recipe("minecraft:chicken", 0, makes("minecraft:cooked_chicken", 1));
        recipe("minecraft:beef", 0, makes("minecraft:cooked_beef", 1));
        recipe(w("ingredient_oddporkchopraw"), 0, makes(w("ingredient_oddporkchopcooked"), 1));
        recipe(w("ingredient_muttonraw"), 0, makes(w("ingredient_muttoncooked"), 1));
        recipe(w("witchhand"), 0, makes("minecraft:rotten_flesh", 6));
        recipe(w("ingredient_tormentedtwine"), 4000, makes(w("pitgrass"), 4, wart, "minecraft:dirt", "minecraft:dandelion"), makes(w("pitdirt"), 4, root, "minecraft:dirt"));
        recipe("minecraft:compass", 5000, makes(w("playercompass"), 1, wart, tear, "minecraft:vine", "minecraft:spider_eye"));
    }

    private static Supplier<ItemStack> fuel(int tier) {
        return () -> com.witcheryport.item.BrewFuelItem.create(tier);
    }

    // ---------------------------------------------------------------- working the ritual

    public static int powerCost(int required, int smallRing, int mediumRing) {
        double scale = 1.4;
        scale -= smallRing == 1 ? 0.2 : smallRing == 3 ? 0.37 : 0.0;
        scale -= mediumRing == 1 ? 0.2 : mediumRing == 3 ? 0.37 : 0.0;
        return (int) Math.floor(required * scale);
    }

    /** Legacy isDistanceAllowed: a coven of six reaches anywhere; otherwise the reach grows with the coven. */
    public static boolean isDistanceAllowed(BlockPos from, BlockPos to, int covenSize) {
        if (covenSize >= 6) {
            return true;
        }
        int scale = (1 + covenSize) * 4;
        double allowed = 2.0 * scale * scale;
        return from.distSqr(to) <= allowed * allowed;
    }

    /**
     * One pulse of the ritual the cauldron at {@code cauldron} is working. {@code pulses} counts from 1. {@code target} is the
     * bound waystone's place (or null for the cauldron), {@code taglocked} the creature of the taglock in the brew.
     */
    public static Status update(ServerLevel level, BlockPos cauldron, BrewData brew, int covenSize, int pulses, @Nullable GlobalPos target, @Nullable UUID taglocked) {
        List<String> items = brew.items();
        Action action = pending(items);
        if (action == null) {
            return Status.FAILED;
        }
        List<String> rest = items.subList(0, items.size() - 1);
        BlockPos at = target != null && target.dimension() == level.dimension() ? target.pos() : cauldron;
        if (action.kind != Kind.ENTITY_TARGET && target != null && target.dimension() != level.dimension()) {
            return Status.FAILED_DISTANCE;
        }
        switch (action.kind) {
            case RECIPE -> {
                Recipe recipe = action.recipeFor(rest);
                if (recipe == null || recipe.result() == null) {
                    return Status.FAILED;
                }
                ItemEntity item = new ItemEntity(level, cauldron.getX() + 0.5, cauldron.getY() + 1.5, cauldron.getZ() + 0.5, recipe.result().get());
                item.setDeltaMovement(0.0, 0.2, 0.0);
                level.addFreshEntity(item);
                return Status.COMPLETE;
            }
            case SUMMON -> {
                Recipe recipe = action.recipeFor(rest);
                if (recipe == null || recipe.creature() == null) {
                    return Status.FAILED;
                }
                Mob mob = recipe.creature().get().create(level, EntitySpawnReason.MOB_SUMMONED);
                if (mob != null) {
                    mob.snapTo(cauldron.getX() + 0.5, cauldron.getY() + 1, cauldron.getZ() + 0.5, 0.0F, 0.0F);
                    mob.finalizeSpawn(level, level.getCurrentDifficultyAt(cauldron), EntitySpawnReason.MOB_SUMMONED, null);
                    mob.setPersistenceRequired();
                    level.addFreshEntity(mob);
                    level.sendParticles(ParticleTypes.EXPLOSION, mob.getX(), mob.getY() + 1, mob.getZ(), 8, 0.5, 1.0, 0.5, 0.0);
                    level.playSound(null, cauldron, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.0F, 1.0F);
                }
                return Status.COMPLETE;
            }
            case ENTITY_TARGET -> {
                LivingEntity victim = taglocked == null ? null : com.witcheryport.item.Taglocks.find(level.getServer(), taglocked);
                if (victim == null) {
                    return Status.FAILED;
                }
                if (victim.level() != level || !isDistanceAllowed(cauldron, victim.blockPosition(), covenSize)
                        || target != null && target.dimension() != level.dimension()) {
                    return Status.FAILED_DISTANCE;
                }
                if (!validEntityTargetCircles(level, cauldron, at, rest, covenSize)) {
                    return Status.FAILED_INVALID_CIRCLES;
                }
                // Immunity completes the ritual and consumes the brew, without wearing an anti-voodoo poppet.
                boolean immune = com.witcheryport.poppet.Poppets.hunterCurseProtection(victim)
                        || AreaMarkers.isProtected(victim, AreaMarkers.Cause.DIRECTED_BREW);
                if (!immune && !com.witcheryport.poppet.Poppets.voodooProtection(null, null, victim, 1)) {
                    Brewing.applyToEntity((ServerLevel) victim.level(), victim, rest, ritualModifiers(victim.position(), covenSize));
                }
                return Status.COMPLETE;
            }
            default -> {
                if (!isDistanceAllowed(cauldron, at, covenSize)) {
                    return Status.FAILED_DISTANCE;
                }
                return disperse(level, cauldron, at, rest, brew.color(), covenSize, pulses);
            }
        }
    }

    /** Transposition and hellgate require their respective medium glyph rings at the ritual's target location. */
    private static boolean validEntityTargetCircles(ServerLevel level, BlockPos cauldron, BlockPos target, List<String> items, int covenSize) {
        boolean transpose = items.stream().anyMatch(item -> Brewing.baseKey(item).equals("minecraft:ender_pearl"));
        boolean hellgate = items.stream().anyMatch(item -> Brewing.baseKey(item).equals("witchery:ingredient_refinedevil"));
        if (!transpose && !hellgate) {
            return true;
        }
        int medium = CircleConfig.ringKind(CircleConfig.read(level, target), 2);
        return (!transpose || medium == 2 && isDistanceAllowed(cauldron, target, covenSize))
                && (!hellgate || medium == 3);
    }

    private static EffectModifiers ritualModifiers(Vec3 at, int covenSize) {
        EffectModifiers modifiers = new EffectModifiers(1.0, 1.0, false, at, null);
        modifiers.ritualised = true;
        modifiers.covenSize = covenSize;
        return modifiers;
    }

    /** The dispersals' onUpdateRitual. */
    private static Status disperse(ServerLevel level, BlockPos cauldron, BlockPos at, List<String> items, int color, int covenSize, int pulses) {
        ImpactModifiers impact = new ImpactModifiers(null);
        for (BrewAction action : Brewing.actions(items)) {
            action.prepareImpact(impact);
        }
        if (impact.gas && !impact.onlyInstant) {
            // a ring of gas spreading out a block further each pulse
            int radius = pulses;
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    double d = Math.sqrt(dx * dx + dz * dz);
                    if (d > radius || d <= radius - 1) {
                        continue;
                    }
                    BlockPos ground = groundNear(level, at.offset(dx, 0, dz));
                    if (ground == null) {
                        continue;
                    }
                    level.sendParticles(ParticleTypes.WITCH, ground.getX() + 0.5, ground.getY() + 1, ground.getZ() + 0.5, 4, 0.5, 0.5, 0.5, 0.0);
                    if (level.getRandom().nextDouble() < 0.01) {
                        Brewing.applyToBlock(level, ground, Direction.UP, 1, items, ritualModifiers(Vec3.atCenterOf(ground), covenSize));
                    }
                    for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(ground.above()).inflate(1.5))) {
                        Brewing.applyToEntity(level, entity, items, ritualModifiers(Vec3.atCenterOf(ground), covenSize));
                    }
                }
            }
            return pulses < 8 + impact.extent * 8 ? Status.ONGOING : Status.COMPLETE;
        }
        if (impact.liquid && !impact.onlyInstant) {
            int radius = 16 + 8 * impact.extent;
            int half = radius / 4;
            int quantity = half + level.getRandom().nextInt(half);
            BrewData payload = new BrewData(List.copyOf(items), color);
            for (int i = 0; i < quantity; i++) {
                int dx = level.getRandom().nextInt(2 * radius) - radius;
                int dz = level.getRandom().nextInt(2 * radius) - radius;
                int height = level.getRandom().nextInt(20);
                // Keep the legacy altitude at low elevations and leave room for flight at high ritual sites.
                int y = Math.min(level.getMaxY(), Math.max(100, at.getY() + 16) + height);
                BlockPos spawn = at.offset(dx, y - at.getY(), dz);
                if (dx * dx + dz * dz <= radius * radius && level.isPositionEntityTicking(spawn)
                        && level.isEmptyBlock(spawn)) {
                    level.addFreshEntity(new BrewDroplet(level, Vec3.atBottomCenterOf(spawn), payload));
                }
            }
            return pulses < 10 + impact.lifetime * 5 ? Status.ONGOING : Status.COMPLETE;
        }
        if (impact.triggered && !impact.onlyInstant) {
            // curses an item lying on the cauldron: whoever uses it next gets the brew
            for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(cauldron.above()))) {
                ItemStack stack = item.getItem();
                if (stack.isEmpty()) {
                    continue;
                }
                if (stack.getCount() > 1) {
                    ItemStack rest = stack.split(stack.getCount() - 1);
                    level.addFreshEntity(new ItemEntity(level, item.getX(), item.getY(), item.getZ(), rest));
                }
                boolean cat = level.getEntitiesOfClass(net.minecraft.world.entity.player.Player.class, new AABB(cauldron.above()).inflate(3.0)).stream()
                        .anyMatch(com.witcheryport.familiar.Familiar::hasCurseMastery);
                ItemCurse.add(stack, items, cat ? 2 : 1);
                level.sendParticles(ParticleTypes.EXPLOSION, item.getX(), item.getY() + 0.5, item.getZ(), 4, 0.25, 0.25, 0.25, 0.0);
                level.playSound(null, cauldron, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 1.0F, 1.0F);
                return Status.COMPLETE;
            }
            return Status.FAILED;
        }
        Brewing.applyToBlock(level, at, Direction.UP, 3 + impact.extent, items, ritualModifiers(Vec3.atCenterOf(at), covenSize));
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(at).inflate(3 + impact.extent))) {
            Brewing.applyToEntity(level, entity, items, ritualModifiers(entity.position(), covenSize));
        }
        return Status.COMPLETE;
    }

    private static @Nullable BlockPos groundNear(ServerLevel level, BlockPos pos) {
        for (int i = 0; i < 8; i++) {
            BlockPos up = pos.above(i);
            if (!level.getBlockState(up).isAir() && level.isEmptyBlock(up.above())) {
                return up;
            }
            BlockPos down = pos.below(i);
            if (i > 0 && !level.getBlockState(down).isAir() && level.isEmptyBlock(down.above())) {
                return down;
            }
        }
        return null;
    }

    /** The item an endless-water or fuel recipe gives back, for tests. */
    public static ItemStack resultOf(String key, List<String> items) {
        if (Brewing.actionFor(key) instanceof Action action) {
            Recipe recipe = action.recipeFor(items);
            if (recipe != null && recipe.result() != null) {
                return recipe.result().get();
            }
        }
        return ItemStack.EMPTY;
    }
}
