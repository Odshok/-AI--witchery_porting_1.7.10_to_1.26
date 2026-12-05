package com.witcheryport.item;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.entity.Werewolves;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryEffects;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.vampire.Vampirism;
import com.witcheryport.werewolf.WerewolfEvents;
import com.witcheryport.werewolf.WerewolfPlayer;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Exercises the moon charm and hunter clothing through item use, block interaction and the damage pipeline. */
public final class ProtectionSelfTest {
    private ProtectionSelfTest() {}

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos pos = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 24);
        if (!level.hasChunksAt(pos.offset(-4, 0, -4), pos.offset(4, 0, 4))) {
            source.sendFailure(Component.literal("Protection self-test needs a loaded test area"));
            return 0;
        }
        List<String> failures = new ArrayList<>();
        TestPlayer player = new TestPlayer(level, pos);
        try {
            testAltar(level, player, pos, failures);
            testCharm(level, player, failures);
            testArmor(level, pos, failures);
        } finally {
            player.discard();
        }
        if (failures.isEmpty()) {
            Witchery.LOGGER.info("Protection self-test: all checks passed (full moon: {})", Werewolves.isFullMoon(level, Vec3.atCenterOf(pos)));
            source.sendSuccess(() -> Component.literal("Protection self-test: all checks passed"), false);
            return 1;
        }
        for (String failure : failures) {
            Witchery.LOGGER.error("Protection self-test FAILED: {}", failure);
            source.sendFailure(Component.literal("Protection self-test FAILED: " + failure));
        }
        return 0;
    }

    private static void testAltar(ServerLevel level, TestPlayer player, BlockPos pos, List<String> failures) {
        var original = level.getBlockState(pos);
        var altar = WitcheryBlocks.ALL.get("wolfaltar").get().defaultBlockState();
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        var charm = WitcheryItems.ALL.get("mooncharm").get();
        AABB area = new AABB(pos).inflate(3);
        var previous = level.getEntitiesOfClass(ItemEntity.class, area);
        try {
            level.setBlockAndUpdate(pos, altar);
            var gold = new ItemStack(Items.GOLD_INGOT, 5);
            player.setItemInHand(InteractionHand.MAIN_HAND, gold);
            WerewolfPlayer.setLevel(player, 1);
            altar.useItemOn(gold, level, player, InteractionHand.MAIN_HAND, hit);
            check(failures, WerewolfPlayer.level(player) == 2 && gold.getCount() == 2,
                    "the first gold offering advances a level-one werewolf");
            level.getEntitiesOfClass(ItemEntity.class, area, drop -> !previous.contains(drop)).forEach(ItemEntity::discard);
            var twoGold = new ItemStack(Items.GOLD_INGOT, 2);
            player.setItemInHand(InteractionHand.MAIN_HAND, twoGold);
            altar.useItemOn(twoGold, level, player, InteractionHand.MAIN_HAND, hit);
            check(failures, twoGold.getCount() == 2 && level.getEntitiesOfClass(ItemEntity.class, area, drop -> !previous.contains(drop)).isEmpty(),
                    "the altar refuses fewer than three ingots");
            gold = new ItemStack(Items.GOLD_INGOT, 5);
            player.setItemInHand(InteractionHand.MAIN_HAND, gold);
            boolean redeemed = altar.useItemOn(gold, level, player, InteractionHand.MAIN_HAND, hit).consumesAction();
            var drops = level.getEntitiesOfClass(ItemEntity.class, area, drop -> !previous.contains(drop));
            check(failures, redeemed && gold.getCount() == 2 && drops.size() == 1 && drops.getFirst().getItem().is(charm),
                    "the altar exchanges exactly three gold ingots for one moon charm");
        } finally {
            level.getEntitiesOfClass(ItemEntity.class, area, drop -> !previous.contains(drop)).forEach(ItemEntity::discard);
            level.setBlockAndUpdate(pos, original);
        }
    }

    private static void testCharm(ServerLevel level, TestPlayer player, List<String> failures) {
        var charm = new ItemStack(WitcheryItems.ALL.get("mooncharm").get());
        player.setItemInHand(InteractionHand.MAIN_HAND, charm);
        var item = charm.getItem();
        check(failures, charm.getMaxDamage() == 49 && charm.getMaxStackSize() == 1 && charm.getRarity() == Rarity.RARE
                && item.getUseDuration(charm, player) == 60 && item.getUseAnimation(charm) == ItemUseAnimation.BOW,
                "the charm has the legacy rarity, durability and use pose");
        var anvil = new AnvilMenu(1, player.getInventory());
        ItemStack worn = charm.copy();
        worn.setDamageValue(25);
        anvil.setItem(0, 0, worn);
        anvil.setItem(1, 0, new ItemStack(Items.IRON_INGOT));
        check(failures, anvil.getSlot(anvil.getResultSlot()).getItem().isEmpty(), "the anvil cannot repair a charm with iron");
        anvil.setItem(1, 0, new ItemStack(Items.GOLD_INGOT));
        ItemStack repaired = anvil.getSlot(anvil.getResultSlot()).getItem();
        check(failures, repaired.is(item) && repaired.getDamageValue() == 13 && worn.getDamageValue() == 25,
                "one gold ingot repairs 12 damage in an anvil");
        WerewolfPlayer.setLevel(player, 2);
        WerewolfEvents.update(player);
        check(failures, WerewolfPlayer.form(player) == WerewolfPlayer.FORM_NONE, "a carried charm suppresses the automatic wolf form");
        if (!Werewolves.isFullMoon(level, player.position())) {
            WerewolfEvents.shift(player);
            check(failures, WerewolfPlayer.form(player) == WerewolfPlayer.FORM_NONE && charm.getDamageValue() == 0,
                    "outside full moon, the form change requires holding use on the charm");
        }
        player.use(charm, 56);
        check(failures, WerewolfPlayer.form(player) == WerewolfPlayer.FORM_NONE && charm.getDamageValue() == 0,
                "release before the level-two activation leaves the charm and form intact");
        player.use(charm, 60);
        check(failures, WerewolfPlayer.form(player) == WerewolfPlayer.FORM_WOLF && charm.getDamageValue() == 1,
                "holding the charm at level two changes to wolf once");
        WerewolfEvents.update(player);
        check(failures, WerewolfPlayer.form(player) == WerewolfPlayer.FORM_WOLF, "carrying the charm retains the chosen form");
        player.setShiftKeyDown(true);
        player.use(charm, 60);
        check(failures, WerewolfPlayer.form(player) == WerewolfPlayer.FORM_NONE && charm.getDamageValue() == 2,
                "crouching as a level-two wolf returns to human form");
        WerewolfPlayer.setLevel(player, 5);
        player.use(charm, 45);
        check(failures, WerewolfPlayer.form(player) == WerewolfPlayer.FORM_WOLFMAN && charm.getDamageValue() == 3,
                "at level five a crouched use changes directly to wolfman at tick 45");
        player.setShiftKeyDown(false);
        player.use(charm, 60);
        check(failures, WerewolfPlayer.form(player) == WerewolfPlayer.FORM_WOLF && charm.getDamageValue() == 4,
                "using the charm while standing changes a wolfman to a wolf");
        var wolfsbane = WitcheryEffects.ALL.get("wolfsbane");
        player.addEffect(new MobEffectInstance(wolfsbane, 100, 2));
        player.use(charm, 60);
        check(failures, WerewolfPlayer.form(player) == WerewolfPlayer.FORM_WOLF && charm.getDamageValue() == 5,
                "strong wolfsbane blocks changing form but spends a use");
        player.removeEffect(wolfsbane);
        player.addEffect(new MobEffectInstance(wolfsbane, 100, 1));
        player.use(charm, 60);
        check(failures, WerewolfPlayer.form(player) == WerewolfPlayer.FORM_NONE && charm.getDamageValue() == 6,
                "weak wolfsbane permits changing form at level five");
        player.removeEffect(wolfsbane);
        WerewolfPlayer.setLevel(player, 1);
        charm.setDamageValue(48);
        player.use(charm, 60);
        check(failures, charm.isEmpty() && WerewolfPlayer.form(player) == WerewolfPlayer.FORM_NONE,
                "a failed level-one attempt spends the charm's last use");
        if (Werewolves.isFullMoon(level, player.position())) {
            WerewolfEvents.update(player);
            check(failures, WerewolfPlayer.form(player) == WerewolfPlayer.FORM_WOLF,
                    "after the last charm breaks the full moon changes the player again");
        }
    }

    private static void testArmor(ServerLevel level, BlockPos pos, List<String> failures) {
        var wolf = WitcheryEntities.WOLFMAN.get().create(level, EntitySpawnReason.COMMAND);
        var vampire = WitcheryEntities.VAMPIRE.get().create(level, EntitySpawnReason.COMMAND);
        var pig = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
        var wearer = new TestPlayer(level, pos);
        var biteTarget = new TestPlayer(level, pos);
        try {
            var plain = new ItemStack(WitcheryItems.ALL.get("huntercoat").get());
            var silver = new ItemStack(WitcheryItems.ALL.get("huntercoatsilvered").get());
            var garlic = new ItemStack(WitcheryItems.ALL.get("huntercoatgarlicked").get());
            float wolfHealth = wolf.getHealth();
            float plainDamage = hit(wearer, plain, wearer.damageSources().mobAttack(wolf));
            check(failures, plain.getDamageValue() > 0 && wolf.getHealth() == wolfHealth, "plain clothing wears and does not reflect");
            float silverDamage = hit(wearer, silver, wearer.damageSources().mobAttack(wolf));
            check(failures, silverDamage > 0 && silverDamage < plainDamage && silver.getDamageValue() == 0 && wolf.getHealth() < wolfHealth,
                    "one silvered piece reduces werewolf damage, reflects damage and keeps its durability");
            hit(wearer, silver, wearer.damageSources().mobAttack(pig));
            check(failures, silver.getDamageValue() > 0, "a normal attack still wears silvered armor");

            float vampireHealth = vampire.getHealth();
            plainDamage = hit(wearer, plain, wearer.damageSources().mobAttack(vampire));
            float garlicDamage = hit(wearer, garlic, wearer.damageSources().mobAttack(vampire));
            check(failures, garlicDamage > 0 && garlicDamage < plainDamage && garlic.getDamageValue() == 0
                    && vampire.getHealth() == vampireHealth, "garlicked clothing reduces vampire damage without wearing or harming the vampire");
            wolf.invulnerableTime = 0;
            wolfHealth = wolf.getHealth();
            hit(wearer, garlic, wearer.damageSources().mobAttack(wolf));
            check(failures, wolf.getHealth() < wolfHealth && garlic.getDamageValue() == 0, "garlicked armor retains its silver protection");

            WerewolfPlayer.setLevel(wearer, 1);
            wearer.setItemSlot(EquipmentSlot.CHEST, silver);
            wearer.invulnerableTime = 0;
            wearer.tickCount = 2;
            float health = wearer.getHealth();
            NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(wearer));
            check(failures, wearer.getHealth() < health, "silver periodically hurts a werewolf even in human form");
            WerewolfPlayer.setLevel(wearer, 0);
            Vampirism.setLevel(wearer, 1);
            wearer.setItemSlot(EquipmentSlot.CHEST, garlic);
            wearer.invulnerableTime = 0;
            health = wearer.getHealth();
            NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(wearer));
            check(failures, wearer.getHealth() < health, "garlicked armor periodically hurts a vampire wearer");

            wolf.setInfectious(true);
            biteTarget.setItemSlot(EquipmentSlot.HEAD, new ItemStack(WitcheryItems.ALL.get("hunterhatsilvered").get()));
            biteTarget.setItemSlot(EquipmentSlot.LEGS, new ItemStack(WitcheryItems.ALL.get("hunterlegssilvered").get()));
            biteTarget.setItemSlot(EquipmentSlot.FEET, new ItemStack(WitcheryItems.ALL.get("hunterbootsgarlicked").get()));
            hit(biteTarget, garlic.copy(), biteTarget.damageSources().mobAttack(wolf));
            check(failures, WerewolfPlayer.level(biteTarget) == 0, "four silvered or garlicked pieces block an infectious bite");
            hit(biteTarget, plain.copy(), biteTarget.damageSources().mobAttack(wolf));
            check(failures, WerewolfPlayer.level(biteTarget) == 1, "one plain piece leaves the victim open to infection");
        } finally {
            wolf.discard();
            vampire.discard();
            pig.discard();
            wearer.discard();
            biteTarget.discard();
        }
    }

    private static float hit(TestPlayer player, ItemStack armor, DamageSource source) {
        player.setItemSlot(EquipmentSlot.CHEST, armor);
        player.tick();
        player.setHealth(player.getMaxHealth());
        player.invulnerableTime = 0;
        player.hurtServer(player.level(), source, 10.0F);
        return player.getMaxHealth() - player.getHealth();
    }

    private static void check(List<String> failures, boolean passed, String description) {
        if (!passed) failures.add(description);
    }

    private static final class TestPlayer extends FakePlayer {
        TestPlayer(ServerLevel level, BlockPos pos) {
            super(level, new GameProfile(UUID.randomUUID(), "WitcheryWard"));
            snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0F, 0.0F);
            connection.markClientLoaded();
            setInvulnerable(false);
            setNoGravity(true);
        }

        void use(ItemStack stack, int ticks) {
            stack.use(level(), this, InteractionHand.MAIN_HAND);
            for (int i = 0; i < ticks && isUsingItem(); i++) {
                updateUsingItem(getUseItem());
            }
            if (isUsingItem()) releaseUsingItem();
        }
    }
}
