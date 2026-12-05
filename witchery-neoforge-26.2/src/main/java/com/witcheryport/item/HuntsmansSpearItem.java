package com.witcheryport.item;

import com.witcheryport.Witchery;

import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/** Heavy melee weapon that can summon an angry wolf when its wielder blocks an attack. */
@EventBusSubscriber(modid = Witchery.MODID)
public final class HuntsmansSpearItem extends Item {
    private static final Identifier KNOCKBACK_ID = Identifier.fromNamespaceAndPath(Witchery.MODID, "huntsmans_spear_knockback");

    public HuntsmansSpearItem(Properties properties) {
        super(properties.sword(ToolMaterial.DIAMOND, 4.0F, -2.4F).rarity(Rarity.EPIC)
                .component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true)
                .delayedComponent(DataComponents.BLOCKS_ATTACKS, context -> CaneSwordItem.swordBlock(context.getOrThrow(DamageTypeTags.BYPASSES_SHIELD)))
                .attributes(ItemAttributeModifiers.builder()
                        .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE_ATTACK_DAMAGE_ID, 7.0,
                                AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                        .add(Attributes.ATTACK_SPEED, new AttributeModifier(BASE_ATTACK_SPEED_ID, -2.4,
                                AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                        .add(Attributes.KNOCKBACK_RESISTANCE, new AttributeModifier(KNOCKBACK_ID, 1.0,
                                AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND).build()));
    }

    @SubscribeEvent
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || !(player.level() instanceof ServerLevel level)
                || !(player.getMainHandItem().getItem() instanceof HuntsmansSpearItem) || !player.isBlocking()
                || player.getUsedItemHand() != InteractionHand.MAIN_HAND || event.getAmount() <= 0.0F
                || event.getSource().is(DamageTypeTags.BYPASSES_SHIELD)
                || !(event.getSource().getEntity() instanceof LivingEntity attacker) || attacker == player
                || !attacker.isAlive() || player.getRandom().nextFloat() >= 0.25F) {
            return;
        }
        var wolf = EntityTypes.WOLF.create(level, EntitySpawnReason.MOB_SUMMONED);
        if (wolf != null) {
            wolf.snapTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
            wolf.setTarget(attacker);
            wolf.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 12000, 1));
            level.addFreshEntity(wolf);
        }
    }
}
