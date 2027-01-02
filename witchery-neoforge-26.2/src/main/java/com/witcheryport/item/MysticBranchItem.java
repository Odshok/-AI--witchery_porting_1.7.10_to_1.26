package com.witcheryport.item;

import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.witcheryport.Witchery;
import com.witcheryport.infusion.BranchSymbols;
import com.witcheryport.infusion.BranchSymbols.Glyph;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Draws a symbol using the player's look direction while the branch is held. */
public final class MysticBranchItem extends PlaceOnAltarItem {
    private static final int USE_TICKS = 36_000;
    private static final float STROKE_ANGLE = 7.0F;
    private record Drawing(float pitch, float yaw, String strokes, @Nullable Glyph prepared) {
    }

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Witchery.MODID);
    private static final Supplier<AttachmentType<Drawing>> DRAWING = ATTACHMENTS.register("branch_drawing",
            () -> AttachmentType.builder(() -> new Drawing(0, 0, "", null))
                    .sync((holder, viewer) -> holder == viewer, ByteBufCodecs.stringUtf8(BranchSymbols.MAX_STROKES)
                            .map(strokes -> new Drawing(0, 0, strokes, null), Drawing::strokes))
                    .build());

    public static String drawnStrokes(Player player) {
        return player.getExistingData(DRAWING.get()).map(Drawing::strokes).orElse("");
    }

    public MysticBranchItem(Properties properties) {
        super(properties.stacksTo(1).rarity(Rarity.RARE).component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer) {
            player.setData(DRAWING.get(), new Drawing(player.getXRot(), player.getYRot(), "", null));
        }
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return USE_TICKS;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.BLOCK;
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (!(entity instanceof ServerPlayer player)) {
            return;
        }
        Drawing drawing = player.getExistingData(DRAWING.get()).orElse(null);
        if (drawing == null || drawing.prepared() != null || drawing.strokes().length() >= BranchSymbols.MAX_STROKES) {
            return;
        }
        float pitch = player.getXRot() - drawing.pitch();
        float yaw = Mth.wrapDegrees(player.getYRot() - drawing.yaw());
        char stroke = 0;
        if (pitch <= -STROKE_ANGLE) {
            stroke = 'U';
        } else if (pitch >= STROKE_ANGLE) {
            stroke = 'D';
        } else if (yaw >= STROKE_ANGLE) {
            stroke = 'R';
        } else if (yaw <= -STROKE_ANGLE) {
            stroke = 'L';
        }
        if (stroke != 0) {
            String strokes = drawing.strokes() + stroke;
            var prepared = BranchSymbols.find(strokes);
            player.setData(DRAWING.get(), new Drawing(player.getXRot(), player.getYRot(), strokes, prepared));
            if (prepared != null) {
                level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_HARP.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
            }
        }
    }

    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remaining) {
        if (!(entity instanceof ServerPlayer player)) {
            return false;
        }
        Drawing drawing = player.removeData(DRAWING.get());
        return BranchSymbols.cast(player, drawing == null ? null : drawing.prepared());
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (entity instanceof ServerPlayer player) {
            player.removeData(DRAWING.get());
        }
        return stack;
    }
}
