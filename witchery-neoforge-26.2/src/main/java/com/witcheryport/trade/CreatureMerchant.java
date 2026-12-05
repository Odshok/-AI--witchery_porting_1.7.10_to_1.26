package com.witcheryport.trade;

import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.witcheryport.Witchery;
import com.witcheryport.entity.Demon;
import com.witcheryport.item.PolynesiaCharmItem;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** A mob's saved stock and its current server-side trading session. */
public final class CreatureMerchant implements Merchant {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Witchery.MODID);
    private static final Supplier<AttachmentType<MerchantOffers>> STOCK = ATTACHMENTS.register("creature_shop_stock",
            () -> AttachmentType.builder(MerchantOffers::new).serialize(MerchantOffers.CODEC.fieldOf("stock")).build());
    private static final Supplier<AttachmentType<Optional<CreatureMerchant>>> ACTIVE = ATTACHMENTS.register("creature_shop_session",
            () -> AttachmentType.<Optional<CreatureMerchant>>builder(Optional::empty).build());
    public static final double REACH = 5.0;

    private final Mob creature;
    private final MerchantOffers stock;
    private final MerchantOffers offers;
    private final ItemStack discountCharm;
    private @Nullable Player customer;

    private CreatureMerchant(Mob creature, ServerPlayer player) {
        this.creature = creature;
        this.customer = player;
        this.stock = creature.getExistingData(STOCK).orElseGet(() -> {
            MerchantOffers generated = creature instanceof Demon ? CreatureOffers.demon(creature) : CreatureOffers.animal(creature);
            creature.setData(STOCK, generated);
            return generated;
        });
        ItemStack held = player.getMainHandItem();
        this.discountCharm = creature instanceof Demon && PolynesiaCharmItem.isDevilsTongue(held) ? held : ItemStack.EMPTY;
        if (discountCharm.isEmpty()) {
            this.offers = stock;
        } else {
            this.offers = stock.copy();
            for (MerchantOffer offer : offers) {
                ItemStack payment = offer.getBaseCostA();
                int discount = payment.is(Items.GOLD_INGOT) ? 5 : payment.is(Items.EMERALD) ? 2 : payment.is(Items.DIAMOND) ? 0 : 1;
                offer.setSpecialPriceDiff(-discount);
            }
        }
    }

    public static boolean open(Mob creature, ServerPlayer player) {
        if (!canReach(creature, player) || isTrading(creature)) {
            return false;
        }
        CreatureMerchant merchant = new CreatureMerchant(creature, player);
        if (merchant.offers.isEmpty()) {
            return false;
        }
        creature.setData(ACTIVE, Optional.of(merchant));
        OptionalInt id = player.openMenu(new SimpleMenuProvider(
                (containerId, inventory, viewer) -> new CreatureMerchantMenu(containerId, inventory, merchant), creature.getDisplayName()));
        if (id.isEmpty()) {
            merchant.setTradingPlayer(null);
            return false;
        }
        player.sendMerchantOffers(id.getAsInt(), merchant.offers, 1, 0, false, false);
        creature.playAmbientSound();
        return true;
    }

    public static boolean isTrading(Mob creature) {
        CreatureMerchant session = creature.getData(ACTIVE).orElse(null);
        return session != null && session.customer != null && session.stillValid(session.customer);
    }

    public static boolean hasStock(Mob creature) {
        return creature.hasData(STOCK);
    }

    public static void markStockEmpty(Mob creature) {
        creature.setData(STOCK, new MerchantOffers());
    }

    public static boolean canReach(Mob creature, Player player) {
        return creature.isAlive() && player.isAlive() && !player.isSpectator() && player.level() == creature.level()
                && creature.getBoundingBox().distanceToSqr(player.getEyePosition()) <= REACH * REACH
                && player.hasLineOfSight(creature);
    }

    @Override
    public boolean stillValid(Player player) {
        return player == customer && player instanceof ServerPlayer serverPlayer && !serverPlayer.hasDisconnected()
                && canReach(creature, player)
                && (creature instanceof Demon || PolynesiaCharmItem.canCharm(creature, player))
                && (offers == stock || !discountCharm.isEmpty() && player.getMainHandItem() == discountCharm);
    }

    @Override
    public void setTradingPlayer(@Nullable Player player) {
        customer = player;
        if (player == null && creature.getData(ACTIVE).orElse(null) == this) {
            creature.removeData(ACTIVE);
        }
    }

    @Override
    public @Nullable Player getTradingPlayer() {
        return customer;
    }

    @Override
    public MerchantOffers getOffers() {
        return offers;
    }

    @Override
    public void notifyTrade(MerchantOffer offer) {
        offer.increaseUses();
        if (offers != stock) {
            stock.get(offers.indexOf(offer)).increaseUses();
            if (customer != null) {
                discountCharm.hurtAndBreak(5, customer, InteractionHand.MAIN_HAND);
            }
        }
        if (creature instanceof Demon demon) {
            demon.onBargain(offer.getBaseCostA());
        } else {
            creature.playAmbientSound();
        }
    }

    @Override
    public void notifyTradeUpdated(ItemStack stack) {
        // The stock is finite. Trade sounds are played when a deal completes.
    }

    @Override
    public void overrideOffers(MerchantOffers offers) {
        // The client receives its own copy through the vanilla merchant packet.
    }

    @Override
    public int getVillagerXp() {
        return 0;
    }

    @Override
    public void overrideXp(int xp) {
        // Creature trades do not use villager progression.
    }

    @Override
    public boolean showProgressBar() {
        return false;
    }

    @Override
    public SoundEvent getNotifyTradeSound() {
        return SoundEvents.VILLAGER_YES;
    }

    @Override
    public boolean isClientSide() {
        return false;
    }

    private static final class CreatureMerchantMenu extends MerchantMenu {
        CreatureMerchantMenu(int id, Inventory inventory, CreatureMerchant merchant) {
            super(id, inventory, merchant);
        }

        @Override
        public ItemStack quickMoveStack(Player player, int slotIndex) {
            if (!stillValid(player)) {
                return ItemStack.EMPTY;
            }
            if (slotIndex != RESULT_SLOT) {
                return super.quickMoveStack(player, slotIndex);
            }
            // Vanilla's result quick-move casts Merchant to Entity to play its sound.
            // Our adapter plays the mob's sound in notifyTrade and only takes a complete result.
            Slot resultSlot = getSlot(RESULT_SLOT);
            ItemStack result = resultSlot.getItem().copy();
            if (result.isEmpty() || !fitsInInventory(result)) {
                return ItemStack.EMPTY;
            }
            ItemStack taken = resultSlot.remove(result.getCount());
            moveItemStackTo(taken, RESULT_SLOT + 1, slots.size(), true);
            resultSlot.onTake(player, result);
            return result;
        }

        private boolean fitsInInventory(ItemStack result) {
            int remaining = result.getCount();
            int largestEmptySlot = 0;
            for (int index = RESULT_SLOT + 1; index < slots.size(); index++) {
                Slot slot = getSlot(index);
                ItemStack existing = slot.getItem();
                if (existing.isEmpty() && slot.mayPlace(result)) {
                    largestEmptySlot = Math.max(largestEmptySlot, slot.getMaxStackSize(result));
                } else if (ItemStack.isSameItemSameComponents(existing, result)) {
                    remaining -= Math.max(0, slot.getMaxStackSize(result) - existing.getCount());
                }
            }
            return remaining <= largestEmptySlot;
        }
    }
}
