package com.witcheryport.dimension;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.block.entity.FetishBlockEntity;
import com.witcheryport.block.entity.AltarBlockEntity;
import com.witcheryport.ritual.Circle;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.RiteRegistry;
import com.witcheryport.ritual.RitualStep;
import com.witcheryport.entity.ThrownBrew;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryDimensions;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.ritual.RiteState;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class SpiritPortalSelfTest {
    private static final BlockPos BASE = new BlockPos(104, 285, 8);

    private SpiritPortalSelfTest() {}

    public static int run(CommandSourceStack source) {
        ServerLevel spirit = source.getServer().getLevel(WitcheryDimensions.SPIRIT_WORLD);
        ServerLevel overworld = source.getServer().overworld();
        if (spirit == null || !ready(spirit) || !ready(overworld)
                || !spirit.getEntitiesOfClass(ItemEntity.class, new AABB(BASE).inflate(5)).isEmpty()
                || !spirit.getEntitiesOfClass(net.minecraft.world.entity.player.Player.class, new AABB(BASE).inflate(6)).isEmpty()
                || !overworld.getEntitiesOfClass(net.minecraft.world.entity.player.Player.class, new AABB(BASE).inflate(12)).isEmpty()) {
            source.sendFailure(Component.literal("Load chunk 104 8 in both worlds and keep players and items away from 104 285 8"));
            return 0;
        }
        try {
            fluids(spirit, "spiritflowing", "bucketspirit", "ingredient_brewflowingspirit");
            clear(spirit);
            fluids(spirit, "hollowtears", "buckethollowtears", "ingredient_brewhollowtears");
            clear(spirit);
            frame(overworld, Direction.EAST);
            pour(overworld, BASE, "bucketspirit");
            check(overworld.getBlockState(BASE).is(block("spiritflowing")), "Overworld activation");
            clear(overworld);
            overworld.setBlockAndUpdate(BASE.below(), Blocks.STONE.defaultBlockState());
            for (Direction side : new Direction[]{Direction.EAST, Direction.SOUTH}) {
                frame(spirit, side);
                spirit.setBlockAndUpdate(BASE.above(2), Blocks.AIR.defaultBlockState());
                pour(spirit, BASE, "bucketspirit");
                check(spirit.getBlockState(BASE).is(block("spiritflowing")), "incomplete frame");
                spirit.setBlockAndUpdate(BASE, Blocks.AIR.defaultBlockState());
                spirit.setBlockAndUpdate(BASE.above(2), Blocks.SNOW_BLOCK.defaultBlockState());
                spirit.setBlockAndUpdate(BASE, block("spiritflowing").defaultBlockState().setValue(LiquidBlock.LEVEL, 1));
                check(spirit.getBlockState(BASE).is(block("spiritflowing")), "flow ignited frame");
                spirit.setBlockAndUpdate(BASE, Blocks.AIR.defaultBlockState());
                pour(spirit, BASE, "buckethollowtears");
                check(spirit.getBlockState(BASE).is(block("hollowtears")), "tears activated frame");
                spirit.setBlockAndUpdate(BASE, Blocks.AIR.defaultBlockState());
                spirit.setBlockAndUpdate(BASE.above(), Blocks.STONE.defaultBlockState());
                pour(spirit, BASE, "bucketspirit");
                check(spirit.getBlockState(BASE).is(block("spiritflowing")), "blocked opening");
                spirit.setBlockAndUpdate(BASE.above(), Blocks.AIR.defaultBlockState());
                spirit.setBlockAndUpdate(BASE, Blocks.AIR.defaultBlockState());
                pour(spirit, BASE.relative(side), "bucketspirit");
                opening(spirit, side, block("spiritportal"));
                check(block("spiritportal").asItem() == Items.AIR, "placeable portal item");
                if (side == Direction.EAST) travel(spirit, overworld);
                spirit.setBlockAndUpdate(BASE.relative(side, 2), Blocks.AIR.defaultBlockState());
                opening(spirit, side, Blocks.AIR);
                clear(spirit);
            }
            source.sendSuccess(() -> Component.literal("Spirit portal self-test passed"), true);
            return 1;
        } catch (RuntimeException ex) {
            Witchery.LOGGER.error("Spirit portal self-test", ex);
            source.sendFailure(Component.literal("Spirit portal self-test failed: " + ex));
            return 0;
        } finally {
            clear(spirit);
            clear(overworld);
        }
    }

    private static Iterable<BlockPos> area() {
        return BlockPos.betweenClosed(BASE.offset(-2, -1, -2), BASE.offset(6, 2, 3));
    }

    private static boolean ready(ServerLevel level) {
        if (!level.isPositionEntityTicking(BASE)) return false;
        for (BlockPos pos : area()) if (!level.isEmptyBlock(pos)) return false;
        return true;
    }

    private static void clear(ServerLevel level) {
        for (BlockPos pos : area()) if (!level.isEmptyBlock(pos)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
    }

    private static Block block(String id) {
        return WitcheryBlocks.ALL.get(id).get();
    }

    private static void pour(ServerLevel level, BlockPos pos, String bucket) {
        ItemStack stack = new ItemStack(WitcheryItems.ALL.get(bucket).get());
        check(((BucketItem) stack.getItem()).emptyContents(null, level, pos, null, stack), "pour " + bucket);
    }

    private static void fluids(ServerLevel level, String id, String bucket, String brew) {
        for (int x = -1; x <= 5; x++) {
            BlockPos p = BASE.east(x);
            level.setBlockAndUpdate(p.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(p.north(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(p.south(), Blocks.STONE.defaultBlockState());
        }
        level.setBlockAndUpdate(BASE.west(), Blocks.STONE.defaultBlockState());
        pour(level, BASE, bucket);
        LiquidBlock liquid = (LiquidBlock) block(id);
        for (int x = 0; x <= 4; x++) {
            BlockPos p = BASE.east(x);
            check(level.getBlockState(p).is(liquid), id + " spread " + x);
            level.getFluidState(p).tick(level, p, level.getBlockState(p));
        }
        check(level.isEmptyBlock(BASE.east(5)), id + " flowed too far");
        check(liquid.pickupBlock(null, level, BASE.east(), level.getBlockState(BASE.east())).isEmpty(), "flow pickup");
        var cow = EntityTypes.COW.create(level, EntitySpawnReason.COMMAND);
        var zombie = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
        touch(level, cow);
        touch(level, zombie);
        boolean spirit = id.equals("spiritflowing");
        var effect = cow.getEffect(spirit ? MobEffects.REGENERATION : MobEffects.WEAKNESS);
        check(effect != null && effect.getAmplifier() == 1 && effect.getDuration() == 100, id + " living effect");
        var weakness = zombie.getEffect(MobEffects.WEAKNESS);
        check(spirit ? weakness != null && weakness.getDuration() == 300 : weakness == null, id + " undead");
        var demon = WitcheryEntities.DEMON.get().create(level, EntitySpawnReason.COMMAND);
        touch(level, demon);
        check(demon.hasEffect(spirit ? MobEffects.WEAKNESS : MobEffects.REGENERATION), id + " demon");
        var nightmare = WitcheryEntities.NIGHTMARE.get().create(level, EntitySpawnReason.COMMAND);
        touch(level, nightmare);
        check(nightmare.hasEffect(MobEffects.WEAKNESS), id + " nightmare");
        cow.removeEffect(effect.getEffect());
        cow.addEffect(new MobEffectInstance(effect.getEffect(), 20, 0));
        touch(level, cow);
        check(cow.getEffect(effect.getEffect()).getDuration() == 20, "existing effect refreshed");
        var cotton = new ItemEntity(level, 104, 285, 8, new ItemStack(WitcheryItems.ALL.get("ingredient_disturbedcotton").get(), 3));
        touch(level, cotton);
        check(cotton.getItem().getCount() == 3 && cotton.getItem().is(WitcheryItems.ALL.get(
                spirit ? "somniancotton" : "ingredient_disturbedcotton").get()), "cotton conversion");
        check(liquid.pickupBlock(null, level, BASE, level.getBlockState(BASE)).is(WitcheryItems.ALL.get(bucket).get())
                && level.isEmptyBlock(BASE), "source pickup");
        new ThrownBrew(level, Vec3.atCenterOf(BASE), new ItemStack(WitcheryItems.ALL.get(brew).get())) {
            void splash() {
                onHit(new BlockHitResult(Vec3.atBottomCenterOf(BASE), Direction.UP, BASE.below(), false));
            }
        }.splash();
        check(level.getBlockState(BASE).is(liquid) && level.getFluidState(BASE).isSource(), "brew " + brew);
        level.setBlockAndUpdate(BASE.below(), Blocks.WATER.defaultBlockState());
        level.getFluidState(BASE).tick(level, BASE, level.getBlockState(BASE));
        check(level.getBlockState(BASE.below()).is(Blocks.WATER), id + " displaced water");
    }

    private static void frame(ServerLevel level, Direction side) {
        for (int i = 0; i < 2; i++) {
            for (int edge : new int[]{-1, 2}) {
                level.setBlockAndUpdate(BASE.relative(side, i).above(edge), Blocks.SNOW_BLOCK.defaultBlockState());
                level.setBlockAndUpdate(BASE.relative(side, edge).above(i), Blocks.SNOW_BLOCK.defaultBlockState());
            }
        }
    }

    private static void opening(ServerLevel level, Direction side, Block expected) {
        for (int x = 0; x < 2; x++) for (int y = 0; y < 2; y++) {
            check(level.getBlockState(BASE.relative(side, x).above(y)).is(expected), "opening " + side + " expected " + expected);
        }
    }

    private static void travel(ServerLevel spirit, ServerLevel overworld) {
        List<String> warnings = new ArrayList<>();
        FakePlayer user = new FakePlayer(spirit, new GameProfile(UUID.randomUUID(), "PortalTester")) {
            @Override
            public void sendSystemMessage(Component message) {
                if (message.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents text
                        && text.getKey().equals("witchery.rite.manifestation.countdown")) {
                    warnings.add(text.getArgs()[0].toString());
                }
            }
        };
        try {
            user.setPos(Vec3.atBottomCenterOf(BASE));
            spirit.addNewPlayer(user);
            user.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 3));
            user.getInventory().setItem(1, new ItemStack(WitcheryItems.ALL.get("ingredient_icyneedle").get()));
            user.setData(RiteState.MANIFEST, 4);
            touch(spirit, user);
            check(user.level() == spirit && user.getInventory().getItem(0).getCount() == 3, "four seconds");
            user.setData(RiteState.MANIFEST, 5);
            BlockPos isolated = BASE.east(4);
            spirit.setBlock(isolated, block("spiritportal").defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            spirit.getBlockState(isolated).entityInside(spirit, isolated, user, InsideBlockEffectApplier.NOOP, true);
            check(user.level() == spirit, "unframed portal");
            touch(spirit, user);
            check(user.level() == overworld && user.getData(RiteState.MANIFEST_GHOST), "manifest at five seconds");
            check(user.getInventory().countItem(Items.DIAMOND) == 0
                    && user.getInventory().countItem(WitcheryItems.ALL.get("ingredient_icyneedle").get()) == 1, "ghost inventory");
            RiteState.tickManifestation(user);
            check(user.level() == spirit && !user.getData(RiteState.MANIFEST_GHOST)
                    && user.getInventory().countItem(Items.DIAMOND) == 3
                    && user.getInventory().countItem(WitcheryItems.ALL.get("ingredient_icyneedle").get()) == 1, "return inventory");
            manifestation(spirit, overworld, user);
            check(warnings.equals(List.of("60", "30", "15")), "countdown warnings " + warnings);
        } finally {
            user.level().removePlayerImmediately(user, Entity.RemovalReason.DISCARDED);
        }
    }

    private static void manifestation(ServerLevel spirit, ServerLevel home, FakePlayer user) {
        var rite = RiteRegistry.all().stream().filter(r -> r.id() == 69).findFirst().orElseThrow();
        var steps = rite.createSteps(new AABB(BASE).inflate(5));
        var grant = steps.getLast();
        var ritual = new ActiveRitual(rite, steps, user.getUUID(), 2);
        user.snapTo(Vec3.atLowerCornerOf(BASE).add(4, 0, 4));
        check(grant.run(spirit, BASE, 20, ritual) == RitualStep.Result.ABORTED_REFUND
                && !user.hasData(RiteState.MANIFEST), "outside circular range");
        user.snapTo(Vec3.atLowerCornerOf(BASE).add(3, 0, 4));
        check(grant.run(spirit, BASE, 40, ritual) == RitualStep.Result.COMPLETED
                && user.getData(RiteState.MANIFEST) == 200, "five-block boundary with coven");
        user.snapTo(Vec3.atBottomCenterOf(BASE));
        performRite(spirit, new ActiveRitual(rite, steps, user.getUUID(), 0));
        tick(user, 100);
        check(user.getData(RiteState.MANIFEST) == 150, "base grant held in spirit world");
        touch(spirit, user);
        check(user.level() == home && Dreaming.ghost(user) && !Dreaming.canSleep(user), "manifested ghost");
        BlockPos pos = BASE.east(2);
        home.setBlockAndUpdate(pos, block("witchsladder").defaultBlockState());
        var walker = (FetishBlockEntity) home.getBlockEntity(pos);
        ItemStack ladder = new ItemStack(WitcheryItems.ALL.get("witchsladder").get());
        ladder.set(WitcheryComponents.SPIRIT_EFFECT.get(), 5);
        walker.applyComponentsFromItemStack(ladder);
        walker.cycleMode();
        sample(home, pos, walker);
        sample(home, pos, walker);
        tick(user, 200);
        check(user.getData(RiteState.MANIFEST) == 150, "protected countdown");
        user.snapTo(Vec3.atBottomCenterOf(pos.west(9)));
        sample(home, pos, walker);
        tick(user, 299);
        check(user.getData(RiteState.MANIFEST) == 150, "early reduction");
        tick(user, 300);
        check(user.getData(RiteState.MANIFEST) == 145, "outside walker, skips do not stack");
        user.snapTo(Vec3.atBottomCenterOf(BASE));
        sample(home, pos, walker);
        Dreaming.needle(user);
        tick(user, 301);
        check(user.level() == spirit && !Dreaming.ghost(user), "early return");
        user.snapTo(Vec3.atBottomCenterOf(BASE));
        touch(spirit, user);
        tick(user, 400);
        check(user.getData(RiteState.MANIFEST) == 140, "skip leaked across portal trips");
        user.getInventory().setItem(2, ladder.copy());
        for (int i = 1; i <= 27; i++) tick(user, 400 + i * 100);
        check(user.level() == home && user.getData(RiteState.MANIFEST) == 5, "last five seconds");
        sample(home, pos, walker);
        tick(user, 3200);
        check(user.level() == spirit && !Dreaming.ghost(user) && !user.hasData(RiteState.MANIFEST)
                && user.getInventory().countItem(Items.DIAMOND) == 3
                && user.getInventory().countItem(ladder.getItem()) == 1, "expiry and bound fetish despite final skip");
        user.snapTo(Vec3.atBottomCenterOf(BASE));
        grant.run(spirit, BASE, 80, ritual);
        touch(spirit, user);
        check(Dreaming.ghost(user), "repeated manifestation");
        user.removeData(RiteState.MANIFEST);
        tick(user, 3300);
        check(user.level() == spirit && !Dreaming.ghost(user) && user.getInventory().countItem(Items.DIAMOND) == 3,
                "ghost without timer must return");
    }

    private static void performRite(ServerLevel level, ActiveRitual ritual) {
        BlockPos altarPos = BASE.east(5);
        level.setBlockAndUpdate(altarPos, block("altar").defaultBlockState());
        var altar = (AltarBlockEntity) level.getBlockEntity(altarPos);
        altar.chargeForTest(5000);
        List<ItemEntity> drops = new ArrayList<>();
        try {
            for (var item : List.of(WitcheryItems.ALL.get("ingredient_spectraldust").get(),
                    WitcheryItems.ALL.get("ingredient_mellifluoushunger").get(), WitcheryItems.ALL.get("ingredient_necrostone").get(),
                    Items.GOLDEN_PICKAXE, WitcheryItems.ALL.get("arthana").get(), Items.GUNPOWDER)) {
                var drop = new ItemEntity(level, BASE.getX() + 0.5, BASE.getY(), BASE.getZ() + 0.5, new ItemStack(item));
                drops.add(drop);
                check(level.addFreshEntity(drop), "offering");
            }
            check(!ritual.ritual().isMatch(level, BASE, List.of(new Circle(16, 0, 0)), new ArrayList<>(drops),
                    true, false, false), "white ring matched");
            check(ritual.ritual().isMatch(level, BASE, List.of(new Circle(0, 16, 0)), new ArrayList<>(drops),
                    true, false, false), "blue ring and offerings");
            long time = 0;
            for (var step : ritual.steps()) {
                time += 20;
                check(step.run(level, BASE, time, ritual) == RitualStep.Result.COMPLETED, "rite 69 step " + time);
            }
            check(altar.getPower() == 0 && drops.stream().allMatch(Entity::isRemoved), "altar and offering cost");
        } finally {
            drops.forEach(Entity::discard);
        }
    }

    private static void tick(FakePlayer user, int ticks) {
        user.tickCount = ticks;
        DreamSelfTest.tick(user);
    }

    private static void sample(ServerLevel home, BlockPos pos, FetishBlockEntity walker) {
        for (int i = 0; i < 20; i++) FetishBlockEntity.serverTick(home, pos, home.getBlockState(pos), walker);
    }

    private static void touch(ServerLevel level, Entity entity) {
        level.getBlockState(BASE).entityInside(level, BASE, entity, InsideBlockEffectApplier.NOOP, true);
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new IllegalStateException(message);
    }
}
