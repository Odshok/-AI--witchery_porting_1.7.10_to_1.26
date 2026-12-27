package com.witcheryport.block;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryBlocks;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class LeechChestSelfTest {
    private LeechChestSelfTest() {}

    public static int run(CommandSourceStack source) {
        var level = source.getLevel();
        var at = BlockPos.containing(source.getPosition()).atY(level.getMaxY()-25);
        var min = at.offset(-1,-1,-1);
        var max = at.offset(1,2,1);
        var area = AABB.encapsulatingFullBlocks(min,max).inflate(1);
        if (!level.hasChunksAt(min,max) || BlockPos.betweenClosedStream(min,max).anyMatch(p -> !level.isEmptyBlock(p))
                || !level.getEntitiesOfClass(ItemEntity.class, area).isEmpty()) {
            source.sendFailure(Component.literal("Leech inventory test requires loaded empty sky at " + at));
            return 0;
        }
        List<String> failures = new ArrayList<>();
        var block = WitcheryBlocks.ALL.get("leechchest").get();
        var player = new FakePlayer(level,new GameProfile(UUID.randomUUID(),"LeechTest"));
        player.snapTo(Vec3.atBottomCenterOf(at.south()));
        var named = new ItemStack(Items.DIAMOND, 3);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Saved gem"));
        var cat = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
        try {
            level.setBlockAndUpdate(at, block.defaultBlockState());
            level.setBlockAndUpdate(at.east(), block.defaultBlockState());
            // Simulate an existing block saved before the inventory block entity was introduced.
            level.removeBlockEntity(at);
            var chest = (BaseContainerBlockEntity) level.getBlockEntity(at);
            var neighbor = (Container) level.getBlockEntity(at.east());
            check(chest.getContainerSize()==27 && chest.isEmpty(), "27 empty slots", failures);
            var namedBlock = new ItemStack(block.asItem());
            namedBlock.set(DataComponents.CUSTOM_NAME, Component.literal("Named chest"));
            chest.applyComponentsFromItemStack(namedBlock);
            check(chest.getName().getString().equals("Named chest"), "anvil name", failures);
            chest.setItem(0,new ItemStack(Items.EMERALD,2));
            chest.setItem(26,named.copy());
            var provider = level.getBlockState(at).getMenuProvider(level,at);
            var menu = provider.createMenu(1,player.getInventory(),player);
            check(menu instanceof ChestMenu && menu.slots.size()==63 && menu.stillValid(player), "single 3x9 menu", failures);
            menu.quickMoveStack(player,26);
            check(chest.getItem(26).isEmpty() && player.getInventory().contains(named), "shift-click out", failures);
            for(int i=27;i<63;i++) if(ItemStack.matches(menu.getSlot(i).getItem(),named)) { menu.quickMoveStack(player,i); break; }
            check(player.getInventory().contains(named)==false && !chest.isEmpty() && neighbor.isEmpty(), "shift-click in; independent neighbor", failures);
            menu.removed(player);
            chest.clearContent();
            chest.setItem(26,named.copy());
            level.setBlockAndUpdate(at.above(),Blocks.STONE.defaultBlockState());
            check(level.getBlockState(at).getMenuProvider(level,at)==null,"solid lid obstruction",failures);
            level.setBlockAndUpdate(at.above(),Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(at.east().above(),Blocks.STONE.defaultBlockState());
            check(level.getBlockState(at).getMenuProvider(level,at)==null,"neighbor lid obstruction",failures);
            level.setBlockAndUpdate(at.east().above(),Blocks.AIR.defaultBlockState());
            cat.snapTo(Vec3.atBottomCenterOf(at.above()));
            cat.setInSittingPose(true);
            level.addFreshEntity(cat);
            check(level.getBlockState(at).getMenuProvider(level,at)==null,"sitting cat blocks",failures);
            cat.setInSittingPose(false);
            check(level.getBlockState(at).getMenuProvider(level,at)!=null,"standing cat permits open",failures);
            cat.snapTo(Vec3.atBottomCenterOf(at.east().above()));
            cat.setInSittingPose(true);
            check(level.getBlockState(at).getMenuProvider(level,at)==null,"neighbor sitting cat blocks",failures);
            cat.discard();
            level.setBlockAndUpdate(at.above(),Blocks.HOPPER.defaultBlockState());
            var input = (HopperBlockEntity)level.getBlockEntity(at.above());
            input.setItem(0,new ItemStack(Items.GOLD_INGOT));
            HopperBlockEntity.pushItemsTick(level,at.above(),level.getBlockState(at.above()),input);
            check(input.isEmpty() && chest.getItem(0).is(Items.GOLD_INGOT),"hopper insertion",failures);
            level.setBlockAndUpdate(at.below(),Blocks.HOPPER.defaultBlockState());
            var output = (HopperBlockEntity)level.getBlockEntity(at.below());
            check(HopperBlockEntity.suckInItems(level,output) && output.getItem(0).is(Items.GOLD_INGOT) && chest.getItem(0).isEmpty(),"hopper extraction",failures);
            output.clearContent();
            player.snapTo(Vec3.atBottomCenterOf(at.offset(30,0,0)));
            check(!chest.stillValid(player),"distance closes menu",failures);
            player.snapTo(Vec3.atBottomCenterOf(at.south()));
            check(chest.stillValid(player),"returning near existing container is valid",failures);
            level.destroyBlock(at,true);
            check(!chest.stillValid(player),"removed container invalid",failures);
            int gems = level.getEntitiesOfClass(ItemEntity.class,area,e -> e.getItem().is(Items.DIAMOND) && e.getItem().getHoverName().equals(named.getHoverName())).stream().mapToInt(e -> e.getItem().getCount()).sum();
            check(gems==3,"destruction drops named contents exactly once",failures);
        } catch(RuntimeException e) {
            failures.add(e.toString()); Witchery.LOGGER.error("Leech inventory test",e);
        } finally {
            if(cat!=null) cat.discard();
            BlockPos.betweenClosedStream(min,max).forEach(p -> level.setBlockAndUpdate(p,Blocks.AIR.defaultBlockState()));
            level.getEntitiesOfClass(ItemEntity.class,area).forEach(ItemEntity::discard);
        }
        String message = failures.isEmpty()?"Leech inventory self-test passed":"Leech inventory self-test FAILED: " + String.join("; ",failures);
        Witchery.LOGGER.info(message);
        source.sendSuccess(() -> Component.literal(message),false);
        return failures.isEmpty()?1:0;
    }

    private static void check(boolean condition,String name,List<String> failures) { if(!condition) failures.add(name); }
}
