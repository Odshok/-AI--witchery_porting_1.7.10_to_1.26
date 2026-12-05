package com.witcheryport.brew;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

/**
 * What an ingredient does in a brew. A brew is the list of ingredients that were thrown into the cauldron; each one is read
 * in turn: modifiers change how the next effect lands, effects use up the capacity the modifiers gave the brew.
 */
public abstract class BrewAction {
    /** Item id of the ingredient. */
    public final String key;
    /** Altar power the brew needs for this ingredient. */
    public final int power;
    public final NameElement name;
    private final List<String> nullifiers = new ArrayList<>();
    private final List<String> priorNullifiers = new ArrayList<>();
    private int yieldPenalty;
    private int forcedColor = -1;

    protected BrewAction(String key, NameElement name, int power) {
        this.key = key;
        this.name = name;
        this.power = power;
    }

    public BrewAction nullifies(String itemKey, boolean onlyPrior) {
        (onlyPrior ? priorNullifiers : nullifiers).add(itemKey);
        return this;
    }

    public BrewAction yieldPenalty(int penalty) {
        yieldPenalty = penalty;
        return this;
    }

    public int yieldPenalty() {
        return yieldPenalty;
    }

    public BrewAction color(int rgb) {
        forcedColor = rgb;
        return this;
    }

    /** The brew colour after this ingredient is added to a brew of colour {@code color} (a running hash, as in the original). */
    public int augmentColor(int color) {
        if (forcedColor == -1) {
            if (color == 0) {
                color = 17;
            }
            return 37 * color + key.hashCode();
        }
        return forcedColor;
    }

    /** Whether the ingredient takes part in the brew's colour only and is not remembered (dyes). */
    public boolean removeWhenAdded() {
        return false;
    }

    public boolean createsSplash() {
        return false;
    }

    /** Takes out of the item list what this ingredient cancels. */
    public void nullify(List<BrewAction> actions, List<String> items) {
        if (!priorNullifiers.isEmpty() && !actions.isEmpty() && priorNullifiers.contains(actions.get(actions.size() - 1).key)) {
            actions.remove(actions.size() - 1);
            items.remove(items.size() - 1);
        }
        if (!nullifiers.isEmpty()) {
            for (int i = actions.size() - 1; i >= 0; i--) {
                if (nullifiers.contains(actions.get(i).key)) {
                    actions.remove(i);
                    items.remove(i);
                }
            }
        }
    }

    /** Returns false if the ingredient cannot count (no capacity left); modifiers and the like always count. */
    public boolean augmentLevels(EffectLevels levels) {
        return true;
    }

    public void augmentModifiers(EffectModifiers modifiers) {
    }

    public void prepareImpact(ImpactModifiers modifiers) {
    }

    public void applyToEntity(ServerLevel level, LivingEntity target, EffectModifiers modifiers) {
    }

    public void applyToBlock(ServerLevel level, BlockPos pos, Direction side, int radius, EffectModifiers modifiers) {
    }

    public int drinkSpeed() {
        return 0;
    }

    /** What of the ingredient's stack the brew must remember for this action (see {@link Brewing#itemOf}); null for nothing. */
    public @org.jspecify.annotations.Nullable String dataOf(net.minecraft.world.item.ItemStack stack) {
        return null;
    }

    public boolean isEffect() {
        return false;
    }

    // ---------------------------------------------------------------- naming

    /** A piece of the brew's name. */
    public interface NameElement {
        void applyTo(NameBuilder builder);
    }

    public enum Position {
        NONE, PREFIX, POSTFIX
    }

    /** A named effect: the translation keys of the normal and inverted effect and how long it lasts. */
    public record Part(String key, String invertedKey, Position position, long baseDuration, long invertedDuration) implements NameElement {
        public Part(String key) {
            this(key, key, Position.NONE, 0, 0);
        }

        public Part(String key, String invertedKey) {
            this(key, invertedKey, Position.NONE, 0, 0);
        }

        public Part(String key, Position position) {
            this(key, key, position, 0, 0);
        }

        public Part lasting(long ticks) {
            return new Part(key, invertedKey, position, ticks, ticks);
        }

        public Part lasting(long ticks, long invertedTicks) {
            return new Part(key, invertedKey, position, ticks, invertedTicks);
        }

        @Override
        public void applyTo(NameBuilder builder) {
            switch (position) {
                case NONE -> builder.append(key, invertedKey, baseDuration, invertedDuration);
                case PREFIX -> builder.appendPrefix(key);
                case POSTFIX -> builder.appendPostfix(key);
            }
        }
    }

    /** The name part of a modifier ingredient: what it adds to the effect after it. */
    public record Mod(int strength, int duration, boolean invert, int extent, int lifetime, boolean removeCeiling) implements NameElement {
        public Mod(int strength, int duration, boolean invert, int extent, int lifetime) {
            this(strength, duration, invert, extent, lifetime, false);
        }

        @Override
        public void applyTo(NameBuilder builder) {
            builder.extent += extent;
            builder.lifetime += lifetime;
            builder.addStrength(strength);
            builder.addDuration(duration);
            if (invert) {
                builder.inverted = true;
            }
            if (removeCeiling) {
                builder.removeCeiling = true;
            }
        }
    }

    // ---------------------------------------------------------------- kinds of ingredient

    /** A modifier: changes the strength, duration and so on of the effect that follows, or the capacity of the brew. */
    public static class Modifier extends BrewAction {
        private final java.util.function.Predicate<EffectLevels> levels;
        private final Consumer<EffectModifiers> modifies;
        private final int drinkSpeed;

        public Modifier(String key, NameElement name, int power, java.util.function.Predicate<EffectLevels> levels, Consumer<EffectModifiers> modifies, int drinkSpeed) {
            super(key, name, power);
            this.levels = levels;
            this.modifies = modifies;
            this.drinkSpeed = drinkSpeed;
        }

        @Override
        public boolean augmentLevels(EffectLevels l) {
            return levels == null || levels.test(l);
        }

        @Override
        public void augmentModifiers(EffectModifiers modifiers) {
            if (modifies != null) {
                modifies.accept(modifiers);
            }
        }

        @Override
        public int drinkSpeed() {
            return drinkSpeed;
        }
    }

    /** Changes how a thrown brew lands. */
    public static class Impact extends BrewAction {
        private final Consumer<ImpactModifiers> impact;

        public Impact(String key, NameElement name, int power, Consumer<ImpactModifiers> impact) {
            super(key, name, power);
            this.impact = impact;
        }

        @Override
        public void prepareImpact(ImpactModifiers modifiers) {
            impact.accept(modifiers);
        }
    }

    /** Makes the brew a thrown one, with a kind of dispersal. */
    public static class Dispersal extends BrewAction {
        private final Consumer<ImpactModifiers> kind;

        public Dispersal(String key, String nameKey, int power, Consumer<ImpactModifiers> kind) {
            super(key, new Part(nameKey, Position.PREFIX), power);
            this.kind = kind;
        }

        @Override
        public boolean createsSplash() {
            return true;
        }

        @Override
        public void prepareImpact(ImpactModifiers modifiers) {
            kind.accept(modifiers);
        }
    }

    /** Sets the colour of the brew (a wool block thrown in). */
    public static class Dye extends BrewAction {
        public Dye(String key, int power, int rgb) {
            super(key, null, power);
            color(rgb);
        }

        @Override
        public boolean removeWhenAdded() {
            return true;
        }
    }

    /** An effect: uses {@code level} of the capacity and acts on creatures and blocks. */
    public static class Effect extends BrewAction {
        public interface OnEntity {
            void apply(ServerLevel level, LivingEntity target, EffectModifiers modifiers);
        }

        public interface OnBlock {
            void apply(ServerLevel level, BlockPos pos, Direction side, int radius, EffectModifiers modifiers);
        }

        private final int level;
        private final OnEntity entity;
        private final OnBlock block;

        public Effect(String key, NameElement name, int power, int level, OnEntity entity, OnBlock block) {
            super(key, name, power);
            this.level = level;
            this.entity = entity;
            this.block = block;
        }

        @Override
        public boolean isEffect() {
            return true;
        }

        @Override
        public boolean augmentLevels(EffectLevels levels) {
            return levels.tryConsume(level);
        }

        @Override
        public void applyToEntity(ServerLevel level, LivingEntity target, EffectModifiers modifiers) {
            if (!modifiers.disableEntityTarget && entity != null) {
                entity.apply(level, target, modifiers);
            }
            modifiers.reset();
        }

        @Override
        public void applyToBlock(ServerLevel level, BlockPos pos, Direction side, int radius, EffectModifiers modifiers) {
            if (!modifiers.disableBlockTarget && block != null) {
                block.apply(level, pos, side, radius, modifiers);
            }
            modifiers.reset();
        }
    }

    /** A potion effect on the creatures in reach (the inverted one if the brew was inverted). */
    public static class PotionEffect extends BrewAction {
        private final Holder<MobEffect> potion;
        private final Holder<MobEffect> invertedPotion;
        private final int baseDuration;
        private final int invertedDuration;
        private final int level;
        private int strengthCeiling = 10;
        private final boolean harmful;
        private final boolean curse;

        public PotionEffect(String key, NameElement name, int power, Holder<MobEffect> potion, long duration, int level) {
            this(key, name, power, potion, duration, potion, duration, level, false);
        }

        public PotionEffect(String key, NameElement name, int power, Holder<MobEffect> potion, long duration, Holder<MobEffect> inverted, long invertedDuration, int level, boolean curse) {
            super(key, name, power);
            this.potion = potion;
            this.invertedPotion = inverted;
            this.baseDuration = (int) duration;
            this.invertedDuration = (int) invertedDuration;
            this.level = level;
            this.harmful = false;
            this.curse = curse;
        }

        public PotionEffect strengthCeiling(int ceiling) {
            strengthCeiling = ceiling;
            return this;
        }

        public boolean isCurse() {
            return curse;
        }

        @Override
        public boolean isEffect() {
            return true;
        }

        @Override
        public boolean augmentLevels(EffectLevels levels) {
            return levels.tryConsume(level);
        }

        @Override
        public void applyToEntity(ServerLevel serverLevel, LivingEntity target, EffectModifiers modifiers) {
            if (!modifiers.disableEntityTarget) {
                if (modifiers.inverted) {
                    apply(target, modifiers, invertedPotion, invertedDuration, strengthCeiling);
                } else {
                    String name = potion.value() instanceof com.witcheryport.effect.WitchEffect witch ? witch.getName() : "";
                    // legacy: the frog's leg only works for a brewer with a brew-mastery familiar; the immune cannot catch disease
                    boolean refused = name.equals("doublejump") && (modifiers.caster == null || !com.witcheryport.familiar.Familiar.hasBrewMastery(modifiers.caster))
                            || name.equals("diseased") && com.witcheryport.effect.WitchEffectEvents.isImmuneToDisease(target);
                    if (refused) {
                        modifiers.reset();
                        return;
                    }
                    apply(target, modifiers, potion, baseDuration, strengthCeiling);
                }
                modifiers.reset();
            }
        }

        /** Puts the effect on the creature at the modifiers' strength (capped) and duration. */
        public static void apply(LivingEntity target, EffectModifiers modifiers, Holder<MobEffect> effect, int duration, int strengthCeiling) {
            int strength = Math.min(modifiers.getStrength(), modifiers.strengthCeilingDisabled ? 10 : strengthCeiling);
            target.addEffect(new MobEffectInstance(effect, modifiers.modifiedDuration(duration), strength, modifiers.noParticles, !modifiers.noParticles));
        }

        public static void apply(LivingEntity target, EffectModifiers modifiers, Holder<MobEffect> effect, int duration) {
            apply(target, modifiers, effect, duration, 10);
        }
    }

    /** Builds the name of the brew from the parts of its ingredients. */
    public static class NameBuilder {
        int extent;
        int lifetime;
        int strength;
        int durationModifier;
        int totalStrength;
        int totalDuration;
        boolean inverted;
        boolean removeCeiling;
        private final boolean terse;
        private final List<net.minecraft.network.chat.Component> prefixes = new ArrayList<>();
        private final List<net.minecraft.network.chat.Component> postfixes = new ArrayList<>();
        private final List<net.minecraft.network.chat.MutableComponent> parts = new ArrayList<>();
        private final List<Long> durations = new ArrayList<>();

        public NameBuilder(boolean terse) {
            this.terse = terse;
        }

        void append(String key, String invertedKey, long duration, long invertedDuration) {
            net.minecraft.network.chat.MutableComponent part = net.minecraft.network.chat.Component.translatable(inverted ? invertedKey : key);
            long base = inverted ? invertedDuration : duration;
            inverted = false;
            if (!terse && strength > 0) {
                part.append(" ").append(net.minecraft.network.chat.Component.translatable("potion.potency." + strength));
            }
            strength = 0;
            parts.add(part);
            durations.add(base * (durationModifier + 1));
            durationModifier = 0;
        }

        void appendPrefix(String key) {
            prefixes.add(net.minecraft.network.chat.Component.translatable(key));
            if (!terse && extent > 0) {
                prefixes.add(net.minecraft.network.chat.Component.translatable("potion.potency." + extent));
            }
            extent = 0;
            if (!terse && lifetime > 0) {
                prefixes.add(net.minecraft.network.chat.Component.literal("[").append(net.minecraft.network.chat.Component.translatable("witchery.brew.lifetime")).append(" ")
                        .append(net.minecraft.network.chat.Component.translatable("potion.potency." + lifetime)).append("]"));
            }
            lifetime = 0;
        }

        void appendPostfix(String key) {
            postfixes.add(net.minecraft.network.chat.Component.translatable(key));
        }

        void addStrength(int amount) {
            if (totalStrength < 7 || removeCeiling) {
                strength += amount;
                totalStrength += amount;
            }
        }

        void addDuration(int amount) {
            if (totalDuration < 7 || removeCeiling) {
                durationModifier += amount;
                totalDuration += amount;
            }
        }

        private static String time(long ticks) {
            long seconds = ticks / 20;
            long minutes = seconds / 60;
            seconds %= 60;
            return minutes + ":" + (seconds < 10 ? "0" : "") + seconds;
        }

        /** The brew's name (terse) or its lines for the tooltip (when not terse). */
        public List<net.minecraft.network.chat.Component> build(boolean splash) {
            List<net.minecraft.network.chat.Component> lines = new ArrayList<>();
            net.minecraft.network.chat.MutableComponent first = net.minecraft.network.chat.Component.empty();
            for (var prefix : prefixes) {
                first.append(prefix).append(" ");
            }
            if (terse) {
                first.append(net.minecraft.network.chat.Component.translatable("witchery.brew.potion")).append(" ");
                for (int i = 0; i < parts.size(); i++) {
                    first.append(parts.get(i));
                    first.append(i < parts.size() - 2 ? ", " : i < parts.size() - 1 ? " & " : " ");
                }
                if (parts.isEmpty()) {
                    first.append(net.minecraft.network.chat.Component.translatable("witchery.brew.potionwater"));
                }
                for (var postfix : postfixes) {
                    first.append(postfix).append(" ");
                }
                lines.add(first);
                return lines;
            }
            if (first.getSiblings().size() > 0) {
                lines.add(first);
            }
            for (int i = 0; i < parts.size(); i++) {
                long duration = splash && durations.get(i) > 0 ? durations.get(i) / 2 : durations.get(i);
                net.minecraft.network.chat.MutableComponent line = parts.get(i).copy();
                if (duration > 0) {
                    line.append(" [" + time(duration) + "]");
                }
                lines.add(line);
            }
            if (parts.isEmpty()) {
                lines.add(net.minecraft.network.chat.Component.translatable("witchery.brew.potionwater"));
            }
            return lines;
        }
    }
}
