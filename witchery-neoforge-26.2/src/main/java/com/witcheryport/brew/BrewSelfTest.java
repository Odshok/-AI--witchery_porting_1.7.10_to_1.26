package com.witcheryport.brew;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.block.BrazierBlock;
import com.witcheryport.block.BrewCloudBlock;
import com.witcheryport.block.CursedBlocks;
import com.witcheryport.block.DistilleryBlock;
import com.witcheryport.block.KettleBlock;
import com.witcheryport.block.WitchesOvenBlock;
import com.witcheryport.block.entity.AltarBlockEntity;
import com.witcheryport.block.entity.BrazierBlockEntity;
import com.witcheryport.block.entity.CauldronBlockEntity;
import com.witcheryport.block.entity.KettleBlockEntity;
import com.witcheryport.block.entity.DistilleryBlockEntity;
import com.witcheryport.block.entity.SpinningWheelBlockEntity;
import com.witcheryport.block.entity.WitchesOvenBlockEntity;
import com.witcheryport.brewing.BrazierRecipes;
import com.witcheryport.brewing.DistilleryRecipes;
import com.witcheryport.effect.WitchEffectEvents;
import com.witcheryport.entity.Owl;
import com.witcheryport.entity.ThrownBrew;
import com.witcheryport.familiar.Familiar;
import com.witcheryport.item.BrewBagItem;
import com.witcheryport.item.BrewFuelItem;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryCreativeTabs;
import com.witcheryport.registry.WitcheryEffects;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * {@code /witchery brew selftest}: block 3 of the porting plan - the brazier, the new potion effects, the cauldron's new
 * actions, gas, liquid and triggered brews, ritual brews and recipes, the bottling skill, the brewer's items and the kettle's
 * hoppers and model state. Works on platforms in the sky above x 380, z 300 (that chunk must be loaded with entities
 * ticking) and clears up after itself.
 */
public final class BrewSelfTest {
    private static final BlockPos BASE = new BlockPos(380, 230, 300);
    private static final GameProfile BREWER = new GameProfile(UUID.fromString("5f0b1c2e-7a43-4c1d-9e1a-77c0a3e5f010"), "[WitcheryBrewTest]");
    /** Ingredients that give a brew 11 capacity, enough for any effect. */
    private static final List<String> CAPACITY = List.of("witchery:ingredient_mandrakeroot", "minecraft:nether_wart", "witchery:ingredient_tearofthegoddess",
            "witchery:ingredient_diamondvapour", "minecraft:nether_star");

    private BrewSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        if (!level.isPositionEntityTicking(BASE)) {
            source.sendFailure(Component.literal("Brew self-test: the chunk at 380 300 is not loaded; forceload it, wait a few seconds and run again"));
            return 1;
        }
        List<String> failures = new ArrayList<>();
        List<Entity> spawned = new ArrayList<>();
        FakePlayer player = new FakePlayer(level, BREWER);
        // whatever an earlier (crashed) run left behind - owls, dropped items, leaves - would skew the counts below
        clearArea(level);
        try {
            brazier(level, failures, spawned);
            effects(level, failures, spawned, player);
            actions(level, failures, spawned);
            clouds(level, failures, spawned);
            cursed(level, failures, player);
            cursedLever(level, failures);
            rituals(level, failures, spawned, player);
            items(level, failures, spawned, player);
            cauldronGuide(level, failures);
            cursedLeaping(level, failures, spawned);
            kettleRaising(level, failures, spawned, player);
            bodega(level, failures, spawned, player);
            kettle(level, failures);
            machines(level, failures);
            seasons(level, failures);
        } catch (RuntimeException e) {
            failures.add("exception " + e);
            com.witcheryport.Witchery.LOGGER.error("Brew self-test", e);
        } finally {
            for (Entity entity : spawned) {
                entity.discard();
            }
            clearArea(level);
        }
        String summary = failures.isEmpty() ? "Brew self-test: all checks passed" : "Brew self-test FAILED: " + String.join("; ", failures);
        source.sendSuccess(() -> Component.literal(summary), true);
        com.witcheryport.Witchery.LOGGER.info(summary);
        return failures.size();
    }

    // ---------------------------------------------------------------- helpers

    /**
     * Empties the whole test strip (x -6..150 from {@link #BASE}): every block, and every entity but players with some room
     * around it, since the platforms reach well past {@code BASE} (the hitchcock owls and the thrown brew are at x +110).
     */
    private static void clearArea(ServerLevel level) {
        AABB area = new AABB(BASE.getX() - 48, BASE.getY() - 48, BASE.getZ() - 48, BASE.getX() + 166, BASE.getY() + 48, BASE.getZ() + 48);
        for (Entity entity : level.getEntitiesOfClass(Entity.class, area, e -> !(e instanceof net.minecraft.world.entity.player.Player))) {
            entity.discard();
        }
        for (BlockPos p : BlockPos.betweenClosed(BASE.offset(-6, -8, -6), BASE.offset(150, 16, 12))) {
            if (!level.getBlockState(p).isAir()) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    private static Block block(String name) {
        return WitcheryBlocks.ALL.get(name).get();
    }

    private static ItemStack item(String name) {
        return new ItemStack(WitcheryItems.ALL.get(name).get());
    }

    private static void cauldronGuide(ServerLevel level, List<String> failures) {
        try {
            com.witcheryport.book.BookCauldronSelfTest.exercise(level, spot(140));
        } catch (RuntimeException error) {
            failures.add("cauldron guide: " + error.getMessage());
            com.witcheryport.Witchery.LOGGER.error("Cauldron guide test", error);
        }
    }

    private static void cursedLeaping(ServerLevel level, List<String> failures, List<Entity> spawned) {
        BlockPos origin = spot(114);
        FakePlayer caster = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "WitcheryLeapCaster"));
        FakePlayer bystander = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "WitcheryLeapTest"));
        caster.snapTo(origin.getX() + 2.5, origin.getY(), origin.getZ() + 0.5, 0, 0);
        bystander.snapTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 4.5, 0, 0);
        caster.setDeltaMovement(Vec3.ZERO);
        LivingEntity direct = spawn(level, EntityTypes.PIG, origin, spawned);
        LivingEntity outside = spawn(level, EntityTypes.PIG, origin.offset(4, 0, 4), spawned);
        level.addNewPlayer(caster);
        level.addNewPlayer(bystander);
        try {
            ThrownBrew.impact(level, "ingredient_brewcursedleaping", origin, direct, caster);
            var jump = direct.getEffect(MobEffects.JUMP_BOOST);
            check(failures, "a direct hit launches a mob and gives it Jump Boost IV for ten seconds",
                    direct.getDeltaMovement().y == 1.6 && jump != null && jump.getAmplifier() == 3 && jump.getDuration() == 200);
            check(failures, "Cursed Leaping launches the thrower and the other nearby player, with falloff",
                    caster.hasEffect(MobEffects.JUMP_BOOST) && bystander.hasEffect(MobEffects.JUMP_BOOST)
                            && caster.getDeltaMovement().y > bystander.getDeltaMovement().y && bystander.getDeltaMovement().y > 0);
            check(failures, "Cursed Leaping does not reach past its radius",
                    !outside.hasEffect(MobEffects.JUMP_BOOST) && outside.getDeltaMovement().y == 0);
        } finally {
            level.removePlayerImmediately(bystander, Entity.RemovalReason.DISCARDED);
            level.removePlayerImmediately(caster, Entity.RemovalReason.DISCARDED);
        }
    }

    private static BlockPos spot(int x) {
        return BASE.offset(x, 0, 0);
    }

    private static void floor(ServerLevel level, BlockPos centre, int radius, Block block) {
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-radius, -1, -radius), centre.offset(radius, -1, radius))) {
            level.setBlock(p, block.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    private static <T extends Entity> T spawn(ServerLevel level, EntityType<T> type, BlockPos pos, List<Entity> spawned) {
        T entity = type.create(level, EntitySpawnReason.COMMAND);
        entity.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0F, 0.0F);
        if (entity instanceof Mob mob) {
            mob.setNoAi(true);
        }
        level.addFreshEntity(entity);
        spawned.add(entity);
        return entity;
    }

    private static List<String> withCapacity(String... keys) {
        List<String> items = new ArrayList<>(CAPACITY);
        items.addAll(List.of(keys));
        return items;
    }

    private static EffectModifiers modifiers(BlockPos at) {
        return new EffectModifiers(1.0, 1.0, false, Vec3.atCenterOf(at), null);
    }

    private static int count(ServerLevel level, BlockPos centre, int radius, Block block) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-radius, -radius, -radius), centre.offset(radius, radius, radius))) {
            if (level.getBlockState(p).is(block)) {
                n++;
            }
        }
        return n;
    }

    private static void check(List<String> failures, String what, boolean ok) {
        if (!ok) {
            failures.add(what);
        }
    }

    // ---------------------------------------------------------------- the brazier

    private static void brazier(ServerLevel level, List<String> failures, List<Entity> spawned) {
        BlockPos pos = spot(0);
        floor(level, pos, 4, Blocks.STONE);
        level.setBlock(pos, block("brazier").defaultBlockState(), Block.UPDATE_ALL);
        check(failures, "brazier has its block entity", level.getBlockEntity(pos) instanceof BrazierBlockEntity);
        if (!(level.getBlockEntity(pos) instanceof BrazierBlockEntity brazier)) {
            return;
        }
        check(failures, "brazier: a cold empty brazier cannot be lit", !brazier.ignite());
        // recipes in any order
        check(failures, "brazier: spectre recipe matches in any order", BrazierRecipes.find(List.of(item("ingredient_graveyarddust"), item("ingredient_wormwood"),
                item("ingredient_batwool"))) == BrazierRecipes.SPECTRES);
        check(failures, "brazier: smoke recipe", BrazierRecipes.find(List.of(new ItemStack(Items.GLOWSTONE_DUST), new ItemStack(Items.GUNPOWDER),
                item("ingredient_quicklime"))) == BrazierRecipes.SMOKE);
        check(failures, "brazier: two items match nothing", BrazierRecipes.find(List.of(item("ingredient_wormwood"), item("ingredient_batwool"))) == null);
        check(failures, "brazier: 8 recipes", BrazierRecipes.all().size() == 8);
        // hopper rules: one item a slot, nothing out
        check(failures, "brazier: hopper may put a single item in an empty slot", brazier.canPlaceItemThroughFace(0, new ItemStack(Items.BONE), Direction.UP));
        check(failures, "brazier: hopper may not fill the ash slot", !brazier.canPlaceItemThroughFace(BrazierBlockEntity.SLOT_ASH, new ItemStack(Items.BONE), Direction.UP));
        check(failures, "brazier: hopper takes nothing out", !brazier.canTakeItemThroughFace(0, new ItemStack(Items.BONE), Direction.DOWN));
        // a wrong mix goes out in smoke once lit
        brazier.addIngredient(new ItemStack(Items.BONE));
        brazier.addIngredient(new ItemStack(Items.DIRT));
        check(failures, "brazier: ash shows two ingredients", level.getBlockState(pos).getValue(BrazierBlock.ASH) == 2);
        check(failures, "brazier: lights with ingredients", brazier.ignite());
        BrazierBlockEntity.serverTick(level, pos, level.getBlockState(pos), brazier);
        check(failures, "brazier: a mix of no recipe is lost", !brazier.hasIngredients() && brazier.getItem(BrazierBlockEntity.SLOT_ASH).isEmpty());
        // drain growth needs no power: crops lose stages
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                if (dx != 0 || dz != 0) {
                    BlockPos crop = pos.offset(dx, 0, dz);
                    level.setBlock(crop.below(), Blocks.FARMLAND.defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(crop, ((CropBlock) Blocks.WHEAT).getStateForAge(7), Block.UPDATE_ALL);
                }
            }
        }
        brazier.addIngredient(item("ingredient_condensedfear"));
        brazier.addIngredient(item("ingredient_applewormy"));
        brazier.addIngredient(item("ingredient_graveyarddust"));
        brazier.ignite();
        check(failures, "brazier: burning with three ingredients and ash", brazier.isBurning());
        int wilted = 0;
        for (int i = 0; i < 600; i++) {
            BrazierBlockEntity.serverTick(level, pos, level.getBlockState(pos), brazier);
        }
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                BlockState crop = level.getBlockState(pos.offset(dx, 0, dz));
                if (crop.is(Blocks.WHEAT) && ((CropBlock) Blocks.WHEAT).getAge(crop) < 7) {
                    wilted++;
                }
            }
        }
        check(failures, "brazier: drain growth wilted crops (" + wilted + ")", wilted > 0);
        check(failures, "brazier: drain growth still burning after 30 s", brazier.isBurning() && brazier.getCookTime() > 0);
        // a burning brazier broken leaves wood ash
        level.destroyBlock(pos, false);
        boolean ash = !level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2), e -> e.getItem().is(WitcheryItems.ALL.get("ingredient_ashwood").get())).isEmpty();
        check(failures, "brazier: broken while burning drops wood ash", ash);
        // auras and summons, called directly (they need an altar's power in play)
        LivingEntity pig = spawn(level, EntityTypes.PIG, pos.offset(2, 0, 0), spawned);
        BrazierRecipes.STRONG.onBurning(level, pos, 60, null);
        check(failures, "brazier: anguish of the dead gives strength nearby", pig.hasEffect(MobEffects.STRENGTH));
        BrazierRecipes.INVISIBLE.onBurning(level, pos, 60, null);
        check(failures, "brazier: deathly veil gives invisibility", pig.hasEffect(MobEffects.INVISIBILITY));
        BlockPos clear = spot(8);
        floor(level, clear, 2, Blocks.STONE);
        BrazierRecipes.SPECTRES.onBurnt(level, clear, 0, null);
        boolean spectre = !level.getEntitiesOfClass(com.witcheryport.entity.Spectre.class, new AABB(clear).inflate(4)).isEmpty();
        check(failures, "brazier: spectre summoned", spectre);
    }

    // ---------------------------------------------------------------- effects

    private static void effects(ServerLevel level, List<String> failures, List<Entity> spawned, FakePlayer player) {
        BlockPos pos = spot(14);
        floor(level, pos, 3, Blocks.STONE);
        LivingEntity pig = spawn(level, EntityTypes.PIG, pos, spawned);
        boolean puddle = false;
        for (int i = 0; i < 40 && !puddle; i++) {
            WitchEffectEvents.applyTick(level, pig, "diseased", 0, 44);
            puddle = level.getBlockState(pos).is(block("disease"));
        }
        check(failures, "diseased: leaves a puddle of disease", puddle);
        LivingEntity sheep = spawn(level, EntityTypes.SHEEP, pos.offset(1, 0, 0), spawned);
        boolean caught = false;
        for (int i = 0; i < 40 && !caught; i++) {
            level.getBlockState(pos).entityInside(level, pos, sheep, net.minecraft.world.entity.InsideBlockEffectApplier.NOOP, true);
            caught = sheep.hasEffect(WitcheryEffects.ALL.get("diseased"));
        }
        check(failures, "disease puddle infects", caught);
        LivingEntity zombie = spawn(level, EntityTypes.ZOMBIE, pos.offset(-1, 0, 0), spawned);
        check(failures, "undead are immune to disease", WitchEffectEvents.isImmuneToDisease(zombie) && !WitchEffectEvents.isImmuneToDisease(sheep));
        BrewAction.PotionEffect diseaseBrew = (BrewAction.PotionEffect) Brewing.actionFor("minecraft:rotten_flesh");
        diseaseBrew.applyToEntity(level, zombie, modifiers(pos));
        check(failures, "disease brew does not take on the undead", !zombie.hasEffect(WitcheryEffects.ALL.get("diseased")));
        check(failures, "diseased and others are incurable by milk", WitchEffectEvents.isIncurable(WitcheryEffects.ALL.get("diseased").value())
                && !WitchEffectEvents.isIncurable(WitcheryEffects.ALL.get("fortune").value()));
        check(failures, "colorful: legacy dye 1 is red", WitchEffectEvents.colorfulRgb(1) == (net.minecraft.world.item.DyeColor.RED.getTextureDiffuseColor() & 0xFFFFFF));
        Brewing.applyToEntity(level, sheep, withCapacity("minecraft:lime_dye"), modifiers(pos));
        MobEffectInstance colour = sheep.getEffect(WitcheryEffects.ALL.get("colorful"));
        check(failures, "colorful: lime dye brew tints (legacy dye 10)", colour != null && colour.getAmplifier() == 10);
        // double jump only for a brewer with a brew-mastery familiar
        BrewAction.PotionEffect frogsLeg = (BrewAction.PotionEffect) Brewing.actionFor("witchery:ingredient_toeoffrog");
        frogsLeg.applyToEntity(level, sheep, modifiers(pos));
        check(failures, "double jump needs a brew-mastery familiar", !sheep.hasEffect(WitcheryEffects.ALL.get("doublejump")));
        // duration boost: lasting effects stretched, then queasy; queasy creatures only get sick
        sheep.removeAllEffects();
        sheep.addEffect(new MobEffectInstance(MobEffects.SPEED, 600));
        Brewing.applyToEntity(level, sheep, withCapacity("witchery:ingredient_creeperheart"), modifiers(pos));
        MobEffectInstance speed = sheep.getEffect(MobEffects.SPEED);
        check(failures, "duration boost stretches effects", speed != null && speed.getDuration() > 600);
        check(failures, "duration boost leaves the creature queasy", sheep.hasEffect(WitcheryEffects.ALL.get("queasy")));
        Brewing.applyToEntity(level, sheep, withCapacity("witchery:ingredient_creeperheart"), modifiers(pos));
        check(failures, "duration boost on the queasy makes them sick", sheep.hasEffect(MobEffects.NAUSEA) || sheep.hasEffect(MobEffects.BLINDNESS));
        // fortune: 20 coal ores broken by a player under fortune III drop more than 20 coal (each one drops 1 without)
        BlockPos ores = pos.offset(-2, 4, 4);
        player.addEffect(new MobEffectInstance(WitcheryEffects.ALL.get("fortune"), 1200, 3));
        for (int i = 0; i < 20; i++) {
            level.setBlock(ores.offset(i % 5, 0, i / 5), Blocks.COAL_ORE.defaultBlockState(), Block.UPDATE_ALL);
        }
        for (int i = 0; i < 20; i++) {
            level.destroyBlock(ores.offset(i % 5, 0, i / 5), true, player);
        }
        int coal = level.getEntitiesOfClass(ItemEntity.class, new AABB(ores).inflate(6)).stream().filter(e -> e.getItem().is(Items.COAL))
                .mapToInt(e -> e.getItem().getCount()).sum();
        player.removeAllEffects();
        check(failures, "fortune: 20 coal ores drop more than 20 coal (" + coal + ")", coal > 20);
    }

    // ---------------------------------------------------------------- cauldron actions

    private static void actions(ServerLevel level, List<String> failures, List<Entity> spawned) {
        BlockPos base = spot(28);
        // pulverisation: stone to cobble
        floor(level, base, 4, Blocks.STONE);
        level.setBlock(base, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        Brewing.applyToBlock(level, base, Direction.UP, 2, withCapacity("minecraft:flint"), modifiers(base));
        check(failures, "pulverisation crumbles stone", level.getBlockState(base).is(Blocks.COBBLESTONE));
        // tidal hold: water held back, then back again
        BlockPos pond = base.offset(0, 4, 0);
        level.setBlock(pond, Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
        Brewing.applyToBlock(level, pond, Direction.UP, 1, withCapacity("minecraft:sand"), modifiers(pond));
        check(failures, "tidal hold takes out the water", level.getBlockState(pond).is(block("slurp")));
        if (level.getBlockEntity(pond) instanceof com.witcheryport.block.SlurpBlock.Entity slurp) {
            check(failures, "tidal hold remembers the water", slurp.getSaved().is(Blocks.WATER));
            for (int i = 0; i < 400 && level.getBlockState(pond).is(block("slurp")); i++) {
                BlockState state = level.getBlockState(pond);
                var ticker = state.getTicker(level, com.witcheryport.registry.WitcheryBlockEntities.SLURP.get());
                if (ticker != null) {
                    ticker.tick(level, pond, state, slurp);
                }
            }
            check(failures, "tidal hold lets the water back", level.getBlockState(pond).is(Blocks.WATER));
        }
        level.setBlock(pond, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        // lily: onto water
        BlockPos water = base.offset(4, 0, 0);
        level.setBlock(water, Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
        Brewing.applyToBlock(level, water.below(), Direction.UP, 1, withCapacity("minecraft:lily_pad"), modifiers(water));
        check(failures, "lilify puts a lily pad on the water", level.getBlockState(water.above()).is(block("lilypad")));
        // trees
        BlockPos sapling = base.offset(-8, 0, 0);
        floor(level, sapling, 3, Blocks.GRASS_BLOCK);
        Brewing.applyToBlock(level, sapling.below(), Direction.UP, 1, withCapacity("minecraft:oak_sapling"), modifiers(sapling));
        check(failures, "tree brew grows an oak", count(level, sapling.above(3), 4, Blocks.OAK_LOG) > 0);
        Brewing.applyToBlock(level, sapling.below(), Direction.UP, 3, withCapacity("minecraft:string"), modifiers(sapling));
        check(failures, "felling cuts the logs", count(level, sapling.above(3), 4, Blocks.OAK_LOG) < 4);
        // strength 0 grows the small oak: trunk 4-6, leaves from 1-3 to 4-6 above the sapling, at most 2 out. Every leaf of
        // any such tree lies within the radius-4 sphere pruning clears around 3 above the sapling, and the count covers the
        // whole tree (a box 4 out), so a leaf pruning misses fails the check whatever height the tree drew.
        Brewing.applyToBlock(level, sapling.above(3), Direction.UP, 5, withCapacity("minecraft:brown_mushroom"), modifiers(sapling));
        int leaves = count(level, sapling.above(3), 4, Blocks.OAK_LEAVES);
        check(failures, "pruning strips the leaves (" + leaves + " left)", leaves == 0);
        // transposed ore
        BlockPos ore = base.offset(0, -3, 6);
        level.setBlock(ore, Blocks.IRON_ORE.defaultBlockState(), Block.UPDATE_ALL);
        List<String> oreBrew = withCapacity("minecraft:glowstone_dust", "minecraft:iron_ingot");
        Brewing.applyToBlock(level, ore.above(3), Direction.UP, 2, oreBrew, modifiers(ore));
        check(failures, "transpose ore pulls up iron ore (strength 1)", level.getBlockState(ore).isAir());
        // raising the dead, no drops
        BlockPos grave = base.offset(8, 0, 0);
        floor(level, grave, 4, Blocks.STONE);
        Brewing.applyToBlock(level, grave.below(), Direction.UP, 1, withCapacity("minecraft:bone"), modifiers(grave));
        List<Mob> undead = level.getEntitiesOfClass(Mob.class, new AABB(grave).inflate(4), m -> m.entityTags().contains(Brewing.NO_DROPS_TAG));
        check(failures, "raising raises the dead, who drop nothing", !undead.isEmpty());
        // raise land
        BlockPos land = base.offset(12, 0, 0);
        floor(level, land, 1, Blocks.DIRT);
        Brewing.applyToBlock(level, land.below(), Direction.UP, 1, withCapacity("minecraft:quartz"), modifiers(land));
        check(failures, "raise land lifts the column", level.getBlockState(land.offset(0, 2, 0)).is(Blocks.DIRT));
        // ice shell around a creature, ice world
        BlockPos shell = base.offset(18, 2, 0);
        LivingEntity pig = spawn(level, EntityTypes.PIG, shell, spawned);
        Brewing.applyToEntity(level, pig, withCapacity("witchery:ingredient_frozenheart"), modifiers(shell));
        check(failures, "ice shell chills and encases", pig.hasEffect(WitcheryEffects.ALL.get("chilled")) && count(level, shell, 3, block("perpetualice")) > 4);
        BlockPos world = base.offset(26, 0, 0);
        floor(level, world, 2, Blocks.STONE);
        Brewing.applyToBlock(level, world.below(), Direction.UP, 1, withCapacity("minecraft:ender_eye"), modifiers(world));
        check(failures, "ice world freezes stone", level.getBlockState(world.below()).is(block("perpetualice")));
        // blight on grass, a toad, buff thieves
        BlockPos field = base.offset(32, 0, 0);
        floor(level, field, 3, Blocks.GRASS_BLOCK);
        level.setBlock(field, Blocks.POPPY.defaultBlockState(), Block.UPDATE_ALL);
        Brewing.applyToBlock(level, field.below(), Direction.UP, 2, withCapacity("minecraft:poisonous_potato"), modifiers(field));
        check(failures, "blight turns flowers to dead bushes", level.getBlockState(field).is(Blocks.DEAD_BUSH));
        Brewing.applyToBlock(level, field, Direction.UP, 1, withCapacity("minecraft:sunflower"), modifiers(field));
        check(failures, "poison toad brew drops a toad", !level.getEntitiesOfClass(com.witcheryport.entity.Toad.class, new AABB(field).inflate(4)).isEmpty());
        LivingEntity thief = spawn(level, EntityTypes.PIG, field.offset(2, 0, 0), spawned);
        LivingEntity victim = spawn(level, EntityTypes.COW, field.offset(-2, 0, 0), spawned);
        victim.addEffect(new MobEffectInstance(MobEffects.SPEED, 600));
        Brewing.applyToEntity(level, thief, withCapacity("minecraft:skeleton_skull"), modifiers(field));
        check(failures, "steal buffs takes the cow's speed", thief.hasEffect(MobEffects.SPEED) && !victim.hasEffect(MobEffects.SPEED));
        LivingEntity near = spawn(level, EntityTypes.COW, field.offset(1, 0, 1), spawned);
        thief.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 600));
        Brewing.applyToEntity(level, thief, withCapacity("minecraft:creeper_head"), modifiers(field));
        check(failures, "spread debuffs passes slowness on (radius 4)", !thief.hasEffect(MobEffects.SLOWNESS) && near.hasEffect(MobEffects.SLOWNESS));
        // levelling: the hill is scraped into the hollow
        BlockPos hill = base.offset(40, 0, 0);
        floor(level, hill, 3, Blocks.STONE);
        level.setBlock(hill.offset(1, 1, 0), Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(hill.offset(-1, -1, 0), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        Brewing.applyToBlock(level, hill.below(), Direction.UP, 2, withCapacity("minecraft:netherrack"), modifiers(hill));
        check(failures, "levelling scrapes the hill", level.getBlockState(hill.offset(1, 1, 0)).isAir());
        check(failures, "levelling fills the hollow", !level.getBlockState(hill.offset(-1, -1, 0)).isAir());
    }

    // ---------------------------------------------------------------- gas and liquid

    private static void clouds(ServerLevel level, List<String> failures, List<Entity> spawned) {
        BlockPos pos = spot(76);
        floor(level, pos, 6, Blocks.STONE);
        List<String> brew = withCapacity("witchery:ingredient_batwool", "minecraft:sugar");
        ImpactModifiers impact = new ImpactModifiers(null);
        for (BrewAction action : Brewing.actions(brew)) {
            action.prepareImpact(impact);
        }
        check(failures, "bat wool makes a gas brew", impact.gas);
        LivingEntity pig = spawn(level, EntityTypes.PIG, pos, spawned);
        Brewing.impact(level, new BrewData(brew, 0x00FF00), Vec3.atCenterOf(pos), null, pos.below(), Direction.UP, null);
        check(failures, "gas brew leaves a cloud", level.getBlockState(pos).is(block("brewgas")));
        var cloudRandom = net.minecraft.util.RandomSource.create(4096L);
        for (int step = 0; step < 6; step++) {
            for (BlockPos p : BlockPos.betweenClosed(pos.offset(-5, 0, -5), pos.offset(5, 5, 5))) {
                BlockState state = level.getBlockState(p);
                if (state.getBlock() instanceof BrewCloudBlock) {
                    state.tick(level, p.immutable(), cloudRandom);
                }
            }
        }
        check(failures, "the gas billows out (" + count(level, pos.above(2), 4, block("brewgas")) + ")", count(level, pos.above(2), 4, block("brewgas")) > 1);
        check(failures, "the gas touches the pig with the brew", pig.hasEffect(MobEffects.SPEED));
        pig.discard();
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-6, 0, -6), pos.offset(6, 6, 6))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        List<String> liquid = withCapacity("witchery:ingredient_wormwood", "minecraft:sugar");
        Brewing.impact(level, new BrewData(liquid, 0x0000FF), Vec3.atCenterOf(pos), null, pos.below(), Direction.UP, null);
        check(failures, "liquid brew leaves a puddle", level.getBlockState(pos).is(block("brewliquid")));
        BlockState puddle = level.getBlockState(pos);
        puddle.tick(level, pos, net.minecraft.util.RandomSource.create(4096L));
        check(failures, "the liquid runs along the ground", count(level, pos, 1, block("brewliquid")) > 1);
    }

    // ---------------------------------------------------------------- triggered brews

    private static void cursed(ServerLevel level, List<String> failures, FakePlayer player) {
        BlockPos wall = spot(92);
        level.setBlock(wall, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        BlockPos button = wall.north();
        level.setBlock(button, Blocks.STONE_BUTTON.defaultBlockState().setValue(net.minecraft.world.level.block.ButtonBlock.FACING, Direction.NORTH), Block.UPDATE_ALL);
        List<String> brew = withCapacity("minecraft:zombie_head", "minecraft:sugar");
        Brewing.impact(level, new BrewData(brew, 0), Vec3.atCenterOf(button), null, button, Direction.NORTH, null);
        check(failures, "triggered brew curses a stone button", level.getBlockState(button).is(block("cbuttonstone")));
        Brewing.impact(level, new BrewData(brew, 0), Vec3.atCenterOf(button), null, button, Direction.NORTH, null);
        check(failures, "a second brew adds a charge", level.getBlockEntity(button) instanceof CursedBlocks.Curse curse && curse.getCount() == 2);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(button), Direction.NORTH, button, false);
        player.snapTo(button.getX() + 0.5, button.getY(), button.getZ() - 1.5, 0.0F, 0.0F);
        level.getBlockState(button).useWithoutItem(level, player, hit);
        check(failures, "pressing the cursed button casts the brew on the presser", player.hasEffect(MobEffects.SPEED));
        check(failures, "the button stays cursed with a charge left", level.getBlockState(button).is(block("cbuttonstone")));
        level.setBlock(button, level.getBlockState(button).setValue(net.minecraft.world.level.block.ButtonBlock.POWERED, false), Block.UPDATE_ALL);
        level.getBlockState(button).useWithoutItem(level, player, hit);
        check(failures, "with no charges left the button is plain again", level.getBlockState(button).is(Blocks.STONE_BUTTON));
        player.removeAllEffects();
    }

    private static void cursedLever(ServerLevel level, List<String> failures) {
        BlockPos pos = spot(96);
        List<Integer> signalAtEffect = new ArrayList<>();
        FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "WitcheryLever")) {
            @Override
            protected void onEffectAdded(MobEffectInstance effect, Entity source) {
                super.onEffectAdded(effect, source);
                if (effect.getEffect().equals(MobEffects.SPEED)) {
                    signalAtEffect.add(level.getSignal(pos, Direction.EAST));
                }
            }
        };
        BlockState plain = Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.WALL)
                .setValue(LeverBlock.FACING, Direction.EAST).setValue(LeverBlock.POWERED, true);
        level.setBlockAndUpdate(pos.west(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, plain);
        BrewData brew = new BrewData(withCapacity("minecraft:zombie_head", "minecraft:sugar"), 0);
        throwAtLever(level, pos, brew);
        throwAtLever(level, pos, brew);
        BlockState cursed = level.getBlockState(pos);
        if (!(level.getBlockEntity(pos) instanceof CursedBlocks.Curse curse) || !cursed.is(block("clever"))) {
            failures.add("triggered brew projectile did not curse a wall lever");
            return;
        }
        check(failures, "cursing preserves the powered wall lever and adds two charges",
                curse.getCount() == 2 && cursed.getValue(LeverBlock.FACE) == AttachFace.WALL
                        && cursed.getValue(LeverBlock.FACING) == Direction.EAST && cursed.getDirectSignal(level, pos, Direction.EAST) == 15);
        var tab = WitcheryCreativeTabs.MAIN.get();
        tab.buildContents(new CreativeModeTab.ItemDisplayParameters(level.enabledFeatures(), true, level.registryAccess()));
        check(failures, "picking the cursed lever yields a vanilla lever", cursed.getCloneItemStack(level, pos, false).is(Items.LEVER));
        check(failures, "the cursed lever is absent from the creative tab",
                tab.getSearchTabDisplayItems().stream().noneMatch(stack -> stack.is(block("clever").asItem())));
        player.snapTo(Vec3.atBottomCenterOf(pos.east()));
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.EAST, pos, false);
        cursed.useWithoutItem(level, player, hit);
        BlockState off = level.getBlockState(pos);
        check(failures, "first click applies the brew and leaves an off cursed lever",
                player.hasEffect(MobEffects.SPEED) && off.is(block("clever"))
                        && off.getSignal(level, pos, Direction.EAST) == 0 && curse.getCount() == 1);
        player.removeAllEffects();
        var saved = curse.saveWithFullMetadata(level.registryAccess());
        level.removeBlockEntity(pos);
        var restored = BlockEntity.loadStatic(pos, off, saved, level.registryAccess());
        if (!(restored instanceof CursedBlocks.Curse remaining)) {
            failures.add("cursed lever did not reload its charge");
            return;
        }
        level.setBlockEntity(remaining);
        off.useWithoutItem(level, player, hit);
        check(failures, "last saved charge applies the effect and returns the original powered lever",
                player.hasEffect(MobEffects.SPEED) && level.getBlockState(pos).equals(plain)
                        && level.getBlockState(pos).getDirectSignal(level, pos, Direction.EAST) == 15 && level.getBlockEntity(pos) == null);
        check(failures, "redstone switches before each charge applies its effect", signalAtEffect.equals(List.of(0, 15)));
        player.removeAllEffects();
        level.getBlockState(pos).useWithoutItem(level, player, hit);
        check(failures, "the plain lever toggles without another effect", !player.hasEffect(MobEffects.SPEED)
                && level.getBlockState(pos).equals(plain.setValue(LeverBlock.POWERED, false)));

        throwAtLever(level, pos, brew);
        level.destroyBlock(pos, true, player);
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1.0));
        check(failures, "breaking a charged lever drops only one vanilla lever",
                level.isEmptyBlock(pos) && drops.size() == 1 && ItemStack.matches(drops.getFirst().getItem(), new ItemStack(Items.LEVER))
                        && !player.hasEffect(MobEffects.SPEED));
        drops.forEach(Entity::discard);
    }

    private static void throwAtLever(ServerLevel level, BlockPos pos, BrewData brew) {
        ItemStack bottle = Brewing.bottle(brew, item("brewbottle"));
        var projectile = new ThrownBrew(level, Vec3.atCenterOf(pos.east(2)), bottle);
        projectile.setDeltaMovement(-0.75, 0, 0);
        if (!level.addFreshEntity(projectile)) throw new IllegalStateException("triggered brew projectile did not spawn");
        for (int tick = 0; tick < 8 && projectile.isAlive(); tick++) level.tickNonPassenger(projectile);
        if (!projectile.isRemoved()) projectile.discard();
    }

    // ---------------------------------------------------------------- ritual brews

    private static void rituals(ServerLevel level, List<String> failures, List<Entity> spawned, FakePlayer player) {
        BlockPos pos = spot(100);
        // recipes worked straight away
        check(failures, "ritual: endless water from wart + glowstone + snow block (damage 80)",
                BrewRitual.resultOf("minecraft:snow_block", List.of("minecraft:nether_wart", "minecraft:glowstone_dust")).getDamageValue() == 80);
        ItemStack fuel = BrewRitual.resultOf("minecraft:charcoal", List.of("witchery:ingredient_mandrakeroot", "minecraft:glowstone_dust", "minecraft:blaze_rod"));
        check(failures, "ritual: brew fuel strength 3 (2)", fuel.getItem() instanceof BrewFuelItem && BrewFuelItem.tier(fuel) == 2);
        check(failures, "ritual: mutandis x6 from an egg", BrewRitual.resultOf("minecraft:egg", List.of("witchery:ingredient_mandrakeroot",
                "witchery:ingredient_exhaleofthehornedone")).getCount() == 6);
        check(failures, "ritual: nothing from the wrong mix", BrewRitual.resultOf("minecraft:egg", List.of("minecraft:nether_wart")).isEmpty());
        // the whole cauldron: fuel costs no power, so the pot works it without an altar
        level.setBlock(pos.below(), Blocks.NETHERRACK.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(pos, block("cauldron").defaultBlockState(), Block.UPDATE_ALL);
        if (!(level.getBlockEntity(pos) instanceof CauldronBlockEntity cauldron)) {
            failures.add("ritual: no cauldron block entity");
            return;
        }
        cauldron.fill(3000);
        cauldron.primeForTest();
        BrewAction root = Brewing.actionFor("witchery:ingredient_mandrakeroot");
        BrewAction charcoal = Brewing.actionFor("minecraft:charcoal");
        check(failures, "ritual: mandrake root goes in", cauldron.addItem(root));
        check(failures, "ritual: a ritual ingredient needs a full pot",
                !((BrewRitual.Action) charcoal).canAdd(List.of("witchery:ingredient_mandrakeroot"), false));
        check(failures, "ritual: charcoal goes into the full pot", cauldron.addItem(charcoal));
        cauldron.primeForTest();
        for (int i = 0; i < 25 && cauldron.isFilled(); i++) {
            cauldron.ritualPulse(level, pos);
        }
        boolean made = !level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2), e -> e.getItem().getItem() instanceof BrewFuelItem).isEmpty();
        check(failures, "ritual: the cauldron makes brew fuel after ten seconds", made);
        check(failures, "ritual: the pot is empty afterwards", !cauldron.isFilled());
        // a dog's tongue casts a splash brew at the cauldron
        cauldron.fill(3000);
        cauldron.primeForTest();
        LivingEntity pig = spawn(level, EntityTypes.PIG, pos.offset(1, 0, 1), spawned);
        for (String key : List.of("minecraft:gunpowder", "witchery:ingredient_mandrakeroot", "minecraft:nether_wart", "minecraft:sugar")) {
            cauldron.addItem(Brewing.actionFor(key));
        }
        BrewAction tongue = Brewing.actionFor("witchery:ingredient_dogtongue");
        // power would come from an altar; this brew costs 250 + 50 + 100, so lend the check a hand
        boolean added = cauldron.addItem(tongue);
        check(failures, "ritual: dog's tongue goes into a full splash brew", added);
        // bottling skill
        com.witcheryport.brew.BrewSkill.set(player, 0);
        check(failures, "skill 0: a bottle takes the whole pot", com.witcheryport.block.CauldronBlock.bottleAmount(player, cauldron) == 3000);
        com.witcheryport.brew.BrewSkill.set(player, 30);
        check(failures, "skill 30: a bottle takes half", com.witcheryport.block.CauldronBlock.bottleAmount(player, cauldron) == 1500);
        com.witcheryport.brew.BrewSkill.set(player, 60);
        check(failures, "skill 60: a bottle takes a third", com.witcheryport.block.CauldronBlock.bottleAmount(player, cauldron) == 1000);
        com.witcheryport.brew.BrewSkill.set(player, 0);
        BrewSkill.onBottled(player, List.of("witchery:ingredient_mandrakeroot", "minecraft:nether_wart", "minecraft:sugar"));
        check(failures, "skill rises after bottling a full enough brew", BrewSkill.get(player) == 1);
        BrewSkill.onBottled(player, List.of("minecraft:sugar"));
        check(failures, "skill does not rise for an empty brew", BrewSkill.get(player) == 1);
    }

    // ---------------------------------------------------------------- the brewer's items

    private static void items(ServerLevel level, List<String> failures, List<Entity> spawned, FakePlayer player) {
        BlockPos pos = spot(110);
        floor(level, pos, 2, Blocks.STONE);
        // endless water into a vanilla cauldron
        level.setBlock(pos, Blocks.CAULDRON.defaultBlockState(), Block.UPDATE_ALL);
        ItemStack water = item("brew.water");
        player.setItemInHand(InteractionHand.MAIN_HAND, water);
        water.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
        check(failures, "endless water fills a cauldron", level.getBlockState(pos).is(Blocks.WATER_CAULDRON)
                && level.getBlockState(pos).getValue(LayeredCauldronBlock.LEVEL) == 3);
        check(failures, "endless water uses one of its hundred", water.getDamageValue() == 1 && water.getMaxDamage() == 100);
        // fuel burns by strength
        check(failures, "brew fuel burns 2400 / 50000 ticks", BrewFuelItem.create(0).getBurnTime(null, level.fuelValues()) == 2400
                && BrewFuelItem.create(3).getBurnTime(null, level.fuelValues()) == 50000);
        // brew bag
        check(failures, "brew bag: strokes (up 0, right 3, a diagonal 4)", BrewBagItem.strokeFor(8, 0) == 0 && BrewBagItem.strokeFor(0, 8) == 3
                && BrewBagItem.strokeFor(4, -4) == 4 && BrewBagItem.strokeFor(1, 1) == -1);
        ItemStack bag = item("brewbag");
        check(failures, "brew bag takes thrown brews only", BrewBagItem.isBrew(item("ingredient_brewvines")) && !BrewBagItem.isBrew(new ItemStack(Items.BONE)));
        NonNullList<ItemStack> contents = BrewBagItem.contents(bag);
        contents.set(2, item("ingredient_brewvines").copyWithCount(3));
        BrewBagItem.store(bag, contents);
        player.snapTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 0.0F, 0.0F);
        boolean thrown = BrewBagItem.throwFrom(bag, level, player, 2);
        check(failures, "brew bag throws the picked brew", thrown && BrewBagItem.contents(bag).get(2).getCount() == 2
                && !level.getEntitiesOfClass(ThrownBrew.class, new AABB(pos).inflate(3)).isEmpty());
        // hitchcock: owls come for the creature it struck
        LivingEntity pig = spawn(level, EntityTypes.PIG, pos.offset(0, 0, 2), spawned);
        ThrownBrew.impact(level, "ingredient_brewhitchcock", pig.blockPosition(), pig, null);
        List<Owl> owls = level.getEntitiesOfClass(Owl.class, new AABB(pig.blockPosition()).inflate(4));
        check(failures, "hitchcock: 3-4 owls go for the creature", (owls.size() == 3 || owls.size() == 4) && owls.stream().allMatch(o -> o.getTarget() == pig));
        spawned.addAll(owls);
        BlockPos missed = pos.north(3);
        ThrownBrew.impact(level, "ingredient_brewhitchcock", missed, null, null);
        var returned = level.getEntitiesOfClass(ItemEntity.class, new AABB(missed), drop -> drop.getItem().is(item("ingredient_brewhitchcock").getItem()));
        spawned.addAll(returned);
        check(failures, "hitchcock: a miss returns the original bottle", returned.size() == 1 && returned.getFirst().getItem().getCount() == 1);
    }

    private static void kettleRaising(ServerLevel level, List<String> failures, List<Entity> spawned, FakePlayer player) {
        BlockPos at = spot(143).south(4);
        floor(level, at, 3, Blocks.DIAMOND_BLOCK);
        ItemStack brew = item("ingredient_brewraising");
        Vec3 above = Vec3.atBottomCenterOf(at).add(0, 0.75, 0);
        var topHit = new ThrownBrew(level, player, brew.copy());
        topHit.snapTo(above.x, above.y, above.z, 0, 0);
        topHit.setDeltaMovement(0, -1.5, 0);
        topHit.tick();

        AABB area = new AABB(at).inflate(4);
        var undead = level.getEntitiesOfClass(Mob.class, area, mob -> mob.getType() == EntityTypes.ZOMBIE
                || mob.getType() == EntityTypes.SKELETON || mob.getType() == EntityTypes.ZOMBIFIED_PIGLIN);
        spawned.addAll(undead);
        check(failures, "kettle raising summons 1-3 undead bound to the thrower", !undead.isEmpty() && undead.size() <= 3
                && undead.stream().allMatch(mob -> com.witcheryport.infusion.InfernalPowers.isEnslavedBy(mob, player)));
        check(failures, "kettle raising does not copy or remove valuable blocks",
                BlockPos.betweenClosedStream(at.offset(-3, -1, -3), at.offset(3, -1, 3))
                        .allMatch(p -> level.getBlockState(p).is(Blocks.DIAMOND_BLOCK))
                && BlockPos.betweenClosedStream(at.offset(-3, 0, -3), at.offset(3, 2, 3)).allMatch(level::isEmptyBlock));
        check(failures, "kettle raising consumes the bottle on a top hit",
                topHit.isRemoved() && level.getEntitiesOfClass(ItemEntity.class, area).isEmpty());

        BlockPos wall = at.north(3);
        level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        Vec3 beside = Vec3.atCenterOf(wall.west());
        var sideHit = new ThrownBrew(level, player, brew.copy());
        sideHit.snapTo(beside.x, beside.y, beside.z, 0, 0);
        sideHit.setDeltaMovement(1, 0, 0);
        sideHit.tick();
        var returned = level.getEntitiesOfClass(ItemEntity.class, area, drop -> drop.getItem().is(brew.getItem()));
        spawned.addAll(returned);
        check(failures, "kettle raising hitting a wall returns exactly one bottle and summons nothing",
                returned.size() == 1 && returned.getFirst().getItem().getCount() == 1
                && level.getEntitiesOfClass(Mob.class, area).size() == undead.size());

        undead.forEach(Entity::discard);
        BlockPos soil = at.south(2).below();
        level.setBlockAndUpdate(soil, Blocks.DIRT.defaultBlockState());
        var soilHit = new ThrownBrew(level, player, brew.copy());
        soilHit.snapTo(above.x, above.y, above.z + 2, 0, 0);
        soilHit.setDeltaMovement(0, -1.5, 0);
        soilHit.tick();
        check(failures, "kettle raising excavates dirt without dropping a block",
                level.isEmptyBlock(soil) && level.getEntitiesOfClass(ItemEntity.class, area).size() == returned.size());
    }

    private static void bodega(ServerLevel level, List<String> failures, List<Entity> spawned, FakePlayer player) {
        BlockPos at = spot(130);
        var wing = "witchery:ingredient_owletswing";
        var brew = withCapacity("minecraft:gunpowder", "minecraft:glowstone_dust", wing);
        var area = new AABB(at).inflate(4);
        var victim = spawn(level, EntityTypes.PIG, at, spawned);
        var owl = spawn(level, WitcheryEntities.OWL.get(), at.east(8), spawned);
        var bat = spawn(level, EntityTypes.BAT, at.east(8), spawned);
        var attackBat = spawn(level, WitcheryEntities.ATTACKBAT.get(), at.east(8), spawned);
        player.setData(Familiar.BOND.get(), new Familiar.Bond(java.util.Optional.empty(), Familiar.OWL, "Test Owl", 0, false));
        Brewing.impact(level, brew, victim.position(), victim, null, null, player);
        check(failures, "Bodega needs an active familiar", level.getEntitiesOfClass(Owl.class, area).isEmpty());
        player.setData(Familiar.BOND.get(), new Familiar.Bond(java.util.Optional.empty(), Familiar.TOAD, "Test Toad", 0, true));
        Brewing.impact(level, brew, victim.position(), victim, null, null, player);
        check(failures, "an active toad does not grant Bodega", level.getEntitiesOfClass(Owl.class, area).isEmpty());
        player.setData(Familiar.BOND.get(), new Familiar.Bond(java.util.Optional.empty(), Familiar.OWL, "Test Owl", 0, true));
        Brewing.applyToEntity(level, owl, brew, new EffectModifiers(1, 1, false, owl.position(), player));
        Brewing.applyToEntity(level, bat, brew, new EffectModifiers(1, 1, false, bat.position(), player));
        Brewing.applyToEntity(level, attackBat, brew, new EffectModifiers(1, 1, false, attackBat.position(), player));
        var immuneArea = new AABB(at.east(8)).inflate(4);
        check(failures, "owls and bats are immune to Bodega", level.getEntitiesOfClass(Owl.class, immuneArea).equals(List.of(owl)));
        Brewing.impact(level, brew, victim.position(), victim, null, null, null);
        check(failures, "Bodega without a caster summons nothing", level.getEntitiesOfClass(Owl.class, area).isEmpty());

        Brewing.impact(level, brew, victim.position(), victim, null, null, player);
        var attackers = level.getEntitiesOfClass(Owl.class, area);
        spawned.addAll(attackers);
        check(failures, "direct strength-one Bodega summons four or five owls targeting the victim",
                (attackers.size() == 4 || attackers.size() == 5) && attackers.stream().allMatch(bird -> bird.getTarget() == victim));
        for (Owl attacker : attackers) {
            attacker.setNoAi(true);
            attacker.setNoGravity(true);
            for (int tick = 0; tick < 399; tick++) attacker.aiStep();
            check(failures, "Bodega owl remains after 399 ticks", attacker.isAlive());
            attacker.aiStep();
            check(failures, "Bodega owl expires on tick 400", attacker.isRemoved());
        }

        // A grazing splash has a 1-in-20 chance. Over 512 attempts the chance of no proc is below 4e-12.
        List<Owl> glancing = List.of();
        for (int attempt = 0; attempt < 512 && glancing.isEmpty(); attempt++) {
            Brewing.applyToEntity(level, victim, brew, new EffectModifiers(0.5, 0.5, true, victim.position(), player));
            glancing = level.getEntitiesOfClass(Owl.class, area, Owl::isAlive);
        }
        spawned.addAll(glancing);
        check(failures, "grazing strength-one Bodega summons two owls targeting the victim",
                glancing.size() == 2 && glancing.stream().allMatch(bird -> bird.getTarget() == victim));
        player.removeData(Familiar.BOND.get());
    }

    // ---------------------------------------------------------------- the kettle

    private static void kettle(ServerLevel level, List<String> failures) {
        BlockPos pos = spot(120);
        level.setBlock(pos, block("kettle").defaultBlockState(), Block.UPDATE_ALL);
        check(failures, "kettle: crossbar shows with nothing above", level.getBlockState(pos).getValue(KettleBlock.CROSSBAR));
        level.setBlock(pos.above(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        check(failures, "kettle: crossbar hidden under a solid block", !level.getBlockState(pos).getValue(KettleBlock.CROSSBAR));
        if (!(level.getBlockEntity(pos) instanceof KettleBlockEntity kettle)) {
            failures.add("kettle: no block entity");
            return;
        }
        check(failures, "kettle: hopper may add glass bottles", kettle.canPlaceItemThroughFace(KettleBlockEntity.BOTTLE_SLOT, new ItemStack(Items.GLASS_BOTTLE, 2), Direction.UP));
        kettle.setItem(KettleBlockEntity.BOTTLE_SLOT, new ItemStack(Items.GLASS_BOTTLE, 2));
        check(failures, "kettle: two bottles hang on the model", level.getBlockState(pos).getValue(KettleBlock.BOTTLES) == 2);
        check(failures, "kettle: no ingredients into a dry kettle", !kettle.canPlaceItemThroughFace(0, new ItemStack(Items.BONE), Direction.UP));
        kettle.fillWater();
        check(failures, "kettle: ingredients into a filled kettle", kettle.canPlaceItemThroughFace(0, new ItemStack(Items.BONE), Direction.UP));
        kettle.setItem(KettleBlockEntity.RESULT_SLOT, item("ingredient_brewvines").copyWithCount(3));
        check(failures, "kettle: hopper may draw a finished brew", kettle.canTakeItemThroughFace(KettleBlockEntity.RESULT_SLOT, item("ingredient_brewvines"), Direction.DOWN));
        ItemStack out = kettle.removeItem(KettleBlockEntity.RESULT_SLOT, 1);
        check(failures, "kettle: drawing a brew uses one of its bottles", out.getCount() == 1 && kettle.bottleCount() == 1);
        kettle.setItem(KettleBlockEntity.RESULT_SLOT, item("ingredient_brewvines"));
        level.setBlockAndUpdate(pos.below(), Blocks.HOPPER.defaultBlockState());
        HopperBlockEntity hopper = (HopperBlockEntity) level.getBlockEntity(pos.below());
        for (int slot = 0; slot < hopper.getContainerSize(); slot++) {
            hopper.setItem(slot, new ItemStack(Items.DIRT));
        }
        check(failures, "kettle: a failed hopper pull leaves the last brew, its bottle and water intact",
                !HopperBlockEntity.suckInItems(level, hopper) && kettle.bottleCount() == 1 && kettle.isFilled()
                        && kettle.getItem(KettleBlockEntity.RESULT_SLOT).getCount() == 1);
        hopper.setItem(0, ItemStack.EMPTY);
        check(failures, "kettle: making room permits one successful pull, using exactly one bottle",
                HopperBlockEntity.suckInItems(level, hopper) && hopper.getItem(0).is(out.getItem())
                        && hopper.getItem(0).getCount() == 1 && kettle.bottleCount() == 0 && !kettle.isFilled());
        for (int slot = 1; slot < hopper.getContainerSize(); slot++) hopper.setItem(slot, ItemStack.EMPTY);
        BlockPos chestPos = pos.below(2);
        level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
        var chest = (Container) level.getBlockEntity(chestPos);
        for (int slot = 0; slot < chest.getContainerSize(); slot++) chest.setItem(slot, new ItemStack(Items.DIRT, 64));
        HopperBlockEntity.pushItemsTick(level, hopper.getBlockPos(), hopper.getBlockState(), hopper);
        check(failures, "kettle: full chest leaves one buffered brew in the output hopper", hopper.countItem(out.getItem()) == 1);
        chest.setItem(0, ItemStack.EMPTY);
        HopperBlockEntity.pushItemsTick(level, hopper.getBlockPos(), hopper.getBlockState(), hopper);
        check(failures, "kettle: the hopper delivers the buffered brew when the chest has room",
                chest.countItem(out.getItem()) == 1 && hopper.countItem(out.getItem()) == 0);
        kettle.fillWater();
        kettle.setItem(KettleBlockEntity.BOTTLE_SLOT, new ItemStack(Items.GLASS_BOTTLE));
        kettle.setItem(KettleBlockEntity.RESULT_SLOT, out.copy());
        var observer = new KettleBlockEntity(pos, kettle.getBlockState());
        receiveMachineState(level, kettle, observer, true);
        check(failures, "kettle: a new observer sees the finished liquid and its bottle",
                observer.isReady() && observer.isFilled() && observer.bottleCount() == 1);
        var pipe = level.getCapability(Capabilities.Item.BLOCK, pos, Direction.EAST);
        if (pipe == null) {
            failures.add("kettle: a pipe can access the side above the fire");
            return;
        }
        ItemResource brew = ItemResource.of(out);
        try (var simulation = Transaction.openRoot()) {
            check(failures, "kettle: a pipe can simulate pulling its last brew", pipe.extract(brew, 1, simulation) == 1);
        }
        check(failures, "kettle: an aborted pipe transfer keeps the brew, bottle and water",
                kettle.isReady() && kettle.bottleCount() == 1 && kettle.isFilled());
        try (var transfer = Transaction.openRoot()) {
            check(failures, "kettle: a pipe can take its last brew", pipe.extract(brew, 1, transfer) == 1);
            transfer.commit();
        }
        check(failures, "kettle: a committed pipe transfer consumes one bottle and empties the last batch",
                !kettle.isReady() && kettle.bottleCount() == 0 && !kettle.isFilled());
        receiveMachineState(level, kettle, observer, false);
        check(failures, "kettle: an existing observer sees the last portion leave the pot",
                !observer.isReady() && observer.bottleCount() == 0 && !observer.isFilled());
    }

    private static void machines(ServerLevel level, List<String> failures) {
        BlockPos wheelPos = spot(124);
        BlockPos distilleryPos = spot(126);
        BlockPos ovenPos = spot(128);
        BlockPos brazierPos = spot(130);
        BlockPos altarPos = spot(132);
        level.setBlockAndUpdate(wheelPos, block("spinningwheel").defaultBlockState());
        level.setBlockAndUpdate(distilleryPos, block("distilleryidle").defaultBlockState());
        level.setBlockAndUpdate(ovenPos, block("witchesovenidle").defaultBlockState());
        level.setBlockAndUpdate(brazierPos, block("brazier").defaultBlockState());
        level.setBlockAndUpdate(altarPos, block("altar").defaultBlockState());
        var wheel = (SpinningWheelBlockEntity) level.getBlockEntity(wheelPos);
        var distillery = (DistilleryBlockEntity) level.getBlockEntity(distilleryPos);
        var oven = (WitchesOvenBlockEntity) level.getBlockEntity(ovenPos);
        var brazier = (BrazierBlockEntity) level.getBlockEntity(brazierPos);
        var altar = (AltarBlockEntity) level.getBlockEntity(altarPos);
        var trackedRack = new DistilleryBlockEntity(distilleryPos, distillery.getBlockState());
        spinningBatches(level, failures, wheel, altar);
        for (int jars : new int[]{0, 1, 2, 3, 4, 7, 2, 0}) {
            distillery.setItem(DistilleryBlockEntity.SLOT_JARS, item("ingredient_clayjar").copyWithCount(jars));
            DistilleryBlockEntity.serverTick(level, distilleryPos, distillery.getBlockState(), distillery);
            receiveMachineState(level, distillery, trackedRack, false);
            check(failures, "distillery: visible rack count with " + jars + " inserted jars",
                    trackedRack.displayedJarCount() == Math.min(jars, 4));
        }
        var recipe = DistilleryRecipes.all().stream().filter(entry -> entry.jars() > 0).findFirst().orElseThrow();
        distillery.setItem(0, new ItemStack(recipe.input1()));
        if (recipe.input2() != null) {
            distillery.setItem(1, new ItemStack(recipe.input2()));
        }
        distillery.setItem(DistilleryBlockEntity.SLOT_JARS, item("ingredient_clayjar").copyWithCount(recipe.jars()));
        DistilleryBlockEntity.serverTick(level, distilleryPos, distillery.getBlockState(), distillery);
        check(failures, "distillery: the working model lights on the first powered tick",
                level.getBlockState(distilleryPos).getValue(DistilleryBlock.LIT));
        for (int tick = 0; tick < 24; tick++) {
            DistilleryBlockEntity.serverTick(level, distilleryPos, distillery.getBlockState(), distillery);
        }
        altar.chargeForTest(0);
        DistilleryBlockEntity.serverTick(level, distilleryPos, distillery.getBlockState(), distillery);
        check(failures, "distillery: the model goes dark on the first tick without power",
                !level.getBlockState(distilleryPos).getValue(DistilleryBlock.LIT));
        altar.chargeForTest(5000);
        for (int tick = 25; tick < DistilleryBlockEntity.COOK_TIME; tick++) {
            DistilleryBlockEntity.serverTick(level, distilleryPos, distillery.getBlockState(), distillery);
        }
        receiveMachineState(level, distillery, trackedRack, false);
        check(failures, "distillery: the completed batch clears the rack and turns off",
                trackedRack.displayedJarCount() == 0 && !level.getBlockState(distilleryPos).getValue(DistilleryBlock.LIT)
                        && !distillery.getItem(DistilleryBlockEntity.FIRST_OUTPUT).isEmpty());
        level.setBlockAndUpdate(ovenPos, oven.getBlockState().setValue(WitchesOvenBlock.LIT, true));
        WitchesOvenBlockEntity.serverTick(level, ovenPos, oven.getBlockState(), oven);
        check(failures, "oven: a saved lit state without burning fuel resets to cold",
                !level.getBlockState(ovenPos).getValue(WitchesOvenBlock.LIT));
        for (int count = 1; count <= 3; count++) {
            brazier.addIngredient(new ItemStack(Items.BONE));
            check(failures, "brazier: visible ash stage with " + count + " ingredients",
                    level.getBlockState(brazierPos).getValue(BrazierBlock.ASH) == count);
        }
        brazier.reset();
        check(failures, "brazier: resetting clears the ash model", level.getBlockState(brazierPos).getValue(BrazierBlock.ASH) == 0);
        cauldronView(level, failures);

        checkOutput(level, wheelPos, wheel, SpinningWheelBlockEntity.SLOT_PRODUCT, new ItemStack(Items.COBWEB), true, failures);
        checkOutput(level, distilleryPos, distillery, DistilleryBlockEntity.FIRST_OUTPUT, item("ingredient_foulfume"), true, failures);
        checkOutput(level, ovenPos, oven, WitchesOvenBlockEntity.SLOT_PRODUCT, new ItemStack(Items.CHARCOAL), true, failures);
        checkOutput(level, ovenPos, oven, WitchesOvenBlockEntity.SLOT_BY_PRODUCT, item("ingredient_foulfume"), true, failures);
        checkOutput(level, brazierPos, brazier, BrazierBlockEntity.SLOT_ASH, item("ingredient_ashwood"), false, failures);
        oven.setItem(WitchesOvenBlockEntity.SLOT_FUEL, new ItemStack(Items.BUCKET));
        var ovenHopper = (HopperBlockEntity) level.getBlockEntity(ovenPos.below());
        check(failures, "oven: the hopper below recovers an empty fuel bucket", HopperBlockEntity.suckInItems(level, ovenHopper)
                && ovenHopper.countItem(Items.BUCKET) == 1);
    }

    private static void spinningBatches(ServerLevel level, List<String> failures, SpinningWheelBlockEntity wheel,
                                        AltarBlockEntity altar) {
        int fibre = SpinningWheelBlockEntity.SLOT_FIBRE;
        int output = SpinningWheelBlockEntity.SLOT_PRODUCT;
        int work = SpinningWheelBlockEntity.TOTAL_COOK_TIME;
        var tracked = new SpinningWheelBlockEntity(wheel.getBlockPos(), wheel.getBlockState());
        wheel.setItem(fibre, new ItemStack(Items.STRING, 7));
        altar.chargeForTest(800);
        tickSpinning(level, wheel, work);
        check(failures, "spinning wheel: seven strings preserve the fibre and altar power",
                ItemStack.matches(wheel.getItem(fibre), new ItemStack(Items.STRING, 7))
                        && wheel.getItem(output).isEmpty() && altar.getPower() == 800);

        wheel.setItem(fibre, new ItemStack(Items.STRING, 8));
        altar.chargeForTest(0);
        tickSpinning(level, wheel, work);
        receiveMachineState(level, wheel, tracked, true);
        check(failures, "spinning wheel: an unpowered batch is still and preserves all eight strings",
                !tracked.isSpinning() && ItemStack.matches(wheel.getItem(fibre), new ItemStack(Items.STRING, 8))
                        && wheel.getItem(output).isEmpty());

        var full = new ItemStack(Items.COBWEB);
        full.setCount(full.getMaxStackSize());
        wheel.setItem(output, full.copy());
        altar.chargeForTest(800);
        tickSpinning(level, wheel, work);
        check(failures, "spinning wheel: a full output blocks fibre and altar consumption",
                ItemStack.matches(wheel.getItem(fibre), new ItemStack(Items.STRING, 8))
                        && ItemStack.matches(wheel.getItem(output), full) && altar.getPower() == 800);

        wheel.setItem(output, ItemStack.EMPTY);
        wheel.setItem(fibre, new ItemStack(Items.STRING, 9));
        tickSpinning(level, wheel, 150);
        float remaining = altar.getPower();
        receiveMachineState(level, wheel, tracked, false);
        var late = new SpinningWheelBlockEntity(wheel.getBlockPos(), wheel.getBlockState());
        receiveMachineState(level, wheel, late, true);
        check(failures, "spinning wheel: both observers see work already in progress", tracked.isSpinning() && late.isSpinning());
        check(failures, "spinning wheel: 150 working ticks use 90 altar power", Math.abs(remaining - 710) < 0.1);
        altar.chargeForTest(0);
        tickSpinning(level, wheel, 20);
        receiveMachineState(level, wheel, tracked, false);
        check(failures, "spinning wheel: losing power stops visible rotation and preserves the batch",
                !tracked.isSpinning() && ItemStack.matches(wheel.getItem(fibre), new ItemStack(Items.STRING, 9))
                        && wheel.getItem(output).isEmpty());
        altar.chargeForTest(remaining);
        tickSpinning(level, wheel, 149);
        check(failures, "spinning wheel: the resumed batch has no early output", wheel.getItem(output).isEmpty());
        tickSpinning(level, wheel, 1);
        check(failures, "spinning wheel: 300 powered ticks make one cobweb from eight strings for 180 altar power",
                ItemStack.matches(wheel.getItem(output), new ItemStack(Items.COBWEB))
                        && ItemStack.matches(wheel.getItem(fibre), new ItemStack(Items.STRING))
                        && Math.abs(altar.getPower() - 620) < 0.1);
        tickSpinning(level, wheel, 1);
        receiveMachineState(level, wheel, tracked, false);
        check(failures, "spinning wheel: the completed batch stays still with power available",
                !tracked.isSpinning() && wheel.removeItem(output, 1).is(Items.COBWEB));
        wheel.setItem(fibre, new ItemStack(Items.STRING, 8));
        tickSpinning(level, wheel, work);
        check(failures, "spinning wheel: a stack of exactly eight strings makes one cobweb",
                wheel.getItem(fibre).isEmpty() && ItemStack.matches(wheel.getItem(output), new ItemStack(Items.COBWEB)));
        wheel.setItem(output, ItemStack.EMPTY);

        int modifier = SpinningWheelBlockEntity.MODIFIER_SLOTS[0];
        wheel.setItem(fibre, new ItemStack(Items.HAY_BLOCK));
        altar.chargeForTest(800);
        tickSpinning(level, wheel, work);
        check(failures, "spinning wheel: the hay recipe waits for Whiff of Magic",
                ItemStack.matches(wheel.getItem(fibre), new ItemStack(Items.HAY_BLOCK))
                        && wheel.getItem(output).isEmpty() && altar.getPower() == 800);
        wheel.setItem(modifier, item("ingredient_whiffofmagic"));
        tickSpinning(level, wheel, work - 1);
        check(failures, "spinning wheel: golden thread has no early output", wheel.getItem(output).isEmpty());
        tickSpinning(level, wheel, 1);
        check(failures, "spinning wheel: one hay bale and one Whiff of Magic make three golden threads",
                ItemStack.matches(wheel.getItem(output), item("ingredient_goldenthread").copyWithCount(3))
                        && wheel.getItem(fibre).isEmpty() && wheel.getItem(modifier).isEmpty()
                        && Math.abs(altar.getPower() - 620) < 0.1);
        wheel.clearContent();
        spinningModifiers(level, failures, wheel, altar, new ItemStack(block("somniancotton").asItem(), 4),
                item("ingredient_odourofpurity"), item("ingredient_reekofmisfortune"), item("ingredient_fancifulthread"));
        spinningModifiers(level, failures, wheel, altar, item("ingredient_disturbedcotton").copyWithCount(4),
                item("ingredient_reekofmisfortune"), item("ingredient_odourofpurity"), item("ingredient_tormentedtwine"));
    }

    private static void spinningModifiers(ServerLevel level, List<String> failures, SpinningWheelBlockEntity wheel,
                                           AltarBlockEntity altar, ItemStack fibre, ItemStack fume, ItemStack wrongFume,
                                           ItemStack result) {
        int[] slots = SpinningWheelBlockEntity.MODIFIER_SLOTS;
        int fibreSlot = SpinningWheelBlockEntity.SLOT_FIBRE;
        int productSlot = SpinningWheelBlockEntity.SLOT_PRODUCT;
        int work = SpinningWheelBlockEntity.TOTAL_COOK_TIME;
        var thread = new ItemStack(Items.STRING);
        var extra = new ItemStack(Items.COBBLESTONE);
        wheel.setItem(fibreSlot, fibre.copy());
        wheel.setItem(slots[2], thread.copy());
        altar.chargeForTest(800);
        tickSpinning(level, wheel, work);
        check(failures, "spinning wheel: missing fume blocks " + result,
                ItemStack.matches(wheel.getItem(fibreSlot), fibre) && ItemStack.matches(wheel.getItem(slots[2]), thread)
                        && wheel.getItem(productSlot).isEmpty() && altar.getPower() == 800);

        wheel.setItem(slots[0], wrongFume.copy());
        tickSpinning(level, wheel, work);
        check(failures, "spinning wheel: the other recipe's fume blocks " + result,
                ItemStack.matches(wheel.getItem(fibreSlot), fibre) && ItemStack.matches(wheel.getItem(slots[2]), thread)
                        && ItemStack.matches(wheel.getItem(slots[0]), wrongFume)
                        && wheel.getItem(productSlot).isEmpty() && altar.getPower() == 800);

        wheel.setItem(slots[0], fume.copy());
        tickSpinning(level, wheel, work);
        check(failures, "spinning wheel: a gap between modifiers still allows " + result,
                wheel.getItem(fibreSlot).isEmpty() && wheel.getItem(slots[0]).isEmpty()
                        && wheel.getItem(slots[1]).isEmpty() && wheel.getItem(slots[2]).isEmpty()
                        && ItemStack.matches(wheel.getItem(productSlot), result) && Math.abs(altar.getPower() - 620) < 0.1);
        wheel.clearContent();

        for (int first = 0; first < slots.length; first++) {
            for (int offset = 1; offset < slots.length; offset++) {
                int second = (first + offset) % slots.length;
                int threadSlot = slots[first];
                int fumeSlot = slots[second];
                int extraSlot = slots[3 - first - second];
                wheel.setItem(fibreSlot, fibre.copyWithCount(fibre.getCount() + 1));
                wheel.setItem(threadSlot, thread.copyWithCount(2));
                wheel.setItem(fumeSlot, fume.copyWithCount(2));
                wheel.setItem(extraSlot, extra.copy());
                altar.chargeForTest(800);
                tickSpinning(level, wheel, work);
                check(failures, "spinning wheel: one modifier set consumed for " + result + " in slots "
                                + threadSlot + " and " + fumeSlot,
                        ItemStack.matches(wheel.getItem(productSlot), result)
                                && ItemStack.matches(wheel.getItem(fibreSlot), fibre.copyWithCount(1))
                                && ItemStack.matches(wheel.getItem(threadSlot), thread)
                                && ItemStack.matches(wheel.getItem(fumeSlot), fume)
                                && ItemStack.matches(wheel.getItem(extraSlot), extra) && Math.abs(altar.getPower() - 620) < 0.1);
                wheel.clearContent();
            }
        }
    }

    private static void tickSpinning(ServerLevel level, SpinningWheelBlockEntity wheel, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            SpinningWheelBlockEntity.serverTick(level, wheel.getBlockPos(), wheel.getBlockState(), wheel);
        }
    }

    private static void receiveMachineState(ServerLevel level, BlockEntity server, BlockEntity observer, boolean initial) {
        var data = initial ? server.getUpdateTag(level.registryAccess())
                : ((ClientboundBlockEntityDataPacket) server.getUpdatePacket()).getTag();
        observer.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), data));
    }

    private static void cauldronView(ServerLevel level, List<String> failures) {
        BlockPos pos = spot(134);
        level.setBlockAndUpdate(pos.below(2), Blocks.NETHERRACK.defaultBlockState());
        level.setBlockAndUpdate(pos.below(), Blocks.FIRE.defaultBlockState());
        level.setBlockAndUpdate(pos, block("cauldron").defaultBlockState());
        var cauldron = (CauldronBlockEntity) level.getBlockEntity(pos);
        var observer = new CauldronBlockEntity(pos, cauldron.getBlockState());
        cauldron.fill(3000);
        for (int tick = 0; tick < 100; tick++) {
            CauldronBlockEntity.serverTick(level, pos, cauldron.getBlockState(), cauldron);
        }
        cauldron.addItem(Brewing.actionFor("witchery:ingredient_mandrakeroot"));
        receiveMachineState(level, cauldron, observer, true);
        check(failures, "cauldron: a new observer sees the full boiling brew and its color",
                observer.isBoiling() && observer.hasBrew() && observer.fillFraction() == 1 && observer.getColor() == cauldron.getColor());
        level.removeBlock(pos.below(), false);
        CauldronBlockEntity.serverTick(level, pos, cauldron.getBlockState(), cauldron);
        receiveMachineState(level, cauldron, observer, false);
        check(failures, "cauldron: removing the fire cools the liquid without emptying it",
                observer.isFilled() && !observer.isBoiling() && !observer.isPowered());
        cauldron.drain(1000);
        receiveMachineState(level, cauldron, observer, false);
        check(failures, "cauldron: a partial drain lowers the visible surface", observer.getWater() == 2000);
        cauldron.drain(2000);
        receiveMachineState(level, cauldron, observer, false);
        check(failures, "cauldron: the last drain removes the surface and brew", !observer.isFilled() && !observer.hasBrew());
    }

    private static void checkOutput(ServerLevel level, BlockPos pos, WorldlyContainer machine, int slot, ItemStack output,
            boolean sideAccess, List<String> failures) {
        machine.setItem(slot, output);
        level.setBlockAndUpdate(pos.below(), Blocks.HOPPER.defaultBlockState());
        var hopper = (HopperBlockEntity) level.getBlockEntity(pos.below());
        check(failures, "hopper below retains " + output.getItem() + " in " + level.getBlockState(pos).getBlock(),
                !HopperBlockEntity.suckInItems(level, hopper) && machine.getItem(slot).getCount() == 1 && hopper.isEmpty());
        var pipe = level.getCapability(Capabilities.Item.BLOCK, pos, Direction.EAST);
        if (pipe == null) {
            failures.add("missing side item capability at " + pos);
            return;
        }
        try (var transfer = Transaction.openRoot()) {
            check(failures, "side extraction of " + output.getItem() + " at " + pos,
                    pipe.extract(ItemResource.of(output), 1, transfer) == (sideAccess ? 1 : 0));
            transfer.commit();
        }
        check(failures, "side transfer keeps the source inventory consistent at " + pos,
                machine.getItem(slot).getCount() == (sideAccess ? 0 : 1));
    }

    // ---------------------------------------------------------------- shifting seasons

    /** The biome of the 4x4x4 cell at {@code pos} (level.getBiome blurs between neighbouring cells). */
    private static net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> cellBiome(ServerLevel level, BlockPos pos) {
        return level.getNoiseBiome(net.minecraft.core.QuartPos.fromBlock(pos.getX()), net.minecraft.core.QuartPos.fromBlock(pos.getY()),
                net.minecraft.core.QuartPos.fromBlock(pos.getZ()));
    }

    private static void seasons(ServerLevel level, List<String> failures) {
        var biomes = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME);
        var desert = biomes.getOrThrow(net.minecraft.world.level.biome.Biomes.DESERT);
        var original = cellBiome(level, BASE);
        BlockPos near = BASE.offset(-8, 0, 0);
        BlockPos far = BASE.offset(0, 0, -24);
        var originalNear = cellBiome(level, near);
        var originalFar = cellBiome(level, far);
        check(failures, "seasons: the test spot is not a desert already", !original.is(net.minecraft.world.level.biome.Biomes.DESERT));
        BrewAction action = Brewing.actionFor(SeasonsAction.KEY);
        check(failures, "seasons: the biome note is a cauldron ingredient", action instanceof SeasonsAction);
        if (!(action instanceof SeasonsAction)) {
            return;
        }
        try {
            // the note's biome is remembered with the ingredient, and kept when more goes in
            ItemStack note = item("biomenote");
            check(failures, "seasons: a blank note is remembered by its key", Brewing.itemOf(action, note).equals(SeasonsAction.KEY));
            note.set(com.witcheryport.registry.WitcheryComponents.BIOME.get(), net.minecraft.world.level.biome.Biomes.DESERT);
            String remembered = Brewing.itemOf(action, note);
            check(failures, "seasons: a note is remembered with its biome (" + remembered + ")", remembered.equals(SeasonsAction.KEY + "#minecraft:desert"));
            BrewData brew = BrewData.EMPTY;
            for (String key : CAPACITY) {
                brew = Brewing.add(brew, Brewing.actionFor(key));
            }
            check(failures, "seasons: 5000 power, 8 capacity fit the brew", Brewing.canAdd(brew.items(), action));
            brew = Brewing.add(brew, action, remembered);
            brew = Brewing.add(brew, Brewing.actionFor("witchery:ingredient_batwool"));
            check(failures, "seasons: the biome survives the next ingredient", brew.items().contains(remembered));
            check(failures, "seasons: the brew costs the note's 5000 power", Brewing.power(brew.items()) >= 5000);
            check(failures, "seasons: the brew is named after the seasons", Brewing.name(brew.items()).getString().contains(
                    net.minecraft.network.chat.Component.translatable("witchery.brew.seasons").getString()));
            // thrown: even with bat wool it splashes, turns the struck cell into a desert and melts the snow there
            ImpactModifiers impact = new ImpactModifiers(null);
            for (BrewAction each : Brewing.actions(brew.items())) {
                each.prepareImpact(impact);
            }
            check(failures, "seasons: the brew only splashes", impact.gas && impact.onlyInstant);
            floor(level, BASE, 2, Blocks.STONE);
            level.setBlock(BASE, Blocks.SNOW.defaultBlockState(), Block.UPDATE_ALL);
            Brewing.impact(level, brew, Vec3.atCenterOf(BASE), null, BASE.below(), Direction.UP, null);
            check(failures, "seasons: no gas cloud is left", !level.getBlockState(BASE.above()).is(block("brewgas")) && !level.getBlockState(BASE).is(block("brewgas")));
            check(failures, "seasons: the struck land is a desert", cellBiome(level, BASE).is(net.minecraft.world.level.biome.Biomes.DESERT));
            check(failures, "seasons: a thrown brew of strength 0 leaves the nearby cell unchanged",
                    cellBiome(level, near).is(originalNear.unwrapKey().orElseThrow()));
            check(failures, "seasons: the desert melts the snow", level.getBlockState(BASE).isAir());
            // a cauldron ritual reaches 15 blocks
            EffectModifiers ritual = modifiers(BASE);
            ritual.ritualised = true;
            Brewing.applyToBlock(level, BASE.below(), Direction.UP, 3, withCapacity(remembered), ritual);
            check(failures, "seasons: a ritual brew reaches 8 blocks", cellBiome(level, near).is(desert.key()));
            check(failures, "seasons: a ritual brew stops before 24 blocks", cellBiome(level, far).is(originalFar.unwrapKey().orElseThrow()));
            // a note without a biome does nothing
            com.witcheryport.ritual.BiomePainter.paint(level, BASE, 15, original, false);
            EffectModifiers blank = modifiers(BASE);
            blank.ritualised = true;
            Brewing.applyToBlock(level, BASE.below(), Direction.UP, 3, withCapacity(SeasonsAction.KEY), blank);
            check(failures, "seasons: a blank note changes nothing", cellBiome(level, BASE).is(original.unwrapKey().orElseThrow()));
            check(failures, "seasons: the painter puts the test biome back", cellBiome(level, near).is(original.unwrapKey().orElseThrow()));
        } finally {
            // leave the test strip with the biome it had, even if a check above threw
            com.witcheryport.ritual.BiomePainter.paint(level, BASE, 15, original, false);
        }
    }
}
