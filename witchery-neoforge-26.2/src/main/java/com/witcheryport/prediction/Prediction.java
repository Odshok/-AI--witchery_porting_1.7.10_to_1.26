package com.witcheryport.prediction;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

/**
 * One kind of prediction of the crystal ball (legacy predictions.Prediction). A held prediction is checked on every
 * blow the player takes, on every block the player breaks and every 100 ticks; a hook that returns true means it came
 * true and it is removed. Once past due, the 100-tick check may also make it come true by force
 * ({@link #selfFulfil}) with {@code selfFulfilChance} per check. The plain class never comes true: kinds override hooks.
 */
public class Prediction {
    /** Ticks after which a prediction is past due (legacy PREDICTION_DURATION_IN_TICKS, 8 minutes). */
    public static final long DUE_TICKS = 9600L;

    public final int id;
    public final int weight;
    public final String translationKey;
    protected final double selfFulfilChance;

    public Prediction(int id, int weight, double selfFulfilChance, String translationKey) {
        this.id = id;
        this.weight = weight;
        this.selfFulfilChance = selfFulfilChance;
        this.translationKey = translationKey;
    }

    /** Whether the crystal ball may pick this prediction for the player. */
    public boolean isPossible(ServerPlayer player) {
        return true;
    }

    public boolean isPastDue(long madeAt, long now) {
        return now - madeAt > DUE_TICKS;
    }

    public boolean shouldTrySelfFulfil(ServerPlayer player) {
        return player.level().getRandom().nextDouble() < selfFulfilChance;
    }

    /** Makes the prediction come true by force; true when it did. */
    public boolean selfFulfil(ServerPlayer player) {
        return false;
    }

    /** A blow the player takes, before armour and not cancelled (legacy LivingHurtEvent). */
    public boolean onHurt(ServerPlayer player, LivingIncomingDamageEvent event, boolean pastDue, boolean veryOld) {
        return false;
    }

    /** Every 100 ticks (legacy LivingUpdateEvent, game time divisible by 100). */
    public boolean onTick(ServerPlayer player, boolean pastDue, boolean veryOld) {
        return false;
    }

    /** A block the player broke drops its items (legacy HarvestDropsEvent). */
    public boolean onBlockDrops(ServerPlayer player, BlockDropsEvent event, boolean pastDue, boolean veryOld) {
        return false;
    }

    /**
     * A prediction that may come true at any time, not only by force (legacy PredictionAlwaysForced): its hooks ask
     * {@link #shouldActivate}, which rolls {@code regularChance} until it is past due (after its own short duration) and
     * the self-fulfilment chance afterwards.
     */
    public static class AlwaysForced extends Prediction {
        protected final int regularDurationTicks;
        protected final double regularChance;

        public AlwaysForced(int id, int weight, double selfFulfilChance, String translationKey, int regularDurationTicks, double regularChance) {
            super(id, weight, selfFulfilChance, translationKey);
            this.regularDurationTicks = regularDurationTicks;
            this.regularChance = regularChance;
        }

        @Override
        public boolean isPastDue(long madeAt, long now) {
            return now - madeAt > regularDurationTicks;
        }

        protected boolean shouldActivate(ServerPlayer player, boolean pastDue) {
            return player.level().getRandom().nextDouble() < (pastDue ? selfFulfilChance : regularChance);
        }
    }
}
