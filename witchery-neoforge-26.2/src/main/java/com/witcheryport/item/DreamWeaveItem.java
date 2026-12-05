package com.witcheryport.item;

import java.util.Locale;

import org.jspecify.annotations.Nullable;

import com.witcheryport.block.DreamCatcherBlock;
import com.witcheryport.registry.WitcheryBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;

/**
 * A dream weaver (legacy ItemGeneral.DreamWeave subitems): hung on the side of a block it becomes a dream catcher,
 * which gives the players sleeping nearby the weave's dream effect, or its nightmare effect when a weaver of
 * nightmares hangs close by.
 */
public class DreamWeaveItem extends Item {
    /** The five weaves, with the legacy weave ids, effects, durations (ticks) and amplifiers. */
    public enum Weave implements StringRepresentable {
        MOVE_FAST(0, "ingredient_weavemovefast", MobEffects.SPEED, MobEffects.SLOWNESS, 7200, 0),
        DIG_FAST(1, "ingredient_weavedigfast", MobEffects.HASTE, MobEffects.MINING_FATIGUE, 7200, 0),
        SATURATION(2, "ingredient_weavesaturation", MobEffects.SATURATION, MobEffects.HUNGER, 4800, 0),
        NIGHTMARES(3, "ingredient_weavenightmares", MobEffects.WEAKNESS, MobEffects.BLINDNESS, 1200, 0),
        INTENSITY(4, "ingredient_weaveintensity", MobEffects.NIGHT_VISION, MobEffects.BLINDNESS, 300, 0);

        public final int legacyId;
        public final String item;
        public final Holder<MobEffect> dream;
        public final Holder<MobEffect> nightmare;
        public final int duration;
        public final int amplifier;

        Weave(int legacyId, String item, Holder<MobEffect> dream, Holder<MobEffect> nightmare, int duration, int amplifier) {
            this.legacyId = legacyId;
            this.item = item;
            this.dream = dream;
            this.nightmare = nightmare;
            this.duration = duration;
            this.amplifier = amplifier;
        }

        public static @Nullable Weave byItem(String item) {
            for (Weave weave : values()) {
                if (weave.item.equals(item)) {
                    return weave;
                }
            }
            return null;
        }

        /** The block state value: move_fast, dig_fast, saturation, nightmares, intensity. */
        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private final Weave weave;

    public DreamWeaveItem(Weave weave, Properties properties) {
        super(properties);
        this.weave = weave;
    }

    public Weave getWeave() {
        return weave;
    }

    /**
     * Legacy placeDreamCatcher: on the side of a solid block the weave becomes a dream catcher in front of it. The top
     * of a block is accepted but nothing happens (as in legacy); the bottom is refused.
     */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        Direction face = context.getClickedFace();
        if (face == Direction.DOWN) {
            return InteractionResult.PASS;
        }
        if (face == Direction.UP) {
            return InteractionResult.SUCCESS;
        }
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos().relative(face);
        Player player = context.getPlayer();
        ItemStack stack = context.getItemInHand();
        BlockState state = place(level, pos, face, weave);
        if (state == null || player != null && !player.mayUseItemAt(pos, face, stack)) {
            return InteractionResult.FAIL;
        }
        if (!level.isClientSide()) {
            level.setBlock(pos, state, Block.UPDATE_ALL);
            level.gameEvent(GameEvent.BLOCK_PLACE, pos, GameEvent.Context.of(player, state));
            var sound = state.getSoundType();
            level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);
            stack.consume(1, player);
        }
        return InteractionResult.SUCCESS;
    }

    /** The dream catcher state for a weave hung at {@code pos} facing {@code face}, or null when it cannot hang there. */
    public static @Nullable BlockState place(Level level, BlockPos pos, Direction face, Weave weave) {
        Block block = WitcheryBlocks.ALL.get("dreamcatcher").get();
        BlockState state = block.defaultBlockState().setValue(DreamCatcherBlock.FACING, face).setValue(DreamCatcherBlock.WEAVE, weave);
        return level.getBlockState(pos).canBeReplaced() && state.canSurvive(level, pos) ? state : null;
    }
}
