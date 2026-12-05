package com.witcheryport.infusion;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.witcheryport.registry.WitcheryComponents.BoundEntity;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

/** A fetish's detection mode and the creatures or creature types registered with taglocks. */
public record FetishAlarm(Mode mode, List<Binding> bindings) {
    public enum Mode implements StringRepresentable {
        PLAYER_WHITELIST("player_whitelist"),
        PLAYER_BLACKLIST("player_blacklist"),
        MOB_WHITELIST("mob_whitelist"),
        MISSING_ANY("missing_any"),
        MISSING_ALL("missing_all"),
        OFF("off");

        private final String name;

        Mode(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    private static final Set<String> GROUP_TYPES = Set.of("minecraft:villager", "witchery:goblin", "minecraft:sheep",
            "minecraft:cow", "minecraft:mooshroom", "minecraft:chicken", "minecraft:pig", "minecraft:horse",
            "minecraft:bat", "minecraft:squid", "witchery:covenwitch");

    public record Binding(BoundEntity target, Optional<Identifier> group) {
        private static final Codec<Binding> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                BoundEntity.CODEC.fieldOf("target").forGetter(Binding::target),
                Identifier.CODEC.optionalFieldOf("group").forGetter(Binding::group)
        ).apply(instance, Binding::new));

        public boolean matches(LivingEntity entity) {
            return group.isPresent() ? group.get().equals(EntityType.getKey(entity.getType())) : target.id().equals(entity.getUUID());
        }

        boolean sameTarget(Binding other) {
            return group.isPresent() || other.group.isPresent() ? group.equals(other.group) : target.id().equals(other.target.id());
        }
    }

    public static final FetishAlarm EMPTY = new FetishAlarm(Mode.OFF, List.of());
    public static final Codec<FetishAlarm> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            StringRepresentable.fromEnum(Mode::values).optionalFieldOf("mode", Mode.OFF).forGetter(FetishAlarm::mode),
            Binding.CODEC.listOf().optionalFieldOf("bindings", List.of()).forGetter(FetishAlarm::bindings)
    ).apply(instance, FetishAlarm::new));

    public FetishAlarm {
        bindings = List.copyOf(bindings);
    }

    public FetishAlarm cycle() {
        Mode[] modes = Mode.values();
        return new FetishAlarm(modes[(mode.ordinal() + 1) % modes.length], bindings);
    }

    public FetishAlarm toggle(BoundEntity target, Optional<Identifier> type) {
        Binding binding = new Binding(target, type.filter(id -> GROUP_TYPES.contains(id.toString())));
        List<Binding> updated = new ArrayList<>(bindings);
        if (!updated.removeIf(binding::sameTarget)) {
            updated.add(binding);
        }
        return new FetishAlarm(mode, updated);
    }

    public FetishAlarm clearBindings() {
        return new FetishAlarm(mode, List.of());
    }

    public Component description() {
        String list = String.join(", ", bindings.stream().map(binding -> (binding.group.isPresent() ? "#" : "") + binding.target.name()).toList());
        return Component.translatable("witchery.fetish.alarm." + mode.getSerializedName(), list);
    }
}
