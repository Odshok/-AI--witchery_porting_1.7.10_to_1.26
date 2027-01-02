package com.witcheryport.infusion;

import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.witcheryport.entity.SpellProjectile;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Glyph variants and base costs from the 1.7.10 EffectRegistry. */
final class BranchSpellEffects {
    static final BranchSymbols.ProjectileEffect CONFUNDUS = new ProjectileSpell(1, null,
            new SpellProjectile.Flight(0xFFE900, 1.5F, false, false, 0), BranchLivingSpells::confundus);
    static final BranchSymbols.ProjectileEffect EXPELLIARMUS = new ProjectileSpell(1, null,
            new SpellProjectile.Flight(0xFF8D02, 3.0F, false, false, 0), BranchLivingSpells::expelliarmus);
    static final BranchSymbols.ProjectileEffect FLIPENDO = new ProjectileSpell(1, null,
            new SpellProjectile.Flight(0xFFF999, 3.0F, false, false, 0), BranchLivingSpells::flipendo);
    static final BranchSymbols.ProjectileEffect IMPEDIMENTA = new ProjectileSpell(1, null,
            new SpellProjectile.Flight(0x5E79FF, 1.5F, false, false, 0), BranchLivingSpells::impedimenta);
    static final BranchSymbols.ProjectileEffect IGNIANIMA = new ProjectileSpell(2, "ignianima",
            new SpellProjectile.Flight(0xFFE760, 3.0F, true, false, 0), BranchLivingSpells::ignianima);
    static final BranchSymbols.ProjectileEffect ATTRAHO = new ProjectileSpell(1, null,
            new SpellProjectile.Flight(0x513726, 1.0F, false, false, 0), BranchLivingSpells::attraho);

    private BranchSpellEffects() {
    }

    static void register(Map<String, BranchSymbols.Glyph> effects) {
        // 1: Accio
        bind(effects, 1, new ProjectileSpell(1, null, new SpellProjectile.Flight(0x513726, 1.0F, false, false, 0),
                BranchLivingSpells::accio),
                strokes(1, "LURRD", "LURRRD"),
                strokes(2, "LUURRDD", "LUURRRDD"),
                strokes(3, "LUUURRRDDD", "LUUURRRRDDD"));
        // 2: Aguamenti
        bind(effects, 2, new ProjectileSpell(1, null, new SpellProjectile.Flight(0x11F3FF, 2.0F, false, false, 0),
                BranchBlockSpells::aguamenti),
                strokes(1, "UURRD", "UURRRD"),
                strokes(2, "UUURRDD", "UUURRRDD"),
                strokes(3, "UUUURRDDD", "UUUURRRDDD"));
        // 3: Alohomora
        bind(effects, 3, new ProjectileSpell(1, null, new SpellProjectile.Flight(0x513726, 0.5F, false, false, 0),
                BranchBlockSpells::alohomora),
                strokes(1, "RURRD", "RURRRD", "RUURRDD", "RUURRRDD"));
        // 4: AvadaKedavra
        bind(effects, 4, new ProjectileSpell(101, null, new SpellProjectile.Flight(0x00FF00, 2.0F, true, false, 0),
                BranchLivingSpells::avadaKedavra),
                strokes(1, "DDRRUULLLLDDR"));
        // 5: CaveInimicum
        bind(effects, 5, new ProjectileSpell(1, null, new SpellProjectile.Flight(0x303030, 3.0F, false, false, 0),
                BranchBlockSpells::caveInimicum),
                strokes(1, "ULUUR", "ULUUUR", "ULLUURR"),
                strokes(2, "ULLUUURR"),
                strokes(3, "ULLLUUUURRR"));
        // 6: Colloportus
        bind(effects, 6, new ProjectileSpell(1, null, new SpellProjectile.Flight(0x513726, 1.0F, false, false, 0),
                BranchBlockSpells::colloportus),
                strokes(1, "LLDDR", "LLDDDR", "LLLDDRR", "LLLDDRDR"));
        // 8: Confundus
        bind(effects, 8, CONFUNDUS,
                strokes(1, "LLUUR", "LLLUURR"),
                strokes(2, "LLLUUURR"),
                strokes(3, "LLLLUUUURRR"));
        // 9: Crucio
        bind(effects, 9, new ProjectileSpell(5, null, new SpellProjectile.Flight(0x6600FF, 2.0F, true, false, 0),
                BranchLivingSpells::crucio),
                strokes(1, "DLDDR", "DLLDDRR"),
                strokes(2, "DLDDDR", "DLLDDDRR"),
                strokes(3, "DLLLDDDDRRR"));
        // 10: Defodio
        bind(effects, 10, new ProjectileSpell(3, null, new SpellProjectile.Flight(0x3D291C, 2.5F, false, false, 0),
                BranchBlockSpells::defodio),
                strokes(1, "UULD", "UUULDD", "UULLDR"),
                strokes(2, "UUULLDDR", "UUUULLDDDR", "UUULLLDDRR"),
                strokes(3, "UUUULLLDDDRR"));
        // 12: Ennervate
        bind(effects, 12, new ProjectileSpell(1, null, new SpellProjectile.Flight(0xFF077B, 1.5F, false, true, 0),
                BranchLivingSpells::ennervate),
                strokes(1, "ULURLUR"),
                strokes(2, "ULLURRLLURR"),
                strokes(3, "ULLLURRRLLLURRR"));
        // 13: Episkey
        bind(effects, 13, new DirectSpell(1, null,
                BranchLivingSpells::episkey),
                strokes(1, "RULDDR"),
                strokes(2, "RUULDDDDR", "RRULLDDRR"),
                strokes(3, "RRUULLDDDDRR"));
        // 15: Expelliarmus
        bind(effects, 15, EXPELLIARMUS,
                strokes(1, "UUD", "UUUDD"),
                strokes(2, "UUUUDDD"),
                strokes(3, "UUUUUDDDD"));
        // 16: Flagrate
        bind(effects, 16, new DirectSpell(1, null,
                BranchBlockSpells::flagrate),
                strokes(1, "RURLUR"));
        // 17: Flipendo
        bind(effects, 17, FLIPENDO,
                strokes(1, "RRL", "RRRLL"),
                strokes(2, "RRRRLLL"),
                strokes(3, "RRRRRLLLL"));
        // 19: Impedimenta
        bind(effects, 19, IMPEDIMENTA,
                strokes(1, "LLR", "LLLRR"),
                strokes(2, "LLLLRRR"),
                strokes(3, "LLLLLRRRR"));
        // 20: Imperio
        bind(effects, 20, new ProjectileSpell(10, null, new SpellProjectile.Flight(0xA30FFF, 1.5F, true, false, 0),
                BranchLivingSpells::imperio),
                strokes(1, "RDDDD"));
        // 21: Incendio
        bind(effects, 21, new ProjectileSpell(1, null, new SpellProjectile.Flight(0xFF3037, 2.0F, false, false, 0),
                BranchBlockSpells::incendio),
                strokes(1, "LUUDD"),
                strokes(2, "LUUUDDD"),
                strokes(3, "LUUUUDDDD"));
        // 22: Lumos
        bind(effects, 22, new ProjectileSpell(1, null, new SpellProjectile.Flight(0xFFFF3A, 0.5F, false, false, 0),
                BranchBlockSpells::lumos),
                strokes(1, "DDDR"));
        // 23: MeteolojinxRecanto
        bind(effects, 23, new DirectSpell(100, null,
                BranchLivingSpells::meteolojinx),
                strokes(1, "UUURRDURRDD"));
        // 26: Nox
        bind(effects, 26, new DirectSpell(50, null,
                BranchBlockSpells::nox),
                strokes(1, "UURDRU"));
        // 31: Protego
        bind(effects, 31, new DirectSpell(1, null,
                BranchBlockSpells::protego),
                strokes(1, "DDU", "DDDUU", "DDDDUUU"));
        // 36: Stupefy
        bind(effects, 36, new ProjectileSpell(5, null, new SpellProjectile.Flight(0x0004FF, 1.5F, false, true, 0),
                BranchLivingSpells::stupefy),
                strokes(1, "RRULUR", "RRRULLURR"),
                strokes(2, "RRUULUUR", "RRRUULLUURR"));
        // 39: Ignianima
        bind(effects, 39, IGNIANIMA,
                strokes(1, "LLUDD", "LLUUDDDD", "LLLUDD", "LLLUUDDDD", "LLLLUDD", "LLLLUUDDDD"));
        // 40: CarnosaDiem
        bind(effects, 40, new DirectSpell(1, "carnosadiem",
                BranchLivingSpells::carnosaDiem),
                strokes(1, "RRUDD", "RRUUDDDD", "RRRUDD", "RRRUUDDDD", "RRRRUDD", "RRRRUUDDDD"));
        // 41: Morsmordre
        bind(effects, 41, new ProjectileSpell(20, "morsmordre", new SpellProjectile.Flight(0x000000, 3.0F, true, false, 8),
                BranchLivingSpells::morsmordre),
                strokes(1, "UULRR", "UULLRRRR", "UUULRR", "UUULLRRRR", "UUUULRR", "UUUULLRRRR"));
        // 42: Tormentum
        bind(effects, 42, new ProjectileSpell(25, "tormentum", new SpellProjectile.Flight(0x222222, 4.0F, true, true, 0),
                BranchLivingSpells::tormentum),
                strokes(1, "DDLRR", "DDLLRRRR", "DDDLRR", "DDDLLRRRR", "DDDDLRR", "DDDDLLRRRR"));
        // 47: Attraho
        bind(effects, 47, ATTRAHO,
                strokes(1, "UUURRDL"));
    }

    private record StrokeSet(int strength, List<String> patterns) {
    }

    private static StrokeSet strokes(int strength, String... patterns) {
        return new StrokeSet(strength, List.of(patterns));
    }

    private static void bind(Map<String, BranchSymbols.Glyph> effects, int id, BranchSymbols.Effect effect, StrokeSet... variants) {
        for (StrokeSet set : variants) {
            var glyph = new BranchSymbols.Glyph(effect, set.strength(), id);
            for (String pattern : set.patterns()) {
                if (effects.putIfAbsent(pattern, glyph) != null) {
                    throw new IllegalStateException("Duplicate branch symbol " + pattern);
                }
            }
        }
    }

    @FunctionalInterface
    private interface Action {
        boolean run(ServerPlayer caster, HitResult hit, Vec3 velocity, int strength);
    }

    private record DirectSpell(int baseCost, @Nullable String knowledge, Action action) implements BranchSymbols.Effect {
        @Override
        public int cost(ServerPlayer player) {
            return baseCost;
        }

        @Override
        public boolean cast(ServerPlayer player, int paidCharges) {
            return cast(player, paidCharges, 1);
        }

        @Override
        public boolean cast(ServerPlayer player, int paidCharges, int strength) {
            HitResult block = player.pick(4, 1, false);
            HitResult target = ProjectileUtil.getHitResultOnViewVector(player, entity -> entity.isPickable(), 4);
            if (target.getType() != HitResult.Type.ENTITY || target.distanceTo(player) >= block.distanceTo(player)) {
                target = block;
            }
            return action.run(player, target, Vec3.ZERO, strength);
        }
    }

    private record ProjectileSpell(int baseCost, @Nullable String knowledge, SpellProjectile.Flight flight,
            SpellProjectile.Impact action) implements BranchSymbols.ProjectileEffect {
        private ProjectileSpell(int baseCost, @Nullable String knowledge, SpellProjectile.Flight flight, Action playerAction) {
            this(baseCost, knowledge, flight, (level, caster, hit, velocity, strength) -> {
                if (caster instanceof ServerPlayer player) {
                    playerAction.run(player, hit, velocity, strength);
                }
            });
        }

        @Override
        public int cost(ServerPlayer player) {
            return baseCost;
        }

        @Override
        public boolean infernalOnly() {
            return flight.curse() && knowledge == null;
        }

        @Override
        public void apply(ServerLevel level, LivingEntity caster, HitResult hit, Vec3 velocity, int strength) {
            action.apply(level, caster, hit, velocity, strength);
        }
    }
}

