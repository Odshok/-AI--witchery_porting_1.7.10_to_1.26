package com.witcheryport.item;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.witcheryport.menu.BrewBagMenu;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;

/**
 * The brew bag (legacy ItemBrewBag): eight throwable brews. Sneak and use it to open it; hold use and flick the view in one
 * of eight directions (up, down, left, right or a diagonal) to pick a brew, and let go to throw it.
 */
public class BrewBagItem extends Item {
    public static final int SLOTS = 8;
    private static final float ORTHOGONAL = 7.0F;
    private static final float DIAGONAL = 3.5F;
    /** Legacy StrokeSet.Stroke.STROKE_TO_INDEX: stroke 0 up, 1 down, 2 left, 3 right, 4..7 the diagonals. */
    private static final int[] STROKE_TO_INDEX = {0, 4, 2, 6, 1, 5, 7, 3};

    private record Gesture(float pitch, float yaw, int index) {
    }

    private static final Map<UUID, Gesture> GESTURES = new HashMap<>();

    public BrewBagItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    /** Whether a stack can go in the bag: a kettle brew that is thrown, or a splash brew from the cauldron. */
    public static boolean isBrew(ItemStack stack) {
        return stack.getItem() instanceof BrewItem || stack.getItem() instanceof BrewBottleItem && BrewBottleItem.isSplash(stack);
    }

    public static NonNullList<ItemStack> contents(ItemStack bag) {
        NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
        bag.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(items);
        return items;
    }

    public static void store(ItemStack bag, NonNullList<ItemStack> items) {
        bag.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 36000;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.BOW;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack bag = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            if (player instanceof ServerPlayer server) {
                server.openMenu(new SimpleMenuProvider((id, inventory, p) -> new BrewBagMenu(id, inventory, hand), bag.getHoverName()));
            }
            return InteractionResult.SUCCESS;
        }
        GESTURES.put(player.getUUID(), new Gesture(player.getXRot(), player.getYHeadRot(), -1));
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    /** The first stroke of the view while the bag is held picks the brew. */
    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack bag, int remaining) {
        if (level.isClientSide() || !(entity instanceof Player player)) {
            return;
        }
        Gesture gesture = GESTURES.get(player.getUUID());
        if (gesture == null || gesture.index() >= 0) {
            return;
        }
        int stroke = strokeFor(gesture.pitch() - player.getXRot(), gesture.yaw() - player.getYHeadRot());
        if (stroke >= 0) {
            int index = STROKE_TO_INDEX[stroke];
            if (contents(bag).get(index).isEmpty()) {
                GESTURES.put(player.getUUID(), new Gesture(player.getXRot(), player.getYHeadRot(), -1));
            } else {
                GESTURES.put(player.getUUID(), new Gesture(gesture.pitch(), gesture.yaw(), index));
                level.playSound(null, player.blockPosition(), SoundEvents.BUNDLE_INSERT, SoundSource.PLAYERS, 0.5F, 1.2F);
            }
        }
    }

    /** Legacy ItemBrewBag.onUsingTick thresholds: 3.5 degrees both ways for a diagonal, 7 for a straight stroke. */
    public static int strokeFor(float pitchDiff, float yawDiff) {
        if (pitchDiff >= DIAGONAL && yawDiff <= -DIAGONAL) {
            return 4;
        } else if (pitchDiff >= DIAGONAL && yawDiff >= DIAGONAL) {
            return 6;
        } else if (pitchDiff <= -DIAGONAL && yawDiff <= -DIAGONAL) {
            return 7;
        } else if (pitchDiff <= -DIAGONAL && yawDiff >= DIAGONAL) {
            return 5;
        } else if (pitchDiff >= ORTHOGONAL) {
            return 0;
        } else if (pitchDiff <= -ORTHOGONAL) {
            return 1;
        } else if (yawDiff <= -ORTHOGONAL) {
            return 2;
        } else if (yawDiff >= ORTHOGONAL) {
            return 3;
        }
        return -1;
    }

    @Override
    public boolean releaseUsing(ItemStack bag, Level level, LivingEntity entity, int remaining) {
        if (!(entity instanceof Player player) || level.isClientSide()) {
            return false;
        }
        Gesture gesture = GESTURES.remove(player.getUUID());
        if (gesture == null || player.isShiftKeyDown()) {
            return false;
        }
        if (gesture.index() < 0) {
            if (player instanceof ServerPlayer server) {
                server.sendSystemMessage(Component.translatable("witchery.infuse.branch.unknownsymbol"), true);
            }
            level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_SNARE.value(), SoundSource.PLAYERS, 0.5F, 1.0F);
            return false;
        }
        return throwFrom(bag, (ServerLevel) level, player, gesture.index());
    }

    /** Throws the brew in the slot, as if thrown by hand. */
    public static boolean throwFrom(ItemStack bag, ServerLevel level, Player player, int index) {
        NonNullList<ItemStack> items = contents(bag);
        ItemStack brew = items.get(index);
        if (brew.isEmpty() || !BrewBottleItem.launch(level, player, brew)) {
            return false;
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SPLASH_POTION_THROW, SoundSource.PLAYERS, 0.5F,
                0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
        if (!player.isCreative()) {
            brew.shrink(1);
        }
        store(bag, items);
        return true;
    }
}
