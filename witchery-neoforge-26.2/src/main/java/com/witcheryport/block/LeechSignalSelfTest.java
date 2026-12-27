package com.witcheryport.block;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.block.entity.LeechChestBlockEntity;
import com.witcheryport.registry.WitcheryBlocks;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Real server menus, a lamp and a comparator, followed by checks on the registered chest ticker. */
@EventBusSubscriber(modid = Witchery.MODID)
public final class LeechSignalSelfTest {
    private static LiveRun live;

    private LeechSignalSelfTest() {}

    private static ServerPlayer player(ServerLevel level, BlockPos pos, String name) {
        GameProfile profile = new GameProfile(UUID.randomUUID(), name);
        var player = new ServerPlayer(level.getServer(),level,profile,ClientInformation.createDefault());
        // Ordinary ServerPlayer menu methods, with a no-op test packet listener instead of a client socket.
        player.connection = new FakePlayer(level,profile).connection;
        player.snapTo(Vec3.atBottomCenterOf(pos.south()));
        return player;
    }

    private static void open(ServerLevel level, BlockPos pos, ServerPlayer player) {
        level.getBlockState(pos).useWithoutItem(level,player,
                new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false));
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition()).atY(level.getMaxY()-25);
        BlockPos min = at.offset(-2,-2,-2);
        BlockPos max = at.offset(2,2,2);
        if (live != null || !level.hasChunksAt(min,max) || BlockPos.betweenClosedStream(min,max).anyMatch(p -> !level.isEmptyBlock(p))) {
            source.sendFailure(Component.literal("Leech signal test needs loaded empty sky at " + at + " and no active run"));
            return 0;
        }
        live = new LiveRun(source,at,min,max);
        try {
            live.setup();
            source.sendSuccess(() -> Component.literal("Leech signal self-test scheduled"),false);
            return 1;
        } catch(RuntimeException error) {
            live.finish(error);
            live = null;
            return 0;
        }
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        if (live==null || live.level.getServer()!=event.getServer()) return;
        try {
            if (!live.tick()) return;
            live.finish(null);
        } catch(RuntimeException error) {
            live.finish(error);
        }
        live = null;
    }

    @SubscribeEvent
    static void sound(PlayLevelSoundEvent.AtPosition event) {
        if (live==null || event.getLevel()!=live.level || event.getSound()==null
                || event.getPosition().distanceToSqr(Vec3.atCenterOf(live.at))>1) return;
        if (event.getSound().value()==SoundEvents.CHEST_OPEN) live.openSounds++;
        if (event.getSound().value()==SoundEvents.CHEST_CLOSE) live.closeSounds++;
    }

    @SubscribeEvent
    static void stopping(ServerStoppingEvent event) {
        if (live!=null && live.level.getServer()==event.getServer()) {
            live.finish(new IllegalStateException("Server stopped during leech signal test"));
            live = null;
        }
    }

    private static final class LiveRun {
        final CommandSourceStack source;
        final ServerLevel level;
        final BlockPos at, min, max;
        final ServerPlayer a, b;
        final List<ServerPlayer> extra = new ArrayList<>();
        final List<String> failures = new ArrayList<>();
        LeechChestBlockEntity chest;
        Cat cat;
        long startTime;
        int openSounds, closeSounds;

        LiveRun(CommandSourceStack source, BlockPos at, BlockPos min, BlockPos max) {
            this.source=source;
            this.level=source.getLevel();
            this.at=at;
            this.min=min;
            this.max=max;
            a=player(level,at,"LeechSignalA");
            b=player(level,at,"LeechSignalB");
        }

        void setup() {
            var block = WitcheryBlocks.ALL.get("leechchest").get();
            level.setBlockAndUpdate(at.below(),Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(at.below(2),Blocks.REDSTONE_LAMP.defaultBlockState());
            level.setBlockAndUpdate(at.north().below(),Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(at.north(),Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING,Direction.SOUTH));
            level.setBlockAndUpdate(at,block.defaultBlockState());
            chest = (LeechChestBlockEntity)level.getBlockEntity(at);
            signal(0);
            open(level,at,a);
            check(a.containerMenu != a.inventoryMenu,"first real menu");
            signal(1);
            check(lampLit(),"lamp powered through support");
            open(level,at,b);
            check(b.containerMenu != b.inventoryMenu,"second real menu");
            signal(2);
            a.closeContainer();
            signal(1);
            b.closeContainer();
            signal(0);
            for(int i=0;i<16;i++) {
                var visitor = player(level,at,"SignalExtra"+i);
                extra.add(visitor);
                open(level,at,visitor);
            }
            check(extra.stream().allMatch(p -> p.containerMenu!=p.inventoryMenu),"16 real viewer menus");
            signal(15);
            extra.forEach(ServerPlayer::closeContainer);
            signal(0);
            check(level.getBlockState(at).hasAnalogOutputSignal() && analog()==0,"empty comparator");
            chest.setItem(0,new ItemStack(Items.COBBLESTONE,64));
            check(analog()==1,"partial comparator");
            for(int i=1;i<chest.getContainerSize();i++) chest.setItem(i,new ItemStack(Items.COBBLESTONE,64));
            check(analog()==15,"full comparator");
            level.setBlockAndUpdate(at.above(),Blocks.STONE.defaultBlockState());
            check(analog()==0,"blocked comparator zero");
            open(level,at,a);
            check(a.containerMenu==a.inventoryMenu,"blocked menu refusal");
            signal(0);
            level.setBlockAndUpdate(at.above(),Blocks.AIR.defaultBlockState());
            check(analog()==15,"unblocked comparator restored");
            level.setBlockAndUpdate(at.east(),block.defaultBlockState());
            level.setBlockAndUpdate(at.east().above(),Blocks.STONE.defaultBlockState());
            check(analog()==0,"neighbor obstruction blocks comparator");
            level.setBlockAndUpdate(at.east().above(),Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(at.east(),Blocks.AIR.defaultBlockState());
            open(level,at,a);
            startTime=level.getGameTime();
        }

        boolean tick() {
            int elapsed = (int)(level.getGameTime()-startTime);
            switch(elapsed) {
                case 1 -> {
                    check(closeTo(chest.getOpenNess(1),0.1F) && closeTo(chest.getOpenNess(0.5F),0.05F),"first tick and interpolation");
                    check(openSounds==1 && closeSounds==0,"opening sound once");
                }
                case 5 -> {
                    check(closeTo(chest.getOpenNess(1),0.5F),"five opening ticks");
                    open(level,at,b);
                    signal(2);
                }
                case 10 -> {
                    check(closeTo(chest.getOpenNess(1),1) && openSounds==1 && closeSounds==0,"fully open without repeated sounds");
                    check(comparatorOutput()==15,"real comparator full");
                    a.closeContainer();
                    signal(1);
                    b.snapTo(Vec3.atBottomCenterOf(at.offset(30,0,0)));
                }
                case 11 -> {
                    signal(0);
                    check(closeTo(chest.getOpenNess(1),0.9F),"distance recheck begins closing");
                    b.closeContainer(); // A delayed close must not subtract again.
                    signal(0);
                }
                case 14 -> check(closeSounds==0,"no early close sound");
                case 16 -> {
                    check(closeTo(chest.getOpenNess(1),0.4F) && closeSounds==1,"close sound below halfway");
                    check(!lampLit(),"support lamp turns off");
                }
                case 20 -> {
                    check(closeTo(chest.getOpenNess(1),0) && closeSounds==1,"closed and sound not repeated");
                    level.setBlockAndUpdate(at.above(),Blocks.STONE.defaultBlockState());
                }
                case 28 -> {
                    check(comparatorOutput()==0,"real comparator drops when obstructed");
                    level.setBlockAndUpdate(at.above(),Blocks.AIR.defaultBlockState());
                }
                case 36 -> {
                    check(comparatorOutput()==15,"real comparator restored without inventory change");
                    b.snapTo(Vec3.atBottomCenterOf(at.south()));
                    open(level,at,a);
                    open(level,at,b);
                    signal(2);
                    level.removePlayerImmediately(b, Entity.RemovalReason.DISCARDED);
                }
                case 37 -> {
                    signal(1);
                    b.closeContainer();
                    signal(1);
                    a.setServerLevel(level.getServer().getLevel(Level.NETHER));
                }
                case 38 -> {
                    signal(0);
                    a.closeContainer();
                    a.setServerLevel(level);
                    check(openSounds==2,"new opening makes one additional sound");
                }
                case 46 -> {
                    check(closeSounds==1,"short reopening does not make a halfway close sound");
                    chest.clearContent();
                }
                case 54 -> {
                    check(comparatorOutput()==0,"real comparator empty");
                    chest.setItem(0,new ItemStack(Items.COBBLESTONE,64));
                }
                case 62 -> {
                    check(comparatorOutput()==1,"real comparator partly filled");
                    cat=EntityTypes.CAT.create(level,EntitySpawnReason.COMMAND);
                    cat.snapTo(Vec3.atBottomCenterOf(at.above()));
                    cat.setNoAi(true);
                    cat.setNoGravity(true);
                    cat.setPersistenceRequired();
                    cat.setOrderedToSit(true);
                    cat.setInSittingPose(true);
                    level.addFreshEntity(cat);
                }
                case 70 -> {
                    check(comparatorOutput()==0,"real comparator blocked by sitting cat");
                    cat.discard();
                }
                case 78 -> {
                    check(comparatorOutput()==1,"real comparator restored after cat leaves");
                    open(level,at,a);
                    signal(1);
                    chest.clearContent();
                    level.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
                    a.closeContainer();
                    check(level.getDirectSignalTo(at.below())==0,"power clears on chest removal");
                }
                case 84 -> {
                    check(!lampLit(),"support lamp clears on removal");
                    return true;
                }
            }
            if (elapsed>84) throw new IllegalStateException("Leech signal tick sequence missed a check");
            return false;
        }

        boolean lampLit() { return level.getBlockState(at.below(2)).getValue(RedstoneLampBlock.LIT); }
        int analog() { return level.getBlockState(at).getAnalogOutputSignal(level,at,Direction.NORTH); }
        int comparatorOutput() { return ((ComparatorBlockEntity)level.getBlockEntity(at.north())).getOutputSignal(); }

        void signal(int expected) {
            var state=level.getBlockState(at);
            for (Direction side : Direction.values()) {
                check(state.getSignal(level,at,side)==expected,"weak " + side + " = " + expected);
                check(state.getDirectSignal(level,at,side)==(side==Direction.UP?expected:0),"strong " + side + " = " + expected);
            }
            check(level.getDirectSignalTo(at.below())==expected,"support power " + expected);
        }

        void check(boolean condition,String name) { if(!condition) failures.add(name); }

        void finish(RuntimeException error) {
            if (error!=null) {
                failures.add(error.toString()); Witchery.LOGGER.error("Leech signal test",error);
            }
            if (cat!=null) cat.discard();
            a.closeContainer(); b.closeContainer(); extra.forEach(ServerPlayer::closeContainer);
            if (level.getBlockEntity(at) instanceof LeechChestBlockEntity tile) tile.clearContent();
            BlockPos.betweenClosedStream(min,max).forEach(p -> level.setBlockAndUpdate(p,Blocks.AIR.defaultBlockState()));
            String message=failures.isEmpty()?"Leech signal self-test passed":"Leech signal self-test FAILED: " + String.join("; ",failures);
            Witchery.LOGGER.info(message);
            source.sendSuccess(() -> Component.literal(message),false);
        }
    }

    private static boolean closeTo(float first,float second) { return Math.abs(first-second)<0.0001F; }
}
