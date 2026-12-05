package com.witcheryport.registry;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import com.witcheryport.Witchery;
import com.witcheryport.effect.WitchEffect;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class WitcheryEffects {
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, Witchery.MODID);
    public static final DeferredHolder<MobEffect, WitchEffect> SOARING = EFFECTS.register("soaring",
            () -> new WitchEffect(MobEffectCategory.BENEFICIAL, 0x8FCCF1).named("soaring"));

    public static final Map<String, DeferredHolder<MobEffect, WitchEffect>> ALL = new LinkedHashMap<>();

    private static final Set<String> HARMFUL = Set.of("paralysed", "wrappedinvine", "spiked", "allergysun", "chilled", "allergydark", "insane",
            "sinking", "overheating", "wakingnightmare", "queasy", "illfitting", "volatility", "enslaved", "mortalcoil", "diseased", "wolfsbane");

    static {
        ALL.put("soaring", SOARING);
        for (String legacy : LegacyContent.EFFECTS) {
            String name = legacy.replace("potion.", "").toLowerCase(java.util.Locale.ROOT);
            MobEffectCategory category = HARMFUL.contains(name) ? MobEffectCategory.HARMFUL : MobEffectCategory.BENEFICIAL;
            int color = 0x404040 + (name.hashCode() & 0xBFBFBF);
            ALL.put(name, EFFECTS.register(name, () -> configure(name, new WitchEffect(category, color))));
        }
    }

    private static net.minecraft.resources.Identifier id(String name) {
        return net.minecraft.resources.Identifier.fromNamespaceAndPath(Witchery.MODID, "effect." + name);
    }

    /** The attribute changes of the effects that have them (the rest of what an effect does is in WitchEffectEvents). */
    private static WitchEffect configure(String name, WitchEffect effect) {
        effect.named(name);
        var multiplied = net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL;
        var plain = net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE;
        switch (name) {
            case "paralysed" -> {
                effect.addAttributeModifier(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED, id(name), -1.0, multiplied);
                effect.addAttributeModifier(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH, id(name), -1.0, multiplied);
            }
            case "chilled" -> effect.addAttributeModifier(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED, id(name), -0.1, multiplied);
            case "swimming" -> effect.addAttributeModifier(net.minecraft.world.entity.ai.attributes.Attributes.WATER_MOVEMENT_EFFICIENCY, id(name), 0.3, plain);
            case "diseased" -> effect.addAttributeModifier(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE, id(name), plain, amplifier -> amplifier >= 1 ? -2.0 : -1.0);
            case "resizing" -> effect.addAttributeModifier(net.minecraft.world.entity.ai.attributes.Attributes.SCALE, id(name), multiplied, amplifier -> switch (amplifier) {
                case 0 -> -0.75;
                case 1 -> -0.6;
                case 2 -> 1.0;
                default -> 2.0;
            });
            default -> {
            }
        }
        return effect;
    }

    private WitcheryEffects() {
    }
}
