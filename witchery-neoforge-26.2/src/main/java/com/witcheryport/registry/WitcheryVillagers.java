package com.witcheryport.registry;

import com.google.common.collect.ImmutableSet;
import com.witcheryport.Witchery;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.trading.TradeSet;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class WitcheryVillagers {
    private static final DeferredRegister<PoiType> POINTS = DeferredRegister.create(Registries.POINT_OF_INTEREST_TYPE, Witchery.MODID);
    private static final DeferredRegister<VillagerProfession> PROFESSIONS = DeferredRegister.create(Registries.VILLAGER_PROFESSION, Witchery.MODID);
    private static final Identifier ID = Identifier.fromNamespaceAndPath(Witchery.MODID, "apothecary");
    public static final ResourceKey<PoiType> APOTHECARY_POI = ResourceKey.create(Registries.POINT_OF_INTEREST_TYPE, ID);
    public static final ResourceKey<VillagerProfession> APOTHECARY = ResourceKey.create(Registries.VILLAGER_PROFESSION, ID);
    private static final ResourceKey<TradeSet> APOTHECARY_TRADES = ResourceKey.create(Registries.TRADE_SET,
            Identifier.fromNamespaceAndPath(Witchery.MODID, "apothecary/level_1"));

    static {
        POINTS.register("apothecary", () -> new PoiType(Set.copyOf(WitcheryBlocks.ALL.get("distilleryidle").get()
                .getStateDefinition().getPossibleStates()), 1, 1));
        PROFESSIONS.register("apothecary", () -> new VillagerProfession(Component.translatable("entity.witchery.villager.apothecary"),
                holder -> holder.is(APOTHECARY_POI), holder -> holder.is(APOTHECARY_POI), ImmutableSet.of(), ImmutableSet.of(),
                SoundEvents.VILLAGER_WORK_CLERIC, Int2ObjectMap.ofEntries(Int2ObjectMap.entry(1, APOTHECARY_TRADES))));
    }

    private WitcheryVillagers() {}

    public static void register(IEventBus bus) {
        POINTS.register(bus);
        PROFESSIONS.register(bus);
    }
}
