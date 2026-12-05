package com.witcheryport.coven;

import java.util.UUID;

import com.witcheryport.Witchery;
import com.witcheryport.entity.CovenWitch;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.spider.Spider;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

/** A pet a coven witch has set on a player drops the trophy that proves the quest is done. */
@EventBusSubscriber(modid = Witchery.MODID)
public final class CovenEvents {
    private CovenEvents() {
    }

    @SubscribeEvent
    static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)) {
            return;
        }
        for (String tag : event.getEntity().entityTags()) {
            if (!tag.startsWith(CovenWitch.QUEST_TAG_PREFIX)) {
                continue;
            }
            UUID witchId = UUID.fromString(tag.substring(CovenWitch.QUEST_TAG_PREFIX.length()));
            Entity witch = level.getEntity(witchId);
            String name = witch == null ? "Witch" : witch.getName().getString();
            Entity pet = event.getEntity();
            event.getDrops().add(new ItemEntity(level, pet.getX(), pet.getY() + 0.5, pet.getZ(), CovenWitch.trophy(witchId, name, pet instanceof Spider)));
        }
    }
}
