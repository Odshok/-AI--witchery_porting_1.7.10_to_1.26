package com.witcheryport.item;

import java.util.List;
import java.util.Set;

import com.witcheryport.Witchery;
import com.witcheryport.block.VoidBrambleBlock;
import com.witcheryport.entity.BoltProjectile;
import com.witcheryport.entity.HornedHuntsman;
import com.witcheryport.infusion.Infusions;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Worn witch robes, belts, and slippers, following the 1.7.10 equipment hooks. */
@EventBusSubscriber(modid = Witchery.MODID)
public final class WitchClothesEvents {
    private static final Set<String> WITCH_CLOTHES = Set.of("witchhat", "babashat", "witchrobe", "necromancerrobe",
            "barkbelt", "bitingbelt", "iceslippers", "rubyslippers", "seepingshoes");
    private static final EquipmentSlot[] CLOTHING_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final Set<Holder<MobEffect>> RETALIATION_EFFECTS = Set.of(MobEffects.MINING_FATIGUE, MobEffects.SLOWNESS,
            MobEffects.POISON, MobEffects.WITHER, MobEffects.BLINDNESS, MobEffects.NAUSEA);
    private static final SoundEvent WOOD_CREAK = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Witchery.MODID, "random.wood_creak"));

    private WitchClothesEvents() {
    }

    @SubscribeEvent
    static void onChangeTarget(LivingChangeTargetEvent event) {
        if (event.getNewAboutToBeSetTarget() instanceof ServerPlayer wearer
                && (event.getEntity() instanceof Creeper && wears(wearer, EquipmentSlot.CHEST, "witchrobe")
                || event.getEntity().is(EntityTypeTags.UNDEAD) && wears(wearer, EquipmentSlot.CHEST, "necromancerrobe"))) {
            event.setNewAboutToBeSetTarget(null);
        }
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.isAlive() && !player.isSpectator()) {
            tick(player, player.level().getGameTime());
        }
    }

    static void tick(ServerPlayer player, long time) {
        ServerLevel level = player.level();
        if (wears(player, EquipmentSlot.FEET, "iceslippers")) {
            freezeUnderfoot(player, level);
        } else if (time % 20 == 0 && player.onGround() && wears(player, EquipmentSlot.FEET, "seepingshoes")) {
            leachPoison(player, level);
        }
        if (time % 100 == 0 && wears(player, EquipmentSlot.LEGS, "barkbelt")) {
            regrowBark(player, level);
        }
    }

    private static void freezeUnderfoot(ServerPlayer player, ServerLevel level) {
        int y = Mth.floor(player.getY() - 1.0);
        ItemStack shoes = player.getItemBySlot(EquipmentSlot.FEET);
        for (int x = Mth.floor(player.getX() - 0.5); x <= Mth.floor(player.getX() + 0.5); x++) {
            for (int z = Mth.floor(player.getZ() - 0.5); z <= Mth.floor(player.getZ() + 0.5); z++) {
                BlockPos pos = new BlockPos(x, y, z);
                if (!level.isLoaded(pos) || !level.mayInteract(player, pos)) {
                    continue;
                }
                var state = level.getBlockState(pos);
                if (state.is(Blocks.WATER)) {
                    level.setBlockAndUpdate(pos, Blocks.PACKED_ICE.defaultBlockState());
                } else if (state.is(Blocks.LAVA) && level.setBlockAndUpdate(pos, Blocks.OBSIDIAN.defaultBlockState())
                        && player.getRandom().nextInt(10) == 0) {
                    shoes.hurtAndBreak(1, player, EquipmentSlot.FEET);
                    if (shoes.isEmpty()) {
                        return;
                    }
                }
            }
        }
    }

    private static void leachPoison(ServerPlayer player, ServerLevel level) {
        boolean poisoned = player.removeEffect(MobEffects.POISON);
        boolean withered = player.removeEffect(MobEffects.WITHER);
        if (!poisoned && !withered) {
            return;
        }
        BlockPos center = player.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-3, -1, -3), center.offset(3, 1, 3))) {
            int x = pos.getX() - center.getX();
            int z = pos.getZ() - center.getZ();
            if (x * x + z * z <= 9 && level.isLoaded(pos) && level.mayInteract(player, pos) && !level.isEmptyBlock(pos)) {
                BoneMealItem.applyBonemeal(new ItemStack(Items.BONE_MEAL), level, pos, player);
            }
        }
    }

    private static void regrowBark(ServerPlayer player, ServerLevel level) {
        BlockPos below = player.blockPosition().below();
        var ground = level.getBlockState(below);
        if (!ground.is(Blocks.GRASS_BLOCK) && !ground.is(Blocks.MYCELIUM)) {
            return;
        }
        ItemStack belt = player.getItemBySlot(EquipmentSlot.LEGS);
        int charges = belt.getOrDefault(WitcheryComponents.BARK_CHARGES.get(), 0);
        if (charges < barkCapacity(player)) {
            belt.set(WitcheryComponents.BARK_CHARGES.get(), charges + 1);
            level.playSound(null, player.blockPosition(), WOOD_CREAK, SoundSource.PLAYERS, 0.5F, 1.0F);
        }
    }

    private static int barkCapacity(LivingEntity wearer) {
        int capacity = 0;
        for (EquipmentSlot slot : CLOTHING_SLOTS) {
            var key = BuiltInRegistries.ITEM.getKey(wearer.getItemBySlot(slot).getItem());
            if (key.getNamespace().equals(Witchery.MODID) && WITCH_CLOTHES.contains(key.getPath())) {
                capacity += 2;
            }
        }
        return capacity;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer wearer) || event.getAmount() <= 0
                || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        DamageSource source = event.getSource();
        if ((source.getEntity() != null || source.getDirectEntity() != null || source.is(DamageTypeTags.IS_EXPLOSION))
                && tryBabaEscape(wearer, source)) {
            event.setCanceled(true);
        } else if ((source.getEntity() != null || source.getDirectEntity() != null)
                && wears(wearer, EquipmentSlot.LEGS, "barkbelt") && !isWooden(source) && absorbWithBark(wearer)) {
            event.setCanceled(true);
        }
    }

    private static boolean tryBabaEscape(ServerPlayer wearer, DamageSource source) {
        if (!wears(wearer, EquipmentSlot.HEAD, "babashat") || wearer.level().dimension().identifier().equals(Identifier.parse("witchery:torment"))
                || com.witcheryport.werewolf.WerewolfPlayer.isBeast(wearer)
                || source.getDirectEntity() instanceof BoltProjectile bolt && bolt.kind() == BoltProjectile.Kind.POWERED_NULLIFYING
                || wearer.getRandom().nextInt(4) != 0) {
            return false;
        }
        var old = Infusions.get(wearer);
        if (!Infusions.acquire(wearer, old.id(), 5, false)) {
            return false;
        }
        if (VoidBrambleBlock.teleportRandomly(wearer.level(), wearer.blockPosition(), wearer, 6)) {
            return true;
        }
        wearer.setData(Infusions.STATE.get(), old);
        return false;
    }

    private static boolean absorbWithBark(ServerPlayer wearer) {
        ItemStack belt = wearer.getItemBySlot(EquipmentSlot.LEGS);
        int charges = Math.min(barkCapacity(wearer), belt.getOrDefault(WitcheryComponents.BARK_CHARGES.get(), 0));
        if (charges == 0) {
            return false;
        }
        int spent = charges > 1 && wearer.getRandom().nextInt(4) == 0 ? 2 : 1;
        belt.set(WitcheryComponents.BARK_CHARGES.get(), charges - spent);
        for (int i = 0; i < spent; i++) {
            ItemEntity bark = new ItemEntity(wearer.level(), wearer.getX() + (wearer.getRandom().nextBoolean() ? 1 : -1),
                    wearer.getY() + 1.5, wearer.getZ() + (wearer.getRandom().nextBoolean() ? 1 : -1), new ItemStack(Items.STICK));
            bark.setNeverPickUp();
            bark.lifespan = 60;
            wearer.level().addFreshEntity(bark);
        }
        return true;
    }

    private static boolean isWooden(DamageSource source) {
        if (source.getDirectEntity() instanceof BoltProjectile bolt) {
            return bolt.kind() == BoltProjectile.Kind.WOODEN || bolt.kind() == BoltProjectile.Kind.NULLIFYING
                    || bolt.kind() == BoltProjectile.Kind.POWERED_NULLIFYING;
        }
        return source.getDirectEntity() instanceof LivingEntity attacker
                && (attacker instanceof HornedHuntsman || attacker.getMainHandItem().is(Items.WOODEN_SWORD));
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    static void onDamage(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer wearer) || event.getNewDamage() <= 0
                || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !wears(wearer, EquipmentSlot.LEGS, "bitingbelt")) {
            return;
        }
        DamageSource source = event.getSource();
        boolean fire = source.is(DamageTypeTags.IS_FIRE);
        if (!fire && source.getDirectEntity() == null && source.getEntity() == null && !source.is(DamageTypeTags.IS_EXPLOSION)) {
            return;
        }
        ItemStack belt = wearer.getItemBySlot(EquipmentSlot.LEGS);
        List<MobEffectInstance> potions = belt.getOrDefault(WitcheryComponents.BITING_POTIONS.get(), List.of());
        for (int i = 0; i < potions.size(); i++) {
            MobEffectInstance effect = potions.get(i);
            if (effect.is(MobEffects.FIRE_RESISTANCE) != fire || wearer.hasEffect(effect.getEffect())) {
                continue;
            }
            LivingEntity target = RETALIATION_EFFECTS.contains(effect.getEffect()) && source.getEntity() instanceof LivingEntity attacker
                    ? attacker : wearer;
            target.addEffect(new MobEffectInstance(effect), wearer);
            if (potions.size() == 1) {
                belt.remove(WitcheryComponents.BITING_POTIONS.get());
            } else {
                belt.set(WitcheryComponents.BITING_POTIONS.get(), List.of(potions.get(1 - i)));
            }
            event.setNewDamage(event.getNewDamage() + 1.0F);
            return;
        }
    }

    @SubscribeEvent
    static void onTooltip(ItemTooltipEvent event) {
        ItemStack item = event.getItemStack();
        if (item.is(WitcheryItems.ALL.get("barkbelt").get())) {
            event.getToolTip().add(Component.translatable("item.witchery.barkbelt.charges", item.getOrDefault(WitcheryComponents.BARK_CHARGES.get(), 0)));
        } else if (item.is(WitcheryItems.ALL.get("bitingbelt").get())) {
            net.minecraft.world.item.alchemy.PotionContents.addPotionTooltip(
                    item.getOrDefault(WitcheryComponents.BITING_POTIONS.get(), List.of()), event.getToolTip()::add, 1.0F, 20.0F);
        }
    }

    static boolean wears(LivingEntity entity, EquipmentSlot slot, String id) {
        return entity.getItemBySlot(slot).is(WitcheryItems.ALL.get(id).get());
    }
}
