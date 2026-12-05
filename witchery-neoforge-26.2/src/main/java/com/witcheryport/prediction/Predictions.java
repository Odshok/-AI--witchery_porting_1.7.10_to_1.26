package com.witcheryport.prediction;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.witcheryport.Witchery;
import com.witcheryport.entity.BabaYaga;
import com.witcheryport.entity.Ent;
import com.witcheryport.registry.WitcheryEntities;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * The crystal ball's predictions (legacy PredictionManager): the registry of kinds, the player's held predictions and
 * the fortune-teller skill. A player holds at most one prediction; gazing again repeats it.
 * DEVIATION: times are overworld game ticks (legacy: wall clock), so a prediction does not age while the server is off.
 * DEVIATION: when the fortune teller gazes for someone else, the teller also gets the message.
 */
public final class Predictions {
    /** Most predictions a player holds at once (legacy MAX_CONCURRENT_PREDICTIONS). */
    public static final int MAX_HELD = 1;
    /** Ticks after which a prediction counts as very old (legacy PREDICTION_EXTREME_DURATION_IN_TICKS). */
    public static final long VERY_OLD_TICKS = 36000L;
    /** The periodic check runs when the game time is divisible by this. */
    public static final int TICK_CHECK_PERIOD = 100;

    public record Held(int id, long madeAt) {
        static final Codec<Held> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("id").forGetter(Held::id),
                Codec.LONG.fieldOf("time").forGetter(Held::madeAt)).apply(i, Held::new));
    }

    /** Held predictions, the fortune-teller skill (legacy WITCFTeller) and whether the player has been to the Nether. */
    public record State(List<Held> held, boolean fortuneTeller, boolean visitedNether) {
        public static final State NONE = new State(List.of(), false, false);
        public static final MapCodec<State> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Held.CODEC.listOf().optionalFieldOf("predictions", List.of()).forGetter(State::held),
                Codec.BOOL.optionalFieldOf("fortune_teller", false).forGetter(State::fortuneTeller),
                Codec.BOOL.optionalFieldOf("visited_nether", false).forGetter(State::visitedNether)).apply(i, State::new));

        public State withHeld(List<Held> list) {
            return new State(List.copyOf(list), fortuneTeller, visitedNether);
        }
    }

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Witchery.MODID);

    public static final Supplier<AttachmentType<State>> STATE = ATTACHMENTS.register("predictions",
            () -> AttachmentType.<State>builder(() -> State.NONE).serialize(State.CODEC).copyOnDeath().build());

    private static final Map<Integer, Prediction> BY_ID = new LinkedHashMap<>();
    /** Set while held predictions are checked, so a hook that sets off another check does not change the list twice. */
    private static boolean checking;

    /** A villager walking to the player it fell for (prediction 9); not saved, the walk is short. */
    public record Lover(UUID mate, int ticksLeft) {
        public static final Lover NONE = new Lover(new UUID(0L, 0L), 0);
    }

    public static final Supplier<AttachmentType<Lover>> LOVER = ATTACHMENTS.register("lover",
            () -> AttachmentType.<Lover>builder(() -> Lover.NONE).build());

    static {
        // legacy WitcheryRecipes ids, weights and keys
        register(new PredictionKinds.Fight(1, 13, 0.05, "witchery.prediction.zombie", () -> EntityTypes.ZOMBIE, e -> e instanceof Zombie, false));
        register(new PredictionKinds.Arrow(2, 13, 0.05, "witchery.prediction.arrowhit"));
        register(new PredictionKinds.Fight(3, 3, 0.05, "witchery.prediction.ent", WitcheryEntities.ENT, e -> e instanceof Ent, false));
        register(new PredictionKinds.Fall(4, 13, 0.05, "witchery.prediction.fall"));
        register(new PredictionKinds.MultiMine(5, 8, 0.05, "witchery.prediction.iron", 1212, 0.01,
                List.of(Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE), () -> Items.RAW_IRON, 8, 20));
        register(new PredictionKinds.MultiMine(6, 3, 0.05, "witchery.prediction.diamond", 1208, 0.01,
                List.of(Blocks.STONE, Blocks.DEEPSLATE), () -> Items.DIAMOND, 1, 1));
        register(new PredictionKinds.MultiMine(7, 3, 0.05, "witchery.prediction.emerald", 1208, 0.01,
                List.of(Blocks.STONE, Blocks.DEEPSLATE), () -> Items.EMERALD, 1, 1));
        register(new PredictionKinds.BuriedTreasure(8, 2, 0.05, "witchery.prediction.treasure", 1210, 0.01));
        register(new PredictionKinds.FallInLove(9, 2, 0.05, "witchery.prediction.love", 1210, 0.01));
        register(new PredictionKinds.Fight(10, 2, 0.05, "witchery.prediction.bababad", WitcheryEntities.BABAYAGA, e -> e instanceof BabaYaga, false));
        register(new PredictionKinds.Fight(11, 2, 0.05, "witchery.prediction.babagood", WitcheryEntities.BABAYAGA, e -> e instanceof BabaYaga, true));
        register(new PredictionKinds.Fight(12, 3, 0.05, "witchery.prediction.friend", () -> EntityTypes.WOLF, e -> e instanceof Wolf, true));
        register(new PredictionKinds.Rescue(13, 13, 0.05, "witchery.prediction.rescued", 1208, 0.01, WitcheryEntities.OWL));
        register(new PredictionKinds.Rescue(14, 13, 0.05, "witchery.prediction.rescued", 1208, 0.01, () -> EntityTypes.WOLF));
        register(new PredictionKinds.Wet(15, 13, 0.05, "witchery.prediction.wet"));
        register(new PredictionKinds.NetherTrip(16, 3, 0.05, "witchery.prediction.tothenether"));
        register(new PredictionKinds.MultiMine(17, 13, 0.05, "witchery.prediction.coal", 1208, 0.01,
                List.of(Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE), () -> Items.COAL, 10, 20));
    }

    private Predictions() {
    }

    /** Adds a kind, replacing one with the same id. */
    public static void register(Prediction prediction) {
        BY_ID.put(prediction.id, prediction);
    }

    public static void unregister(int id) {
        BY_ID.remove(id);
    }

    public static @Nullable Prediction byId(int id) {
        return BY_ID.get(id);
    }

    public static Collection<Prediction> all() {
        return BY_ID.values();
    }

    public static State state(ServerPlayer player) {
        return player.getData(STATE.get());
    }

    public static List<Held> held(ServerPlayer player) {
        return state(player).held();
    }

    public static void setFortuneTeller(ServerPlayer player, boolean active) {
        State s = state(player);
        player.setData(STATE.get(), new State(s.held(), active, s.visitedNether()));
    }

    public static void setVisitedNether(ServerPlayer player) {
        State s = state(player);
        if (!s.visitedNether()) {
            player.setData(STATE.get(), new State(s.held(), s.fortuneTeller(), true));
        }
    }

    public static void setHeld(ServerPlayer player, List<Held> held) {
        player.setData(STATE.get(), state(player).withHeld(held));
    }

    public static void clear(ServerPlayer player) {
        setHeld(player, List.of());
    }

    /** The clock of all predictions: overworld game time. */
    public static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    /**
     * The fortune teller gazes for the player (legacy makePrediction): needs the fortune-teller skill unless the player
     * is in creative mode; a player who holds a prediction hears it again, else gets a new one picked by weight among
     * the possible kinds. Returns the prediction told, or null.
     */
    public static @Nullable Prediction make(ServerPlayer player, ServerPlayer fortuneTeller, boolean sendMessage) {
        if (!player.isCreative() && !state(fortuneTeller).fortuneTeller()) {
            tell(player, fortuneTeller, Component.translatable("witchery.prediction.unskilled").withStyle(ChatFormatting.RED));
            return null;
        }
        List<Held> held = held(player);
        Prediction told = null;
        if (held.size() < MAX_HELD) {
            List<Prediction> possible = new ArrayList<>();
            for (Prediction prediction : BY_ID.values()) {
                if (prediction.weight > 0 && held.stream().noneMatch(h -> h.id() == prediction.id) && prediction.isPossible(player)) {
                    possible.add(prediction);
                }
            }
            told = pick(player.level().getRandom(), possible);
            if (told != null) {
                List<Held> list = new ArrayList<>(held);
                list.add(new Held(told.id, now(player.level().getServer())));
                setHeld(player, list);
                if (sendMessage) {
                    tell(player, fortuneTeller, message(told, player));
                }
            }
        } else {
            for (Held h : held) {
                Prediction prediction = BY_ID.get(h.id());
                if (prediction != null) {
                    told = prediction;
                    if (sendMessage) {
                        tell(player, fortuneTeller, message(prediction, player));
                    }
                }
            }
        }
        if (told == null && sendMessage) {
            tell(player, fortuneTeller, Component.translatable("witchery.prediction.none", player.getName()).withStyle(ChatFormatting.DARK_PURPLE));
        }
        return told;
    }

    private static Component message(Prediction prediction, ServerPlayer player) {
        return Component.translatable(prediction.translationKey, player.getName()).withStyle(ChatFormatting.LIGHT_PURPLE);
    }

    private static void tell(ServerPlayer player, ServerPlayer fortuneTeller, Component message) {
        player.sendSystemMessage(message);
        if (fortuneTeller != player) {
            fortuneTeller.sendSystemMessage(message);
        }
    }

    /** A kind picked at random by weight (legacy getRandomItem), or null when there is none. */
    public static @Nullable Prediction pick(RandomSource random, List<Prediction> possible) {
        int total = 0;
        for (Prediction prediction : possible) {
            total += prediction.weight;
        }
        if (total <= 0) {
            return null;
        }
        int roll = random.nextInt(total);
        for (Prediction prediction : possible) {
            roll -= prediction.weight;
            if (roll < 0) {
                return prediction;
            }
        }
        return null;
    }

    public static void onHurt(ServerPlayer player, LivingIncomingDamageEvent event) {
        check(player, (p, pastDue, veryOld) -> p.onHurt(player, event, pastDue, veryOld), false);
    }

    public static void onBlockDrops(ServerPlayer player, BlockDropsEvent event) {
        check(player, (p, pastDue, veryOld) -> p.onBlockDrops(player, event, pastDue, veryOld), false);
    }

    /** The periodic check: also drops unknown kinds and makes past-due predictions come true by force. */
    public static void onTick(ServerPlayer player) {
        check(player, (p, pastDue, veryOld) -> p.onTick(player, pastDue, veryOld)
                || pastDue && p.shouldTrySelfFulfil(player) && p.selfFulfil(player), true);
    }

    private interface Hook {
        boolean cameTrue(Prediction prediction, boolean pastDue, boolean veryOld);
    }

    private static void check(ServerPlayer player, Hook hook, boolean dropUnknown) {
        List<Held> held = held(player);
        if (held.isEmpty() || checking) {
            return;
        }
        long now = now(player.level().getServer());
        List<Held> kept = new ArrayList<>();
        boolean changed = false;
        checking = true;
        try {
            for (Held h : held) {
                Prediction prediction = BY_ID.get(h.id());
                boolean cameTrue = prediction == null ? dropUnknown
                        : hook.cameTrue(prediction, prediction.isPastDue(h.madeAt(), now), now - h.madeAt() > VERY_OLD_TICKS);
                if (cameTrue) {
                    changed = true;
                } else {
                    kept.add(h);
                }
            }
        } finally {
            checking = false;
        }
        if (changed) {
            setHeld(player, kept);
        }
    }
}
