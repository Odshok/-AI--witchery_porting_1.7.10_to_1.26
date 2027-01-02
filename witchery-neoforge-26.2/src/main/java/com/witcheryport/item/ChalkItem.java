package com.witcheryport.item;

import java.util.function.Supplier;

import com.witcheryport.block.CircleBlock;
import com.witcheryport.block.GlyphBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import com.witcheryport.registry.WitcherySounds;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Chalk for drawing ritual circles. Right-click the top of a block to draw a glyph on it, or on an existing glyph to
 * change it to this chalk's kind (or just redraw it in a new variant). The heart chalk places the circle block.
 */
public class ChalkItem extends Item {
    public static final int DURABILITY = 64;
    private static final SoundEvent DRAW = WitcherySounds.event("random.chalk");

    private final Supplier<Block> glyph;

    public ChalkItem(Supplier<Block> glyph, Properties properties) {
        super(properties.durability(DURABILITY));
        this.glyph = glyph;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos clicked = context.getClickedPos();
        boolean drawn = drawGlyph(level, clicked, context.getClickedFace(), glyph.get());
        if (drawn) {
            if (!level.isClientSide()) {
                level.playSound(null, clicked, DRAW, SoundSource.BLOCKS, 1.0F, 1.0F);
                if (context.getPlayer() != null) {
                    context.getItemInHand().hurtAndBreak(1, context.getPlayer(), EquipmentSlot.MAINHAND);
                }
            }
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    /** Draws {@code block} on the clicked spot; returns whether chalk was used. */
    public static boolean drawGlyph(Level level, BlockPos clicked, Direction face, Block block) {
        BlockState existing = level.getBlockState(clicked);
        boolean isCircle = block instanceof CircleBlock;
        if (!isCircle && block instanceof GlyphBlock glyphBlock) {
            if (existing.getBlock() instanceof GlyphBlock) {
                // redraw an existing glyph, turning it into this kind
                if (!level.isClientSide()) {
                    level.setBlock(clicked, glyphBlock.randomVariant(level.getRandom()), 3);
                }
                return true;
            }
            BlockPos above = clicked.above();
            BlockState place = glyphBlock.randomVariant(level.getRandom());
            if (face == Direction.UP && level.getBlockState(above).canBeReplaced() && place.canSurvive(level, above)) {
                if (!level.isClientSide()) {
                    level.setBlock(above, place, 3);
                }
                return true;
            }
            return false;
        }
        if (isCircle && !existing.is(block)) {
            BlockPos above = clicked.above();
            BlockState place = block.defaultBlockState();
            if (face == Direction.UP && level.getBlockState(above).canBeReplaced() && place.canSurvive(level, above)) {
                if (!level.isClientSide()) {
                    level.setBlock(above, place, 3);
                }
                return true;
            }
        }
        return false;
    }
}
