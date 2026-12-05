package com.witcheryport.item;

import java.util.List;

import com.witcheryport.block.KettleBlock;
import com.witcheryport.brewing.KettleRecipes;
import com.witcheryport.curse.Curses;
import com.witcheryport.infusion.Infusions;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.ServerChatEvent;

/** Scenarios for wearing, charging and using the clothing added by block 6. */
final class ClothesPassivesSelfTest {
    private ClothesPassivesSelfTest() {
    }

    static void run(ServerLevel level, FakePlayer wearer, FakePlayer other, Mob pig, List<String> failures) {
        testRobes(level, wearer, failures);
        testBabaHat(level, wearer, pig, failures);
        testBelts(level, wearer, pig, failures);
        testShoes(level, wearer, pig, failures);
        testRubySlippers(level, wearer, failures);
        testDeathClothes(level, wearer, failures);
        testEarmuffs(level, wearer, failures);
        testGoblinEquipment(level, wearer, other, failures);
    }

    private static void testRobes(ServerLevel level, FakePlayer wearer, List<String> failures) {
        Mob creeper = EntityTypes.CREEPER.create(level, EntitySpawnReason.COMMAND);
        Mob zombie = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
        if (creeper == null || zombie == null) {
            failures.add("Could not create attackers for the robe tests");
            return;
        }
        try {
            wear(wearer, EquipmentSlot.CHEST, "witchrobe");
            creeper.setTarget(wearer);
            zombie.setTarget(wearer);
            check(failures, creeper.getTarget() == null && zombie.getTarget() == wearer,
                    "Witch's Robes should repel creepers, but not zombies");
            wear(wearer, EquipmentSlot.CHEST, "necromancerrobe");
            creeper.setTarget(wearer);
            zombie.setTarget(wearer);
            check(failures, creeper.getTarget() == wearer && zombie.getTarget() == null,
                    "Necromancer's Robes should repel zombies, but not creepers");

            var regular = new KettleRecipes.Recipe(Items.POTION, 3, 1, 0, 500, 0, "", true, List.of());
            var raising = new KettleRecipes.Recipe(stack("ingredient_brewraising").getItem(), 3, 1, 0, 500, 0, "", true, List.of());
            check(failures, countKettleBonuses(wearer, raising) > 300 && countKettleBonuses(wearer, regular) == 0,
                    "Necromancer's Robes should add brews of raising only");
            wear(wearer, EquipmentSlot.CHEST, "witchrobe");
            check(failures, countKettleBonuses(wearer, regular) > 300 && countKettleBonuses(wearer, raising) == 0,
                    "Witch's Robes should add ordinary kettle brews only");
        } finally {
            creeper.discard();
            zombie.discard();
            wearer.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        }
    }

    private static int countKettleBonuses(FakePlayer wearer, KettleRecipes.Recipe recipe) {
        RandomSource random = RandomSource.create(1280);
        int bonus = 0;
        for (int draw = 0; draw < 1000; draw++) {
            bonus += KettleBlock.clothingBonus(random, wearer, recipe);
        }
        return bonus;
    }

    private static void testBabaHat(ServerLevel level, FakePlayer wearer, Mob attacker, List<String> failures) {
        Vec3 origin = wearer.position();
        BlockPos here = wearer.blockPosition();
        Vec3 ground = new Vec3(origin.x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, here.getX(), here.getZ()), origin.z);
        try {
            wearer.snapTo(ground.x, ground.y, ground.z, 0, 0);
            wear(wearer, EquipmentSlot.HEAD, "babashat");
            resetHealth(wearer);
            wearer.hurtServer(level, level.damageSources().mobAttack(attacker), 4);
            check(failures, wearer.getHealth() < wearer.getMaxHealth() && wearer.position().equals(ground),
                    "Baba Yaga's Hat rescued a player without infusion");
            Infusions.infuse(wearer, Infusions.LIGHT, 20);
            boolean escaped = false;
            for (int hit = 0; hit < 80 && !escaped; hit++) {
                resetHealth(wearer);
                wearer.hurtServer(level, level.damageSources().mobAttack(attacker), 4);
                escaped = !wearer.position().equals(ground) && wearer.getHealth() == wearer.getMaxHealth();
            }
            check(failures, escaped && Infusions.charges(wearer) == 15,
                    "Baba Yaga's Hat did not cancel a hit and move an infused player for five charges");
        } finally {
            wearer.snapTo(origin.x, origin.y, origin.z, 0, 0);
            wearer.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            Infusions.clear(wearer);
        }
    }

    private static void testBelts(ServerLevel level, FakePlayer wearer, Mob attacker, List<String> failures) {
        BlockPos ground = wearer.blockPosition().below();
        var original = level.getBlockState(ground);
        try {
            ItemStack bark = wear(wearer, EquipmentSlot.LEGS, "barkbelt");
            wear(wearer, EquipmentSlot.CHEST, "witchrobe");
            level.setBlock(ground, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            WitchClothesEvents.tick(wearer, 100);
            check(failures, bark.getOrDefault(WitcheryComponents.BARK_CHARGES.get(), 0) == 0, "Bark Belt charged on stone");
            level.setBlock(ground, Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
            for (int step = 1; step <= 8; step++) {
                WitchClothesEvents.tick(wearer, step * 100L);
            }
            check(failures, bark.getOrDefault(WitcheryComponents.BARK_CHARGES.get(), 0) == 4,
                    "Bark Belt did not cap its charges at two per witch clothing piece");
            wearer.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            resetHealth(wearer);
            wearer.hurtServer(level, level.damageSources().mobAttack(attacker), 4);
            int remaining = bark.getOrDefault(WitcheryComponents.BARK_CHARGES.get(), 0);
            check(failures, wearer.getHealth() == wearer.getMaxHealth() && remaining <= 1,
                    "Charged Bark Belt did not absorb a mob attack at its reduced equipment capacity");
            wearer.invulnerableTime = 0;
            attacker.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.WOODEN_SWORD));
            wearer.hurtServer(level, level.damageSources().mobAttack(attacker), 4);
            check(failures, wearer.getHealth() < wearer.getMaxHealth() && bark.getOrDefault(WitcheryComponents.BARK_CHARGES.get(), 0) == remaining,
                    "A wooden sword should bypass bark without consuming a piece");
            attacker.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);

            ItemStack belt = stack("bitingbelt");
            belt.setDamageValue(3);
            ItemStack charged = addPotion(level, belt, Potions.POISON);
            charged = addPotion(level, charged, Potions.SWIFTNESS);
            check(failures, !charged.isEmpty() && charged.getDamageValue() == 3,
                    "Charging Biting Belt failed or reset its wear");
            wearer.setItemSlot(EquipmentSlot.LEGS, charged);
            resetHealth(wearer);
            wearer.hurtServer(level, level.damageSources().mobAttack(attacker), 2);
            check(failures, attacker.hasEffect(MobEffects.POISON) && !wearer.hasEffect(MobEffects.POISON)
                    && !wearer.hasEffect(MobEffects.SPEED) && wearer.getHealth() < wearer.getMaxHealth() - 2,
                    "First belt potion should poison the attacker and bite the wearer");
            wearer.invulnerableTime = 0;
            wearer.hurtServer(level, level.damageSources().mobAttack(attacker), 2);
            check(failures, wearer.hasEffect(MobEffects.SPEED)
                            && charged.getOrDefault(WitcheryComponents.BITING_POTIONS.get(), List.of()).isEmpty(),
                    "Second belt potion should speed up its wearer and empty the potion queue");
            attacker.removeEffect(MobEffects.POISON);
            wearer.removeEffect(MobEffects.SPEED);
            charged = addPotion(level, belt, Potions.FIRE_RESISTANCE);
            wearer.setItemSlot(EquipmentSlot.LEGS, charged);
            resetHealth(wearer);
            wearer.hurtServer(level, level.damageSources().mobAttack(attacker), 2);
            check(failures, !wearer.hasEffect(MobEffects.FIRE_RESISTANCE), "Biting Belt spent its fire protection on melee");
            wearer.invulnerableTime = 0;
            wearer.hurtServer(level, level.damageSources().inFire(), 2);
            check(failures, wearer.hasEffect(MobEffects.FIRE_RESISTANCE)
                            && charged.getOrDefault(WitcheryComponents.BITING_POTIONS.get(), List.of()).isEmpty(),
                    "Fire damage should activate the Biting Belt's fire resistance");
        } finally {
            level.setBlock(ground, original, Block.UPDATE_ALL);
            wearer.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
            wearer.removeEffect(MobEffects.FIRE_RESISTANCE);
        }
    }

    private static ItemStack addPotion(ServerLevel level, ItemStack belt, net.minecraft.core.Holder<net.minecraft.world.item.alchemy.Potion> potion) {
        ItemStack bottle = new ItemStack(Items.POTION);
        bottle.set(DataComponents.POTION_CONTENTS, new PotionContents(potion));
        CraftingInput input = CraftingInput.of(2, 1, List.of(belt, bottle));
        return level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level)
                .map(recipe -> recipe.value().assemble(input)).orElse(ItemStack.EMPTY);
    }

    private static void testShoes(ServerLevel level, FakePlayer wearer, Mob pig, List<String> failures) {
        BlockPos at = wearer.blockPosition();
        BlockPos water = at.below();
        BlockPos lava = water.east();
        BlockPos crop = at.south();
        BlockPos plate = at.west(2);
        var positions = List.of(water, lava, crop.below(), crop, plate.below(), plate);
        var originals = positions.stream().map(level::getBlockState).toList();
        Vec3 pigPosition = pig.position();
        Vec3 plateCenter = Vec3.atBottomCenterOf(plate);
        ItemEntity droppedItem = new ItemEntity(level, plateCenter.x, plateCenter.y, plateCenter.z, new ItemStack(Items.STICK));
        try {
            level.setBlock(water, Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
            level.setBlock(lava, Blocks.LAVA.defaultBlockState(), Block.UPDATE_CLIENTS);
            wear(wearer, EquipmentSlot.FEET, "iceslippers");
            Vec3 origin = wearer.position();
            wearer.setPos(at.getX() + 0.95, at.getY(), at.getZ() + 0.5);
            WitchClothesEvents.tick(wearer, 1);
            check(failures, level.getBlockState(water).is(Blocks.PACKED_ICE) && level.getBlockState(lava).is(Blocks.OBSIDIAN),
                    "Icy Slippers did not turn surface water into packed ice and lava into obsidian");
            wearer.setPos(origin);

            level.setBlock(crop.below(), Blocks.FARMLAND.defaultBlockState(), Block.UPDATE_CLIENTS);
            level.setBlock(crop, Blocks.WHEAT.defaultBlockState(), Block.UPDATE_CLIENTS);
            wear(wearer, EquipmentSlot.FEET, "seepingshoes");
            wearer.setOnGround(false);
            wearer.addEffect(new MobEffectInstance(MobEffects.POISON, 200));
            wearer.addEffect(new MobEffectInstance(MobEffects.WITHER, 200));
            WitchClothesEvents.tick(wearer, 20);
            check(failures, wearer.hasEffect(MobEffects.POISON) && wearer.hasEffect(MobEffects.WITHER),
                    "Seeping Shoes should only act while grounded");
            wearer.setOnGround(true);
            WitchClothesEvents.tick(wearer, 40);
            check(failures, !wearer.hasEffect(MobEffects.POISON) && !wearer.hasEffect(MobEffects.WITHER)
                            && level.getBlockState(crop).getValue(CropBlock.AGE) > 0,
                    "Seeping Shoes should remove poison and wither and fertilize nearby crops");

            level.setBlockAndUpdate(plate.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(plate, WitcheryBlocks.ALL.get("icepressureplate").get().defaultBlockState());
            if (!level.addFreshEntity(droppedItem)) throw new IllegalStateException("Could not spawn pressure plate test item");
            level.getBlockState(plate).entityInside(level, plate, droppedItem, InsideBlockEffectApplier.NOOP, true);
            check(failures, !level.getBlockState(plate).getValue(PressurePlateBlock.POWERED),
                    "A dropped item should not press a perpetual ice pressure plate");
            pig.setPos(plateCenter);
            level.getBlockState(plate).entityInside(level, plate, pig, InsideBlockEffectApplier.NOOP, true);
            check(failures, !level.getBlockState(plate).getValue(PressurePlateBlock.POWERED),
                    "Perpetual ice pressure plate fired without Icy Slippers");
            pig.setItemSlot(EquipmentSlot.FEET, stack("iceslippers"));
            level.getBlockState(plate).entityInside(level, plate, pig, InsideBlockEffectApplier.NOOP, true);
            check(failures, level.getBlockState(plate).getValue(PressurePlateBlock.POWERED),
                    "Perpetual ice pressure plate did not respond to Icy Slippers");
            var pressed = level.getBlockState(plate);
            check(failures, pressed.getSignal(level, plate, Direction.EAST) == 15
                            && pressed.getDirectSignal(level, plate, Direction.UP) == 15,
                    "A pressed ice plate sends signal 15 to neighbors and the supporting block");
            pig.setPos(pigPosition);
            pressed.tick(level, plate, level.getRandom());
            check(failures, level.getBlockState(plate).getSignal(level, plate, Direction.EAST) == 0,
                    "The ice plate releases after the wearer leaves, even with a dropped item still on it");
            level.setBlockAndUpdate(plate, Blocks.OAK_PRESSURE_PLATE.defaultBlockState());
            level.getBlockState(plate).entityInside(level, plate, droppedItem, InsideBlockEffectApplier.NOOP, true);
            check(failures, level.getBlockState(plate).getSignal(level, plate, Direction.EAST) == 15,
                    "An oak pressure plate responds to the same dropped item");
        } finally {
            droppedItem.discard();
            for (int i = 0; i < positions.size(); i++) {
                level.setBlock(positions.get(i), originals.get(i), Block.UPDATE_ALL);
            }
            wearer.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
            pig.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
            pig.setPos(pigPosition);
        }
    }

    private static void testRubySlippers(ServerLevel level, FakePlayer wearer, List<String> failures) {
        Vec3 origin = wearer.position();
        BlockPos destination = wearer.blockPosition().east(4);
        List<ItemEntity> stones = new java.util.ArrayList<>();
        try {
            wear(wearer, EquipmentSlot.FEET, "rubyslippers");
            stones.add(waystone(level, wearer, destination));
            chant(wearer, "There's no place like home");
            check(failures, stones.getFirst().isAlive() && wearer.position().equals(origin),
                    "Ruby Slippers teleported without infusion or consumed the waystone on failure");
            Infusions.infuse(wearer, Infusions.OVERWORLD, 100);
            wearer.getRandom().setSeed(12345);
            check(failures, chant(wearer, "There's no place like home") && !stones.getFirst().isAlive()
                            && wearer.position().distanceTo(Vec3.atBottomCenterOf(destination)) < 1 && Infusions.charges(wearer) == 60,
                    "Ruby Slippers did not teleport with a bound waystone for 40 charges");
            stones.add(waystone(level, wearer, destination));
            check(failures, chant(wearer, "Нет места лучше, чем дом") && stones.getLast().isAlive() && Infusions.charges(wearer) == 60,
                    "Ruby Slippers cool down before consuming another waystone");
            stones.getLast().discard();
            BlockPos home = destination.south(3);
            wearer.setRespawnPosition(new FakePlayer.RespawnConfig(LevelData.RespawnData.of(level.dimension(), home, 0, 0), true), false);
            Infusions.infuse(wearer, Infusions.OVERWORLD, 100);
            check(failures, chant(wearer, "There's no place like home.") && wearer.blockPosition().equals(home) && Infusions.charges(wearer) == 20,
                    "Ruby Slippers did not return to the respawn position for 80 charges");
        } finally {
            stones.forEach(Entity::discard);
            wearer.snapTo(origin.x, origin.y, origin.z, 0, 0);
            Infusions.clear(wearer);
            wearer.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
        }
    }

    private static ItemEntity waystone(ServerLevel level, FakePlayer wearer, BlockPos destination) {
        ItemStack stone = stack("ingredient_waystonebound");
        stone.set(WitcheryComponents.BOUND_LOCATION.get(), GlobalPos.of(level.dimension(), destination));
        ItemEntity entity = new ItemEntity(level, wearer.getX(), wearer.getY(), wearer.getZ(), stone);
        entity.setNoGravity(true);
        level.addFreshEntity(entity);
        return entity;
    }

    private static boolean chant(FakePlayer wearer, String words) {
        return NeoForge.EVENT_BUS.post(new ServerChatEvent(wearer, words, Component.literal(words))).isCanceled();
    }

    private static void testDeathClothes(ServerLevel level, FakePlayer wearer, List<String> failures) {
        wear(wearer, EquipmentSlot.CHEST, "deathsrobe");
        resetHealth(wearer);
        wearer.hurtServer(level, level.damageSources().inFire(), 6);
        check(failures, wearer.getHealth() == wearer.getMaxHealth() && wearer.hasEffect(MobEffects.FIRE_RESISTANCE),
                "Death's Robes did not prevent fire damage and grant resistance");
        wearer.invulnerableTime = 0;
        wearer.hurtServer(level, level.damageSources().generic(), 3);
        check(failures, wearer.getHealth() < wearer.getMaxHealth(), "Death's Robes shielded ordinary damage");
        wearer.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        wearer.removeEffect(MobEffects.FIRE_RESISTANCE);

        var water = Blocks.WATER.defaultBlockState().getFluidState();
        check(failures, !wearer.canStandOnFluid(water), "Player without Death's Feet stands on water");
        wear(wearer, EquipmentSlot.FEET, "deathsfeet");
        check(failures, wearer.canStandOnFluid(water) && !wearer.canStandOnFluid(Blocks.LAVA.defaultBlockState().getFluidState()),
                "Death's Feet should support the wearer on water but not lava");
        Vec3 origin = wearer.position();
        BlockPos waterPos = wearer.blockPosition().below();
        var original = level.getBlockState(waterPos);
        try {
            level.setBlock(waterPos, Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
            wearer.move(MoverType.SELF, new Vec3(0, -0.5, 0));
            check(failures, wearer.getY() > waterPos.getY() + 0.8 && wearer.onGround(),
                    "Death's Feet did not collide with the water surface");
        } finally {
            wearer.setPos(origin);
            level.setBlock(waterPos, original, Block.UPDATE_ALL);
        }
        Curses.set(wearer, Curses.SINKING, 1);
        check(failures, !wearer.canStandOnFluid(water), "Death's Feet should not override the sinking curse");
        Curses.set(wearer, Curses.SINKING, 0);
        wearer.setShiftKeyDown(true);
        check(failures, !wearer.canStandOnFluid(water), "Sneaking should let Death's Feet sink in water");
        wearer.setShiftKeyDown(false);

        wear(wearer, EquipmentSlot.HEAD, "deathscowl");
        wear(wearer, EquipmentSlot.CHEST, "deathsrobe");
        wear(wearer, EquipmentSlot.MAINHAND, "deathshand");
        resetHealth(wearer);
        wearer.hurtServer(level, level.damageSources().magic(), 14);
        float fullSetDamage = wearer.getMaxHealth() - wearer.getHealth();
        wearer.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
        resetHealth(wearer);
        wearer.hurtServer(level, level.damageSources().magic(), 14);
        check(failures, fullSetDamage == 7 && wearer.getMaxHealth() - wearer.getHealth() == 14,
                "The three Death clothes and the held hand should cap damage at 7 until a piece is removed");
        wearer.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        wearer.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        wearer.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
    }

    private static void testGoblinEquipment(ServerLevel level, FakePlayer wearer, FakePlayer other, List<String> failures) {
        ItemStack bow = new ItemStack(Items.BOW);
        wearer.setItemInHand(InteractionHand.MAIN_HAND, bow);
        check(failures, wearer.getProjectile(bow).isEmpty(), "Ordinary bow received ammo from empty inventory");
        wear(wearer, EquipmentSlot.CHEST, "quiverofmog");
        check(failures, wearer.getProjectile(bow).is(Items.ARROW), "Mog's Quiver did not provide ammunition to an empty bow");
        bow.getItem().use(level, wearer, InteractionHand.MAIN_HAND);
        bow.getItem().releaseUsing(bow, level, wearer, bow.getUseDuration(wearer) - 20);
        var arrows = level.getEntitiesOfClass(Arrow.class, wearer.getBoundingBox().inflate(3), a -> a.getOwner() == wearer);
        check(failures, arrows.size() == 1 && arrows.getFirst().pickup == AbstractArrow.Pickup.CREATIVE_ONLY
                        && arrows.getFirst().getData(GoblinClothesEvents.MOGGED_ARROW) && bow.getDamageValue() == 1,
                "Bow fired with Mog's Quiver should produce one marked, non-recoverable arrow and take wear");
        arrows.forEach(Entity::discard);
        ItemStack ammo = new ItemStack(Items.ARROW, 3);
        wearer.getInventory().setItem(3, ammo);
        bow.getItem().use(level, wearer, InteractionHand.MAIN_HAND);
        bow.getItem().releaseUsing(bow, level, wearer, bow.getUseDuration(wearer) - 20);
        check(failures, wearer.getInventory().getItem(3).getCount() == 3 && bow.getDamageValue() == 2,
                "Mog's Quiver consumed physical ammo or made the bow immune to wear");
        level.getEntitiesOfClass(Arrow.class, wearer.getBoundingBox().inflate(3), a -> a.getOwner() == wearer).forEach(Entity::discard);
        wearer.getInventory().setItem(3, ItemStack.EMPTY);
        wearer.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        wearer.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        wear(wearer, EquipmentSlot.LEGS, "gurdleofgulg");
        resetHealth(other);
        other.setDeltaMovement(Vec3.ZERO);
        other.hurtServer(level, level.damageSources().playerAttack(wearer), 1);
        check(failures, other.getHealth() == other.getMaxHealth() - 5 && other.getDeltaMovement().y > 0.9,
                "Gulg's Girdle should launch players and deal 5 damage with an empty hand");
        resetHealth(other);
        Arrow ordinary = new Arrow(level, wearer, new ItemStack(Items.ARROW), null);
        other.hurtServer(level, level.damageSources().arrow(ordinary, wearer), 2);
        check(failures, other.getHealth() == other.getMaxHealth() - 2 && !other.hasEffect(MobEffects.BLINDNESS),
                "Ordinary arrow got a melee bonus when its shooter emptied their hand after firing");
        ordinary.discard();
    }

    private static void testEarmuffs(ServerLevel level, FakePlayer wearer, List<String> failures) {
        var mandrake = WitcheryEntities.MANDRAKE.get().create(level, EntitySpawnReason.COMMAND);
        if (mandrake == null) {
            failures.add("Could not create mandrake for the earmuffs test");
            return;
        }
        try {
            wear(wearer, EquipmentSlot.HEAD, "earmuffs");
            resetHealth(wearer);
            mandrake.doHurtTarget(level, wearer);
            check(failures, !wearer.hasEffect(MobEffects.NAUSEA), "Mandrake nauseated a player wearing earmuffs");
            wearer.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            resetHealth(wearer);
            mandrake.doHurtTarget(level, wearer);
            check(failures, wearer.hasEffect(MobEffects.NAUSEA), "Mandrake did not nauseate an unprotected player");
        } finally {
            mandrake.discard();
            wearer.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            wearer.removeEffect(MobEffects.NAUSEA);
        }
    }

    private static void resetHealth(FakePlayer player) {
        player.setInvulnerable(false);
        player.getAbilities().invulnerable = false;
        player.setHealth(player.getMaxHealth());
        player.invulnerableTime = 0;
    }

    private static ItemStack wear(FakePlayer wearer, EquipmentSlot slot, String id) {
        ItemStack item = stack(id);
        wearer.setItemSlot(slot, item);
        return item;
    }

    private static ItemStack stack(String id) {
        return new ItemStack(WitcheryItems.ALL.get(id).get());
    }

    private static void check(List<String> failures, boolean passed, String message) {
        if (!passed) failures.add(message);
    }
}
