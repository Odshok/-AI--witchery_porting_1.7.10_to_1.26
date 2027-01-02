package com.witcheryport.infusion;

import com.witcheryport.brew.BrewData;
import com.witcheryport.brew.Brewing;
import com.witcheryport.entity.ThrownBrew;
import com.witcheryport.item.LeonardsUrnItem;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryEffects;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** Leonard symbols 43–46 use the corresponding slot of the first urn in the caster's inventory. */
record LeonardUrnSpell(int slot) implements BranchSymbols.Effect {
    private ItemStack findBrew(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack urn = inventory.getItem(i);
            if (!urn.isEmpty() && urn.getItem() instanceof LeonardsUrnItem) {
                if (slot >= LeonardsUrnItem.capacity(urn)) {
                    return ItemStack.EMPTY;
                }
                ItemStack brew = LeonardsUrnItem.contents(urn).get(slot);
                return LeonardsUrnItem.isBrew(brew) ? brew : ItemStack.EMPTY;
            }
        }
        return ItemStack.EMPTY;
    }

    boolean hasBrew(ServerPlayer player) { return !findBrew(player).isEmpty(); }

    @Override
    public int cost(ServerPlayer player) {
        ItemStack brew = findBrew(player);
        if (brew.isEmpty()) {
            return 5;
        }
        var data = brew.getOrDefault(WitcheryComponents.BREW.get(), BrewData.EMPTY);
        int used = Brewing.levels(data.items()).used();
        var worship = player.getEffect(WitcheryEffects.ALL.get("worship"));
        if (worship == null) {
            used *= 2;
        } else if (worship.getAmplifier() == 0) {
            used += (used + 1) / 2;
        }
        return Math.max(4, used);
    }

    @Override
    public boolean cast(ServerPlayer player, int paidCharges) {
        ItemStack brew = findBrew(player);
        var level = player.level();
        if (brew.isEmpty()) {
            return false;
        }
        ItemStack projectileBrew = brew.copyWithCount(1);
        ThrownBrew projectile = new ThrownBrew(level, player, projectileBrew);
        projectile.setNoGravity(true);
        projectile.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 4.0F, 0.0F);
        if (!level.addFreshEntity(projectile)) {
            if (paidCharges > 0) {
                Infusions.recharge(player, paidCharges);
            }
            return false;
        }
        projectile.applyOnProjectileSpawned(level, projectileBrew);
        level.playSound(null, player.blockPosition(), SoundEvents.GHAST_SHOOT, SoundSource.PLAYERS, 1.0F, 1.0F);
        return true;
    }
}
