package com.witcheryport.brew;

import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.witcheryport.Witchery;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * The brewer's bottling skill, 0..100 (legacy ExtendedPlayer.skillLevelPotionBottling). It rises by one each time a brew
 * that fills its capacity well enough for the brewer's level is bottled; every 30 points less of the brew is lost per bottle.
 */
public final class BrewSkill {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Witchery.MODID);

    public static final Supplier<AttachmentType<Integer>> BOTTLING = ATTACHMENTS.register("bottling_skill",
            () -> AttachmentType.builder(() -> 0).serialize(Codec.INT.fieldOf("level")).copyOnDeath().build());

    public static final int MAX = 100;

    private BrewSkill() {
    }

    public static int get(Player player) {
        return player.getData(BOTTLING.get());
    }

    public static void set(Player player, int level) {
        player.setData(BOTTLING.get(), Math.max(0, Math.min(level, MAX)));
    }

    /** Legacy EffectLevelCounter.canIncreasePlayerSkill: the brew must use a share of capacity that grows with the skill. */
    public static boolean canIncrease(EffectLevels levels, int skill) {
        int max = levels.max();
        int used = levels.used();
        if (used > max || max == 0) {
            return false;
        } else if (skill < 30) {
            return max > 1 && used > 1;
        } else if (skill < 60) {
            return max >= 4 && used >= 4;
        } else if (skill < 90) {
            return max >= 6 && used >= 6;
        } else if (skill >= MAX) {
            return false;
        }
        return max >= 8 && used >= 8;
    }

    /** Called after a brew is bottled. */
    public static void onBottled(Player player, java.util.List<String> items) {
        int skill = get(player);
        if (canIncrease(Brewing.levels(items), skill)) {
            set(player, skill + 1);
            int now = get(player);
            if ((now == 30 || now == 60 || now == 90) && player instanceof ServerPlayer server) {
                server.sendSystemMessage(Component.translatable("witchery.brew.skillincrease"));
            }
        }
    }
}
