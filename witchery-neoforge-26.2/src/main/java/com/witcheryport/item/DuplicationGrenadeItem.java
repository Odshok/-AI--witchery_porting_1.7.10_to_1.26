package com.witcheryport.item;

import com.witcheryport.entity.DuplicationGrenade;

import net.minecraft.core.Direction;
import net.minecraft.core.Position;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileItem;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.Level;

public final class DuplicationGrenadeItem extends Item implements ProjectileItem {
    public DuplicationGrenadeItem(Properties properties) {
        super(properties.stacksTo(16).rarity(Rarity.UNCOMMON).component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true));
    }

    /** A mirror binds the shell to the player imprint. The binding follows the item when traded or dispensed. */
    public static void bind(ItemStack grenade, Player player) {
        grenade.set(DataComponents.PROFILE, ResolvableProfile.createResolved(player.getGameProfile()));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level instanceof ServerLevel server) {
            ItemStack held = player.getItemInHand(hand);
            ItemStack carried = held.copyWithCount(1);
            if (!carried.has(DataComponents.PROFILE)) bind(carried, player);
            DuplicationGrenade grenade = new DuplicationGrenade(server, player, carried);
            grenade.shootFromRotation(player, player.getXRot(), player.getYRot(), -20.0F, 0.75F, 1.0F);
            if (!server.addFreshEntity(grenade)) return InteractionResult.FAIL;
            held.consume(1, player);
            server.playSound(null, player.blockPosition(), SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 0.5F, 1.0F);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public Projectile asProjectile(Level level, Position position, ItemStack stack, Direction direction) {
        return new DuplicationGrenade(level, position, stack);
    }

    @Override
    public DispenseConfig createDispenseConfig() {
        return DispenseConfig.builder().power(0.75F).build();
    }
}
