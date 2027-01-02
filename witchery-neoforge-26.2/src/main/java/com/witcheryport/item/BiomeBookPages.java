package com.witcheryport.item;

import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashSet;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.common.Tags;

/**
 * The pages of the book of biomes: the legacy book listed every biome of each BiomeDictionary type in a fixed order of
 * sections, so a biome of several types has several pages. The types are the NeoForge biome tags now.
 */
public final class BiomeBookPages {
    /** One section of the book: the lang key suffix of its bookmark and the tag that fills it. */
    public record Section(String name, TagKey<Biome> tag) {
    }

    /** The legacy BIOME_TYPES order: beach, forest, hills, mesa, mountain, plains, sandy, snowy, swamp, wasteland, river, ocean, spooky, magical. */
    public static final List<Section> SECTIONS = List.of(
            new Section("beach", Tags.Biomes.IS_BEACH),
            new Section("forest", Tags.Biomes.IS_FOREST),
            new Section("hills", Tags.Biomes.IS_HILL),
            new Section("mesa", Tags.Biomes.IS_BADLANDS),
            new Section("mountain", Tags.Biomes.IS_MOUNTAIN),
            new Section("plains", Tags.Biomes.IS_PLAINS),
            new Section("sandy", Tags.Biomes.IS_SANDY),
            new Section("snowy", Tags.Biomes.IS_SNOWY),
            new Section("swamp", Tags.Biomes.IS_SWAMP),
            new Section("wasteland", Tags.Biomes.IS_WASTELAND),
            new Section("river", Tags.Biomes.IS_RIVER),
            new Section("ocean", Tags.Biomes.IS_OCEAN),
            new Section("spooky", Tags.Biomes.IS_SPOOKY),
            new Section("magical", Tags.Biomes.IS_MAGICAL));

    /** The ordinary edition groups biomes differently and associates each group with a rite focus. */
    public record Topic(String name, String focus, List<TagKey<Biome>> tags) {
        @SafeVarargs
        private Topic(String name, String focus, TagKey<Biome>... tags) {
            this(name, focus, List.of(tags));
        }
    }

    public static final List<Topic> TOPICS = List.of(
            new Topic("forest", "minecraft:oak_sapling", Tags.Biomes.IS_FOREST),
            new Topic("plains", "minecraft:short_grass", Tags.Biomes.IS_PLAINS),
            new Topic("mountain", "minecraft:obsidian", Tags.Biomes.IS_MOUNTAIN),
            new Topic("hills", "minecraft:stone", Tags.Biomes.IS_HILL),
            new Topic("swamp", "minecraft:slime_ball", Tags.Biomes.IS_SWAMP),
            new Topic("water", "minecraft:water_bucket", Tags.Biomes.IS_AQUATIC, Tags.Biomes.IS_RIVER, Tags.Biomes.IS_OCEAN),
            new Topic("desert", "minecraft:cactus", Tags.Biomes.IS_DESERT),
            new Topic("frozen", "witchery:ingredient_icyneedle", Tags.Biomes.IS_SNOWY, Tags.Biomes.IS_ICY, Tags.Biomes.IS_AQUATIC_ICY),
            new Topic("jungle", "minecraft:jungle_sapling", Tags.Biomes.IS_JUNGLE),
            new Topic("wasteland", "minecraft:netherrack", Tags.Biomes.IS_WASTELAND),
            new Topic("beach", "minecraft:sand", Tags.Biomes.IS_BEACH),
            new Topic("mushroom", "minecraft:red_mushroom", Tags.Biomes.IS_MUSHROOM),
            new Topic("magical", "minecraft:skeleton_skull", Tags.Biomes.IS_MAGICAL));

    public static List<ResourceKey<Biome>> members(HolderGetter<Biome> biomes, List<TagKey<Biome>> tags) {
        var keys = new LinkedHashSet<ResourceKey<Biome>>();
        for (var tag : tags) biomes.get(tag).ifPresent(set -> {
            for (Holder<Biome> holder : set) holder.unwrapKey().ifPresent(keys::add);
        });
        return List.copyOf(keys);
    }

    /** A humid biome in the legacy sense (BiomeGenBase.isHighHumidity: rainfall above 0.85). */
    public static final float HUMID_DOWNFALL = 0.85F;
    /** Below this base temperature a biome with precipitation snows (vanilla coldEnoughToSnow at sea level). */
    public static final float SNOW_TEMPERATURE = 0.15F;

    /** All pages in order and the first page of every section (same index as {@link #SECTIONS}). */
    public record Pages(List<ResourceKey<Biome>> biomes, int[] sectionStarts) {
        /** The page a book opens on: the first page of its biome, or page 0 when the biome is not in the book. */
        public int indexOf(ResourceKey<Biome> biome) {
            return Math.max(0, biomes.indexOf(biome));
        }

        public ResourceKey<Biome> get(int page) {
            return biomes.get(page);
        }

        public boolean emptySection(int section) {
            return sectionStarts[section] == (section + 1 == sectionStarts.length ? size() : sectionStarts[section + 1]);
        }

        public int size() {
            return biomes.size();
        }
    }

    /** Display fallback is not a selection. Only a deliberate navigation can replace an absent key. */
    public static final class Cursor {
        private final Pages pages;
        private final ResourceKey<Biome> opened;
        private int page;
        private boolean chosen;

        public Cursor(Pages pages, ResourceKey<Biome> opened) {
            this.pages = pages;
            this.opened = opened;
            this.page = pages.indexOf(opened);
        }
        public int page() { return page; }
        public boolean missing() { return !chosen && !pages.biomes().contains(opened); }
        public void turn(int index) {
            if (index >= 0 && index < pages.size()) { page = index; chosen = true; }
        }
        public ResourceKey<Biome> changedTo() {
            return chosen && !pages.get(page).equals(opened) ? pages.get(page) : null;
        }
    }

    /** What a page tells about its biome. */
    public record Info(float downfall, float temperature, boolean humid, boolean snows, boolean lightning) {
        public static Info of(Biome biome) {
            Biome.ClimateSettings climate = biome.getModifiedClimateSettings();
            boolean snows = climate.hasPrecipitation() && climate.temperature() < SNOW_TEMPERATURE;
            return new Info(climate.downfall(), climate.temperature(), climate.downfall() > HUMID_DOWNFALL, snows,
                    climate.hasPrecipitation() && !snows);
        }
    }

    private BiomeBookPages() {
    }

    public static Pages build(HolderGetter<Biome> biomes) {
        List<ResourceKey<Biome>> pages = new ArrayList<>();
        int[] starts = new int[SECTIONS.size()];
        for (int i = 0; i < SECTIONS.size(); i++) {
            starts[i] = pages.size();
            biomes.get(SECTIONS.get(i).tag()).ifPresent(set -> {
                for (Holder<Biome> holder : set) {
                    holder.unwrapKey().ifPresent(pages::add);
                }
            });
        }
        return new Pages(List.copyOf(pages), starts);
    }
}
