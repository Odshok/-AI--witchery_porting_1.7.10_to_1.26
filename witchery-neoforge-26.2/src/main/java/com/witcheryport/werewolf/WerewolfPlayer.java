package com.witcheryport.werewolf;

import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.witcheryport.Witchery;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * The lycanthropy of a player: level (0 is human, 1-10), the form they are in (human, wolf or wolfman) and when they
 * last howled. Each form and level gives a table of boosts, as in the original. Kept through death.
 */
public final class WerewolfPlayer {
    public static final int MAX_LEVEL = 10;
    public static final int FORM_NONE = 0;
    public static final int FORM_WOLF = 1;
    public static final int FORM_WOLFMAN = 2;

    public record State(int level, int form, long lastHowl, WolfTrials.Progress trial) {
        public static final State HUMAN = new State(0, FORM_NONE, 0L, WolfTrials.Progress.EMPTY);
        public static final MapCodec<State> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.INT.optionalFieldOf("level", 0).forGetter(State::level),
                Codec.INT.optionalFieldOf("form", FORM_NONE).forGetter(State::form),
                Codec.LONG.optionalFieldOf("howl", 0L).forGetter(State::lastHowl),
                WolfTrials.Progress.CODEC.optionalFieldOf("trial", WolfTrials.Progress.EMPTY).forGetter(State::trial)).apply(i, State::new));
    }

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Witchery.MODID);

    public static final Supplier<AttachmentType<State>> STATE = ATTACHMENTS.register("werewolf",
            () -> AttachmentType.<State>builder(() -> State.HUMAN).serialize(State.CODEC).copyOnDeath()
                    .sync(net.minecraft.network.codec.ByteBufCodecs.fromCodecWithRegistries(State.CODEC.codec())).build());
    static final Supplier<AttachmentType<Long>> LAST_BONE_FIND = ATTACHMENTS.register("last_bone_find",
            () -> AttachmentType.builder(() -> 0L).serialize(Codec.LONG.fieldOf("time")).copyOnDeath().build());

    /** What a form gives at a level: speed (a fraction), jump and sprint-leap, extra health, damage multiplier, flat damage resistance, fall blocks forgiven, and the most a hit can do. */
    public record Boost(float speed, double jump, double leap, int health, float damage, float resistance, int fall, float damageCap) {
    }

    /** Wolfman boosts by level 0-10. */
    public static final Boost[] WOLFMAN = {
        new Boost(0, 0, 0, 0, 0, 0, 0, 4), new Boost(0, 0, 0, 0, 0, 0, 0, 4), new Boost(0, 0, 0, 0, 0, 0, 0, 3), new Boost(0, 0, 0, 0, 0, 0, 0, 3),
        new Boost(0, 0, 0, 0, 0, 0, 0, 3), new Boost(0.2F, 0.2, 0.2, 20, 4, 3, 3, 2), new Boost(0.2F, 0.3, 0.2, 20, 4, 3, 4, 2), new Boost(0.4F, 0.4, 0.4, 20, 5, 4, 5, 2),
        new Boost(0.4F, 0.5, 0.4, 30, 6, 4, 6, 2), new Boost(0.5F, 0.6, 0.6, 40, 7, 5, 7, 2), new Boost(0.5F, 0.6, 0.6, 40, 7, 5, 7, 2)};

    /** Wolf boosts by level 0-10. */
    public static final Boost[] WOLF = {
        new Boost(0, 0, 0, 0, 0, 0, 0, 4), new Boost(0.5F, 0.2, 0.2, 0, 1, 0, 2, 4), new Boost(0.5F, 0.2, 0.2, 0, 1, 0, 2, 3), new Boost(0.75F, 0.2, 0.3, 0, 2, 0, 2, 3),
        new Boost(0.75F, 0.2, 0.4, 0, 2, 0, 3, 3), new Boost(0.75F, 0.2, 0.5, 0, 2, 0, 3, 2), new Boost(1.0F, 0.2, 0.6, 0, 2, 1, 3, 2), new Boost(1.25F, 0.3, 0.7, 4, 2, 1, 4, 2),
        new Boost(1.5F, 0.3, 0.8, 8, 3, 2, 4, 2), new Boost(1.75F, 0.3, 0.9, 12, 3, 3, 5, 2), new Boost(1.75F, 0.3, 1.0, 12, 3, 3, 5, 2)};

    private static final Identifier SPEED_ID = Identifier.fromNamespaceAndPath(Witchery.MODID, "wolf_speed");
    private static final Identifier DAMAGE_ID = Identifier.fromNamespaceAndPath(Witchery.MODID, "wolf_damage");
    private static final Identifier HEALTH_ID = Identifier.fromNamespaceAndPath(Witchery.MODID, "wolf_health");

    private WerewolfPlayer() {
    }

    public static State get(Player player) {
        return player.getData(STATE.get());
    }

    public static int level(Player player) {
        return get(player).level();
    }

    public static int form(Player player) {
        State state = player.getExistingDataOrNull(STATE);
        return state == null ? FORM_NONE : state.form();
    }

    public static boolean isWerewolf(Player player) {
        return level(player) > 0;
    }

    public static boolean isBeast(Player player) {
        return form(player) != FORM_NONE;
    }

    /** The boosts of the player's current form and level, or null when human. */
    public static Boost boost(Player player) {
        State s = get(player);
        return switch (s.form()) {
            case FORM_WOLF -> WOLF[Mth.clamp(s.level(), 0, MAX_LEVEL)];
            case FORM_WOLFMAN -> WOLFMAN[Mth.clamp(s.level(), 0, MAX_LEVEL)];
            default -> null;
        };
    }

    public static void setLevel(Player player, int level) {
        State s = get(player);
        level = Mth.clamp(level, 0, MAX_LEVEL);
        if (level == s.level()) {
            return;
        }
        int form = level == 0 ? FORM_NONE : s.form();
        player.setData(STATE.get(), new State(level, form, s.lastHowl(), WolfTrials.Progress.EMPTY));
        if (form != s.form()) {
            refreshFormDimensions(player);
        }
        applyBoost(player);
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.sendSystemMessage(Component.translatable(level == 0 ? "witchery.werewolf.cured" : "witchery.werewolf.level", level), true);
        }
    }

    public static void setForm(Player player, int form) {
        State s = get(player);
        player.setData(STATE.get(), new State(s.level(), form, s.lastHowl(), s.trial()));
        if (form != s.form()) {
            refreshFormDimensions(player);
        }
        applyBoost(player);
    }

    static void refreshFormDimensions(Player player) {
        var dimensions = player.getDimensions(player.getPose());
        if (dimensions.width() == player.getBbWidth() && dimensions.height() == player.getBbHeight()
                && dimensions.eyeHeight() == player.getEyeHeight()) {
            return;
        }
        // Use the ordinary crouch/crawl fallback before expanding underneath a ceiling.
        if (player instanceof ServerPlayer && dimensions.height() > player.getBbHeight()
                && !player.isSpectator() && !player.isPassenger() && player.getForcedPose() == null
                && !player.level().noCollision(player, dimensions.makeBoundingBox(player.position()))) {
            for (Pose pose : new Pose[] {Pose.CROUCHING, Pose.SWIMMING}) {
                if (player.level().noCollision(player, player.getDimensions(pose).makeBoundingBox(player.position()))) {
                    player.setPose(pose);
                    return;
                }
            }
        }
        player.refreshDimensions();
    }

    public static void setLastHowl(Player player, long time) {
        State s = get(player);
        player.setData(STATE.get(), new State(s.level(), s.form(), time, s.trial()));
    }

    static void setTrial(Player player, WolfTrials.Progress trial) {
        State s = get(player);
        player.setData(STATE.get(), new State(s.level(), s.form(), s.lastHowl(), trial));
    }

    /** Puts the form's speed, damage and health boosts on the player (and removes the old ones). */
    public static void applyBoost(Player player) {
        Boost boost = boost(player);
        modify(player.getAttribute(Attributes.MOVEMENT_SPEED), SPEED_ID, boost == null ? 0 : boost.speed(), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        modify(player.getAttribute(Attributes.ATTACK_DAMAGE), DAMAGE_ID, boost == null ? 0 : boost.damage(), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        modify(player.getAttribute(Attributes.MAX_HEALTH), HEALTH_ID, boost == null ? 0 : boost.health(), AttributeModifier.Operation.ADD_VALUE);
        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
    }

    private static void modify(AttributeInstance attribute, Identifier id, double amount, AttributeModifier.Operation operation) {
        if (attribute == null) {
            return;
        }
        if (amount == 0) {
            attribute.removeModifier(id);
        } else {
            attribute.addOrReplacePermanentModifier(new AttributeModifier(id, amount, operation));
        }
    }
}
