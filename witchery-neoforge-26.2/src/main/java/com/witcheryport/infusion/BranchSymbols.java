package com.witcheryport.infusion;

import java.util.HashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.witcheryport.entity.SpellProjectile;
import com.witcheryport.registry.WitcheryEffects;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/** Server-side dispatch for the stroke sets from the original EffectRegistry. */
public final class BranchSymbols {
    public static final int MAX_STROKES = 15;

    private static final Map<String, Glyph> EFFECTS = register();

    public record Glyph(Effect effect, int strength, int id) {
        public boolean visibleInBook() { return id != 4 && id != 16; }
    }

    public record Gesture(String strokes, Glyph glyph) {}

    /** Read-only catalogue of actual accepted inputs, independent of hash iteration order. */
    public static java.util.List<Gesture> gestures() {
        return EFFECTS.entrySet().stream().map(e -> new Gesture(e.getKey(), e.getValue()))
                .sorted(java.util.Comparator.comparingInt((Gesture g) -> g.glyph().id())
                        .thenComparingInt(g -> g.glyph().strength()).thenComparingInt(g -> g.strokes().length()).thenComparing(Gesture::strokes)).toList();
    }

    public enum Access { READY, INFUSION, INFERNAL, KNOWLEDGE, COOLDOWN, CHARGES }
    public record Quote(int strength, int cost, int nominalCost, boolean learned, long cooldownSeconds, Access access, boolean hasRequiredBrew) {}

    /** Snapshot of requirements, not a cast; an actual target may still reject an otherwise ready attempt. */
    public static Quote quote(ServerPlayer player, Glyph glyph) {
        var effect = glyph.effect();
        int strength = effectiveStrength(player, glyph);
        int nominal = effect.cost(player, glyph.strength());
        int cost = player.isCreative() ? 0 : effect.cost(player, strength);
        String knowledge = effect.knowledge();
        boolean learned = knowledge == null || SpellKnowledge.knows(player, knowledge);
        long cooldown = knowledge == null || !learned ? 0 : Math.max(0, (SpellKnowledge.remaining(player, knowledge) + 19) / 20);
        Access access = player.isCreative() ? Access.READY
                : Infusions.id(player) == Infusions.NONE ? Access.INFUSION
                : effect.infernalOnly() && Infusions.id(player) != Infusions.INFERNAL ? Access.INFERNAL
                : !learned ? Access.KNOWLEDGE : cooldown > 0 ? Access.COOLDOWN
                : Infusions.charges(player) < cost ? Access.CHARGES : Access.READY;
        return new Quote(strength, cost, nominal, learned, cooldown, access, !(effect instanceof LeonardUrnSpell urn) || urn.hasBrew(player));
    }

    private static int effectiveStrength(ServerPlayer player, Glyph glyph) {
        var worship = player.getEffect(WitcheryEffects.ALL.get("worship"));
        return worship != null && glyph.strength() <= worship.getAmplifier() + 2 ? glyph.strength() : 1;
    }

    private static Map<String, Glyph> register() {
        Map<String, Glyph> effects = new HashMap<>();
        BranchSpellEffects.register(effects);
        effects.put("RULLD", new Glyph(new LeonardUrnSpell(0), 1, 43));
        effects.put("LDRRU", new Glyph(new LeonardUrnSpell(1), 1, 44));
        effects.put("DRUUL", new Glyph(new LeonardUrnSpell(2), 1, 45));
        effects.put("ULDDR", new Glyph(new LeonardUrnSpell(3), 1, 46));
        return Map.copyOf(effects);
    }

    public interface Effect {
        int cost(ServerPlayer player);

        boolean cast(ServerPlayer player, int paidCharges);

        default int cost(ServerPlayer player, int strength) {
            return cost(player) << (strength - 1);
        }

        default boolean cast(ServerPlayer player, int paidCharges, int strength) {
            return cast(player, paidCharges);
        }

        default boolean infernalOnly() {
            return false;
        }

        default @Nullable String knowledge() {
            return null;
        }
    }

    public interface ProjectileEffect extends Effect, SpellProjectile.Impact {
        SpellProjectile.Flight flight();

        @Override
        default boolean cast(ServerPlayer player, int paidCharges) {
            return cast(player, paidCharges, 1);
        }

        @Override
        default boolean cast(ServerPlayer player, int paidCharges, int strength) {
            if (SpellProjectile.launch(player.level(), player, flight(), strength, this) != null) {
                return true;
            }
            if (paidCharges > 0) {
                Infusions.recharge(player, paidCharges);
            }
            return false;
        }
    }

    private BranchSymbols() {
    }

    public static @Nullable Glyph find(String strokes) {
        return EFFECTS.get(strokes);
    }

    public static boolean cast(ServerPlayer player, @Nullable Glyph glyph) {
        if (glyph == null) {
            return refuse(player, "witchery.infuse.branch.unknownsymbol");
        }

        Effect effect = glyph.effect();
        int strength = effectiveStrength(player, glyph);
        int cost = 0;
        if (!player.isCreative()) {
            int infusion = Infusions.id(player);
            if (infusion == Infusions.NONE) {
                return refuse(player, "witchery.infuse.branch.infusionrequired");
            }
            if (effect.infernalOnly() && infusion != Infusions.INFERNAL) {
                return refuse(player, "witchery.infuse.branch.infernalrequired");
            }
            String knowledge = effect.knowledge();
            if (knowledge != null) {
                if (!SpellKnowledge.knows(player, knowledge)) {
                    return refuse(player, "witchery.infuse.branch.unknowneffect");
                }
                long remaining = SpellKnowledge.remaining(player, knowledge);
                if (remaining > 0) {
                    return refuse(player, "witchery.infuse.branch.effectoncooldown", (remaining + 19) / 20);
                }
            }
            cost = effect.cost(player, strength);
            if (!Infusions.acquire(player, infusion, cost, false)) {
                return refuse(player, "witchery.infuse.branch.nocharges");
            }
        }
        if (!effect.cast(player, cost, strength)) {
            fizz(player);
            return false;
        }
        return true;
    }

    private static boolean refuse(ServerPlayer player, String message, Object... arguments) {
        Infusions.message(player, Component.translatable(message, arguments).withStyle(ChatFormatting.RED));
        fizz(player);
        return false;
    }

    private static void fizz(ServerPlayer player) {
        player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_SNARE.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
    }
}
