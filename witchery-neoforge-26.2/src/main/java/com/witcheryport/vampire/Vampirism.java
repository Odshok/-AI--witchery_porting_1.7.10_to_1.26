package com.witcheryport.vampire;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.witcheryport.Witchery;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * The vampirism of a player: level (0 is human, 1-10), blood power (what a vampire lives on and spends on powers), the
 * human blood a plain player carries for vampires to drink, the selected power and the progress of the current
 * level-up quest. Kept through death.
 */
public final class Vampirism {
    public static final int MAX_LEVEL = 10;
    public static final int MAX_HUMAN_BLOOD = 500;

    /** The powers a vampire can select, with the level each needs and what it costs to start. */
    public enum Power {
        NONE(0, 0), DRINK(1, 0), MESMERIZE(2, 50), SPEED(4, 10), BAT(7, 50), ULTIMATE(10, 50);

        public final int minLevel;
        public final int initialCost;

        Power(int minLevel, int initialCost) {
            this.minLevel = minLevel;
            this.initialCost = initialCost;
        }
    }

    public record State(int level, int blood, int humanBlood, int power, boolean vision, int quest, int cap, boolean bat, int ultimate, int charges, List<Long> visited) {
        public static final State HUMAN = new State(0, 0, 50, 0, false, 0, 0, false, 0, 0, List.of());
        public static final MapCodec<State> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.INT.optionalFieldOf("level", 0).forGetter(State::level),
                Codec.INT.optionalFieldOf("blood", 0).forGetter(State::blood),
                Codec.INT.optionalFieldOf("human", 50).forGetter(State::humanBlood),
                Codec.INT.optionalFieldOf("power", 0).forGetter(State::power),
                Codec.BOOL.optionalFieldOf("vision", false).forGetter(State::vision),
                Codec.INT.optionalFieldOf("quest", 0).forGetter(State::quest),
                Codec.INT.optionalFieldOf("cap", 0).forGetter(State::cap),
                Codec.BOOL.optionalFieldOf("bat", false).forGetter(State::bat),
                Codec.INT.optionalFieldOf("ultimate", 0).forGetter(State::ultimate),
                Codec.INT.optionalFieldOf("charges", 0).forGetter(State::charges),
                Codec.LONG.listOf().optionalFieldOf("visited", List.of()).forGetter(State::visited)).apply(i, State::new));

        State level(int v) { return new State(v, blood, humanBlood, power, vision, quest, cap, bat, ultimate, charges, visited); }
        State blood(int v) { return new State(level, v, humanBlood, power, vision, quest, cap, bat, ultimate, charges, visited); }
        State human(int v) { return new State(level, blood, v, power, vision, quest, cap, bat, ultimate, charges, visited); }
        State power(int v) { return new State(level, blood, humanBlood, v, vision, quest, cap, bat, ultimate, charges, visited); }
        State vision(boolean v) { return new State(level, blood, humanBlood, power, v, quest, cap, bat, ultimate, charges, visited); }
        State quest(int v) { return new State(level, blood, humanBlood, power, vision, v, cap, bat, ultimate, charges, visited); }
        State cap(int v) { return new State(level, blood, humanBlood, power, vision, quest, v, bat, ultimate, charges, visited); }
        State bat(boolean v) { return new State(level, blood, humanBlood, power, vision, quest, cap, v, ultimate, charges, visited); }
        State ultimate(int u, int c) { return new State(level, blood, humanBlood, power, vision, quest, cap, bat, u, c, visited); }
        State visited(List<Long> v) { return new State(level, blood, humanBlood, power, vision, quest, cap, bat, ultimate, charges, v); }
    }

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Witchery.MODID);

    public static final Supplier<AttachmentType<State>> STATE = ATTACHMENTS.register("vampirism",
            () -> AttachmentType.<State>builder(() -> State.HUMAN).serialize(State.CODEC).sync(net.minecraft.network.codec.ByteBufCodecs.fromCodecWithRegistries(State.CODEC.codec())).copyOnDeath().build());

    private static final Supplier<AttachmentType<Integer>> CANE_RESERVE = ATTACHMENTS.register("cane_blood_reserve",
            () -> AttachmentType.<Integer>builder(() -> 0).serialize(Codec.INT.fieldOf("amount")).copyOnDeath().build());

    public static void fillCaneReserve(Player player, int amount) {
        player.setData(CANE_RESERVE, Math.min(250, player.getData(CANE_RESERVE) + amount));
    }

    public static boolean drinkCaneReserve(Player player) {
        State state = get(player);
        int reserve = player.getData(CANE_RESERVE);
        if (reserve <= 0 || !isVampire(player) || state.blood() >= maxBlood(state.level())) {
            return false;
        }
        player.removeData(CANE_RESERVE);
        addBlood(player, reserve);
        return true;
    }

    /** The blood of a villager: how much there was at a game time (it recovers one point every two seconds). */
    public record Blood(int amount, long time) {
        public static final MapCodec<Blood> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.INT.optionalFieldOf("amount", MAX_VILLAGER_BLOOD).forGetter(Blood::amount),
                Codec.LONG.optionalFieldOf("time", 0L).forGetter(Blood::time)).apply(i, Blood::new));
    }

    public static final int MAX_VILLAGER_BLOOD = 300;

    public static final Supplier<AttachmentType<Blood>> VILLAGER_BLOOD = ATTACHMENTS.register("villager_blood",
            () -> AttachmentType.<Blood>builder(() -> new Blood(MAX_VILLAGER_BLOOD, 0L)).serialize(Blood.CODEC).build());

    /** Blood a villager has now, counting its recovery since it was last drunk from. */
    public static int villagerBlood(LivingEntity villager) {
        Blood b = villager.getData(VILLAGER_BLOOD.get());
        return (int) Math.min(MAX_VILLAGER_BLOOD, b.amount() + Math.max(0, villager.level().getGameTime() - b.time()) / 40);
    }

    /** Takes up to {@code quantity} from the villager's blood; returns what was taken. */
    public static int takeVillagerBlood(LivingEntity villager, int quantity) {
        int now = villagerBlood(villager);
        int taken = Math.min(now, quantity);
        villager.setData(VILLAGER_BLOOD.get(), new Blood(now - taken, villager.level().getGameTime()));
        return taken;
    }

    private Vampirism() {
    }

    public static State get(Player player) {
        return player.getData(STATE.get());
    }

    private static void set(Player player, State state) {
        player.setData(STATE.get(), state);
    }

    public static int level(Player player) {
        return get(player).level();
    }

    public static boolean isVampire(Player player) {
        return level(player) > 0;
    }

    public static int maxBlood(int level) {
        return 500 + level * 250;
    }

    public static Power power(Player player) {
        return Power.values()[Mth.clamp(get(player).power(), 0, Power.values().length - 1)];
    }

    /** Becomes a vampire of the level (0 cures); the quest and the selected power start afresh. */
    public static void setLevel(Player player, int level) {
        State s = get(player);
        level = Mth.clamp(level, 0, MAX_LEVEL);
        if (level == s.level()) {
            return;
        }
        if (level == 0) {
            set(player, State.HUMAN);
        } else {
            set(player, new State(level, level == 1 ? 125 : s.blood(), 0, 0, s.vision(), 0, s.cap(), false, level >= 10 ? s.ultimate() : 0, level >= 10 ? s.charges() : 0, List.of()));
        }
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.sendSystemMessage(Component.translatable(level == 0 ? "witchery.vampire.cured" : "witchery.vampire.level", level), true);
        }
    }

    public static void levelUp(Player player) {
        if (level(player) < MAX_LEVEL) {
            setLevel(player, level(player) + 1);
            player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.0F);
        }
    }

    public static int blood(Player player) {
        return get(player).blood();
    }

    /** Sets the blood power within 0 and the maximum of the level. */
    public static void setBlood(Player player, int blood) {
        State s = get(player);
        set(player, s.blood(Mth.clamp(blood, 0, maxBlood(s.level()))));
    }

    /** Adds blood power; a level 1 vampire that fills up to the brim advances to level 2. */
    public static void addBlood(Player player, int amount) {
        State s = get(player);
        if (s.blood() < maxBlood(s.level())) {
            setBlood(player, s.blood() + amount);
            if (com.witcheryport.Config.ALLOW_VAMPIRE_QUESTS.get() && s.level() == 1 && blood(player) == maxBlood(1)) {
                levelUp(player);
            }
        }
    }

    /** Adds blood power but no higher than {@code cap}. */
    public static void addBlood(Player player, int amount, int cap) {
        State s = get(player);
        if (s.blood() < maxBlood(s.level()) && s.blood() < cap) {
            setBlood(player, Math.min(s.blood() + amount, cap));
        }
    }

    /** Spends blood power: all of {@code amount} when {@code exact}, otherwise whatever is there (at least 1). Creative players pay nothing. */
    public static boolean spendBlood(Player player, int amount, boolean exact) {
        if (player.isCreative()) {
            return true;
        }
        State s = get(player);
        if (s.blood() >= (exact ? amount : 1)) {
            setBlood(player, s.blood() - amount);
            return true;
        }
        return false;
    }

    public static int humanBlood(Player player) {
        return get(player).humanBlood();
    }

    public static void setHumanBlood(Player player, int blood) {
        State s = get(player);
        set(player, s.human(Mth.clamp(blood, 0, MAX_HUMAN_BLOOD)));
    }

    /** What a vampire gets when it drinks from this player. */
    public static int takeHumanBlood(Player player, int quantity) {
        int taken = Math.min(humanBlood(player), quantity);
        setHumanBlood(player, humanBlood(player) - taken);
        return taken;
    }

    public static void setPower(Player player, Power power) {
        State s = get(player);
        set(player, s.power(power.ordinal()));
    }

    public static boolean vision(Player player) {
        return get(player).vision();
    }

    public static void toggleVision(Player player) {
        State s = get(player);
        set(player, s.vision(!s.vision()));
    }

    public static int quest(Player player) {
        return get(player).quest();
    }

    public static void setQuest(Player player, int counter) {
        State s = get(player);
        set(player, s.quest(counter));
    }

    /** The level the vampire book lets the quests lead to (at least 3 once a book has been read). */
    public static int cap(Player player) {
        return get(player).cap();
    }

    public static void increaseCap(Player player, int cap) {
        State s = get(player);
        if (cap > s.cap()) {
            set(player, s.cap(Math.max(cap, 3)));
        }
    }

    /** Whether a quest may raise the level now: below the level the book allows. */
    public static boolean canLevelUp(Player player) {
        State s = get(player);
        return com.witcheryport.Config.ALLOW_VAMPIRE_QUESTS.get() && s.level() < s.cap();
    }

    public static boolean isBat(Player player) {
        return get(player).bat();
    }

    public static void setBat(Player player, boolean bat) {
        set(player, get(player).bat(bat));
    }

    public static final int ULTIMATE_NONE = 0;
    public static final int ULTIMATE_STORM = 1;
    public static final int ULTIMATE_SWARM = 2;
    public static final int ULTIMATE_FARM = 3;

    public static int ultimate(Player player) {
        return get(player).ultimate();
    }

    public static int ultimateCharges(Player player) {
        return get(player).charges();
    }

    public static void setUltimate(Player player, int ultimate, int charges) {
        set(player, get(player).ultimate(ultimate, charges));
    }

    /** Remembers a place (a packed chunk position) for the village quest; returns false if it was already visited. */
    public static boolean visit(Player player, long chunk) {
        State s = get(player);
        if (s.visited().contains(chunk)) {
            return false;
        }
        List<Long> visited = new ArrayList<>(s.visited());
        visited.add(chunk);
        set(player, s.visited(visited));
        return true;
    }

    /** A day and open sky: the sun burns vampires. Rain protects. */
    public static boolean isInSunlight(LivingEntity entity) {
        if (!(entity.level() instanceof ServerLevel level) || !level.dimensionType().hasSkyLight() || !level.isBrightOutside() || level.isRaining()) {
            return false;
        }
        return !CoffinBlock.isShelteredSleeper(entity)
                && level.canSeeSky(net.minecraft.core.BlockPos.containing(entity.getX(), entity.getEyeY(), entity.getZ()));
    }
}
