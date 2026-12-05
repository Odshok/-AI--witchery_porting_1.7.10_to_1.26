package com.witcheryport.brew;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryComponents;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * A brew cursed onto an item by a triggered ritual brew (legacy NBT "WITCCurse" and DispersalTriggered.EventHooks): the next
 * right clicks with the item cast the brew on whoever holds it, one charge every five seconds.
 */
@EventBusSubscriber(modid = Witchery.MODID)
public final class ItemCurse {
    public record Data(List<String> items, int count, long delay) {
        public static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.listOf().fieldOf("items").forGetter(Data::items),
                Codec.INT.fieldOf("count").forGetter(Data::count),
                Codec.LONG.optionalFieldOf("delay", 0L).forGetter(Data::delay)).apply(i, Data::new));
    }

    private ItemCurse() {
    }

    /** Curses the stack with the brew; the same brew again adds charges. */
    public static void add(ItemStack stack, List<String> items, int charges) {
        Data old = stack.get(WitcheryComponents.ITEM_CURSE.get());
        if (old != null && old.items().equals(items)) {
            stack.set(WitcheryComponents.ITEM_CURSE.get(), new Data(old.items(), old.count() + charges, old.delay()));
        } else {
            stack.set(WitcheryComponents.ITEM_CURSE.get(), new Data(List.copyOf(items), charges, 0L));
        }
    }

    /** Fires the curse on the holder; true if a charge was used. */
    public static boolean trigger(ServerLevel level, Player player, ItemStack stack) {
        Data curse = stack.get(WitcheryComponents.ITEM_CURSE.get());
        if (curse == null) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (curse.delay() != 0 && now <= curse.delay()) {
            return false;
        }
        boolean used = false;
        int charges = curse.count();
        if (charges > 0) {
            Brewing.applyToEntity(level, player, curse.items(), new EffectModifiers(1.0, 1.0, false, player.position(), null));
            level.sendParticles(ParticleTypes.WITCH, player.getX(), player.getY() + 1, player.getZ(), 16, 0.5, 0.5, 0.5, 0.0);
            level.playSound(null, player.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.5F, 0.6F);
            charges--;
            used = true;
        }
        if (charges > 0) {
            stack.set(WitcheryComponents.ITEM_CURSE.get(), new Data(curse.items(), charges, now + 5000L));
        } else {
            stack.remove(WitcheryComponents.ITEM_CURSE.get());
        }
        return used;
    }

    @SubscribeEvent
    static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getLevel() instanceof ServerLevel level) {
            trigger(level, event.getEntity(), event.getItemStack());
        }
    }

    @SubscribeEvent
    static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel() instanceof ServerLevel level) {
            trigger(level, event.getEntity(), event.getItemStack());
        }
    }
}
