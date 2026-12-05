package com.witcheryport.item;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.block.PlantMineBlock;
import com.witcheryport.block.entity.PlacedItemBlockEntity;
import com.witcheryport.entity.Nightmare;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.vampire.Vampirism;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Exercises the player entry points for the Block 6 melee items in a loaded test chunk. */
public final class WeaponSelfTest {
    private WeaponSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos pos = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 20);
        FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "WeaponTest"));
        player.setInvulnerable(false);
        player.connection.markClientLoaded();
        player.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        List<String> failures = new ArrayList<>();
        List<Mob> mobs = new ArrayList<>();
        AABB area = new AABB(pos).inflate(7);
        List<ItemEntity> oldDrops = level.getEntitiesOfClass(ItemEntity.class, area);
        BlockState old = level.getBlockState(pos);
        BlockState oldBelow = level.getBlockState(pos.below());
        BlockState oldAbove = level.getBlockState(pos.above());
        try {
            ItemStack boline = wear(player, EquipmentSlot.MAINHAND, "boline");
            check(failures, level.setBlockAndUpdate(pos, Blocks.COBWEB.defaultBlockState()) && player.gameMode.destroyBlock(pos),
                    "the boline cuts cobwebs through normal mining");
            check(failures, hasDrop(level, area, oldDrops, new ItemStack(Items.COBWEB)) && boline.getDamageValue() == 0,
                    "the boline drops an intact cobweb without wear");

            level.setBlockAndUpdate(pos.below(), Blocks.DIRT.defaultBlockState());
            BlockState trap = WitcheryBlocks.ALL.get("plantmine").get().defaultBlockState()
                    .setValue(PlantMineBlock.FLOWER, PlantMineBlock.Flower.DANDELION)
                    .setValue(PlantMineBlock.TRAP, PlantMineBlock.Trap.INK);
            level.setBlockAndUpdate(pos, trap);
            player.gameMode.destroyBlock(pos);
            check(failures, hasDrop(level, area, oldDrops, PlantMineBlock.stackOf(trap)) && boline.getDamageValue() == 2,
                    "harvest preserves both trap properties and charges two durability");

            var rose = WitcheryBlocks.ALL.get("bloodrose").get();
            level.setBlockAndUpdate(pos, rose.defaultBlockState());
            player.gameMode.destroyBlock(pos);
            check(failures, hasDrop(level, area, oldDrops, new ItemStack(rose)), "the boline recovers a blood rose");
            int wearAfterRose = boline.getDamageValue();
            level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            player.gameMode.destroyBlock(pos);
            check(failures, boline.getDamageValue() == wearAfterRose + 2, "mining ordinary stone costs two durability");

            var sheep = EntityTypes.SHEEP.create(level, EntitySpawnReason.COMMAND);
            sheep.snapTo(pos.getX() + 2.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
            sheep.setNoAi(true);
            sheep.setNoGravity(true);
            sheep.setPersistenceRequired();
            level.addFreshEntity(sheep);
            mobs.add(sheep);
            ItemStack held = player.getMainHandItem();
            held.interactLivingEntity(player, sheep, InteractionHand.MAIN_HAND);
            held.interactLivingEntity(player, sheep, InteractionHand.MAIN_HAND);
            ItemStack wool = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace("white_wool")));
            check(failures, sheep.isSheared() && hasDrop(level, area, oldDrops, wool)
                    && held.getDamageValue() == wearAfterRose + 3, "shearing drops wool and a second use costs nothing");
            sheep.discard();

            ItemStack arthana = wear(player, EquipmentSlot.MAINHAND, "arthana");
            level.setBlockAndUpdate(pos, WitcheryBlocks.ALL.get("altar").get().defaultBlockState());
            BlockHitResult aboveAltar = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false);
            level.setBlockAndUpdate(pos.above(), Blocks.STONE.defaultBlockState());
            player.gameMode.useItemOn(player, level, arthana, InteractionHand.MAIN_HAND, aboveAltar);
            check(failures, player.getMainHandItem() == arthana && level.getBlockState(pos.above()).is(Blocks.STONE),
                    "a blocked altar neither consumes the arthana nor replaces the obstacle");
            level.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
            player.gameMode.useItemOn(player, level, arthana, InteractionHand.MAIN_HAND, aboveAltar);
            check(failures, player.getMainHandItem().isEmpty() && level.getBlockEntity(pos.above()) instanceof PlacedItemBlockEntity placed
                    && placed.getStack().is(WitcheryItems.ALL.get("arthana").get()), "the arthana can be laid on an altar");
            testArthanaDrops(level, mobs, failures);

            ItemStack cane = wear(player, EquipmentSlot.MAINHAND, "canesword");
            cane.setDamageValue(5);
            double sheathed = attackDamage(cane);
            player.setShiftKeyDown(true);
            cane.use(level, player, InteractionHand.MAIN_HAND);
            var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
            var saved = ItemStack.CODEC.parse(ops, ItemStack.CODEC.encodeStart(ops, cane).getOrThrow()).getOrThrow();
            double drawn = attackDamage(saved);
            testCaneReserve(level, pos, player, mobs, cane, failures);
            cane.use(level, player, InteractionHand.MAIN_HAND);
            player.setShiftKeyDown(false);
            check(failures, drawn > sheathed && saved.getDamageValue() == 5 && saved.has(DataComponents.BLOCKS_ATTACKS)
                    && attackDamage(cane) == sheathed && cane.getDamageValue() == 5
                    && player.getMainHandItem() == cane, "the cane switches combat damage without changing the stack or its wear");
            check(failures, cane.getMaxDamage() == new ItemStack(Items.DIAMOND_SWORD).getMaxDamage(),
                    "the cane has diamond durability");

            ItemStack pick = new ItemStack(WitcheryItems.ALL.get("kobolditepickaxe").get());
            check(failures, pick.getMaxDamage() == new ItemStack(Items.DIAMOND_PICKAXE).getMaxDamage()
                    && pick.isCorrectToolForDrops(Blocks.OBSIDIAN.defaultBlockState())
                    && pick.getDestroySpeed(Blocks.STONE.defaultBlockState()) == 8.0F,
                    "the koboldite pickaxe has diamond durability, speed and harvest tier");
            ItemStack silver = wear(player, EquipmentSlot.MAINHAND, "silversword");
            check(failures, com.witcheryport.entity.Werewolves.isSilverDamage(level.damageSources().playerAttack(player)),
                    "a direct hit with the silver sword counts as silver");
            silver.shrink(1);
            check(failures, !com.witcheryport.entity.Werewolves.isSilverDamage(level.damageSources().playerAttack(player)),
                    "an empty hand does not deal silver damage");

            ItemStack hand = wear(player, EquipmentSlot.MAINHAND, "deathshand");
            var target = pig(level, pos.east(2), mobs);
            var neighbor = pig(level, pos.east(3), mobs);
            target.getAttribute(Attributes.ARMOR).setBaseValue(20);
            hand.use(level, player, InteractionHand.MAIN_HAND);
            player.attack(target);
            check(failures, target.getHealth() == 8.0F && neighbor.getHealth() == 10.0F,
                    "the hand deals 2 touch damage to one target without the set");
            wear(player, EquipmentSlot.HEAD, "deathscowl");
            wear(player, EquipmentSlot.CHEST, "deathsrobe");
            wear(player, EquipmentSlot.FEET, "deathsfeet");
            hand.use(level, player, InteractionHand.MAIN_HAND);
            player.getFoodData().setFoodLevel(0);
            player.setHealth(10);
            target.invulnerableTime = 0;
            player.attack(target);
            check(failures, target.getHealth() == 3.0F && neighbor.getHealth() == 5.0F
                    && player.getFoodData().getFoodLevel() == 20 && player.getHealth() == 16.0F,
                    "the hungry scythe hits both targets and restores food and health per hit (target=" + target.getHealth()
                            + ", neighbor=" + neighbor.getHealth() + ", food=" + player.getFoodData().getFoodLevel()
                            + ", player=" + player.getHealth() + ")");
            player.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
            neighbor.invulnerableTime = 0;
            float before = target.getHealth();
            player.attack(neighbor);
            check(failures, neighbor.getHealth() == 3.0F && target.getHealth() == before,
                    "removing one set piece immediately disables the area attack");
            player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);

            testSpear(level, pos, area, player, mobs, failures);
            testNightmareDefense(level, pos, player, mobs, failures);
        } finally {
            mobs.forEach(Mob::discard);
            level.getEntitiesOfClass(ItemEntity.class, area).stream()
                    .filter(item -> !oldDrops.contains(item)).forEach(ItemEntity::discard);
            level.setBlockAndUpdate(pos.above(), oldAbove);
            level.setBlockAndUpdate(pos, old);
            level.setBlockAndUpdate(pos.below(), oldBelow);
        }

        String result = failures.isEmpty() ? "Weapon self-test: all checks passed" : "Weapon self-test FAILED: " + String.join(", ", failures);
        if (failures.isEmpty()) {
            Witchery.LOGGER.info(result);
            source.sendSuccess(() -> Component.literal(result), false);
            return 1;
        }
        Witchery.LOGGER.error(result);
        source.sendFailure(Component.literal(result));
        return 0;
    }

    private static void testArthanaDrops(ServerLevel level, List<Mob> mobs, List<String> failures) {
        var skeleton = EntityTypes.SKELETON.create(level, EntitySpawnReason.COMMAND);
        var zombie = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
        mobs.add(skeleton);
        mobs.add(zombie);
        RandomSource random = RandomSource.create(0xB011);
        int skeletonHeads = 0;
        int zombieHeads = 0;
        int lootingHeads = 0;
        int dust = 0;
        var spectralDust = WitcheryItems.ALL.get("ingredient_spectraldust").get();
        for (int i = 0; i < 4000; i++) {
            ItemStack drop = ArthanaEvents.rollDrop(skeleton, true, 0, random);
            if (drop.is(Items.SKELETON_SKULL)) skeletonHeads++;
            if (drop.is(spectralDust)) dust++;
            if (ArthanaEvents.rollDrop(zombie, true, 0, random).is(Items.ZOMBIE_HEAD)) zombieHeads++;
            if (ArthanaEvents.rollDrop(skeleton, true, 2, random).is(Items.SKELETON_SKULL)) lootingHeads++;
        }
        check(failures, skeletonHeads >= 160 && skeletonHeads <= 240 && zombieHeads >= 50 && zombieHeads <= 110
                && lootingHeads >= 530 && lootingHeads <= 670 && dust >= 110 && dust <= 200,
                "the arthana rolls skeleton head, zombie head, looting and dust rates ("
                        + skeletonHeads + ", " + zombieHeads + ", " + lootingHeads + ", " + dust + ")");
        check(failures, ArthanaEvents.rollDrop(skeleton, false, 2, random).isEmpty(),
                "kills without an arthana do not receive its loot");
    }

    private static void testCaneReserve(ServerLevel level, BlockPos pos, FakePlayer player, List<Mob> mobs, ItemStack cane,
            List<String> failures) {
        var villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
        villager.snapTo(pos.getX() + 2.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        villager.setNoAi(true);
        villager.setNoGravity(true);
        villager.setPersistenceRequired();
        level.addFreshEntity(villager);
        mobs.add(villager);
        Vampirism.setLevel(player, 1);
        Vampirism.setBlood(player, 0);
        villager.hurtServer(level, level.damageSources().playerAttack(player), 100.0F);
        player.setShiftKeyDown(false);
        cane.use(level, player, InteractionHand.MAIN_HAND);
        check(failures, Vampirism.blood(player) == 0, "the drawn cane does not spend the blood reserve");
        player.stopUsingItem();
        player.setShiftKeyDown(true);
        cane.use(level, player, InteractionHand.MAIN_HAND);
        player.setShiftKeyDown(false);
        cane.use(level, player, InteractionHand.MAIN_HAND);
        check(failures, Vampirism.blood(player) > 0, "a vampire can drink the blood of a cane sword kill while sheathed");
        Vampirism.setBlood(player, 0);
        cane.use(level, player, InteractionHand.MAIN_HAND);
        check(failures, Vampirism.blood(player) == 0, "a spent cane blood reserve cannot be drunk again");
        Vampirism.setLevel(player, 0);
        player.setShiftKeyDown(true);
        cane.use(level, player, InteractionHand.MAIN_HAND);
    }

    private static void testSpear(ServerLevel level, BlockPos pos, AABB area, FakePlayer player, List<Mob> mobs,
            List<String> failures) {
        ItemStack spear = wear(player, EquipmentSlot.MAINHAND, "huntsmanspear");
        Mob attacker = pig(level, pos.south(2), mobs);
        List<Wolf> originalWolves = level.getEntitiesOfClass(Wolf.class, area);
        var hit = level.damageSources().mobAttack(attacker);
        player.setYHeadRot(0.0F);
        player.setHealth(player.getMaxHealth());
        player.invulnerableTime = 0;
        player.hurtServer(level, hit, 2.0F);
        check(failures, player.getHealth() == player.getMaxHealth() - 2.0F
                && level.getEntitiesOfClass(Wolf.class, area).size() == originalWolves.size(),
                "holding the spear without blocking neither blocks a hit nor summons a wolf");
        spear.use(level, player, InteractionHand.MAIN_HAND);
        check(failures, player.isBlocking(), "right-clicking with the spear starts blocking");
        try {
            player.invulnerableTime = 0;
            player.setHealth(player.getMaxHealth());
            player.hurtServer(level, level.damageSources().fall(), 2.0F);
            check(failures, player.getHealth() == player.getMaxHealth() - 2.0F
                    && level.getEntitiesOfClass(Wolf.class, area).size() == originalWolves.size(), "blocking does not prevent fall damage or summon a wolf");
            player.invulnerableTime = 0;
            player.setHealth(player.getMaxHealth());
            player.hurtServer(level, hit, 2.0F);
            check(failures, player.getHealth() == player.getMaxHealth() - 1.0F, "blocking with the spear halves a frontal hit");
            for (int i = 0; i < 40; i++) {
                if (level.getEntitiesOfClass(Wolf.class, area).size() > originalWolves.size()) {
                    break;
                }
                player.invulnerableTime = 0;
                player.setHealth(player.getMaxHealth());
                player.hurtServer(level, hit, 2.0F);
            }
            check(failures, !level.getEntitiesOfClass(Wolf.class, area, wolf -> !originalWolves.contains(wolf)
                    && wolf.getTarget() == attacker && wolf.hasEffect(net.minecraft.world.effect.MobEffects.STRENGTH)).isEmpty(),
                    "blocking a creature with the spear can summon a wolf that attacks that creature");
        } finally {
            player.stopUsingItem();
            level.getEntitiesOfClass(Wolf.class, area).stream().filter(wolf -> !originalWolves.contains(wolf)).forEach(Mob::discard);
        }
    }

    private static void testNightmareDefense(ServerLevel level, BlockPos pos, FakePlayer player, List<Mob> mobs,
            List<String> failures) {
        Nightmare ordinary = nightmare(level, pos.west(2), mobs);
        Nightmare speared = nightmare(level, pos.west(4), mobs);
        var damage = level.damageSources().playerAttack(player);
        player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        check(failures, ordinary.hurtServer(level, damage, 50.0F) && ordinary.getHealth() == 85.0F,
                "a Nightmare outside its defense window takes at most 15 damage");
        wear(player, EquipmentSlot.MAINHAND, "huntsmanspear");
        check(failures, speared.hurtServer(level, damage, 5.0F) && speared.getHealth() == 95.0F,
                "the opening spear hit damages the Nightmare");

        // The test runs in the Overworld and can also run in a test level with the Spirit World key.
        boolean spiritWorld = level.dimension().identifier().equals(Identifier.fromNamespaceAndPath("witchery", "spiritworld"));
        int spearWindow = spiritWorld ? 40 : 30;
        int normalWindow = spiritWorld ? 80 : 40;
        for (int i = 1; i < spearWindow; i++) {
            ordinary.tick();
            speared.tick();
        }
        check(failures, !speared.hurtServer(level, damage, 5.0F) && speared.getHealth() == 95.0F,
                "a spear hit one tick before the shortened window expires is blocked");
        ordinary.tick();
        speared.tick();
        check(failures, speared.hurtServer(level, damage, 5.0F) && speared.getHealth() == 90.0F
                && !ordinary.hurtServer(level, damage, 5.0F) && ordinary.getHealth() == 85.0F,
                "the spear window ends first and an already active ordinary window still blocks the spear");
        for (int i = spearWindow; i < normalWindow - 1; i++) {
            ordinary.tick();
        }
        check(failures, !ordinary.hurtServer(level, damage, 5.0F) && ordinary.getHealth() == 85.0F,
                "an ordinary window still blocks a hit one tick before expiry");
        ordinary.tick();
        check(failures, ordinary.hurtServer(level, damage, 5.0F) && ordinary.getHealth() == 80.0F,
                "the ordinary opening window expires on schedule");
        check(failures, ordinary.hurtServer(level, level.damageSources().genericKill(), Float.MAX_VALUE) && !ordinary.isAlive(),
                "the administrative kill damage still bypasses Nightmare defense");

        BlockPos fluidPos = pos.south(4);
        BlockState previous = level.getBlockState(fluidPos);
        Nightmare submerged = nightmare(level, fluidPos, mobs);
        try {
            level.setBlockAndUpdate(fluidPos, WitcheryBlocks.ALL.get("spiritflowing").get().defaultBlockState());
            submerged.hurtServer(level, damage, 5.0F);
            // Suppress the ordinary vanilla hit cooldown to isolate the Nightmare's extra protection.
            submerged.invulnerableTime = 0;
            check(failures, submerged.hurtServer(level, damage, 5.0F) && submerged.getHealth() == 90.0F,
                    "Flowing Spirit prevents a Nightmare from entering its defense window");
        } finally {
            level.setBlockAndUpdate(fluidPos, previous);
        }
    }

    private static Nightmare nightmare(ServerLevel level, BlockPos pos, List<Mob> mobs) {
        Nightmare nightmare = WitcheryEntities.NIGHTMARE.get().create(level, EntitySpawnReason.COMMAND);
        nightmare.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        nightmare.setNoAi(true);
        nightmare.setNoGravity(true);
        nightmare.setPersistenceRequired();
        level.addFreshEntity(nightmare);
        mobs.add(nightmare);
        return nightmare;
    }

    private static Mob pig(ServerLevel level, BlockPos pos, List<Mob> mobs) {
        var pig = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
        pig.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        pig.setNoAi(true);
        pig.setNoGravity(true);
        pig.setPersistenceRequired();
        level.addFreshEntity(pig);
        mobs.add(pig);
        return pig;
    }

    private static double attackDamage(ItemStack stack) {
        return stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY)
                .compute(Attributes.ATTACK_DAMAGE, 1.0, EquipmentSlot.MAINHAND);
    }

    private static ItemStack wear(FakePlayer player, EquipmentSlot slot, String name) {
        ItemStack stack = new ItemStack(WitcheryItems.ALL.get(name).get());
        player.setItemSlot(slot, stack);
        return stack;
    }

    private static boolean hasDrop(ServerLevel level, AABB area, List<ItemEntity> oldDrops, ItemStack expected) {
        return !level.getEntitiesOfClass(ItemEntity.class, area, drop -> !oldDrops.contains(drop)
                && ItemStack.isSameItemSameComponents(drop.getItem(), expected)).isEmpty();
    }

    private static void check(List<String> failures, boolean ok, String description) {
        if (!ok) {
            failures.add(description);
        }
    }
}
