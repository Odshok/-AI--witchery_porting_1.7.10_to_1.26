package com.witcheryport.entity;

import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.block.SlurpBlock;
import com.witcheryport.block.entity.AltarBlockEntity;
import com.witcheryport.block.entity.CircleBlockEntity;
import com.witcheryport.brew.BrewData;
import com.witcheryport.brew.Brewing;
import com.witcheryport.brew.EffectModifiers;
import com.witcheryport.item.Taglocks;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryBlockEntities;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryEffects;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.ritual.CircleConfig;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class BlockEightSelfTest {
    private final ServerLevel level;
    private final AABB area;
    private final FakePlayer player;

    private BlockEightSelfTest(ServerLevel level, AABB area) {
        this.level = level;
        this.area = area;
        this.player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "WitcheryDrops"));
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 34);
        BlockPos min = at.offset(-6, -2, -13);
        BlockPos max = at.offset(77, 9, 10);
        AABB area = AABB.encapsulatingFullBlocks(min, max);
        if (!level.hasChunksAt(min, max) || BlockPos.betweenClosedStream(min, max).anyMatch(pos -> !level.isEmptyBlock(pos))
                || !level.getEntities(null, area).isEmpty()) {
            source.sendFailure(Component.literal("Block 8 self-test needs loaded, empty sky near " + at.toShortString()));
            return 0;
        }
        BlockEightSelfTest test = new BlockEightSelfTest(level, area);
        try {
            test.brew(at);
            test.spectreAppearance();
            test.binding(at.east(14));
            test.spirits(at.east(22));
            test.standardRites(at.east(58));
            Runnable verifyTravel = test.travel(at.east(32));
            level.getServer().schedule(level.getServer().wrapRunnable(() -> {
                try {
                    verifyTravel.run();
                    String message = "Block 8 self-test passed in " + level.dimension().identifier();
                    Witchery.LOGGER.info(message);
                    source.sendSuccess(() -> Component.literal(message), false);
                } catch (RuntimeException error) {
                    fail(source, error);
                } finally {
                    test.clean(min, max);
                }
            }));
            source.sendSuccess(() -> Component.literal("Block 8 self-test scheduled"), false);
            return 1;
        } catch (RuntimeException error) {
            test.clean(min, max);
            fail(source, error);
            return 0;
        }
    }

    private void spectreAppearance() {
        var type = WitcheryEntities.SPECTRE.get();
        Spectre ghost = type.create(level, EntitySpawnReason.NATURAL);
        ghost.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.ZERO), EntitySpawnReason.NATURAL, null);
        check(ghost.isObscured(), "a naturally spawned spectre starts obscured");

        var observer = type.create(level, EntitySpawnReason.LOAD);
        observer.getEntityData().assignValues(ghost.getEntityData().getNonDefaultValues());
        check(observer.isObscured(), "a new tracker sees an obscured spectre");
        ghost.getEntityData().packDirty();
        Brewing.actionFor("witchery:ingredient_odourofpurity").applyToEntity(level, ghost,
                new EffectModifiers(1, 1, true, ghost.position(), player));
        observer.getEntityData().assignValues(ghost.getEntityData().packDirty());
        check(!ghost.isObscured() && !observer.isObscured(), "revealing changes the existing client's spectre opacity");

        ghost.setObscured(true);
        var saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        ghost.saveWithoutId(saved);
        observer.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved.buildResult()));
        check(observer.isObscured(), "an obscured spectre remains obscured after reload");
    }

    private void brew(BlockPos at) {
        BrewData splash = new BrewData(List.of("minecraft:gunpowder", "minecraft:nether_wart", "minecraft:sugar"), 0xBB4488);
        ItemStack held = Brewing.bottle(splash, item("brewbottle", 2));
        player.snapTo(Vec3.atBottomCenterOf(at));
        player.setXRot(0);
        player.setYRot(0);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        held.getItem().use(level, player, InteractionHand.MAIN_HAND);
        ThrownBrew thrown = level.getEntitiesOfClass(ThrownBrew.class, area).getFirst();
        check(held.getCount() == 1 && thrown.getDeltaMovement().length() > 0.70
                && thrown.getDeltaMovement().length() < 0.80, "a hand-thrown splash uses one bottle and the original launch speed");
        thrown.discard();

        BlockPos dispenser = at.above(2);
        level.setBlockAndUpdate(dispenser, Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.EAST));
        var inventory = (DispenserBlockEntity) level.getBlockEntity(dispenser);
        BrewData drink = new BrewData(splash.items().subList(1, 3), 0xBB4488);
        inventory.setItem(0, Brewing.bottle(drink, item("brewbottle", 2)));
        dispense(dispenser);
        check(inventory.getItem(0).getCount() == 1 && level.getEntitiesOfClass(ThrownBrew.class, area).isEmpty()
                && level.getEntitiesOfClass(ItemEntity.class, area).stream().anyMatch(drop -> drink.equals(drop.getItem().get(WitcheryComponents.BREW.get()))),
                "the dispenser ejects a drinkable bottle as an item");

        inventory.setItem(0, Brewing.bottle(splash, item("brewbottle", 2)));
        dispense(dispenser);
        thrown = level.getEntitiesOfClass(ThrownBrew.class, area).getFirst();
        check(inventory.getItem(0).getCount() == 1 && thrown.getOwner() == null, "one bottle launches as a projectile from a dispenser");
        TagValueOutput saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        thrown.saveWithoutId(saved);
        thrown.discard();
        thrown = new ThrownBrew(WitcheryEntities.BREW.get(), level);
        var tag = saved.buildResult();
        tag.remove("UUID");
        thrown.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
        check(splash.equals(thrown.getItem().get(WitcheryComponents.BREW.get())), "a reloaded bottle retains its composition and tint");
        Pig direct = pig(at.east(4).above(2));
        Pig nearby = pig(at.east(4).above(2).south(2));
        Pig outside = pig(at.east(4).above(2).south(5));
        thrown.setPos(Vec3.atCenterOf(at.east(2).above(2)));
        thrown.setDeltaMovement(0.7, 0.05, 0);
        check(level.addFreshEntity(thrown), "restore flying bottle");
        for (int tick = 0; tick < 8 && thrown.isAlive(); tick++) level.tickNonPassenger(thrown);
        var directEffect = direct.getEffect(MobEffects.SPEED);
        var splashEffect = nearby.getEffect(MobEffects.SPEED);
        check(!thrown.isAlive() && directEffect != null && splashEffect != null && directEffect.getDuration() > splashEffect.getDuration()
                && !outside.hasEffect(MobEffects.SPEED), "a restored bottle shatters on the direct target with distance falloff"
                + " (flying=" + thrown.isAlive() + ", direct=" + directEffect + ", splash=" + splashEffect + ")");

        BlockPos wall = at.north(6).east(5).above(2);
        BlockPos water = wall.east();
        level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(water, Blocks.WATER.defaultBlockState());
        BrewData tide = new BrewData(List.of("minecraft:gunpowder", "witchery:ingredient_mandrakeroot", "minecraft:sand"), 0);
        ThrownBrew tidal = new ThrownBrew(level, Vec3.atCenterOf(wall.west(2)),
                Brewing.bottle(tide, item("brewbottle", 1)));
        tidal.setDeltaMovement(0.7, 0, 0);
        check(level.addFreshEntity(tidal), "add tidal hold projectile");
        tick(tidal, 8);
        check(tidal.isRemoved() && level.getBlockEntity(water) instanceof SlurpBlock.Entity,
                "the bottle shatters on the wall and holds back the water");
        var state = level.getBlockState(water);
        var hole = (SlurpBlock.Entity) level.getBlockEntity(water);
        var ticker = ((SlurpBlock) state.getBlock()).getTicker(level, state, WitcheryBlockEntities.SLURP.get());
        for (int i = 0; i < 199; i++) ticker.tick(level, water, state, hole);
        check(level.getBlockEntity(water) == hole, "water remains held for the full ten-second block effect");
        ticker.tick(level, water, state, hole);
        check(level.getBlockState(water).is(Blocks.WATER), "water returns after 200 ticks");
        liquidHold(at.offset(8, 3, -9), Blocks.WATER.defaultBlockState(), "minecraft:sand");
        liquidHold(at.offset(8, 3, 7), Blocks.LAVA.defaultBlockState(), "minecraft:cobblestone");
    }

    private void liquidHold(BlockPos source, BlockState liquid, String ingredient) {
        BlockPos flow = source.east();
        BlockPos replaced = source.west();
        BlockState flowing = liquid.setValue(LiquidBlock.LEVEL, 4);
        level.setBlockAndUpdate(source, liquid);
        level.setBlockAndUpdate(flow, flowing);
        level.setBlockAndUpdate(replaced, liquid);
        List<String> brew = List.of("minecraft:nether_wart", ingredient);
        var modifiers = new EffectModifiers(1.0, 1.0, false, Vec3.atCenterOf(source), null);
        Brewing.applyToBlock(level, source, Direction.UP, 1, brew, modifiers);
        BlockState cavity = level.getBlockState(source);
        var type = WitcheryBlockEntities.SLURP.get();
        var ticker = cavity.getTicker(level, type);
        check(ticker != null && level.getFluidState(source).isEmpty() && level.getFluidState(flow).isEmpty()
                && cavity.getCollisionShape(level, source).isEmpty(), "source and flow become passable dry holes for " + liquid);
        var first = level.getBlockEntity(source, type).orElseThrow();
        var stream = level.getBlockEntity(flow, type).orElseThrow();
        var obsolete = level.getBlockEntity(replaced, type).orElseThrow();
        for (int i = 0; i < 70; i++) {
            ticker.tick(level, source, cavity, first);
            ticker.tick(level, flow, cavity, stream);
            ticker.tick(level, replaced, cavity, obsolete);
        }
        Brewing.applyToBlock(level, source, Direction.UP, 1, brew, modifiers);
        var saved = stream.saveWithFullMetadata(level.registryAccess());
        level.removeBlockEntity(flow);
        var restored = (SlurpBlock.Entity) BlockEntity.loadStatic(flow, cavity, saved, level.registryAccess());
        check(restored != null, "reload flowing liquid hole for " + liquid);
        level.setBlockEntity(restored);

        for (int i = 70; i < 199; i++) {
            ticker.tick(level, source, cavity, first);
            ticker.tick(level, flow, cavity, restored);
            ticker.tick(level, replaced, cavity, obsolete);
        }
        check(level.getBlockState(source).equals(cavity) && level.getBlockState(flow).equals(cavity),
                "repeated brew and reload preserve the original duration for " + liquid);
        level.setBlockAndUpdate(replaced, Blocks.STONE.defaultBlockState());
        ticker.tick(level, replaced, cavity, obsolete);
        ticker.tick(level, source, cavity, first);
        ticker.tick(level, flow, cavity, restored);
        check(level.getBlockState(source).equals(liquid) && level.getBlockState(flow).equals(flowing),
                "timeout restores the exact source and flow states for " + liquid);
        check(level.getBlockState(replaced).is(Blocks.STONE), "expired slurp leaves the replacement in place for " + liquid);
    }

    private void binding(BlockPos at) {
        ring(at, "circleglyphotherwhere", 1);
        ItemEntity ordinary = new ItemEntity(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, item("ingredient_waystone", 1), 0, 0, 0);
        level.addFreshEntity(ordinary);
        ordinary.setNoGravity(true);
        tick(ordinary, 80);
        check(ordinary.isAlive(), "a regular item spawn does not activate the glyphs");
        ordinary.discard();

        ItemEntity raw = toss(at, item("ingredient_waystone", 10));
        level.removeBlock(at.east(), false);
        tick(raw, 80);
        check(raw.isAlive() && raw.getItem().getCount() == 10, "a missing glyph leaves the tossed stack intact");
        TagValueOutput saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        raw.saveWithoutId(saved);
        raw.discard();
        raw = new ItemEntity(EntityTypes.ITEM, level);
        var tag = saved.buildResult();
        tag.remove("UUID");
        raw.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
        check(level.addFreshEntity(raw), "restore tossed stone");
        ring(at, "circleglyphotherwhere", 1);
        tick(raw, 40);
        var address = GlobalPos.of(level.dimension(), at);
        check(drops(at, "ingredient_waystonebound").stream().anyMatch(drop ->
                drop.getItem().getCount() == 8 && address.equals(drop.getItem().get(WitcheryComponents.BOUND_LOCATION.get())))
                && drops(at, "ingredient_waystone").stream().anyMatch(drop -> drop.getItem().getCount() == 2)
                && level.isEmptyBlock(at.east()), "eight stones bind to the center, two remain, and the ring is used up");
        level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(2)).forEach(Entity::discard);

        ring(at, "circleglyphotherwhere", 1);
        Pig target = pig(at.north());
        BlockPos altarAt = at.north(4);
        level.setBlockAndUpdate(altarAt, WitcheryBlocks.ALL.get("altar").get().defaultBlockState());
        var altar = (AltarBlockEntity) level.getBlockEntity(altarAt);
        altar.chargeForTest(3999);
        ItemEntity second = toss(at, item("ingredient_waystone", 2));
        tick(second, 80);
        check(second.isAlive() && altar.getPower() == 3999 && !level.isEmptyBlock(at.east()), "creature binding requires 4000 power");
        altar.chargeForTest(4500);
        tick(second, 40);
        check(altar.getPower() == 500 && drops(at, "ingredient_waystonecreaturebound").stream()
                .anyMatch(drop -> drop.getItem().getCount() == 1 && Taglocks.isBoundTo(drop.getItem(), target, 1))
                && drops(at, "ingredient_waystone").stream().anyMatch(drop -> drop.getItem().getCount() == 1),
                "a nearby creature binds one stone and the altar pays once");
    }

    private void spirits(BlockPos at) {
        for (String id : List.of("ingredient_attunedstone", "ingredient_subduedspirit")) {
            ring(at, "circleglyphritual", 1);
            ItemEntity drop = toss(at, item(id, 2));
            tick(drop, 79);
            check(drop.isAlive() && level.getEntitiesOfClass(Spirit.class, new AABB(at).inflate(2)).isEmpty(),
                    "the glyph ritual waits before releasing a spirit");
            tick(drop, 1);
            var spirits = level.getEntitiesOfClass(Spirit.class, new AABB(at).inflate(2));
            check(spirits.size() == 1 && level.isEmptyBlock(at.east())
                    && drops(at, id).stream().mapToInt(e -> e.getItem().getCount()).sum() == 1,
                    "one " + id + " releases one spirit and consumes the ring");
            Spirit spirit = spirits.getFirst();
            spirit.expire(level);
            check(drops(at, "ingredient_subduedspirit").stream().mapToInt(e -> e.getItem().getCount()).sum()
                    == (id.equals("ingredient_subduedspirit") ? 1 : 0), "the released spirit does not return a token");
            level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(2)).forEach(Entity::discard);
        }
    }

    private void standardRites(BlockPos at) {
        ItemStack raw = craft(2, 1, new ItemStack(Items.FLINT), item("ingredient_boneneedle", 1));
        ItemStack attuned = craft(1, 3, item("ingredient_whiffofmagic", 1), new ItemStack(Items.DIAMOND), new ItemStack(Items.LAVA_BUCKET));
        check(raw.is(item("ingredient_waystone", 1).getItem()) && attuned.is(item("ingredient_attunedstone", 1).getItem()),
                "the ordinary waystone and attuned stone still craft");

        for (BlockPos floor : BlockPos.betweenClosed(at.offset(-6, -1, -6), at.offset(6, -1, 6))) {
            level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        }
        BlockPos altarAt = at.north(7);
        level.setBlockAndUpdate(altarAt, WitcheryBlocks.ALL.get("altar").get().defaultBlockState());
        var altar = (AltarBlockEntity) level.getBlockEntity(altarAt);
        altar.chargeForTest(3000);
        CircleConfig.draw(level, at, 1);
        ItemEntity offered = toss(at, raw);
        performRite(at, item("ingredient_enderdew", 1), new ItemStack(Items.GLOWSTONE_DUST));
        var reward = drops(at, "ingredient_waystonebound").getFirst();
        check(offered.isRemoved() && GlobalPos.of(level.dimension(), at).equals(reward.getItem().get(WitcheryComponents.BOUND_LOCATION.get()))
                && altar.getPower() == 2500, "rite 2 binds a tossed waystone and pays 500 power");
        reward.discard();

        CircleConfig.draw(level, at, 1 | (1 << 3));
        offered = toss(at, attuned);
        performRite(at, new ItemStack(Items.GLOWSTONE_DUST), new ItemStack(Items.REDSTONE),
                item("ingredient_ashwood", 1), item("ingredient_quicklime", 1));
        check(offered.isRemoved() && drops(at, "ingredient_attunedstonecharged").size() == 1 && altar.getPower() == 500,
                "rite 3 charges a tossed attuned stone and pays 2000 power");
        drops(at, "ingredient_attunedstonecharged").forEach(Entity::discard);

        CircleConfig.draw(level, at, 2);
        BlockPos destination = at.east(12);
        level.setBlockAndUpdate(destination.below(), Blocks.STONE.defaultBlockState());
        Pig traveller = pig(at.north());
        ItemStack stone = item("ingredient_waystonebound", 1);
        stone.set(WitcheryComponents.BOUND_LOCATION.get(), GlobalPos.of(level.dimension(), destination));
        offered = toss(at, stone);
        performRite(at);
        check(offered.isRemoved() && traveller.blockPosition().equals(destination),
                "rite 5 still teleports from the sixteen-glyph ring");

        Pig secondTraveller = pig(at.north());
        ItemStack livingStone = item("ingredient_waystonecreaturebound", 1);
        Taglocks.set(livingStone, 1, new WitcheryComponents.BoundEntity(traveller.getUUID(), traveller.getName().getString()));
        offered = toss(at, livingStone);
        performRite(at);
        check(offered.isRemoved() && secondTraveller.blockPosition().equals(destination),
                "rite 91 accepts a creature-bound stone and brings the traveller to that creature");
    }

    private ItemStack craft(int width, int height, ItemStack... stacks) {
        var grid = CraftingInput.of(width, height, List.of(stacks));
        return level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, grid, level)
                .map(recipe -> recipe.value().assemble(grid)).orElse(ItemStack.EMPTY);
    }

    private void performRite(BlockPos at, ItemStack... offerings) {
        for (ItemStack stack : offerings) {
            level.addFreshEntity(new ItemEntity(level, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, stack, 0, 0, 0));
        }
        var circle = (CircleBlockEntity) level.getBlockEntity(at);
        check(circle.activate(level, null) == 1, "the normal ritual accepts the offerings");
        for (int tick = 0; tick < 200 && circle.isRitualActive(); tick++) {
            CircleBlockEntity.serverTick(level, at, level.getBlockState(at), circle);
        }
        check(!circle.isRitualActive(), "the normal ritual runs to completion");
    }

    private Runnable travel(BlockPos at) {
        ring(at, "circleglyphotherwhere", 2);
        BlockPos destination = at.east(10);
        level.setBlockAndUpdate(destination.below(), Blocks.STONE.defaultBlockState());
        Pig traveller = pig(at.north());
        Pig inhibited = pig(at.south());
        inhibited.addEffect(new MobEffectInstance(WitcheryEffects.ALL.get("enderinhibition"), 300, 1));
        Pig outOfRange = pig(at.east(5));
        ItemEntity cargo = new ItemEntity(level, at.getX() + 0.5, at.getY(), at.getZ() + 1.5, new ItemStack(Items.DIAMOND), 0, 0, 0);
        cargo.setNoGravity(true);
        level.addFreshEntity(cargo);
        ItemStack stone = item("ingredient_waystonebound", 2);
        stone.set(WitcheryComponents.BOUND_LOCATION.get(), GlobalPos.of(level.dimension(), destination));
        ItemEntity thrown = toss(at, stone);
        tick(thrown, 80);
        check(thrown.getItem().getCount() == 1
                && level.getBlockState(at.east(2)).is(WitcheryBlocks.ALL.get("circleglyphotherwhere").get()),
                "travel spends one bound stone and keeps the larger ring");

        BlockPos secondRing = at.north(9);
        ring(secondRing, "circleglyphotherwhere", 2);
        Pig livingDestination = pig(secondRing.east(10));
        Pig secondTraveller = pig(secondRing);
        ItemStack linked = item("ingredient_waystonecreaturebound", 1);
        Taglocks.set(linked, 1, new WitcheryComponents.BoundEntity(livingDestination.getUUID(), livingDestination.getName().getString()));
        ItemEntity linkedDrop = toss(secondRing.east(), linked);
        tick(linkedDrop, 80);
        livingDestination.snapTo(Vec3.atBottomCenterOf(secondRing.east(12)));
        check(linkedDrop.isRemoved(), "travel accepts a stone one block from the ring center");

        BlockPos failedRing = at.south(7);
        ring(failedRing, "circleglyphotherwhere", 2);
        Pig stays = pig(failedRing);
        ItemStack missing = item("ingredient_waystonebound", 1);
        Taglocks.set(missing, 1, new WitcheryComponents.BoundEntity(UUID.randomUUID(), "Missing"));
        ItemEntity missingDrop = toss(failedRing, missing);
        tick(missingDrop, 80);
        check(missingDrop.isRemoved(), "the ring spends the stone even when its address no longer resolves");
        return () -> {
            check(traveller.position().distanceTo(Vec3.atBottomCenterOf(destination)) < 1
                    && cargo.position().distanceTo(Vec3.atBottomCenterOf(destination)) < 1
                    && thrown.position().distanceTo(Vec3.atBottomCenterOf(destination)) < 1
                    && inhibited.blockPosition().equals(at.south()) && outOfRange.blockPosition().equals(at.east(5)),
                    "travel carries creatures and dropped items while leaving inhibited and distant creatures behind");
            check(secondTraveller.position().distanceTo(livingDestination.position()) < 1 && stays.blockPosition().equals(failedRing),
                    "an entity binding uses the moving target, while an unavailable target moves nothing");
        };
    }

    private void dispense(BlockPos pos) {
        level.getBlockState(pos).tick(level, pos, level.getRandom());
    }

    private Pig pig(BlockPos pos) {
        Pig pig = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
        pig.snapTo(Vec3.atBottomCenterOf(pos));
        pig.setNoAi(true);
        pig.setNoGravity(true);
        pig.setPersistenceRequired();
        check(level.addFreshEntity(pig), "add persistent pig fixture");
        return pig;
    }

    private ItemEntity toss(BlockPos pos, ItemStack stack) {
        player.snapTo(Vec3.atBottomCenterOf(pos));
        ItemEntity drop = CommonHooks.onPlayerTossEvent(player, stack, false, false);
        check(drop != null, "toss item through the player drop event");
        drop.setPos(Vec3.atBottomCenterOf(pos));
        drop.setDeltaMovement(Vec3.ZERO);
        drop.setNoGravity(true);
        return drop;
    }

    private List<ItemEntity> drops(BlockPos pos, String id) {
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2), e -> e.getItem().is(WitcheryItems.ALL.get(id).get()));
    }

    private void ring(BlockPos center, String glyph, int radius) {
        var block = WitcheryBlocks.ALL.get(glyph).get();
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                if (Math.max(Math.abs(x), Math.abs(z)) == radius && (radius == 1 || Math.abs(x) + Math.abs(z) < 4)) {
                    BlockPos pos = center.offset(x, 0, z);
                    level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
                    level.setBlockAndUpdate(pos, block.defaultBlockState());
                }
            }
        }
    }

    private void tick(Entity entity, int ticks) {
        for (int i = 0; i < ticks && entity.isAlive(); i++) level.tickNonPassenger(entity);
    }

    private void clean(BlockPos min, BlockPos max) {
        BlockPos.betweenClosedStream(min, max).filter(pos -> !level.isEmptyBlock(pos))
                .forEach(pos -> level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState()));
        level.getEntitiesOfClass(Entity.class, area, entity -> !(entity instanceof net.minecraft.world.entity.player.Player)).forEach(Entity::discard);
    }

    private static ItemStack item(String id, int count) {
        return new ItemStack(WitcheryItems.ALL.get(id).get(), count);
    }

    private static void check(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }

    private static void fail(CommandSourceStack source, RuntimeException error) {
        Witchery.LOGGER.error("Block 8 self-test FAILED", error);
        source.sendFailure(Component.literal("Block 8 self-test FAILED: " + error.getMessage()));
    }
}
