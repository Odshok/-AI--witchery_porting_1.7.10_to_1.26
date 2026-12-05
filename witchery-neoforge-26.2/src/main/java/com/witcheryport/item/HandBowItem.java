package com.witcheryport.item;

import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import com.witcheryport.entity.BoltProjectile;
import com.witcheryport.entity.BoltProjectile.Kind;
import com.witcheryport.infusion.Infusions;
import com.witcheryport.poppet.Poppets;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.vampire.Vampirism;
import com.witcheryport.werewolf.WerewolfPlayer;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;

/** Crouch and hold to load or change ammunition, then release a normal use to fire. */
public final class HandBowItem extends Item {
    private enum Ammo {
        WOODEN("ingredient_boltstake", Kind.WOODEN),
        NULLIFYING("ingredient_boltantimagic", Kind.NULLIFYING),
        HOLY("ingredient_boltholy", Kind.HOLY),
        SPLITTING("ingredient_boltsplitting", Kind.WOODEN),
        SILVER("ingredient_boltsilver", Kind.SILVER);

        private static final Ammo[] CYCLE = values();
        private final String itemId;
        private final Kind kind;

        Ammo(String itemId, Kind kind) {
            this.itemId = itemId;
            this.kind = kind;
        }

        private Item item() {
            return WitcheryItems.ALL.get(itemId).get();
        }

        private static @Nullable Ammo read(ItemStack bow, String key) {
            CustomData data = bow.get(DataComponents.CUSTOM_DATA);
            if (data == null) return null;
            int index = data.copyTag().getIntOr(key, 0) - 1;
            return index >= 0 && index < CYCLE.length ? CYCLE[index] : null;
        }
    }

    private static final String LOADED = "WITCBoltTypeCurrent";
    private static final String PREFERRED = "WITCBoltTypePreferred";
    private static final int LOAD_TICKS = 10;
    private static final int CRITICAL_TICKS = 20;
    private static final SoundEvent CLICK = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("witchery", "random.click"));
    private static final SoundEvent WIND_UP = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("witchery", "random.wind_up"));

    public HandBowItem(Properties properties) {
        super(properties.durability(768).enchantable(1));
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.BOW;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (WerewolfPlayer.isBeast(player) || Vampirism.isBat(player)
                || !player.isShiftKeyDown() && Ammo.read(player.getItemInHand(hand), LOADED) == null) {
            return InteractionResult.PASS;
        }
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack bow, int remaining) {
        int elapsed = getUseDuration(bow, user) - remaining;
        if (level instanceof ServerLevel server && user instanceof Player player && player.isShiftKeyDown()
                && (elapsed == 5 || elapsed == 10 || elapsed == 15) && findAmmo(player, bow) != null) {
            server.playSound(null, player.blockPosition(), CLICK, SoundSource.PLAYERS, 0.6F, 1.0F);
        }
    }

    @Override
    public boolean releaseUsing(ItemStack bow, Level level, LivingEntity user, int timeLeft) {
        if (!(level instanceof ServerLevel server) || !(user instanceof Player player)
                || WerewolfPlayer.isBeast(player) || Vampirism.isBat(player)) {
            return false;
        }
        int elapsed = getUseDuration(bow, user) - timeLeft;
        Ammo loaded = Ammo.read(bow, LOADED);
        if (player.isShiftKeyDown() && elapsed >= LOAD_TICKS) {
            return load(server, player, bow, loaded);
        }
        return loaded != null && fire(server, player, bow, loaded, elapsed >= CRITICAL_TICKS);
    }

    private static @Nullable Ammo findAmmo(Player player, ItemStack bow) {
        Ammo loaded = Ammo.read(bow, LOADED);
        Ammo preferred = Ammo.read(bow, PREFERRED);
        int start = loaded != null ? (loaded.ordinal() + 1) % Ammo.CYCLE.length : preferred == null ? 0 : preferred.ordinal();
        for (int i = 0; i < Ammo.CYCLE.length; i++) {
            Ammo candidate = Ammo.CYCLE[(start + i) % Ammo.CYCLE.length];
            if (candidate != loaded && !findStack(player.getInventory(), candidate).isEmpty()) return candidate;
        }
        return null;
    }

    private static ItemStack findStack(Inventory inventory, Ammo ammo) {
        Item item = ammo.item();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(item)) return stack;
        }
        return ItemStack.EMPTY;
    }

    private static boolean load(ServerLevel level, Player player, ItemStack bow, @Nullable Ammo old) {
        Ammo next = findAmmo(player, bow);
        if (next == null) return false;
        Inventory inventory = player.getInventory();
        if (!player.hasInfiniteMaterials()) {
            findStack(inventory, next).shrink(1);
            if (old != null) inventory.placeItemBackInInventory(new ItemStack(old.item()));
        }
        CustomData.update(DataComponents.CUSTOM_DATA, bow, data -> {
            data.putInt(LOADED, next.ordinal() + 1);
            if (old != null) data.putInt(PREFERRED, next.ordinal() + 1);
        });
        inventory.setChanged();
        level.playSound(null, player.blockPosition(), WIND_UP, SoundSource.PLAYERS, 1.0F, 1.0F);
        return true;
    }

    private static boolean fire(ServerLevel level, Player player, ItemStack bow, Ammo ammo, boolean critical) {
        boolean nullifying = ammo == Ammo.NULLIFYING;
        boolean powered = nullifying && Poppets.isFullHunterSetWorn(player, false);
        Kind kind = powered ? Kind.POWERED_NULLIFYING : ammo.kind;
        var infinity = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.INFINITY);
        boolean retain = EnchantmentHelper.getItemEnchantmentLevel(infinity, bow) > 0 && player.getRandom().nextFloat() < 0.25F;
        boolean splitting = ammo == Ammo.SPLITTING;
        float power = critical ? 1.0F : 0.95F * 2.95F / 3.0F;
        boolean spawned = false;
        int spread = splitting ? 20 : 0;
        for (int offset = -spread; offset <= spread; offset += 20) {
            BoltProjectile bolt = new BoltProjectile(level, player, kind, nullifying ? ItemStack.EMPTY : bow);
            bolt.setBaseDamage(splitting ? 1.0 : 2.0);
            bolt.setCritArrow(critical);
            bolt.pickup = retain || player.hasInfiniteMaterials() ? AbstractArrow.Pickup.DISALLOWED : AbstractArrow.Pickup.ALLOWED;
            bolt.shootFromRotation(player, player.getXRot(), player.getYRot() + offset, 0.0F, power * 2, 1.0F);
            if (level.addFreshEntity(bolt)) {
                spawned = true;
                bolt.applyOnProjectileSpawned(level, kind.recover());
            }
        }
        if (!spawned) return false;
        if (powered) Infusions.drain(player, 1.0F);
        if (!retain) CustomData.update(DataComponents.CUSTOM_DATA, bow, data -> data.remove(LOADED));
        bow.hurtAndBreak(2, player, player.getUsedItemHand());
        player.getInventory().setChanged();
        level.playSound(null, player.blockPosition(), SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1.0F,
                1.0F / (player.getRandom().nextFloat() * 0.4F + 1.2F) + power * 0.5F);
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
        Ammo loaded = Ammo.read(stack, LOADED);
        lines.accept(Component.translatable(loaded == null ? "item.witchery.handbow.unloaded" : "item.witchery.handbow.loaded",
                loaded == null ? Component.empty() : new ItemStack(loaded.item()).getHoverName()));
    }
}
