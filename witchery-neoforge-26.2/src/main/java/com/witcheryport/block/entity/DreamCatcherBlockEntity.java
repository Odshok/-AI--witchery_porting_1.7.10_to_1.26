package com.witcheryport.block.entity;

import java.util.List;

import com.witcheryport.Config;
import com.witcheryport.block.DreamCatcherBlock;
import com.witcheryport.item.DreamWeaveItem;
import com.witcheryport.registry.WitcheryBlockEntities;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.vampire.Vampirism;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;

/**
 * A dream catcher (legacy TileEntityDreamCatcher). The weave is the block state's {@code weave}, so the models can draw
 * it; this keeps the sleep watch: once enough players are in bed it remembers whether the sleepers wake to day or
 * night, and when that time comes the players within 5 blocks get the weave's dream — day sleepers who are not
 * vampires, night (coffin) sleepers who are. A weaver of nightmares within 5 blocks turns it into the nightmare effect,
 * a weaver of intensity strengthens it.
 */
public class DreamCatcherBlockEntity extends BlockEntity {
    /** Blocks around the catcher it reaches and looks for other catchers in (legacy 5). */
    public static final int RADIUS = 5;

    private boolean buffIfDay;
    private boolean buffIfNight;

    public DreamCatcherBlockEntity(BlockPos pos, BlockState state) {
        super(WitcheryBlockEntities.DREAM_CATCHER.get(), pos, state);
    }

    public DreamWeaveItem.Weave getWeave() {
        return getBlockState().getValue(DreamCatcherBlock.WEAVE);
    }

    public void setWeave(DreamWeaveItem.Weave weave) {
        if (level != null) {
            level.setBlock(worldPosition, getBlockState().setValue(DreamCatcherBlock.WEAVE, weave), Block.UPDATE_ALL);
        }
    }

    /** Whether the catcher has seen the sleepers and waits for them to wake to day (or to night). */
    public boolean isWaiting() {
        return buffIfDay || buffIfNight;
    }

    /** The weave falls out when the catcher is broken or loses its wall. */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level != null && !level.isClientSide() && state.hasProperty(DreamCatcherBlock.WEAVE)) {
            Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(),
                    new ItemStack(WitcheryItems.ALL.get(state.getValue(DreamCatcherBlock.WEAVE).item).get()));
        }
    }

    /**
     * Legacy updateEntity, tick for tick: a remembered wake-up time that has come gives the dreams; any remembered time
     * is forgotten on the next tick (so while the sleepers lie in bed it is set again every other tick until the
     * night is skipped); with nothing remembered, enough sleepers make it remember the opposite of now.
     */
    public static void serverTick(Level level, BlockPos pos, BlockState state, DreamCatcherBlockEntity catcher) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        if (catcher.buffIfDay || catcher.buffIfNight) {
            boolean day = server.isBrightOutside();
            if (catcher.buffIfDay && day || catcher.buffIfNight && !day) {
                giveDreams(server, pos, catcher.getWeave(), day);
            }
            catcher.buffIfDay = false;
            catcher.buffIfNight = false;
            catcher.setChanged();
        }
        if (!catcher.buffIfDay && !catcher.buffIfNight && enoughAsleep(server.players(), Config.PERCENTAGE_OF_PLAYERS_SLEEPING_FOR_BUFF.get())) {
            catcher.buffIfDay = !server.isBrightOutside();
            catcher.buffIfNight = !catcher.buffIfDay;
            catcher.setChanged();
        }
    }

    /**
     * Legacy areAllPlayersAsleep: at least {@code percent}% of the players (rounded down, and at least one sleeper) are
     * lying in bed.
     */
    public static boolean enoughAsleep(List<? extends Player> players, int percent) {
        int needed = (int) Math.floor(0.01F * percent * players.size());
        for (Player player : players) {
            if (player.isSleeping() && --needed <= 0) {
                return true;
            }
        }
        return false;
    }

    /**
     * The players within reach of the catcher at {@code pos} get its weave's dream (or nightmare): those who slept by
     * night (it is now {@code day}) unless vampires, those who slept by day if vampires.
     */
    public static void giveDreams(ServerLevel level, BlockPos pos, DreamWeaveItem.Weave weave, boolean day) {
        boolean dream = true;
        boolean enhanced = false;
        for (BlockPos other : BlockPos.betweenClosed(pos.offset(-RADIUS, -RADIUS, -RADIUS), pos.offset(RADIUS, RADIUS, RADIUS))) {
            if (other.equals(pos)) {
                continue;
            }
            BlockState state = level.getBlockState(other);
            if (state.getBlock() instanceof DreamCatcherBlock) {
                DreamWeaveItem.Weave near = state.getValue(DreamCatcherBlock.WEAVE);
                dream &= near != DreamWeaveItem.Weave.NIGHTMARES;
                enhanced |= near == DreamWeaveItem.Weave.INTENSITY;
            }
        }
        AABB box = new AABB(pos).inflate(RADIUS);
        for (Player player : level.getEntitiesOfClass(Player.class, box)) {
            if (day != Vampirism.isVampire(player)) {
                apply(player, weave, dream, enhanced);
            }
        }
    }

    /**
     * Legacy DreamWeave.applyEffect: the dream effect, which an intensity weaver nearby lengthens by 2400 ticks for
     * saturation and otherwise strengthens by one level but shortens by 2400 ticks; or the nightmare effect, one level
     * stronger with intensity. A shortened dream that would last no time at all (intensity's own 300 ticks) is skipped,
     * where the legacy gave a negative duration that ended at once.
     */
    public static void apply(Player player, DreamWeaveItem.Weave weave, boolean dream, boolean enhanced) {
        if (dream) {
            boolean saturation = weave.dream.is(MobEffects.SATURATION);
            int duration = enhanced ? (saturation ? weave.duration + 2400 : weave.duration - 2400) : weave.duration;
            int amplifier = enhanced && !saturation ? weave.amplifier + 1 : weave.amplifier;
            if (duration > 0) {
                player.addEffect(new MobEffectInstance(weave.dream, duration, amplifier));
            }
        } else {
            player.addEffect(new MobEffectInstance(weave.nightmare, weave.duration, enhanced ? weave.amplifier + 1 : weave.amplifier));
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putBoolean("BuffIfDay", buffIfDay);
        output.putBoolean("BuffIfNight", buffIfNight);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        buffIfDay = input.getBooleanOr("BuffIfDay", false);
        buffIfNight = input.getBooleanOr("BuffIfNight", false);
    }
}
