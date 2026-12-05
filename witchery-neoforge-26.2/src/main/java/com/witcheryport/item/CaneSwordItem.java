package com.witcheryport.item;

import java.util.List;
import java.util.Optional;

import com.witcheryport.Witchery;
import com.witcheryport.vampire.Vampirism;

import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/** A cane that can be drawn as a diamond-tier blade, and siphons blood for vampires. */
@EventBusSubscriber(modid = Witchery.MODID)
public final class CaneSwordItem extends Item {
    private static final Identifier DRAWN_MODEL = Identifier.fromNamespaceAndPath(Witchery.MODID, "canesword_drawn");
    private static final SoundEvent DRAW_SOUND = sound("random.sworddraw");
    private static final SoundEvent SHEATHE_SOUND = sound("random.swordsheathe");
    private static final SoundEvent DRINK_SOUND = sound("random.drink");

    public CaneSwordItem(Item.Properties properties) {
        super(properties.sword(ToolMaterial.DIAMOND, 3.0F, -2.4F).enchantable(ToolMaterial.IRON.enchantmentValue())
                .attributes(ItemAttributeModifiers.builder().add(Attributes.ATTACK_SPEED,
                        new AttributeModifier(BASE_ATTACK_SPEED_ID, -2.4, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND).build()).rarity(Rarity.RARE));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        boolean drawn = isDrawn(stack);
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide()) {
                setDrawn(stack, !drawn, level);
                level.playSound(null, player.blockPosition(), drawn ? SHEATHE_SOUND : DRAW_SOUND, SoundSource.PLAYERS, 1.0F, 1.0F);
            }
            return InteractionResult.SUCCESS;
        }
        if (drawn) {
            return super.use(level, player, hand);
        }
        if (!level.isClientSide() && Vampirism.drinkCaneReserve(player)) {
            level.playSound(null, player.blockPosition(), DRINK_SOUND, SoundSource.PLAYERS, 1.0F, 1.0F);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    private void setDrawn(ItemStack stack, boolean drawn, Level level) {
        if (drawn) {
            stack.set(DataComponents.ITEM_MODEL, DRAWN_MODEL);
            stack.set(DataComponents.BLOCKS_ATTACKS,
                    swordBlock(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DamageTypeTags.BYPASSES_SHIELD)));
        } else {
            stack.set(DataComponents.ITEM_MODEL, components().get(DataComponents.ITEM_MODEL));
            stack.remove(DataComponents.BLOCKS_ATTACKS);
        }
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS,
                stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY)
                        .withModifierAdded(Attributes.ATTACK_DAMAGE,
                                new AttributeModifier(BASE_ATTACK_DAMAGE_ID, drawn ? 6.0 : 0.0, AttributeModifier.Operation.ADD_VALUE),
                                EquipmentSlotGroup.MAINHAND));
    }

    private static boolean isDrawn(ItemStack stack) {
        return DRAWN_MODEL.equals(stack.get(DataComponents.ITEM_MODEL));
    }

    static BlocksAttacks swordBlock(HolderSet<DamageType> bypassedBy) {
        return new BlocksAttacks(0.0F, 0.0F,
                List.of(new BlocksAttacks.DamageReduction(90.0F, Optional.empty(), 0.0F, 0.5F)),
                new BlocksAttacks.ItemDamageFunction(0.0F, 0.0F, 0.0F),
                Optional.of(bypassedBy), Optional.empty(), Optional.empty());
    }

    @SubscribeEvent
    static void onKill(LivingDeathEvent event) {
        if (!(event.getSource().getDirectEntity() instanceof Player attacker) || !Vampirism.isVampire(attacker)) {
            return;
        }
        ItemStack stack = attacker.getMainHandItem();
        if (!(stack.getItem() instanceof CaneSwordItem) || !isDrawn(stack)) {
            return;
        }
        LivingEntity victim = event.getEntity();
        if (victim instanceof Villager || victim instanceof com.witcheryport.entity.VillageGuard) {
            Vampirism.fillCaneReserve(attacker, Vampirism.villagerBlood(victim));
        } else if (victim instanceof Player player && !Vampirism.isVampire(player)) {
            Vampirism.fillCaneReserve(attacker, Vampirism.get(player).humanBlood());
        }
    }

    private static SoundEvent sound(String path) {
        return SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Witchery.MODID, path));
    }
}
