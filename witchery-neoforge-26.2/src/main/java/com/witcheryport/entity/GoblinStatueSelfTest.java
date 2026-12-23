package com.witcheryport.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.block.entity.AltarBlockEntity;
import com.witcheryport.block.entity.CircleBlockEntity;
import com.witcheryport.block.WorshipStatueBlock;
import com.witcheryport.block.entity.WorshipStatueBlockEntity;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryComponents.BoundEntity;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.RiteRegistry;
import com.witcheryport.ritual.RitualStep;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class GoblinStatueSelfTest {
    private static final UUID OWNER = UUID.fromString("65e01a5b-1c7d-4608-a683-3752f86ebc61");
    private static final BoundEntity EXPECTED = new BoundEntity(OWNER, "StatueOwner");

    public static int run(CommandSourceStack source, String mode) {
        ServerLevel level = source.getLevel();
        BlockPos pos = BlockPos.containing(source.getPosition());
        Block statue = WitcheryBlocks.ALL.get("statueofworship").get();
        if (mode.equals("resume")) {
            check(level.getBlockState(pos).is(statue), "saved statue exists");
            checkDrop(level, pos, EXPECTED);
            level.removeBlock(pos, false);
        } else if (mode.equals("save")) {
            check(level.isEmptyBlock(pos), "empty save position");
            FakePlayer carrier = player(level, UUID.randomUUID(), "StatueCarrier");
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            ItemStack stack = new ItemStack(statue);
            stack.set(WitcheryComponents.BOUND_ENTITY.get(), EXPECTED);
            place(level, pos, carrier, stack, 180);
            checkDrop(level, pos, EXPECTED);
        } else {
            runRites(level, pos, statue);
        }
        Witchery.LOGGER.info("Goblin statue {} selftest passed", mode);
        source.sendSuccess(() -> Component.literal("Goblin statue " + mode + " selftest passed"), false);
        return 1;
    }

    private static void runRites(ServerLevel level, BlockPos pos, Block statue) {
        AABB area = new AABB(pos).inflate(9);
        check(level.hasChunksAt(pos.offset(-9, 0, -9), pos.offset(9, 0, 9)), "loaded circle");
        check(level.getEntitiesOfClass(ItemEntity.class, area).isEmpty(), "clear offerings");
        check(BlockPos.betweenClosedStream(pos.offset(-6,-1,-6), pos.offset(6,0,6)).allMatch(level::isEmptyBlock), "empty test platform");
        FakePlayer initiator = player(level, UUID.randomUUID(), "StatueInitiator");
        FakePlayer owner = player(level, OWNER, EXPECTED.name());
        Vec3 origin = Vec3.atLowerCornerOf(pos);
        initiator.snapTo(origin.add(7, 0, 0));
        owner.snapTo(origin.add(4, 0, 0));
        List<BlockPos> fixture = new ArrayList<>();
        BlockPos altarPos = pos.offset(6, 0, 5);
        BlockPos placed = pos.offset(5, 0, -5);
        try {
            level.addNewPlayer(initiator);
            level.addNewPlayer(owner);
            for (int x = -4; x <= 4; x++) {
                for (int z = -4; z <= 4; z++) {
                    if (Math.abs(x)==3 && Math.abs(z)<=1 || Math.abs(z)==3 && Math.abs(x)<=1
                            || Math.abs(x)==2 && Math.abs(z)==2) {
                        BlockPos glyph = pos.offset(x, 0, z);
                        fixture.add(glyph);
                        level.setBlockAndUpdate(glyph.below(), Blocks.STONE.defaultBlockState());
                        level.setBlockAndUpdate(glyph, WitcheryBlocks.ALL.get("circleglyphritual").get().defaultBlockState());
                    }
                }
            }
            fixture.add(pos);
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos, WitcheryBlocks.ALL.get("circle").get().defaultBlockState());
            CircleBlockEntity circle = (CircleBlockEntity) level.getBlockEntity(pos);
            fixture.add(altarPos);
            level.setBlockAndUpdate(altarPos, WitcheryBlocks.ALL.get("altar").get().defaultBlockState());
            AltarBlockEntity altar = (AltarBlockEntity) level.getBlockEntity(altarPos);
            List<ItemStack> offerings = List.of(new ItemStack(statue),
                    new ItemStack(WitcheryItems.ALL.get("ingredient_belladonna").get()),
                    new ItemStack(Items.POPPY), new ItemStack(Items.DANDELION));
            altar.chargeForTest(4000);
            offer(level, pos, offerings);
            complete(level, pos, circle, initiator);
            var results = level.getEntitiesOfClass(ItemEntity.class, area);
            check(results.size()==1 && altar.getPower()==0, "4000 power and ingredients consumed");
            ItemStack bound = results.getFirst().getItem().copy();
            check(EXPECTED.equals(bound.get(WitcheryComponents.BOUND_ENTITY.get())), "boundary player owns the rite");
            results.forEach(Entity::discard);

            check(bound.getHoverName().getString().contains(EXPECTED.name()), "item displays owner name");
            owner.snapTo(origin.add(1, 0, 0));
            initiator.snapTo(origin.add(-1, 0, 0));
            var players = level.getEntitiesOfClass(Player.class, new AABB(pos.getX()-4, pos.getY(), pos.getZ()-4,
                    pos.getX()+4, pos.getY()+1, pos.getZ()+4));
            check(players.size() == 2, "two players in the circle");
            Player last = players.getLast();
            altar.chargeForTest(4000);
            offer(level, pos, offerings);
            complete(level, pos, circle, initiator);
            results = level.getEntitiesOfClass(ItemEntity.class, area);
            check(results.size() == 1 && new BoundEntity(last.getUUID(), last.getGameProfile().name())
                    .equals(results.getFirst().getItem().get(WitcheryComponents.BOUND_ENTITY.get())), "last player selected");
            results.forEach(Entity::discard);
            initiator.snapTo(origin.add(7, 0, 0));

            altar.chargeForTest(3999);
            offer(level, pos, offerings);
            complete(level, pos, circle, initiator);
            check(altar.getPower() == 3999 && level.getEntitiesOfClass(ItemEntity.class, area).size() == 4
                    && offerings.stream().allMatch(stack -> resultsMatch(level, area, stack)), "insufficient power refunds");
            level.getEntitiesOfClass(ItemEntity.class, area).forEach(Entity::discard);
            List<BlockPos> glyphs = new ArrayList<>(fixture);
            BlockPos missingGlyph = glyphs.getFirst();
            level.removeBlock(missingGlyph, false);
            offer(level, pos, offerings);
            check(circle.activate(level, initiator, 0) == 0, "missing white glyph rejects rite");
            level.setBlockAndUpdate(missingGlyph, WitcheryBlocks.ALL.get("circleglyphritual").get().defaultBlockState());
            level.getEntitiesOfClass(ItemEntity.class, area).forEach(Entity::discard);
            offer(level, pos, offerings.subList(0, 3));
            check(circle.activate(level, initiator, 0) == 0, "missing dandelion rejects rite");
            level.getEntitiesOfClass(ItemEntity.class, area).forEach(Entity::discard);

            for (Vec3 outside : List.of(origin.add(4.01, 0, 0), origin.add(0, 1.01, 0))) {
                owner.snapTo(outside);
                altar.chargeForTest(4000);
                offer(level, pos, offerings);
                complete(level, pos, circle, initiator);
                results = level.getEntitiesOfClass(ItemEntity.class, area);
                check(results.size()==4 && offerings.stream().allMatch(stack -> resultsMatch(level, area, stack)),
                        "no eligible player refunds four unbound offerings");
                results.forEach(Entity::discard);
            }

            owner.snapTo(origin);
            for (int id : new int[]{88, 89}) {
                var rite = RiteRegistry.all().stream().filter(candidate -> candidate.id() == id).findFirst().orElseThrow();
                var steps = rite.createSteps(area);
                var running = new ActiveRitual(rite, steps, initiator.getUUID(), 0) {
                    @Override
                    public ServerPlayer getInitiatingPlayer(ServerLevel ignored) {
                        return initiator;
                    }
                };
                check(steps.getLast().run(level, pos, 20, running) == RitualStep.Result.COMPLETED, "waystone rite " + id);
                results = level.getEntitiesOfClass(ItemEntity.class, area);
                check(results.size() == 1 && new BoundEntity(initiator.getUUID(), initiator.getGameProfile().name())
                        .equals(results.getFirst().getItem().get(WitcheryComponents.BOUND_ENTITY.get())), "waystone still binds initiator " + id);
                results.forEach(Entity::discard);
            }

            fixture.add(placed);
            level.setBlockAndUpdate(placed.below(), Blocks.STONE.defaultBlockState());
            for (int yaw : new int[]{0, 90, 180, 270}) {
                place(level, placed, initiator, bound.copy(), yaw);
                check(level.getBlockState(placed).getValue(com.witcheryport.block.FacingBlock.FACING)
                        == Direction.fromYRot(yaw).getOpposite(), "placement direction " + yaw);
                checkDrop(level, placed, EXPECTED);
                var entity = (WorshipStatueBlockEntity) level.getBlockEntity(placed);
                var copy = new WorshipStatueBlockEntity(placed, entity.getBlockState());
                copy.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(
                        net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), entity.getUpdateTag(level.registryAccess())));
                check(EXPECTED.equals(copy.owner()), "client update contains the owner");
                initiator.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
                check(initiator.gameMode.destroyBlock(placed), "survival destruction");
                var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(placed).inflate(1));
                check(drops.size()==1 && ItemStack.matches(bound, drops.getFirst().getItem()), "exactly one bound drop");
                bound = drops.getFirst().getItem().copy();
                drops.forEach(Entity::discard);
            }
            place(level, placed, initiator, bound, 180);
            initiator.gameMode.changeGameModeForPlayer(GameType.CREATIVE);
            check(initiator.gameMode.destroyBlock(placed)
                    && level.getEntitiesOfClass(ItemEntity.class, new AABB(placed).inflate(1)).isEmpty(), "creative no drop");
            level.setBlockAndUpdate(placed, statue.defaultBlockState());
            level.removeBlockEntity(placed);
            check(!level.getBlockState(placed).getValue(WorshipStatueBlock.HAS_MODEL), "legacy state has static fallback");
            checkDrop(level, placed, null);
            level.removeBlock(placed, false);
            initiator.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
            place(level, placed, initiator, new ItemStack(statue), 180);
            check(((WorshipStatueBlockEntity)level.getBlockEntity(placed)).owner() == null, "ordinary placed statue has no owner");
            checkDrop(level, placed, null);
        } finally {
            level.getEntitiesOfClass(ItemEntity.class, area).forEach(Entity::discard);
            fixture.forEach(at -> level.removeBlock(at, false));
            fixture.stream().filter(at -> !at.equals(altarPos)).forEach(at -> level.removeBlock(at.below(), false));
            level.removePlayerImmediately(owner, Entity.RemovalReason.DISCARDED);
            level.removePlayerImmediately(initiator, Entity.RemovalReason.DISCARDED);
        }
    }

    private static boolean resultsMatch(ServerLevel level, AABB area, ItemStack expected) {
        return level.getEntitiesOfClass(ItemEntity.class, area).stream()
                .anyMatch(drop -> ItemStack.matches(drop.getItem(), expected));
    }

    private static void offer(ServerLevel level, BlockPos pos, List<ItemStack> stacks) {
        for (ItemStack stack : stacks) {
            level.addFreshEntity(new ItemEntity(level, pos.getX()+0.5, pos.getY()+0.5, pos.getZ()+0.5, stack.copy()));
        }
    }

    private static void complete(ServerLevel level, BlockPos pos, CircleBlockEntity circle, FakePlayer initiator) {
        check(circle.activate(level, initiator, 0)==1, "actual rite 90 matches");
        for (int i=0; i<500 && circle.isRitualActive(); i++) {
            CircleBlockEntity.serverTick(level, pos, circle.getBlockState(), circle);
        }
        check(!circle.isRitualActive(), "rite terminates");
    }

    private static FakePlayer player(ServerLevel level, UUID id, String name) {
        FakePlayer player = new FakePlayer(level, new GameProfile(id, name));
        player.connection.markClientLoaded();
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        return player;
    }

    private static void place(ServerLevel level, BlockPos pos, FakePlayer carrier, ItemStack stack, int yaw) {
        carrier.snapTo(pos.getX()+0.5, pos.getY(), pos.getZ()+2.5, yaw, 0);
        carrier.setItemInHand(InteractionHand.MAIN_HAND, stack);
        carrier.gameMode.useItemOn(carrier, level, stack, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, pos.below(), false));
        check(level.getBlockState(pos).is(WitcheryBlocks.ALL.get("statueofworship").get())
                && level.getBlockState(pos).getValue(WorshipStatueBlock.HAS_MODEL) && stack.isEmpty(), "placement");
    }

    private static void checkDrop(ServerLevel level, BlockPos pos, BoundEntity expected) {
        var drops = Block.getDrops(level.getBlockState(pos), level, pos, level.getBlockEntity(pos));
        check(drops.size()==1 && java.util.Objects.equals(expected, drops.getFirst().get(WitcheryComponents.BOUND_ENTITY.get())),
                "drop retains original owner");
    }

    private static void check(boolean passed, String label) {
        if (!passed) throw new IllegalStateException("Goblin statue selftest: " + label);
    }
}
