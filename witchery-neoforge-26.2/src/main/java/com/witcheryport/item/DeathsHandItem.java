package com.witcheryport.item;

import com.witcheryport.Witchery;
import com.witcheryport.entity.SummonedUndead;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.jspecify.annotations.Nullable;

/** Death's hand delivers a spectral touch. The three pieces of Death's clothing unlock the scythe. */
@EventBusSubscriber(modid = Witchery.MODID)
public final class DeathsHandItem extends Item {
    private static final Identifier SCYTHE_MODEL = Identifier.fromNamespaceAndPath(Witchery.MODID, "deaths_scythe");

    public DeathsHandItem(Item.Properties properties) {
        super(properties.stacksTo(1).rarity(Rarity.EPIC));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!wearsSet(player)) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel server) {
            ItemStack stack = player.getItemInHand(hand);
            boolean deploy = !isDeployed(stack);
            setDeployed(stack, deploy);
            if (deploy) {
                server.playSound(null, player.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.0F, 1.0F);
                server.sendParticles(ParticleTypes.WITCH, player.getX(), player.getY() + 1.0, player.getZ(), 16, 0.5, 1.0, 0.5, 0.0);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean onLeftClickEntity(ItemStack stack, Player player, Entity entity) {
        if (player.level() instanceof ServerLevel level && entity instanceof LivingEntity target) {
            if (isDeployed(stack) && wearsSet(player)) {
                sweep(level, player, target);
            } else {
                setDeployed(stack, false);
                SummonedUndead.touchOfDeath(target, player, 2.0F);
            }
        }
        return true;
    }

    private static void sweep(ServerLevel level, Player player, LivingEntity target) {
        int hunger = player.getFoodData().getFoodLevel();
        float damageFraction = hunger == 0 ? 0.5F : hunger <= 4 ? 0.25F : hunger <= 10 ? 0.2F : 0.15F;
        float minimumDamage = hunger <= 4 ? 4.0F : 3.0F;
        int foodRestored = hunger == 0 ? 10 : hunger <= 4 ? 3 : hunger <= 10 ? 2 : 1;
        int healthRestored = hunger == 0 ? 3 : hunger <= 4 ? 2 : hunger <= 10 ? 1 : 0;
        AABB area = new AABB(target.getX() - 1.5, target.getBoundingBox().minY, target.getZ() - 1.5,
                target.getX() + 1.5, target.getBoundingBox().maxY, target.getZ() + 1.5);
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, area,
                entity -> entity != player && entity.isAlive() && !entity.isSpectator())) {
            float damage = Math.max(Math.min(victim.getMaxHealth(), 20.0F) * damageFraction, minimumDamage);
            if (SummonedUndead.touchOfDeath(victim, player, damage)) {
                player.getFoodData().eat(foodRestored, 0.0F);
                player.heal(healthRestored);
            }
        }
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
        if (!(owner instanceof Player player) || !isDeployed(stack)) {
            return;
        }
        if (!wearsSet(player)) {
            setDeployed(stack, false);
        } else if (level.getGameTime() % 20 == 0) {
            int food = Math.max(0, player.getFoodData().getFoodLevel() - 2);
            player.getFoodData().setFoodLevel(food);
            player.getFoodData().setSaturation(Math.min(food, player.getFoodData().getSaturationLevel()));
        }
    }

    @SubscribeEvent
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Player player && player.getMainHandItem().getItem() instanceof DeathsHandItem
                && wearsSet(player) && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setAmount(Math.min(event.getAmount(), 7.0F));
        }
    }

    public static boolean wearsSet(Player player) {
        return player.getItemBySlot(EquipmentSlot.HEAD).is(WitcheryItems.ALL.get("deathscowl").get())
                && player.getItemBySlot(EquipmentSlot.CHEST).is(WitcheryItems.ALL.get("deathsrobe").get())
                && player.getItemBySlot(EquipmentSlot.FEET).is(WitcheryItems.ALL.get("deathsfeet").get());
    }

    private static boolean isDeployed(ItemStack stack) {
        return SCYTHE_MODEL.equals(stack.get(DataComponents.ITEM_MODEL));
    }

    private void setDeployed(ItemStack stack, boolean deployed) {
        stack.set(DataComponents.ITEM_MODEL, deployed ? SCYTHE_MODEL : components().get(DataComponents.ITEM_MODEL));
    }
}
