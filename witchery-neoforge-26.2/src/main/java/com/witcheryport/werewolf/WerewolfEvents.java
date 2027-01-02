package com.witcheryport.werewolf;

import com.witcheryport.registry.WitcherySounds;
import net.minecraft.sounds.SoundEvent;
import com.witcheryport.Witchery;
import com.witcheryport.entity.WerewolfVillager;
import com.witcheryport.entity.Werewolves;
import com.witcheryport.entity.Wolfman;
import com.witcheryport.item.HunterClothes;
import com.witcheryport.registry.WitcheryEffects;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.vampire.Vampirism;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * What lycanthropy does to a player: at a full moon (unless they carry a moon charm or are under wolfsbane) they turn into
 * a wolf, and back when the moon wanes. In a beast form they see in the dark, drop their armour, move and hit harder,
 * take little damage from ordinary things and a lot from silver, jump and leap, and feed on what they kill. From level 2
 * they can shift by choice using a moon charm, from level 5 they can become a wolfman, and the howl (level 7+
 * for wolfmen, 8+ for wolves) paralyses everything near or calls wolves. The wolf altar tracks trials that raise the level.
 */
@EventBusSubscriber(modid = Witchery.MODID)
public final class WerewolfEvents {
    private static final SoundEvent FEED = WitcherySounds.event("mob.wolfman.eat");
    private static final long HOWL_COOLDOWN = 20L * 60;
    private static final long BONE_FIND_COOLDOWN_MILLIS = 60_000L;

    private WerewolfEvents() {
    }

    private static boolean hasCharm(Player player) {
        return player.getInventory().contains(stack -> stack.is(WitcheryItems.ALL.get("mooncharm").get()));
    }

    private static boolean protectedFromMoon(Player player) {
        return hasCharm(player) || blocksShifting(player);
    }

    /** At the original thresholds, wolfsbane I, II and III suppress up to levels 1, 3 and 6 respectively. */
    private static boolean blocksShifting(Player player) {
        MobEffectInstance wolfsbane = player.getEffect(WitcheryEffects.ALL.get("wolfsbane"));
        return wolfsbane != null && Math.max(1, wolfsbane.getAmplifier() * 3) >= WerewolfPlayer.level(player);
    }

    /** Every two seconds: follow the moon, and keep the beast's senses and bare body up. */
    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 40 == 1 && WerewolfPlayer.isWerewolf(player)) {
            update(player);
        }
    }

    @SubscribeEvent
    static void onPlayerPreTick(PlayerTickEvent.Pre event) {
        Player player = event.getEntity();
        if (player.hasData(WerewolfPlayer.STATE)) {
            WerewolfPlayer.refreshFormDimensions(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onBlockDrops(BlockDropsEvent event) {
        findBones(event, System.currentTimeMillis());
    }

    static void findBones(BlockDropsEvent event, long now) {
        if (!(event.getBreaker() instanceof ServerPlayer player)
                || WerewolfPlayer.form(player) != WerewolfPlayer.FORM_WOLF || WerewolfPlayer.level(player) < 3) {
            return;
        }
        var drops = event.getDrops();
        if (drops.size() != 1 || !drops.getFirst().getItem().is(Items.DIRT)) {
            return;
        }

        Long lastFind = player.getExistingDataOrNull(WerewolfPlayer.LAST_BONE_FIND);
        if (lastFind != null && now - lastFind <= BONE_FIND_COOLDOWN_MILLIS) {
            return;
        }
        var random = player.getRandom();
        if (random.nextInt(20) != 0) {
            return;
        }

        ItemEntity dirt = drops.getFirst();
        ItemStack bones = new ItemStack(Items.BONE, random.nextInt(5) == 0 ? 2 : 1);
        ItemEntity find = new ItemEntity(event.getLevel(), dirt.getX(), dirt.getY(), dirt.getZ(), bones);
        find.setDefaultPickUpDelay();
        drops.add(find);
        player.setData(WerewolfPlayer.LAST_BONE_FIND, now);
    }

    /** One cycle of a werewolf's life; public for the self test. */
    public static void update(ServerPlayer player) {
        ServerLevel level = player.level();
        boolean moon = Werewolves.isFullMoon(level, player.position());
        int form = WerewolfPlayer.form(player);
        if (form == WerewolfPlayer.FORM_NONE) {
            if (moon && !protectedFromMoon(player)) {
                WerewolfPlayer.setForm(player, WerewolfPlayer.FORM_WOLF);
                level.playSound(null, player.blockPosition(), Wolfman.HOWL, SoundSource.PLAYERS, 1.0F, 0.8F);
                beastSenses(player, false);
            }
        } else if (!moon && !protectedFromMoon(player)) {
            WerewolfPlayer.setForm(player, WerewolfPlayer.FORM_NONE);
            level.sendParticles(ParticleTypes.POOF, player.getX(), player.getY() + 1, player.getZ(), 12, 0.5, 0.8, 0.5, 0.02);
        } else {
            beastSenses(player, form == WerewolfPlayer.FORM_WOLFMAN);
        }
    }

    private static void beastSenses(ServerPlayer player, boolean wolfman) {
        player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0, true, false));
        player.removeEffect(MobEffects.POISON);
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND}) {
            if (slot == EquipmentSlot.MAINHAND && !wolfman) {
                continue;
            }
            ItemStack stack = player.getItemBySlot(slot);
            if (!stack.isEmpty() && !stack.is(WitcheryItems.ALL.get("mooncharm").get())) {
                player.drop(stack.copy(), true);
                player.setItemSlot(slot, ItemStack.EMPTY);
            }
        }
    }

    /** During a full moon, the port's shift key cycles the available forms. */
    public static void shift(ServerPlayer player) {
        if (WerewolfPlayer.level(player) < 2 || blocksShifting(player)
                || !Werewolves.isFullMoon(player.level(), player.position())) {
            snare(player);
            return;
        }
        int next = switch (WerewolfPlayer.form(player)) {
            case WerewolfPlayer.FORM_NONE -> WerewolfPlayer.FORM_WOLF;
            case WerewolfPlayer.FORM_WOLF -> WerewolfPlayer.level(player) >= 5 ? WerewolfPlayer.FORM_WOLFMAN : WerewolfPlayer.FORM_NONE;
            default -> WerewolfPlayer.FORM_NONE;
        };
        applyForm(player, next);
        SoundEvent sound = next == WerewolfPlayer.FORM_NONE ? SoundEvents.FIRE_EXTINGUISH : SoundEvents.ENDER_DRAGON_GROWL;
        player.level().playSound(null, player.blockPosition(), sound, SoundSource.PLAYERS, 1.0F, 0.8F);
    }

    /** Standing toggles human and wolf; crouching selects wolfman once that form is unlocked. */
    public static boolean shiftWithCharm(ServerPlayer player) {
        int level = WerewolfPlayer.level(player);
        if (level < 2 || blocksShifting(player)) {
            return false;
        }
        boolean crouching = player.isShiftKeyDown();
        int next = switch (WerewolfPlayer.form(player)) {
            case WerewolfPlayer.FORM_NONE -> crouching && level >= 5 ? WerewolfPlayer.FORM_WOLFMAN : WerewolfPlayer.FORM_WOLF;
            case WerewolfPlayer.FORM_WOLF -> crouching && level >= 5 ? WerewolfPlayer.FORM_WOLFMAN : WerewolfPlayer.FORM_NONE;
            case WerewolfPlayer.FORM_WOLFMAN -> crouching ? WerewolfPlayer.FORM_NONE : WerewolfPlayer.FORM_WOLF;
            default -> WerewolfPlayer.FORM_NONE;
        };
        applyForm(player, next);
        return true;
    }

    private static void applyForm(ServerPlayer player, int next) {
        WerewolfPlayer.setForm(player, next);
        if (next != WerewolfPlayer.FORM_NONE) {
            beastSenses(player, next == WerewolfPlayer.FORM_WOLFMAN);
        }
    }

    /** The howl key: a wolfman (level 7+) freezes everything near; a wolf (level 8+) calls wolves. Once a minute. */
    public static void howl(ServerPlayer player) {
        if (WolfTrials.howl(player)) return;
        ServerLevel level = player.level();
        int form = WerewolfPlayer.form(player);
        int levelNow = WerewolfPlayer.level(player);
        long now = level.getGameTime();
        boolean ready = player.isCreative() || WerewolfPlayer.get(player).lastHowl() + HOWL_COOLDOWN < now;
        boolean wolfman = form == WerewolfPlayer.FORM_WOLFMAN && levelNow >= 7;
        boolean wolf = form == WerewolfPlayer.FORM_WOLF && levelNow >= 8;
        if (!ready || !(wolfman || wolf)) {
            snare(player);
            return;
        }
        level.playSound(null, player.blockPosition(), Wolfman.HOWL, SoundSource.PLAYERS, 1.5F, 0.8F);
        WerewolfPlayer.setLastHowl(player, now);
        if (wolfman) {
            var paralysed = WitcheryEffects.ALL.get("paralysed");
            for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(16.0))) {
                boolean kin = entity instanceof Wolfman || entity instanceof WerewolfVillager
                        || entity instanceof Player other && (WerewolfPlayer.isWerewolf(other) || Vampirism.isVampire(other));
                if (entity != player && !kin) {
                    int ticks = (4 + level.getRandom().nextInt(levelNow - 6)) * 20;
                    entity.addEffect(new MobEffectInstance(paralysed, ticks, 3));
                    entity.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, 6));
                }
            }
        } else {
            int count = 2 + level.getRandom().nextInt(levelNow - 7);
            for (int i = 0; i < count; i++) {
                Wolf pup = EntityTypes.WOLF.create(level, EntitySpawnReason.MOB_SUMMONED);
                if (pup != null) {
                    pup.snapTo(player.getX() + Mth.nextInt(level.getRandom(), -3, 3), player.getY(), player.getZ() + Mth.nextInt(level.getRandom(), -3, 3));
                    pup.tame(player);
                    var coil = WitcheryEffects.ALL.get("mortalcoil");
                    if (coil != null) {
                        pup.addEffect(new MobEffectInstance(coil, 200, 0));
                    }
                    level.addFreshEntity(pup);
                }
            }
        }
    }

    private static void snare(ServerPlayer player) {
        player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_SNARE.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
    }

    @SubscribeEvent
    static void onJump(LivingEvent.LivingJumpEvent event) {
        if (event.getEntity() instanceof Player player && WerewolfPlayer.isBeast(player)) {
            WerewolfPlayer.Boost boost = WerewolfPlayer.boost(player);
            if (boost != null) {
                var motion = player.getDeltaMovement();
                double leapX = 0;
                double leapZ = 0;
                if (player.isSprinting()) {
                    float yaw = player.getYRot() * Mth.DEG_TO_RAD;
                    leapX = -Mth.sin(yaw) * boost.leap();
                    leapZ = Mth.cos(yaw) * boost.leap();
                }
                player.setDeltaMovement(motion.x + leapX, motion.y + boost.jump(), motion.z + leapZ);
            }
        }
    }

    @SubscribeEvent
    static void onFall(LivingFallEvent event) {
        if (event.getEntity() instanceof Player player && WerewolfPlayer.isBeast(player)) {
            WerewolfPlayer.Boost boost = WerewolfPlayer.boost(player);
            if (boost != null) {
                event.setDistance(Math.max(0.0F, event.getDistance() - boost.fall()));
            }
        }
    }

    /** Damage to and from a werewolf in beast form, and the bite that spreads the curse. */
    @SubscribeEvent
    static void onHurt(LivingIncomingDamageEvent event) {
        var source = event.getSource();
        if (event.getEntity() instanceof Player victim) {
            if (WerewolfPlayer.isBeast(victim)) {
                WerewolfPlayer.Boost boost = WerewolfPlayer.boost(victim);
                boolean exempt = source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_DROWNING);
                if (boost != null && !exempt) {
                    float amount = event.getAmount();
                    if (!source.is(DamageTypeTags.IS_FIRE)) {
                        amount = Math.max(0.0F, amount - boost.resistance());
                    }
                    boolean fromWerewolf = source.getEntity() instanceof Wolfman || source.getEntity() instanceof WerewolfVillager
                            || source.getEntity() instanceof Player p && WerewolfPlayer.isBeast(p);
                    if (!fromWerewolf) {
                        amount = Werewolves.isSilverDamage(source) ? amount + 5.0F : Math.max(Math.min(amount, boost.damageCap()), 0.5F);
                    }
                    if (amount <= 0.0F) {
                        event.setCanceled(true);
                        return;
                    }
                    event.setAmount(amount);
                }
            }
            if (source.getEntity() instanceof Wolfman wolfman && wolfman.isInfectious()) {
                infect(victim);
            }
        }
        if (source.getEntity() instanceof Player attacker && WerewolfPlayer.isBeast(attacker)) {
            ItemStack held = attacker.getMainHandItem();
            if (!held.isEmpty() && held.has(DataComponents.WEAPON)) {
                event.setAmount(2.0F);
            }
            LivingEntity target = event.getEntity();
            if (WerewolfPlayer.level(attacker) >= 10 && com.witcheryport.Config.ALLOW_PLAYER_TO_PLAYER_WOLF_INFECTION.getAsBoolean() && target instanceof Player victim && target.getHealth() - event.getAmount() < target.getMaxHealth() * 0.25F
                    && target.getHealth() > 0 && attacker.level().getRandom().nextInt(4) == 1) {
                infect(victim);
            }
        }
    }

    /** Level 1 lycanthropy from a bite unless the victim or their armor is immune. */
    public static boolean infect(Player victim) {
        if (WerewolfPlayer.isWerewolf(victim) || Vampirism.isVampire(victim) || Werewolves.hasWolfsbane(victim)
                || HunterClothes.isFullSet(victim, true)) {
            return false;
        }
        WerewolfPlayer.setLevel(victim, 1);
        if (victim instanceof ServerPlayer serverVictim) {
            serverVictim.sendSystemMessage(Component.translatable("witchery.werewolf.infection").withStyle(net.minecraft.ChatFormatting.DARK_PURPLE));
        }
        return true;
    }

    /** A beast of level 4+ eats what it kills (8 food) unless it is undead. */
    @SubscribeEvent
    static void onKill(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        WolfTrials.onKill(player, event.getEntity(), event.getSource().getDirectEntity() == player);
        if (WerewolfPlayer.isBeast(player) && WerewolfPlayer.level(player) >= 4 && !event.getEntity().is(EntityTypeTags.UNDEAD)) {
            player.getFoodData().eat(8, 0.8F);
            if (player.getRandom().nextInt(3) == 0) {
                var victim = event.getEntity();
                player.level().playSound(null, victim.getX(), victim.getY(), victim.getZ(), FEED, SoundSource.PLAYERS, 0.5F, 1.0F);
            }
        }
    }

    @SubscribeEvent
    static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getTarget() instanceof Wolf wolf)
                || !WolfTrials.canBefriend(event.getEntity(), wolf)) return;
        if (event.getEntity() instanceof ServerPlayer player) WolfTrials.befriend(player, wolf);
        event.setCancellationResult(InteractionResult.SUCCESS_SERVER);
        event.setCanceled(true);
    }

    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        WerewolfPlayer.applyBoost(event.getEntity());
    }

    @SubscribeEvent
    static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        WerewolfPlayer.applyBoost(event.getEntity());
    }

    @SubscribeEvent
    static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        WerewolfPlayer.applyBoost(event.getEntity());
    }
}
