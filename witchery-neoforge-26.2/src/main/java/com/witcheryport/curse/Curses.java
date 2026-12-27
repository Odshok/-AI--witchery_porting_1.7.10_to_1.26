package com.witcheryport.curse;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryEffects;

import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jspecify.annotations.Nullable;

/** Curse levels on creatures (legacy NBT keys kept as ids). A missing entry means the creature is not cursed. */
public final class Curses {
    public static final String CURSED = "witcheryCursed";
    public static final String INSANITY = "witcheryInsanity";
    public static final String SINKING = "witcherySinking";
    public static final String OVERHEATING = "witcheryOverheating";
    public static final String WAKING_NIGHTMARE = "witcheryWakingNightmare";
    public static final String[] ALL = {CURSED, INSANITY, SINKING, OVERHEATING, WAKING_NIGHTMARE};

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Witchery.MODID);

    private static final Codec<Map<String, Integer>> LEVEL_CODEC = Codec.unboundedMap(Codec.STRING, Codec.INT);

    public static final Supplier<AttachmentType<Map<String, Integer>>> LEVELS = ATTACHMENTS.register("curses",
            () -> AttachmentType.<Map<String, Integer>>builder(() -> new HashMap<>())
                    .serialize(LEVEL_CODEC.fieldOf("levels"))
                    .sync(net.minecraft.network.codec.ByteBufCodecs.fromCodecWithRegistries(LEVEL_CODEC))
                    .copyOnDeath().build());

    private Curses() {
    }

    /** The curse level: what the curse rite set, or the level (amplifier + 1) of the matching potion effect, whichever is higher. */
    public static int level(LivingEntity entity, String curse) {
        int level = entity.getData(LEVELS.get()).getOrDefault(curse, 0);
        Holder<MobEffect> effect = effectFor(curse);
        if (effect != null) {
            var instance = entity.getEffect(effect);
            if (instance != null) {
                level = Math.max(level, instance.getAmplifier() + 1);
            }
        }
        return level;
    }

    private static @Nullable Holder<MobEffect> effectFor(String curse) {
        String effect = switch (curse) {
            case INSANITY -> "insane";
            case SINKING -> "sinking";
            case OVERHEATING -> "overheating";
            case WAKING_NIGHTMARE -> "wakingnightmare";
            default -> null;
        };
        return effect == null ? null : WitcheryEffects.ALL.get(effect);
    }

    public static boolean has(LivingEntity entity, String curse) {
        return level(entity, curse) > 0;
    }

    public static void set(LivingEntity entity, String curse, int level) {
        Map<String, Integer> levels = new HashMap<>(entity.getData(LEVELS.get()));
        if (level <= 0) {
            levels.remove(curse);
            var effect = effectFor(curse);
            if (effect != null) {
                entity.removeEffect(effect);
            }
        } else {
            levels.put(curse, level);
        }
        entity.setData(LEVELS.get(), levels);
    }

    /** Symptoms cleared by both a successful curse-lifting rite and the goddess. */
    public static void clearSymptoms(LivingEntity entity) {
        entity.removeEffect(MobEffects.POISON);
        entity.removeEffect(MobEffects.WEAKNESS);
        entity.removeEffect(MobEffects.BLINDNESS);
        entity.removeEffect(MobEffects.MINING_FATIGUE);
        entity.removeEffect(MobEffects.SLOWNESS);
    }

    public static boolean hasAny(LivingEntity entity) {
        for (String curse : ALL) {
            if (has(entity, curse)) {
                return true;
            }
        }
        return false;
    }
}
