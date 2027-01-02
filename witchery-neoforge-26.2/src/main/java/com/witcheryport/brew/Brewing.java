package com.witcheryport.brew;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The brewing of the Witch's Cauldron: the table of ingredients and what a list of them makes. Ritual brews, the lingering
 * gas, liquid and triggered clouds are not ported: those dispersals act as a splash.
 */
public final class Brewing {
    private static final Map<String, BrewAction> ACTIONS = new LinkedHashMap<>();
    private static boolean ready;

    /** Creatures with this tag drop nothing when they die (the dead raised by a brew). */
    public static final String NO_DROPS_TAG = BrewRegistry.NO_DROPS_TAG;

    private Brewing() {
    }

    static void register(BrewAction action) {
        ACTIONS.put(action.key, action);
    }

    private static synchronized Map<String, BrewAction> table() {
        if (!ready) {
            ready = true;
            BrewRegistry.fill();
            BrewRitual.fill();
        }
        return ACTIONS;
    }

    public static String keyOf(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    public static void raiseFromKettle(ServerLevel level, BlockPos hit, @Nullable Player raiser) {
        BrewRegistry.raiseFromKettle(level, hit, raiser);
    }

    /**
     * How an ingredient is remembered in a brew: its action key, plus {@code #data} when the stack carries something the
     * action needs later (the biome of a biome note; the legacy brew kept whole item stacks).
     */
    public static String itemOf(BrewAction action, ItemStack stack) {
        String data = stack.isEmpty() ? null : action.dataOf(stack);
        return data == null ? action.key : action.key + DATA_SEPARATOR + data;
    }

    private static final char DATA_SEPARATOR = '#';

    /** The action key of a remembered ingredient (without its data). */
    public static String baseKey(String item) {
        int at = item.indexOf(DATA_SEPARATOR);
        return at < 0 ? item : item.substring(0, at);
    }

    /** The data of a remembered ingredient, or null. */
    public static @Nullable String dataOf(String item) {
        int at = item.indexOf(DATA_SEPARATOR);
        return at < 0 ? null : item.substring(at + 1);
    }

    public static @Nullable BrewAction actionFor(ItemStack stack) {
        return table().get(keyOf(stack));
    }

    public static @Nullable BrewAction actionFor(String key) {
        return table().get(baseKey(key));
    }

    /** Effective actions in registration order, including the late effects and ritual actions. */
    public static List<BrewAction> allActions() {
        return List.copyOf(table().values());
    }

    public static List<BrewAction> actions(List<String> items) {
        List<BrewAction> list = new ArrayList<>();
        for (String key : items) {
            BrewAction action = table().get(baseKey(key));
            if (action != null) {
                list.add(action);
            }
        }
        return list;
    }

    // ---------------------------------------------------------------- making a brew in the cauldron

    /** Whether the ingredient can join the brew: it must not repeat itself without an effect between, and an effect needs capacity left. */
    public static boolean canAdd(List<String> items, BrewAction action) {
        EffectLevels levels = new EffectLevels();
        boolean found = false;
        for (BrewAction existing : actions(items)) {
            existing.augmentLevels(levels);
            if (existing == action) {
                found = true;
            } else if (existing.isEffect()) {
                found = false;
            }
        }
        return !found && action.augmentLevels(levels);
    }

    /** The brew after the ingredient is added (cancelled ingredients taken out, the colour mixed in). */
    public static BrewData add(BrewData brew, BrewAction action) {
        return add(brew, action, action.key);
    }

    /** {@link #add(BrewData, BrewAction)} for an ingredient remembered as {@code item} (see {@link #itemOf}). */
    public static BrewData add(BrewData brew, BrewAction action, String item) {
        List<BrewAction> actions = new ArrayList<>();
        List<String> items = new ArrayList<>();
        for (String existing : brew.items()) {
            BrewAction known = table().get(baseKey(existing));
            if (known != null) {
                actions.add(known);
                items.add(existing);
            }
        }
        action.nullify(actions, items);
        if (!action.removeWhenAdded()) {
            items.add(item);
        }
        return new BrewData(items, action.augmentColor(brew.color()));
    }

    public static int power(List<String> items) {
        int total = 0;
        for (BrewAction action : actions(items)) {
            total += action.power;
        }
        return total;
    }

    public static boolean isSplash(List<String> items) {
        for (BrewAction action : actions(items)) {
            if (action.createsSplash()) {
                return true;
            }
        }
        return false;
    }

    public static int drinkSpeed(List<String> items) {
        int speed = 32;
        for (BrewAction action : actions(items)) {
            speed += action.drinkSpeed();
        }
        return Math.max(speed, 2);
    }

    public static EffectLevels levels(List<String> items) {
        EffectLevels levels = new EffectLevels();
        for (BrewAction action : actions(items)) {
            action.augmentLevels(levels);
        }
        return levels;
    }

    public static int yieldPenalty(List<String> items) {
        int penalty = 0;
        for (BrewAction action : actions(items)) {
            penalty += action.yieldPenalty();
        }
        return penalty;
    }

    /** The name of the brew bottle ("Splash Brew of Speed & Strength"). */
    public static Component name(List<String> items) {
        BrewAction.NameBuilder builder = new BrewAction.NameBuilder(true);
        for (BrewAction action : actions(items)) {
            if (action.name != null) {
                action.name.applyTo(builder);
            }
        }
        return builder.build(isSplash(items)).get(0);
    }

    /** The tooltip lines: each effect with its strength and how long it lasts, and a note on how fast it is drunk. */
    public static List<Component> info(List<String> items) {
        BrewAction.NameBuilder builder = new BrewAction.NameBuilder(false);
        for (BrewAction action : actions(items)) {
            if (action.name != null) {
                action.name.applyTo(builder);
            }
        }
        List<Component> lines = new ArrayList<>(builder.build(isSplash(items)));
        int speed = drinkSpeed(items);
        if (speed != 32) {
            String key = speed > 48 ? "veryslow" : speed > 32 ? "slow" : speed < 16 ? "veryfast" : "fast";
            lines.add(Component.translatable("witchery.brew.drinkspeed", Component.translatable("witchery.brew.drinkspeed." + key)));
        }
        return lines;
    }

    /** The item stack of a bottle of the brew. */
    public static ItemStack bottle(BrewData brew, ItemStack template) {
        template.set(com.witcheryport.registry.WitcheryComponents.BREW.get(), brew);
        MutableComponent name = Component.empty().append(name(brew.items())).withStyle(style -> style.withItalic(false));
        template.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, name);
        template.set(net.minecraft.core.component.DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(info(brew.items())));
        int rgb = brew.color() == 0 ? 0x3A6E4F : brew.color() & 0xFFFFFF;
        template.set(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA, new net.minecraft.world.item.component.CustomModelData(List.of(),
                List.of(isSplash(brew.items())), List.of(), List.of(rgb)));
        return template;
    }

    // ---------------------------------------------------------------- using a brew

    public static void applyToEntity(ServerLevel level, LivingEntity target, List<String> items, EffectModifiers modifiers) {
        for (String item : items) {
            BrewAction action = table().get(baseKey(item));
            if (action != null && action.augmentLevels(modifiers.levels)) {
                modifiers.data = dataOf(item);
                action.augmentModifiers(modifiers);
                action.applyToEntity(level, target, modifiers);
            }
        }
    }

    public static void applyToBlock(ServerLevel level, BlockPos pos, Direction side, int radius, List<String> items, EffectModifiers modifiers) {
        for (String item : items) {
            BrewAction action = table().get(baseKey(item));
            if (action != null && action.augmentLevels(modifiers.levels)) {
                modifiers.data = dataOf(item);
                action.augmentModifiers(modifiers);
                action.applyToBlock(level, pos, side, radius, modifiers);
            }
        }
    }

    /** Drinking: the brew acts on the drinker at full strength. */
    public static void drink(ServerLevel level, Player player, List<String> items) {
        applyToEntity(level, player, items, new EffectModifiers(1.0, 1.0, false, null, player));
    }

    /**
     * A thrown brew lands at {@code at}: everything within 3 blocks (plus the extent) is affected, the less the farther it is
     * from the centre; a block that was struck is affected too.
     */
    public static void impact(ServerLevel level, List<String> items, Vec3 at, @Nullable LivingEntity struck, @Nullable BlockPos block, @Nullable Direction side, @Nullable Player thrower) {
        impact(level, new BrewData(items, 0), at, struck, block, side, thrower);
    }

    /**
     * A thrown brew lands. A gas or liquid brew leaves a cloud in the block next to where it struck (legacy DispersalGas /
     * DispersalLiquid); a triggered brew curses the button, lever, plate or door it struck (legacy DispersalTriggered);
     * anything else splashes.
     */
    public static void impact(ServerLevel level, BrewData brew, Vec3 at, @Nullable LivingEntity struck, @Nullable BlockPos block, @Nullable Direction side, @Nullable Player thrower) {
        List<String> items = brew.items();
        ImpactModifiers impact = new ImpactModifiers(thrower);
        for (BrewAction action : actions(items)) {
            action.prepareImpact(impact);
        }
        if (!impact.onlyInstant && (impact.gas || impact.liquid)) {
            BlockPos spot = block != null && side != null ? block.relative(side) : BlockPos.containing(at);
            com.witcheryport.block.BrewCloudBlock.release(level, spot, impact.gas, items, brew.color(), impact.lifetime, impact.extent, thrower);
            return;
        }
        if (!impact.onlyInstant && impact.triggered && com.witcheryport.block.CursedBlocks.curse(level, brew, block, side, BlockPos.containing(at), impact, thrower)) {
            return;
        }
        double radius = 3 + impact.extent;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius))) {
            double distanceSq = target.distanceToSqr(at);
            if (distanceSq <= radius * radius) {
                boolean direct = target == struck;
                double scale = direct ? 1.0 : 1.0 - Math.sqrt(distanceSq) / radius;
                applyToEntity(level, target, items, new EffectModifiers(scale, 0.5 * scale, !direct, at, thrower));
            }
        }
        if (block != null) {
            applyToBlock(level, block, side == null ? Direction.UP : side, (int) Math.ceil(radius), items, new EffectModifiers(1.0, 1.0, false, at, thrower));
        }
    }
}
