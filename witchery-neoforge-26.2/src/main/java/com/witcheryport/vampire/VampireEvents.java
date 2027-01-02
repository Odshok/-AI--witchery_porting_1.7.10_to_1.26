package com.witcheryport.vampire;

import com.witcheryport.registry.WitcherySounds;
import net.minecraft.sounds.SoundEvent;
import java.util.Locale;

import com.witcheryport.Witchery;
import com.witcheryport.entity.AttackBat;
import com.witcheryport.entity.VillageGuard;
import com.witcheryport.entity.WerewolfVillager;
import com.witcheryport.entity.Wolfman;
import com.witcheryport.item.GlassGobletItem;
import com.witcheryport.registry.WitcheryEffects;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * What being a vampire does, server side: living on blood instead of food, burning in the sun, drinking from creatures
 * and mesmerizing them (the selected power decides what a right-click on a creature does), the powers used with the key
 * (speed, bat form, the ultimates), and the quests that raise the level, up to the level the vampire book allows.
 */
@EventBusSubscriber(modid = Witchery.MODID)
public final class VampireEvents {
    private static final SoundEvent HYPNOSIS = WitcherySounds.event("random.hypnosis");
    private static final SoundEvent SWARM_APPEAR = WitcherySounds.event("random.poof");
    private static final int DRINK_AMOUNT = 10;
    private static final int BOOSTED_DRINK_AMOUNT = 15;
    private static final int NIGHT_QUEST_CYCLES = 300;
    private static final int VILLAGER_QUEST_DRINKS = 5;
    private static final int SUN_QUEST_HITS = 10;
    private static final int BLAZE_QUEST_KILLS = 20;
    private static final int VILLAGE_QUEST_VISITS = 3;

    private VampireEvents() {
    }

    // ---------------------------------------------------------------- the life of a vampire

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (Vampirism.isBat(player)) {
            if (!player.getAbilities().mayfly) {
                player.getAbilities().mayfly = true;
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
            }
            player.fallDistance = 0;
        }
        if (player.tickCount % 40 != 1) {
            return;
        }
        if (!Vampirism.isVampire(player)) {
            Vampirism.setHumanBlood(player, Vampirism.humanBlood(player) + 2);
            return;
        }
        update(player);
    }

    /** One cycle (two seconds) of a vampire's life; public for the self test. */
    public static void update(ServerPlayer player) {
        ServerLevel level = player.level();
        int vampireLevel = Vampirism.level(player);
        if (player.isInWater()) {
            player.setAirSupply(300);
        }
        if (Vampirism.isBat(player) && (vampireLevel < 7 || !Vampirism.spendBlood(player, 1, true))) {
            leaveBat(player);
        }
        if (com.witcheryport.Config.ALLOW_VAMPIRE_QUESTS.get()
                && vampireLevel == 3 && !level.isBrightOutside() && (Vampirism.canLevelUp(player) || player.isCreative())) {
            if (Vampirism.quest(player) >= NIGHT_QUEST_CYCLES || Vampirism.quest(player) >= 10 && player.isCreative()) {
                if (Vampirism.canLevelUp(player)) {
                    Vampirism.levelUp(player);
                }
            } else {
                Vampirism.setQuest(player, Vampirism.quest(player) + 1);
            }
        }
        if (vampireLevel == 7 && Vampirism.canLevelUp(player)) {
            villageQuest(player, level);
        }
        if (Vampirism.vision(player)) {
            player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0, true, false));
        }
        player.removeEffect(MobEffects.POISON);
        while (player.getFoodData().getFoodLevel() < 20 && Vampirism.spendBlood(player, 5, true) && !player.isCreative()) {
            player.getFoodData().setFoodLevel(player.getFoodData().getFoodLevel() + 1);
        }
        if (Vampirism.blood(player) == 0 && player.getFoodData().getFoodLevel() == 0) {
            player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200, 8, true, false));
            player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 200, 1, true, false));
            player.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, 200, 1, true, false));
        }
        if (Vampirism.isInSunlight(player) && !player.isCreative()) {
            if (Vampirism.blood(player) == 0 && player.tickCount > 400) {
                player.hurtServer(level, level.damageSources().genericKill(), Float.MAX_VALUE);
                return;
            }
            if (vampireLevel >= 5) {
                Vampirism.spendBlood(player, 60, false);
                player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200, 3, true, false));
                player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 200, 0, true, true));
                player.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, 200, 0, true, true));
            } else {
                Vampirism.setBlood(player, 0);
            }
            if (Vampirism.blood(player) == 0) {
                player.igniteForSeconds(5.0F);
            }
        }
    }

    /** Level 7: step into the area of three different villages (found by their bells). */
    private static void villageQuest(ServerPlayer player, ServerLevel level) {
        var bell = level.getPoiManager().findClosest(type -> type.is(net.minecraft.world.entity.ai.village.poi.PoiTypes.MEETING), player.blockPosition(), 32,
                net.minecraft.world.entity.ai.village.poi.PoiManager.Occupancy.ANY);
        if (bell.isPresent() && Vampirism.visit(player, net.minecraft.world.level.ChunkPos.pack(bell.get().getX() >> 4, bell.get().getZ() >> 4))) {
            if (Vampirism.quest(player) >= VILLAGE_QUEST_VISITS) {
                Vampirism.levelUp(player);
            } else {
                Vampirism.setQuest(player, Vampirism.quest(player) + 1);
                level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
            }
        }
    }

    // ---------------------------------------------------------------- clothes

    private static boolean isLightVampireClothes(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return path.equals("vampirehat") || path.equals("vampirecoat") || path.equals("vampirecoat_female") || path.equals("vampirelegs")
                || path.equals("vampirelegs_kilt") || path.equals("vampireboots");
    }

    /** Light vampire clothes worn: two make a bite drink more, three make a gaze last longer. */
    public static int lightPiecesWorn(LivingEntity entity) {
        int count = 0;
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (isLightVampireClothes(entity.getItemBySlot(slot))) {
                count++;
            }
        }
        return count;
    }

    // ---------------------------------------------------------------- what vampires cannot do

    @SubscribeEvent
    static void onUseStart(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() instanceof Player player && Vampirism.isVampire(player) && event.getItem().has(DataComponents.FOOD)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void onHurt(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Player player && Vampirism.isVampire(player) && event.getSource().is(DamageTypeTags.IS_DROWNING)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void onFall(LivingFallEvent event) {
        if (event.getEntity() instanceof Player player && Vampirism.isBat(player)) {
            event.setDistance(0);
        }
    }

    /** A dead vampire's things stay a while (five minutes) so they can be recovered. */
    @SubscribeEvent
    static void onDrops(LivingDropsEvent event) {
        if (event.getEntity() instanceof Player player && Vampirism.isVampire(player)) {
            for (ItemEntity drop : event.getDrops()) {
                drop.lifespan = 20 * 60 * 5;
            }
        }
    }

    @SubscribeEvent
    static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (Vampirism.isBat(event.getEntity())) {
            Vampirism.setBat(event.getEntity(), false);
        }
    }

    // ---------------------------------------------------------------- quests from kills and chicken blood

    @SubscribeEvent
    static void onKill(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) {
            return;
        }
        LivingEntity victim = event.getEntity();
        if (Vampirism.level(player) == 5 && Vampirism.canLevelUp(player) && victim.getType() == EntityTypes.BLAZE) {
            if (Vampirism.quest(player) >= BLAZE_QUEST_KILLS - 1) {
                Vampirism.levelUp(player);
            } else {
                Vampirism.setQuest(player, Vampirism.quest(player) + 1);
            }
        }
        if (victim.getType() == EntityTypes.CHICKEN && player.getMainHandItem().is(WitcheryItems.ALL.get("boline").get())) {
            GlassGobletItem.collectChickenBlood(player, victim);
        }
    }

    // ---------------------------------------------------------------- interactions

    @SubscribeEvent
    static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getHand() != InteractionHand.MAIN_HAND || !(event.getTarget() instanceof LivingEntity target)) {
            return;
        }
        if (GlassGobletItem.hasBlood(player.getMainHandItem()) && (target instanceof Villager || target instanceof VillageGuard)) {
            GlassGobletItem.tryConvertToVampire(player, target, player.getMainHandItem());
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
            return;
        }
        Vampirism.Power power = Vampirism.power(player);
        if (!Vampirism.isVampire(player) || power == Vampirism.Power.NONE) {
            return;
        }
        if (power == Vampirism.Power.DRINK) {
            drink(player, target);
        } else if (power == Vampirism.Power.MESMERIZE) {
            mesmerize(player, target);
        }
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    /** Vampires burn at garlic; those of level 6+ smash stone with their bare hands (sneaking) at the cost of hunger. */
    @SubscribeEvent
    static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !Vampirism.isVampire(player) || player.isCreative()) {
            return;
        }
        BlockState state = event.getLevel().getBlockState(event.getPos());
        if (state.getBlock() instanceof com.witcheryport.block.GarlicGarlandBlock) {
            player.igniteForSeconds(1.0F);
            event.setCanceled(true);
        } else if (Vampirism.level(player) >= 6 && !Vampirism.isBat(player) && player.isShiftKeyDown() && player.getFoodData().getFoodLevel() > 0
                && !player.getMainHandItem().isCorrectToolForDrops(Blocks.STONE.defaultBlockState())
                && (state.is(Blocks.STONE) || state.is(Blocks.NETHERRACK) || state.is(Blocks.COBBLESTONE))) {
            player.level().destroyBlock(event.getPos(), true, player);
            player.causeFoodExhaustion(10.0F);
            event.setCanceled(true);
        }
    }

    private static void drink(ServerPlayer player, LivingEntity target) {
        ServerLevel level = player.level();
        double range = target.hasEffect(WitcheryEffects.ALL.get("paralysed")) ? 2.1 : 1.3;
        double dx = target.getX() - player.getX();
        double dz = target.getZ() - player.getZ();
        if (dx * dx + dz * dz > range * range + 0.0001) {
            return;
        }
        int amount = lightPiecesWorn(player) >= 2 ? BOOSTED_DRINK_AMOUNT : DRINK_AMOUNT;
        if (Vampirism.isBat(player)) {
            amount = 2;
        }
        boolean fed = true;
        if (target instanceof Wolfman || target instanceof WerewolfVillager) {
            player.hurtServer(level, level.damageSources().mobAttack(target), 4.0F);
            level.sendParticles(ParticleTypes.FLAME, target.getX(), target.getY() + target.getBbHeight() * 0.8, target.getZ(), 12, 0.3, 0.2, 0.3, 0.02);
            fed = false;
        } else if (target instanceof VillageGuard || target instanceof Villager) {
            Vampirism.addBlood(player, Vampirism.takeVillagerBlood(target, amount));
            if (target instanceof Villager) {
                villagerQuest(player, target);
            }
        } else if (target instanceof Player victim) {
            Vampirism.addBlood(player, Vampirism.takeHumanBlood(victim, amount));
        } else if (target instanceof Animal) {
            target.hurtServer(level, level.damageSources().playerAttack(player), 1.0F);
            Vampirism.addBlood(player, 2, (int) Math.ceil(Vampirism.maxBlood(Vampirism.level(player)) * 0.25F));
        } else {
            fed = false;
        }
        if (fed) {
            level.sendParticles(new DustParticleOptions(0xAA0000, 1.0F), target.getX(), target.getY() + target.getBbHeight() * 0.8, target.getZ(), 10, 0.2, 0.2, 0.2, 0.0);
            level.playSound(null, target.blockPosition(), WitcherySounds.DRINK, SoundSource.PLAYERS, 0.6F, 0.8F);
        }
    }

    /** Level 2: five villagers drunk to between 250 and 280 blood. Level 8: the same, but only villagers shut in an iron cage. */
    private static void villagerQuest(ServerPlayer player, LivingEntity villager) {
        int vampireLevel = Vampirism.level(player);
        if (com.witcheryport.Config.ALLOW_VAMPIRE_QUESTS.get()
                && (vampireLevel == 2 || vampireLevel == 8 && Vampirism.canLevelUp(player) && villagerIsInCage(villager))) {
            int blood = Vampirism.villagerBlood(villager);
            if (blood >= 250 && blood <= 280) {
                if (Vampirism.quest(player) >= VILLAGER_QUEST_DRINKS) {
                    Vampirism.levelUp(player);
                } else {
                    Vampirism.setQuest(player, Vampirism.quest(player) + 1);
                    player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
                }
            } else if (blood < 240) {
                Vampirism.setQuest(player, 0);
            }
        }
    }

    /** A cage: a column of two with at least 15 iron bars around it and a roof of 9 solid blocks over it (within a block of the villager). */
    public static boolean villagerIsInCage(LivingEntity villager) {
        BlockPos origin = villager.blockPosition();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (isCaged(villager.level(), origin.offset(dx, 0, dz))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isCaged(Level level, BlockPos pos) {
        int bars = 0;
        for (int y = 0; y <= 1; y++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if ((dx != 0 || dz != 0) && level.getBlockState(pos.offset(dx, y, dz)).is(Blocks.IRON_BARS)) {
                        bars++;
                    }
                }
            }
        }
        if (bars < 15) {
            return false;
        }
        int solid = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (!level.getBlockState(pos.offset(dx, 2, dz)).canBeReplaced()) {
                    solid++;
                }
            }
        }
        return solid >= 9;
    }

    /** Level 2 and up: sneaking toggles night vision; otherwise a villager, guard or player is paralysed for a few seconds (50 blood). */
    private static void mesmerize(ServerPlayer player, LivingEntity target) {
        ServerLevel level = player.level();
        int vampireLevel = Vampirism.level(player);
        if (vampireLevel < 2) {
            snare(player);
            return;
        }
        if (player.isShiftKeyDown()) {
            Vampirism.toggleVision(player);
            return;
        }
        boolean valid = target instanceof Player || target instanceof VillageGuard || target instanceof Villager;
        var paralysed = WitcheryEffects.ALL.get("paralysed");
        if (!valid || target.hasEffect(paralysed) || !Vampirism.spendBlood(player, Vampirism.Power.MESMERIZE.initialCost, true)) {
            snare(player);
            return;
        }
        int seconds = 5 + vampireLevel / 2 + Math.max(0, (vampireLevel - 4) / 2) + (lightPiecesWorn(player) >= 3 ? 3 : 0);
        target.addEffect(new MobEffectInstance(paralysed, seconds * 20, vampireLevel >= 8 ? 5 : 4));
        target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, seconds * 20, 6));
        target.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, seconds * 20, 128, true, false));
        level.playSound(null, player.blockPosition(), HYPNOSIS, SoundSource.PLAYERS, 0.5F, 1.0F);
    }

    // ---------------------------------------------------------------- the power key

    /** The power key: speed boosts stack (10 blood), bat form toggles (50 blood, level 7+), an ultimate fires (level 10, charges). */
    public static void use(ServerPlayer player) {
        ServerLevel level = player.level();
        Vampirism.Power power = Vampirism.power(player);
        int vampireLevel = Vampirism.level(player);
        if (!Vampirism.isVampire(player) || power == Vampirism.Power.NONE) {
            snare(player);
            return;
        }
        switch (power) {
            case MESMERIZE -> {
                if (player.isShiftKeyDown()) {
                    Vampirism.toggleVision(player);
                }
            }
            case SPEED -> {
                if (Vampirism.isBat(player) || vampireLevel < 4) {
                    snare(player);
                    return;
                }
                var effect = player.getEffect(MobEffects.SPEED);
                int stage = effect == null ? 0 : (int) Math.ceil(Math.log(effect.getAmplifier() + 2) / Math.log(2.0));
                if (stage <= Math.ceil((vampireLevel - 3) / 2.0F) && Vampirism.spendBlood(player, power.initialCost, true)) {
                    int amplifier = effect == null ? 1 : (effect.getAmplifier() + 2) * 2 - 1;
                    int ticks = effect == null ? 200 : effect.getDuration() + 60;
                    player.addEffect(new MobEffectInstance(MobEffects.SPEED, ticks, amplifier, true, true));
                    player.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, ticks, stage + 1, true, true));
                    level.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.5F, 1.0F);
                } else {
                    snare(player);
                }
            }
            case BAT -> {
                if (vampireLevel < 7) {
                    snare(player);
                } else if (Vampirism.isBat(player)) {
                    leaveBat(player);
                    level.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.5F, 1.0F);
                } else if (Vampirism.spendBlood(player, power.initialCost, true)) {
                    enterBat(player);
                    level.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.5F, 1.0F);
                } else {
                    snare(player);
                }
            }
            case ULTIMATE -> ultimate(player);
            default -> snare(player);
        }
    }

    private static void enterBat(ServerPlayer player) {
        Vampirism.setBat(player, true);
        player.getAbilities().mayfly = true;
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
    }

    /** Leaves bat form, handing flight back unless the player may fly anyway. */
    public static void leaveBat(ServerPlayer player) {
        Vampirism.setBat(player, false);
        if (!player.isCreative() && !player.isSpectator()) {
            player.getAbilities().mayfly = false;
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
        }
    }

    private static void ultimate(ServerPlayer player) {
        ServerLevel level = player.level();
        int kind = Vampirism.ultimate(player);
        int charges = Vampirism.ultimateCharges(player);
        if (Vampirism.level(player) < 10 || charges <= 0 && !player.isCreative() || kind == Vampirism.ULTIMATE_NONE || Vampirism.isBat(player)) {
            snare(player);
            return;
        }
        boolean done = false;
        switch (kind) {
            case Vampirism.ULTIMATE_STORM -> {
                if (!level.isThundering()) {
                    int duration = (300 + level.getRandom().nextInt(600)) * 20;
                    var weather = level.getWeatherData();
                    weather.setClearWeatherTime(0);
                    weather.setRainTime(duration);
                    weather.setThunderTime(duration);
                    weather.setRaining(true);
                    weather.setThundering(true);
                    done = true;
                }
            }
            case Vampirism.ULTIMATE_SWARM -> {
                for (int i = 0; i < 15; i++) {
                    AttackBat bat = WitcheryEntities.ATTACKBAT.get().create(level, EntitySpawnReason.MOB_SUMMONED);
                    if (bat != null) {
                        bat.snapTo(player.getX() + level.getRandom().nextInt(7) - 3, player.getY() + 3 + level.getRandom().nextDouble(), player.getZ() + level.getRandom().nextInt(7) - 3);
                        bat.setOwner(player);
                        level.addFreshEntity(bat);
                        done = true;
                    }
                }
                if (done) level.playSound(null, player.blockPosition(), SWARM_APPEAR, SoundSource.PLAYERS, 0.5F, 1.0F);
            }
            case Vampirism.ULTIMATE_FARM -> {
                var spawn = player.getRespawnConfig();
                if (spawn != null) {
                    ServerLevel dimension = level.getServer().getLevel(spawn.respawnData().dimension());
                    if (dimension != null) {
                        BlockPos home = spawn.respawnData().pos();
                        done = player.teleport(new TeleportTransition(dimension, Vec3.atBottomCenterOf(home.above()), Vec3.ZERO, player.getYRot(), player.getXRot(),
                                TeleportTransition.DO_NOTHING)) != null;
                    }
                }
            }
            default -> {
            }
        }
        if (done) {
            level.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.5F, 1.0F);
            if (!player.isCreative()) {
                Vampirism.setUltimate(player, kind, charges - 1);
            }
        } else {
            snare(player);
        }
    }

    /** Moves to the next power the vampire can use: none, drink, mesmerize, speed, bat, ultimate, and round again. */
    public static void cycle(ServerPlayer player) {
        if (!Vampirism.isVampire(player)) {
            return;
        }
        Vampirism.Power[] order = {Vampirism.Power.NONE, Vampirism.Power.DRINK, Vampirism.Power.MESMERIZE, Vampirism.Power.SPEED, Vampirism.Power.BAT, Vampirism.Power.ULTIMATE};
        int index = 0;
        for (int i = 0; i < order.length; i++) {
            if (order[i] == Vampirism.power(player)) {
                index = i;
            }
        }
        for (int step = 1; step <= order.length; step++) {
            Vampirism.Power next = order[(index + step) % order.length];
            if (next == Vampirism.Power.NONE) {
                Vampirism.setPower(player, next);
                player.sendSystemMessage(Component.translatable("witchery.vampire.power.none"), true);
                return;
            }
            if (Vampirism.level(player) >= next.minLevel && select(player, next)) {
                return;
            }
        }
    }

    /** Selects a power if the vampire is high enough; returns whether it was selected. */
    public static boolean select(ServerPlayer player, Vampirism.Power power) {
        boolean available = Vampirism.isVampire(player) && Vampirism.level(player) >= power.minLevel
                && (power != Vampirism.Power.ULTIMATE || Vampirism.ultimate(player) != Vampirism.ULTIMATE_NONE);
        if (!available) {
            player.sendSystemMessage(Component.translatable("witchery.vampire.power.unavailable"), true);
            return false;
        }
        Vampirism.setPower(player, power);
        player.sendSystemMessage(Component.translatable("witchery.vampire.power." + power.name().toLowerCase(Locale.ROOT)), true);
        return true;
    }

    private static void snare(ServerPlayer player) {
        player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_SNARE.value(), SoundSource.PLAYERS, 1.0F, 0.5F);
    }

    // ---------------------------------------------------------------- helpers shared with other classes

    /** The chat hint of the book chapter for the player's current level. */
    public static void showHint(ServerPlayer player) {
        int level = Vampirism.level(player);
        player.sendSystemMessage(Component.translatable("witchery.vampire.hint." + level).withStyle(ChatFormatting.DARK_RED));
    }

    /** Burns undead in a sun grenade's burst; a vampire of level 4 that is burnt ten times is hardened against the sun. */
    public static void sunBurst(ServerLevel level, BlockPos pos) {
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(4.0, 2.0, 4.0))) {
            boolean vampirePlayer = entity instanceof Player p && Vampirism.isVampire(p);
            if (entity.is(EntityTypeTags.UNDEAD) || vampirePlayer) {
                entity.igniteForSeconds(5.0F);
                if (entity instanceof ServerPlayer player && Vampirism.level(player) == 4 && Vampirism.canLevelUp(player)) {
                    if (Vampirism.quest(player) >= SUN_QUEST_HITS - 1) {
                        Vampirism.levelUp(player);
                    } else {
                        Vampirism.setQuest(player, Vampirism.quest(player) + 1);
                    }
                }
            }
        }
        level.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 30, 1.5, 1.0, 1.5, 0.05);
    }
}
