package com.witcheryport.poppet;

import org.jspecify.annotations.Nullable;

import com.witcheryport.Config;
import com.witcheryport.Witchery;
import com.witcheryport.block.entity.PoppetShelfBlockEntity;
import com.witcheryport.infusion.FetishEffect;
import com.witcheryport.item.HunterClothes;
import com.witcheryport.item.PoppetItem;
import com.witcheryport.item.Taglocks;
import com.witcheryport.registry.WitcheryDimensions;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Finding the poppet that protects a player (legacy ItemPoppet.findBoundPoppetInWorld): first in the player's own
 * inventory, then on every poppet shelf of the allowed dimensions. The poppet found is spent at once.
 */
public final class Poppets {
    private Poppets() {
    }

    /** Shorthand for the common search: any poppet of this type bound to the player, from inventory or shelf. */
    public static @Nullable ItemStack find(PoppetItem.Type type, Player player, int damage) {
        return find(type, player, damage, false, false);
    }

    /**
     * Finds a poppet of {@code type} bound to {@code player} and spends it (whole, or {@code damage} for a poppet that
     * wears down). {@code needsSecond}: the poppet must also hold a second taglock (vampiric). {@code onlyBoosted}: only
     * poppets the player carries count, and only while a fetish of enhanced poppets is near (legacy onlyBoosted).
     * Returns the poppet (a copy taken before spending when it broke) or null. A full set of hunter clothes stops
     * every poppet of the wearer.
     */
    public static @Nullable ItemStack find(PoppetItem.Type type, Player player, int damage, boolean needsSecond, boolean onlyBoosted) {
        if (isFullHunterSetWorn(player, false)) {
            return null;
        }
        ItemStack found = findIn(player.getInventory(), type, player, damage, needsSecond, onlyBoosted);
        if (found != null || onlyBoosted || !(player.level() instanceof ServerLevel own)) {
            return found;
        }
        for (ServerLevel level : own.getServer().getAllLevels()) {
            if (!shelvesCount(level)) {
                continue;
            }
            PoppetShelves shelves = PoppetShelves.get(level);
            for (BlockPos pos : shelves.list()) {
                if (!level.isLoaded(pos)) {
                    continue;
                }
                if (!(level.getBlockEntity(pos) instanceof PoppetShelfBlockEntity shelf)) {
                    shelves.remove(pos);
                    continue;
                }
                found = findIn(shelf, type, player, damage, needsSecond, false);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static boolean matches(ItemStack stack, PoppetItem.Type type, Player player, boolean needsSecond) {
        return PoppetItem.is(stack, type) && Taglocks.isBoundTo(stack, player, 1) && (!needsSecond || Taglocks.has(stack, 2));
    }

    private static @Nullable ItemStack findIn(Container container, PoppetItem.Type type, Player player, int damage, boolean needsSecond, boolean onlyBoosted) {
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (!matches(stack, type, player, needsSecond)) {
                continue;
            }
            if (onlyBoosted && !isEnhanced(player)) {
                return null;
            }
            ItemStack before = stack.copy();
            boolean gone = PoppetItem.spend(stack, damage);
            if (gone) {
                container.setItem(slot, ItemStack.EMPTY);
            }
            container.setChanged();
            return gone ? before : stack;
        }
        return null;
    }

    /** Wear an anti-voodoo poppet takes, and a voodoo poppet that it turns away, per blow (legacy ITEM_DAMAGE). */
    public static final int VOODOO_PROTECTION_DAMAGE = 350;

    /**
     * Whether the target's anti-voodoo poppets turn black magic away (legacy ItemPoppet.voodooProtectionActivated with a
     * strength): a strength of N needs N protections in a row, each wearing an anti-voodoo poppet by 350; lightning
     * strikes the attacker on the last one. Next to a fetish of enhanced poppets one protection is always enough.
     */
    public static boolean voodooProtection(@Nullable Player attacker, @Nullable ItemStack voodoo, LivingEntity target, int strength) {
        if (strength <= 1 || target instanceof Player player && isEnhanced(player)) {
            return voodooProtection(attacker, voodoo, target, true, false);
        }
        for (int i = 1; i <= strength; i++) {
            if (!voodooProtection(attacker, voodoo, target, i == strength, false)) {
                return false;
            }
        }
        return true;
    }

    /** One protection: only players carry anti-voodoo poppets. The attacking voodoo poppet is worn by 350 too. */
    public static boolean voodooProtection(@Nullable Player attacker, @Nullable ItemStack voodoo, LivingEntity target, boolean lightning, boolean onlyBoosted) {
        if (!(target instanceof Player player) || find(PoppetItem.Type.ANTI_VOODOO, player, VOODOO_PROTECTION_DAMAGE, false, onlyBoosted) == null) {
            return false;
        }
        if (attacker != null && voodoo != null) {
            PoppetItem.addDamage(voodoo, VOODOO_PROTECTION_DAMAGE);
        }
        if (lightning) {
            strikeWithLightning(attacker);
        }
        return true;
    }

    /** Lightning strikes where the player stands (the punishment of an attacker whose black magic was turned away). */
    public static void strikeWithLightning(@Nullable Player player) {
        if (player != null && player.level() instanceof ServerLevel level) {
            net.minecraft.world.entity.LightningBolt bolt = net.minecraft.world.entity.EntityTypes.LIGHTNING_BOLT.create(level,
                    net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
            if (bolt != null) {
                bolt.snapTo(player.getX(), player.getY(), player.getZ(), 0.0F, 0.0F);
                level.addFreshEntity(bolt);
            }
        }
    }

    /** Hunter clothes turn magic away one time in four (legacy ItemHunterClothes.isMagicalProtectionActive). */
    public static boolean hunterMagicProtection(LivingEntity entity) {
        return entity != null && isFullHunterSetWorn(entity, false) && entity.getRandom().nextDouble() < 0.25;
    }

    /** Shelves of this level protect: the vanilla dimensions and the spirit world, or any with the restriction off. */
    public static boolean shelvesCount(Level level) {
        if (!Config.RESTRICT_POPPET_SHELVES_TO_VANILLA_AND_SPIRIT_DIMENSIONS.getAsBoolean()) {
            return true;
        }
        ResourceKey<Level> key = level.dimension();
        return key == Level.OVERWORLD || key == Level.NETHER || key == Level.END || key == WitcheryDimensions.SPIRIT_WORLD;
    }

    /** A fetish of enhanced poppets is near the player. */
    public static boolean isEnhanced(Player player) {
        return FetishEffect.POPPET_ENHANCEMENT.isNearTo(player);
    }

    /**
     * All four hunter pieces are worn; garlicked armor also counts as silvered.
     */
    public static boolean isFullHunterSetWorn(LivingEntity entity, boolean silvered) {
        return HunterClothes.isFullSet(entity, silvered);
    }

    /** Legacy hunter clothes turn away curses 90% of the time when the full set is worn. */
    public static boolean hunterCurseProtection(LivingEntity entity) {
        return entity != null && isFullHunterSetWorn(entity, false) && entity.getRandom().nextDouble() < 0.90;
    }
}
