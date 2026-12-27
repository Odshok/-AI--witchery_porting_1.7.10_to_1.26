package com.witcheryport.block;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.block.entity.LeechChestBlockEntity;
import com.witcheryport.item.Taglocks;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryItems;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class LeechTaglockSelfTest {
    private LeechTaglockSelfTest() {}

    private static final class Visitor extends FakePlayer {
        private Component overlay;

        private Visitor(ServerLevel level, GameProfile profile) {
            super(level, profile);
        }

        @Override public void sendOverlayMessage(Component message) {
            overlay = message;
        }
    }

    private static Visitor player(ServerLevel level, BlockPos pos, int number) {
        var player = new Visitor(level, new GameProfile(new UUID(0x12_03, number), "LeechVisitor" + number));
        player.snapTo(Vec3.atBottomCenterOf(pos.south()));
        return player;
    }

    private static void open(ServerLevel level, BlockPos pos, FakePlayer player) {
        var provider = level.getBlockState(pos).getMenuProvider(level, pos);
        if (provider != null) {
            var menu = provider.createMenu(1, player.getInventory(), player);
            menu.removed(player);
        }
    }

    private static ItemStack kit(int count) {
        return new ItemStack(WitcheryItems.ALL.get("taglockkit").get(), count);
    }

    private static void click(ServerLevel level, BlockPos pos, FakePlayer player, InteractionHand hand) {
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        var stack = player.getItemInHand(hand);
        if (!stack.getItem().onItemUseFirst(stack, new UseOnContext(player, hand, hit)).consumesAction()) {
            level.getBlockState(pos).useWithoutItem(level, player, hit);
        }
    }

    private static ItemStack gem() {
        var stack = new ItemStack(Items.DIAMOND, 3);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Leech test gem"));
        return stack;
    }

    public static int run(CommandSourceStack source, String mode) {
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition()).atY(level.getMaxY()-25);
        var block = WitcheryBlocks.ALL.get("leechchest").get();
        AABB area = new AABB(at).inflate(4);
        if (!level.hasChunksAt(at.offset(-4, 0, -4), at.offset(4, 0, 4)) || !level.isEmptyBlock(at.above())
                || (mode.equals("resume") ? !level.getBlockState(at).is(block) : !level.isEmptyBlock(at))
                || !level.getEntitiesOfClass(ItemEntity.class, area).isEmpty()) {
            source.sendFailure(Component.literal("Leech taglock test requires prepared loaded sky at " + at));
            return 0;
        }
        List<String> failures = new ArrayList<>();
        var a = player(level, at, 1);
        var b = player(level, at, 2);
        var c = player(level, at, 3);
        var d = player(level, at, 4);
        List<FakePlayer> online = new ArrayList<>();
        try {
            if (!mode.equals("resume")) {
                level.setBlockAndUpdate(at, block.defaultBlockState());
                for (var visitor : List.of(a,b,a,c,d)) open(level, at, visitor);
                ((LeechChestBlockEntity) level.getBlockEntity(at)).setItem(26,gem());
            }
            var chest = (LeechChestBlockEntity) level.getBlockEntity(at);
            check(ItemStack.matches(chest.getItem(26), gem()), "named inventory retained", failures);
            if (!mode.equals("save")) {
                level.addNewPlayer(a); online.add(a);
                level.addNewPlayer(b); online.add(b);
                level.addNewPlayer(d); online.add(d);
                d.setItemInHand(InteractionHand.MAIN_HAND, kit(1));
                click(level,at,d,InteractionHand.MAIN_HAND);
                check(Taglocks.isBoundTo(d.getMainHandItem(),b,1), "newest available stranger B; C offline; ignore self", failures);
                d.setItemInHand(InteractionHand.MAIN_HAND, kit(1));
                click(level,at,d,InteractionHand.MAIN_HAND);
                check(!Taglocks.has(d.getMainHandItem(),1), "A evicted; no repeat B", failures);
                check(Component.translatable("tile.witcheryLeechChest.playernotloggedin",c.getName().getString())
                        .equals(d.overlay), "offline visitor message", failures);
                level.addNewPlayer(c); online.add(c);
                d.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                d.setItemInHand(InteractionHand.OFF_HAND,kit(1));
                // The normal primary-hand block path must allow an offhand kit before opening the menu.
                level.getBlockState(at).useWithoutItem(level,d,new BlockHitResult(Vec3.atCenterOf(at),Direction.UP,at,false));
                check(Taglocks.isBoundTo(d.getOffhandItem(),c,1), "offhand C on return", failures);
                level.destroyBlock(at,true);
                List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class,area);
                List<ItemStack> chests = drops.stream().map(ItemEntity::getItem).filter(s -> s.is(block.asItem())).toList();
                check(chests.size()==1 && chests.getFirst().getCount()==1, "one chest drop", failures);
                check(drops.stream().map(ItemEntity::getItem).filter(s -> ItemStack.matches(s,gem())).count()==1, "independent named gem drop", failures);
                if (!chests.isEmpty()) {
                    a.setItemInHand(InteractionHand.MAIN_HAND,chests.getFirst().copy());
                    var hit = new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false);
                    check(a.getMainHandItem().getItem().useOn(new UseOnContext(a,InteractionHand.MAIN_HAND,hit))
                            .consumesAction(), "place dropped chest item", failures);
                    var placed = (LeechChestBlockEntity)level.getBlockEntity(at);
                    check(placed.isEmpty(), "placed chest has no duplicate contents", failures);
                    a.setItemInHand(InteractionHand.MAIN_HAND,kit(1));
                    click(level,at,a,InteractionHand.MAIN_HAND);
                    check(Taglocks.isBoundTo(a.getMainHandItem(),d,1), "remaining D survives chest item transfer", failures);
                    a.setItemInHand(InteractionHand.MAIN_HAND,kit(1));
                    click(level,at,a,InteractionHand.MAIN_HAND);
                    check(!Taglocks.has(a.getMainHandItem(),1), "transferred D only once", failures);
                }
                // Empty ordinary placement must initialize an independent history.
                level.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(at,block.defaultBlockState());
                level.setBlockAndUpdate(at.above(),Blocks.STONE.defaultBlockState());
                open(level,at,b);
                level.setBlockAndUpdate(at.above(),Blocks.AIR.defaultBlockState());
                click(level,at,a,InteractionHand.MAIN_HAND);
                check(!Taglocks.has(a.getMainHandItem(),1), "blocked opening does not record B", failures);
                open(level,at,a);
                click(level,at,a,InteractionHand.MAIN_HAND);
                check(!Taglocks.has(a.getMainHandItem(),1), "own record cannot be taken", failures);
                check(Component.translatable("tile.witcheryLeechChest.onlyowntaglock").equals(a.overlay),
                        "own record message", failures);
                b.setItemInHand(InteractionHand.MAIN_HAND,kit(1));
                click(level,at,b,InteractionHand.MAIN_HAND);
                check(Taglocks.isBoundTo(b.getMainHandItem(),a,1), "own record retained for others", failures);

                open(level,at,b);
                open(level,at,c);
                for (int i=0;i<36;i++) d.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE,64));
                d.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.COBBLESTONE,64));
                d.getAbilities().instabuild = false;
                d.setItemInHand(InteractionHand.MAIN_HAND,kit(2));
                click(level,at,d,InteractionHand.MAIN_HAND);
                check(d.getMainHandItem().getCount()==1 && !Taglocks.has(d.getMainHandItem(),1),
                        "stack consumes exactly one blank", failures);
                check(level.getEntitiesOfClass(ItemEntity.class,area,e -> Taglocks.isBoundTo(e.getItem(),c,1))
                        .stream().mapToInt(e -> e.getItem().getCount()).sum()==1, "full inventory drops one C taglock", failures);
                click(level,at,d,InteractionHand.MAIN_HAND);
                check(Taglocks.isBoundTo(d.getMainHandItem(),b,1), "next same-tick click takes B", failures);
                click(level,at,d,InteractionHand.MAIN_HAND);
                check(Taglocks.isBoundTo(d.getMainHandItem(),b,1), "failed filled-kit click preserves binding", failures);
                open(level,at,c);
                click(level,at,d,InteractionHand.MAIN_HAND);
                check(Taglocks.isBoundTo(d.getMainHandItem(),c,1), "legacy filled-kit rebinding", failures);
            }
        } catch (RuntimeException e) {
            failures.add(e.toString()); Witchery.LOGGER.error("Leech taglock test",e);
        } finally {
            online.forEach(p -> level.removePlayerImmediately(p, Entity.RemovalReason.DISCARDED));
            if (!mode.equals("save") || !failures.isEmpty()) {
                level.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
                level.getEntitiesOfClass(ItemEntity.class,area).forEach(ItemEntity::discard);
            }
        }
        String message = "Leech taglock " + mode + (failures.isEmpty()?" passed at "+at:" FAILED: "+String.join("; ",failures));
        Witchery.LOGGER.info(message);
        source.sendSuccess(() -> Component.literal(message),false);
        return failures.isEmpty()?1:0;
    }

    private static void check(boolean condition, String name, List<String> failures) {
        if (!condition) failures.add(name);
    }
}
