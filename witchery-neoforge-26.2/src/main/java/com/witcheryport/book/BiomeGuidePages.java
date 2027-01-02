package com.witcheryport.book;

import java.util.ArrayList;
import java.util.List;

import com.witcheryport.Config;
import com.witcheryport.item.BiomeBookItem;
import com.witcheryport.item.BiomeBookPages;
import com.witcheryport.ritual.rite.LateRites;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** A section-based catalogue, distinct from the copyable extended edition. */
final class BiomeGuidePages {
    private static final String LANG = "witchery.guide.biomes.";
    private BiomeGuidePages() {}

    static List<Identifier> legacyOrder() {
        var keys = new ArrayList<Identifier>();
        keys.add(key("intro"));
        BiomeBookPages.TOPICS.forEach(topic -> keys.add(key(topic.name())));
        return keys;
    }

    static List<GuideBook.Page> pages(ServerPlayer reader) {
        var registry = reader.level().registryAccess().lookupOrThrow(Registries.BIOME);
        var result = new ArrayList<GuideBook.Page>();
        var intro = tr(Config.ALLOW_BIOME_MODIFICATION_RITUALS.get() ? "intro.text" : "intro.disabled");
        result.add(new GuideBook.Page(key("intro"),tr("intro.title"),intro,List.of(),List.of()));
        for (var topic : BiomeBookPages.TOPICS) {
            var focus = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(topic.focus())));
            var body = Component.empty().append(tr("focus",focus.getHoverName()));
            var targets = LateRites.climateTargets(topic.focus());
            for (int i=0;i<targets.size();i++) {
                var target = ResourceKey.create(Registries.BIOME,Identifier.withDefaultNamespace(targets.get(i)));
                body.append("\n").append(tr("target",i+1,BiomeBookItem.biomeName(target)));
            }
            var members = BiomeBookPages.members(registry,topic.tags());
            body.append("\n\n").append(tr("listed",members.size()));
            if (members.isEmpty()) body.append("\n").append(tr("empty"));
            for (var biome : members) body.append("\n").append(BiomeBookItem.biomeName(biome));
            result.add(new GuideBook.Page(key(topic.name()),Component.translatable("witchery.book.biomes."+topic.name()+".name"),tr("body",body),List.of(),List.of()));
        }
        return result;
    }
    private static Component tr(String id,Object... args) { return Component.translatable(LANG+id,args); }
    private static Identifier key(String id) { return GuideBook.key("biomes/"+id); }
}
