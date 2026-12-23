package com.witcheryport.worldgen;

import com.witcheryport.Config;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;

public enum VillageBuilding {
    WITCH_HUT("witch_hut", 0, 4, 5),
    APOTHECARY("apothecary", 0, 9, 6),
    BOOKSHOP("bookshop", 1, 8, 6),
    KEEP("keep", 1, 14, 14),
    TOWER("tower", 1, 6, 6);

    private static final Set<String> HOUSE_POOLS = Set.of("village/plains/houses", "village/desert/houses",
            "village/savanna/houses", "village/snowy/houses", "village/taiga/houses");
    public final Identifier template;
    public final int floorX;
    public final int width;
    public final int depth;

    VillageBuilding(String path, int floorX, int width, int depth) {
        this.template = Identifier.fromNamespaceAndPath("witchery", "village/" + path);
        this.floorX = floorX;
        this.width = width;
        this.depth = depth;
    }

    public boolean enabled() {
        return switch (this) {
            case WITCH_HUT -> Config.GENERATE_WITCH_HUTS.get();
            case APOTHECARY -> Config.GENERATE_APOTHECARIES.get();
            case BOOKSHOP -> Config.GENERATE_BOOK_SHOPS.get();
            case KEEP -> Config.TOWN_KEEP_MODE.get() > 0 && Config.TOWN_KEEP_WEIGHT.get() > 0;
            case TOWER -> true;
        };
    }

    /** Ordinary 26.2 villages have depth six. A larger jigsaw start may allow a second shop. */
    public int limit(RandomSource random, int maxDepth) {
        return switch (this) {
            case WITCH_HUT -> random.nextBoolean() ? 1 : 0;
            case APOTHECARY, BOOKSHOP -> maxDepth > 6 ? 1 + random.nextInt(2) : 1;
            case KEEP -> Config.TOWN_KEEP_MODE.get() == 2 ? 1 : random.nextInt(2);
            case TOWER -> {
                int groups = 0;
                for (int i = 0; i < 4; i++) if (random.nextBoolean()) groups++;
                yield groups;
            }
        };
    }

    public int candidateWeight(int remaining) {
        return switch (this) {
            case KEEP -> Config.TOWN_KEEP_WEIGHT.get();
            case TOWER -> 20 * remaining;
            default -> 0;
        };
    }

    public static Identifier location(StructurePoolElement element) {
        if (element instanceof SinglePoolElement single) {
            try {
                return single.getTemplateLocation();
            } catch (IllegalStateException ignored) {
                // Runtime-created pool elements have no registered template location.
            }
        }
        return null;
    }

    public boolean matches(StructurePoolElement element) {
        return template.equals(location(element));
    }

    public static VillageBuilding from(StructurePoolElement element) {
        Identifier id = location(element);
        for (VillageBuilding building : values()) if (building.template.equals(id)) return building;
        return null;
    }

    public static boolean isHousePool(Identifier pool) {
        return pool != null && pool.getNamespace().equals("minecraft") && HOUSE_POOLS.contains(pool.getPath());
    }

    public static boolean isVillageCenter(StructurePoolElement element) {
        Identifier id = location(element);
        return id != null && id.getNamespace().equals("minecraft") && id.getPath().startsWith("village/")
                && id.getPath().contains("/town_centers/");
    }

    public static boolean isOrdinaryCenter(StructurePoolElement element) {
        return isVillageCenter(element) && !location(element).getPath().contains("/zombie/");
    }
}
