package com.witcheryport.registry;

import java.util.List;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.witcheryport.Witchery;
import com.witcheryport.infusion.FetishAlarm;

import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Item data that replaced the legacy NBT: where a waystone (or similar item) is bound to, and which creature a taglock kit holds. */
public final class WitcheryComponents {
    public static final DeferredRegister<DataComponentType<?>> COMPONENTS = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, Witchery.MODID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Identifier>> GUIDE_BOOKMARK =
            COMPONENTS.register("guide_bookmark", () -> DataComponentType.<Identifier>builder()
                    .persistent(Identifier.CODEC).networkSynchronized(Identifier.STREAM_CODEC).build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.witcheryport.block.entity.MirrorBlockEntity.Link>> MIRROR_LINK =
            COMPONENTS.register("mirror_link", () -> DataComponentType.<com.witcheryport.block.entity.MirrorBlockEntity.Link>builder()
                    .persistent(com.witcheryport.block.entity.MirrorBlockEntity.Link.CODEC).build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> BARK_CHARGES = COMPONENTS.register("bark_charges",
            () -> DataComponentType.<Integer>builder().persistent(Codec.intRange(0, 8)).networkSynchronized(ByteBufCodecs.VAR_INT).build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> URN_CAPACITY = COMPONENTS.register("urn_capacity",
            () -> DataComponentType.<Integer>builder().persistent(Codec.intRange(1, 4)).networkSynchronized(ByteBufCodecs.VAR_INT).build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> SPECTRAL_CHARGES = COMPONENTS.register("spectral_charges",
            () -> DataComponentType.<Integer>builder().persistent(Codec.intRange(1, com.witcheryport.item.SpectralStoneItem.MAX_SPIRITS))
                    .networkSynchronized(ByteBufCodecs.VAR_INT).build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<MobEffectInstance>>> BITING_POTIONS = COMPONENTS.register("biting_potions",
            () -> DataComponentType.<List<MobEffectInstance>>builder().persistent(MobEffectInstance.CODEC.listOf(0, 2))
                    .networkSynchronized(MobEffectInstance.STREAM_CODEC.apply(ByteBufCodecs.list(2))).build());

    /** The creature whose hair or blood a taglock kit holds. */
    public record BoundEntity(UUID id, String name) {
        public static final Codec<BoundEntity> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.CODEC.fieldOf("id").forGetter(BoundEntity::id),
                Codec.STRING.fieldOf("name").forGetter(BoundEntity::name)).apply(i, BoundEntity::new));
        public static final StreamCodec<io.netty.buffer.ByteBuf, BoundEntity> STREAM_CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, BoundEntity::id, ByteBufCodecs.STRING_UTF8, BoundEntity::name, BoundEntity::new);
    }

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<GlobalPos>> BOUND_LOCATION = COMPONENTS.register("bound_location",
            () -> DataComponentType.<GlobalPos>builder().persistent(GlobalPos.CODEC).networkSynchronized(GlobalPos.STREAM_CODEC.cast()).build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.witcheryport.item.DuplicationStaffItem.Schematic>> DUPLICATION_SCHEMATIC =
            COMPONENTS.register("duplication_schematic", () -> DataComponentType.<com.witcheryport.item.DuplicationStaffItem.Schematic>builder()
                    .persistent(com.witcheryport.item.DuplicationStaffItem.Schematic.CODEC).build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> DUPLICATION_ROTATION = COMPONENTS.register("duplication_rotation",
            () -> DataComponentType.<Integer>builder().persistent(Codec.intRange(0, 3)).networkSynchronized(ByteBufCodecs.VAR_INT).build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BoundEntity>> BOUND_ENTITY = COMPONENTS.register("bound_entity",
            () -> DataComponentType.<BoundEntity>builder().persistent(BoundEntity.CODEC).networkSynchronized(BoundEntity.STREAM_CODEC.cast()).build());

    public static final Codec<List<BoundEntity>> LEECH_VISITORS_CODEC = BoundEntity.CODEC.listOf(0, 3);
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<BoundEntity>>> LEECH_VISITORS =
            COMPONENTS.register("leech_visitors", () -> DataComponentType.<List<BoundEntity>>builder()
                    .persistent(LEECH_VISITORS_CODEC).build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Identifier>> TAGLOCK_CREATURE_TYPE = COMPONENTS.register("taglock_creature_type",
            () -> DataComponentType.<Identifier>builder().persistent(Identifier.CODEC).networkSynchronized(Identifier.STREAM_CODEC).build());

    /** The second taglock of a vampiric poppet: the creature that takes the damage of the first one (legacy taglock index 2). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BoundEntity>> BOUND_TARGET = COMPONENTS.register("bound_target",
            () -> DataComponentType.<BoundEntity>builder().persistent(BoundEntity.CODEC).networkSynchronized(BoundEntity.STREAM_CODEC.cast()).build());

    /** A brew cursed onto an item by a triggered ritual brew (brew/ItemCurse). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.witcheryport.brew.ItemCurse.Data>> ITEM_CURSE = COMPONENTS.register("item_curse",
            () -> DataComponentType.<com.witcheryport.brew.ItemCurse.Data>builder().persistent(com.witcheryport.brew.ItemCurse.Data.CODEC).build());

    /** What a circle talisman remembers: the glyph kind of each of the three rings (see CircleConfig). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> CIRCLE_CONFIG = COMPONENTS.register("circle_config",
            () -> DataComponentType.<Integer>builder().persistent(com.mojang.serialization.Codec.INT).networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());

    /** The spirit effect bound into a fetish by the bind rites (see LateRites). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> SPIRIT_EFFECT = COMPONENTS.register("spirit_effect",
            () -> DataComponentType.<Integer>builder().persistent(com.mojang.serialization.Codec.INT).networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<FetishAlarm>> FETISH_ALARM = COMPONENTS.register("fetish_alarm",
            () -> DataComponentType.<FetishAlarm>builder().persistent(FetishAlarm.CODEC)
                    .networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(FetishAlarm.CODEC)).build());

    /** Whose blood a glass goblet holds (absent: the goblet is empty). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> BLOOD_OWNER = COMPONENTS.register("blood_owner",
            () -> DataComponentType.<String>builder().persistent(com.mojang.serialization.Codec.STRING).networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8).build());

    /** How many pages the vampire book has had added (it lets the quests lead to level pages + 1). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> BOOK_PAGES = COMPONENTS.register("book_pages",
            () -> DataComponentType.<Integer>builder().persistent(com.mojang.serialization.Codec.INT).networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());

    /** The ingredients and colour of a brew (a brew bottle, or the contents of a cauldron). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.witcheryport.brew.BrewData>> BREW = COMPONENTS.register("brew",
            () -> DataComponentType.<com.witcheryport.brew.BrewData>builder().persistent(com.witcheryport.brew.BrewData.CODEC).networkSynchronized(com.witcheryport.brew.BrewData.STREAM_CODEC).build());

    /** The open page of a book of biomes, the biome of a biome note. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome>>> BIOME = COMPONENTS.register("biome",
            () -> DataComponentType.<net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome>>builder()
                    .persistent(net.minecraft.resources.ResourceKey.codec(Registries.BIOME))
                    .networkSynchronized(net.minecraft.resources.ResourceKey.streamCodec(Registries.BIOME)).build());

    private WitcheryComponents() {
    }
}
