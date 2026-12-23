package com.witcheryport.entity;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Exercises real block breaks, the scoped drop event and the mining goal on actual server ticks. */
@EventBusSubscriber(modid = Witchery.MODID)
public final class GoblinDigSelfTest {
    private static final List<Run> RUNS = new ArrayList<>();
    private GoblinDigSelfTest() {}

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos pad = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 24);
        BlockPos from = pad.offset(-8,-1,-6), to = pad.offset(8,5,6);
        if (!level.hasChunksAt(from,to) || !level.isPositionEntityTicking(pad)
                || RUNS.stream().anyMatch(run -> run.level == level)
                || BlockPos.betweenClosedStream(from,to).anyMatch(pos -> !level.isEmptyBlock(pos))) {
            source.sendFailure(Component.literal("Goblin dig needs an isolated, loaded, empty sky fixture"));
            return 0;
        }
        Run run = new Run(source,pad,from,to);
        try {
            run.setup();
            RUNS.add(run);
            source.sendSuccess(() -> Component.literal("Goblin dig scheduled; harvest cases passed"), true);
            return 1;
        } catch (RuntimeException error) {
            run.finish(error);
            return 0;
        }
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        var iterator = RUNS.iterator();
        while (iterator.hasNext()) {
            Run run = iterator.next();
            if (run.source.getServer() != event.getServer()) continue;
            try {
                if (!run.tick()) continue;
                run.finish(null);
            } catch (RuntimeException error) {
                run.finish(error);
            }
            iterator.remove();
        }
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent event) {
        RUNS.removeIf(run -> run.source.getServer() == event.getServer());
    }

    private static final class Run {
        final CommandSourceStack source;
        final ServerLevel level;
        final BlockPos pad, from, to, target, second, knotPos, chestPos;
        final AABB area;
        final Item koboldPick = WitcheryItems.ALL.get("kobolditepickaxe").get();
        final Item dust = WitcheryItems.ALL.get("ingredient_kobolditedust").get();
        TestGoblin miner;
        Goblin carrier;
        LeashFenceKnotEntity knot;
        ChestBlockEntity chest;
        int phase, ticks, firstBreak;
        Vec3 departure;

        Run(CommandSourceStack source, BlockPos pad, BlockPos from, BlockPos to) {
            this.source = source;
            level = source.getLevel();
            this.pad = pad;
            this.from = from;
            this.to = to;
            target = pad.offset(1,1,0);
            second = target.east();
            knotPos = pad.offset(0,1,1);
            chestPos = pad.offset(-4,1,0);
            area = AABB.encapsulatingFullBlocks(from,to).inflate(1);
        }

        void setup() {
            // Bedrock flooring prevents incidental vertical mining during the timing checks.
            for (BlockPos pos : BlockPos.betweenClosed(from.atY(pad.getY()-1),to.atY(pad.getY()))) {
                level.setBlockAndUpdate(pos, Blocks.BEDROCK.defaultBlockState());
            }
            level.setBlockAndUpdate(knotPos, Blocks.OAK_FENCE.defaultBlockState());
            knot = LeashFenceKnotEntity.getOrCreateKnot(level,knotPos);
            miner = new TestGoblin(level);
            miner.snapTo(Vec3.atBottomCenterOf(pad.above()));
            miner.setProfession(4); // A cook mines too, regardless of trade.
            miner.setPersistenceRequired();
            miner.setNoAi(true);
            check(level.addFreshEntity(miner),"miner spawn failed");
            miner.setLeashedTo(knot,true);
            handover();
            checkHarvests();
            checkCancellation();
            checkPlayer();
            clearDrops();
            prepareTiming(koboldPick);
        }

        void handover() {
            FakePlayer player = new FakePlayer(level,new GameProfile(UUID.randomUUID(),"DigTester"));
            player.snapTo(miner.position());
            try {
                player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(koboldPick));
                miner.interact(player,InteractionHand.MAIN_HAND,Vec3.ZERO);
                check(miner.getMainHandItem().is(koboldPick) && player.getMainHandItem().isEmpty(),"koboldite pickaxe not accepted through right click");
            } finally { player.discard(); }
        }

        void checkHarvests() {
            mine(Items.IRON_PICKAXE,Blocks.STONE.defaultBlockState(),Items.COBBLESTONE,1,1,.009999);
            mine(Items.IRON_PICKAXE,Blocks.STONE.defaultBlockState(),Items.COBBLESTONE,1,0,.01);
            mine(koboldPick,Blocks.STONE.defaultBlockState(),Items.COBBLESTONE,1,1,.019999);
            mine(koboldPick,Blocks.STONE.defaultBlockState(),Items.COBBLESTONE,1,0,.02);
            mine(Items.IRON_PICKAXE,Blocks.IRON_ORE.defaultBlockState(),Items.RAW_IRON,1,1,.049999);
            mine(Items.IRON_PICKAXE,Blocks.IRON_ORE.defaultBlockState(),Items.RAW_IRON,1,0,.05);
            mine(koboldPick,Blocks.IRON_ORE.defaultBlockState(),Items.RAW_IRON,1,1,.5,.079999);
            mine(koboldPick,Blocks.IRON_ORE.defaultBlockState(),Items.RAW_IRON,1,0,.5,.08);
            mine(koboldPick,Blocks.IRON_ORE.defaultBlockState(),Items.IRON_INGOT,2,0,.499999,.25,.08);
            mine(koboldPick,Blocks.IRON_ORE.defaultBlockState(),Items.IRON_INGOT,3,1,.499999,.249999,.079999);
            mine(koboldPick,Blocks.DIAMOND_ORE.defaultBlockState(),Items.DIAMOND,1,1,.079999);
            reject(Items.IRON_PICKAXE,Blocks.BEDROCK.defaultBlockState(),target);
            reject(Items.WOODEN_PICKAXE,Blocks.DIAMOND_ORE.defaultBlockState(),target);
            reject(Items.IRON_PICKAXE,Blocks.OAK_PLANKS.defaultBlockState(),target);
            reject(Items.IRON_PICKAXE,Blocks.IRON_BLOCK.defaultBlockState(),target);
            reject(Items.IRON_PICKAXE,Blocks.PACKED_ICE.defaultBlockState(),target);
            mine(Items.IRON_PICKAXE,Blocks.DIRT.defaultBlockState(),Items.DIRT,1,1,.009999);
            mine(Items.IRON_PICKAXE,Blocks.SAND.defaultBlockState(),Items.SAND,1,0,.01);
            reject(Items.IRON_PICKAXE,Blocks.STONE.defaultBlockState(),pad.offset(5,1,0));
            // The first collision is an unsuitable material. A stone behind it is unreachable to the pickaxe.
            level.setBlockAndUpdate(target,Blocks.GLASS.defaultBlockState());
            reject(Items.IRON_PICKAXE,Blocks.STONE.defaultBlockState(),second);
            level.setBlockAndUpdate(target,Blocks.AIR.defaultBlockState());
        }

        void mine(Item tool, BlockState state, Item product, int amount, int dustCount, double... values) {
            clearDrops();
            miner.holdCargo(new ItemStack(tool));
            level.setBlockAndUpdate(target,state);
            Rolls random = new Rolls(values);
            check(GoblinMining.harvest(miner,target,state,random),"harvest refused: "+state);
            check(level.isEmptyBlock(target),"harvest did not remove block");
            check(count(product)==amount && count(dust)==dustCount && total()==amount+dustCount,"wrong drops for "+state+" expected "+amount+" "+product+" and dust "+dustCount+", got "+describeDrops());
            check(random.used==values.length,"wrong number of reward rolls");
            check(miner.getMainHandItem().is(tool) && miner.getMainHandItem().getDamageValue()==0,"legacy mining consumed pickaxe durability");
        }

        void reject(Item tool, BlockState state, BlockPos pos) {
            clearDrops();
            miner.holdCargo(new ItemStack(tool));
            level.setBlockAndUpdate(pos,state);
            check(!GoblinMining.harvest(miner,pos,state,new Rolls()),"invalid target mined: "+state+" at "+pos);
            check(level.getBlockState(pos)==state && total()==0,"invalid target changed or dropped items");
            level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
        }

        void checkCancellation() {
            miner.holdCargo(new ItemStack(Items.IRON_PICKAXE));
            var stone = Blocks.STONE.defaultBlockState();
            clearDrops();
            level.setBlockAndUpdate(target,stone);
            var rules = level.getGameRules();
            boolean griefing = rules.get(GameRules.MOB_GRIEFING);
            rules.set(GameRules.MOB_GRIEFING,false,source.getServer());
            try {
                check(!GoblinMining.harvest(miner,target,stone,new Rolls()) && level.getBlockState(target)==stone && total()==0,"disabled mob griefing was ignored");
            } finally { rules.set(GameRules.MOB_GRIEFING,griefing,source.getServer()); }
            Consumer<BreakBlockEvent> cancel = event -> { if (event.getPos().equals(target)) event.setCanceled(true); };
            NeoForge.EVENT_BUS.addListener(cancel);
            try {
                check(!GoblinMining.harvest(miner,target,stone,new Rolls()) && level.getBlockState(target)==stone && total()==0,"cancelled break changed state or produced loot");
            } finally { NeoForge.EVENT_BUS.unregister(cancel); }
            Consumer<BreakBlockEvent> detach = event -> { if (event.getPos().equals(target)) miner.removeLeash(); };
            NeoForge.EVENT_BUS.addListener(detach);
            try {
                check(!GoblinMining.harvest(miner,target,stone,new Rolls()) && level.getBlockState(target)==stone && total()==0,"leash removed by break listener was ignored");
            } finally { NeoForge.EVENT_BUS.unregister(detach); }
            knot = LeashFenceKnotEntity.getOrCreateKnot(level,knotPos);
            miner.setLeashedTo(knot,true);
            Consumer<BreakBlockEvent> removeTool = event -> { if (event.getPos().equals(target)) miner.holdCargo(ItemStack.EMPTY); };
            NeoForge.EVENT_BUS.addListener(removeTool);
            try {
                check(!GoblinMining.harvest(miner,target,stone,new Rolls()) && level.getBlockState(target)==stone && total()==0,"tool removed by break listener was ignored");
            } finally { NeoForge.EVENT_BUS.unregister(removeTool); }
            miner.holdCargo(new ItemStack(Items.IRON_PICKAXE));
            Consumer<BreakBlockEvent> replace = event -> { if (event.getPos().equals(target)) level.setBlockAndUpdate(target,Blocks.DIAMOND_BLOCK.defaultBlockState()); };
            NeoForge.EVENT_BUS.addListener(replace);
            try {
                check(!GoblinMining.harvest(miner,target,stone,new Rolls()) && level.getBlockState(target).is(Blocks.DIAMOND_BLOCK) && total()==0,"changed target was harvested after event");
            } finally { NeoForge.EVENT_BUS.unregister(replace); }
            level.setBlockAndUpdate(target,stone);
            Consumer<BlockDropsEvent> cancelDrops = event -> { if (event.getPos().equals(target)) event.setCanceled(true); };
            NeoForge.EVENT_BUS.addListener(cancelDrops);
            try {
                check(GoblinMining.harvest(miner,target,stone,new Rolls(0)) && level.isEmptyBlock(target) && total()==0,"cancelled drops were emitted");
            } finally { NeoForge.EVENT_BUS.unregister(cancelDrops); }
        }

        void checkPlayer() {
            clearDrops();
            FakePlayer player = new FakePlayer(level,new GameProfile(UUID.randomUUID(),"OrdinaryMiner"));
            player.snapTo(miner.position());
            try {
                player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(koboldPick));
                level.setBlockAndUpdate(target,Blocks.IRON_ORE.defaultBlockState());
                check(player.gameMode.destroyBlock(target) && count(Items.RAW_IRON)==1 && total()==1,"player mining incorrectly received goblin rewards");
            } finally { player.discard(); }
        }

        void prepareTiming(Item tool) {
            miner.setNoAi(true);
            miner.snapTo(Vec3.atBottomCenterOf(pad.above()));
            miner.setDeltaMovement(Vec3.ZERO);
            miner.holdCargo(new ItemStack(tool));
            level.setBlockAndUpdate(target,Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(second,Blocks.STONE.defaultBlockState());
            miner.setNoAi(false);
            firstBreak = -1;
            ticks = 0;
        }

        boolean tick() {
            ticks++;
            check(ticks <= 450,"timeout in phase "+phase+" at "+miner.position()+" drops="+describeDrops());
            if (phase==0 || phase==1) {
                int nextDelay = phase==0 ? 4 : 60;
                if (level.isEmptyBlock(target) && firstBreak<0) {
                    check(ticks>=59 && ticks<=90,"first harvest delay: "+ticks);
                    firstBreak=ticks;
                }
                if (level.isEmptyBlock(second)) {
                    check(firstBreak>=0 && ticks-firstBreak>=nextDelay && ticks-firstBreak<=nextDelay+4,"next harvest delay: "+(ticks-firstBreak)+" expected "+nextDelay);
                    check(count(Items.COBBLESTONE)==2,"timed mining drops missing or duplicated");
                    clearDrops();
                    phase = phase==0 ? 10 : 12;
                    miner.setNoAi(true);
                    ticks=0;
                }
            } else if (phase==10 && ticks==4) {
                prepareTiming(Items.IRON_PICKAXE);
                phase=1;
            } else if (phase==12 && ticks==4) {
                prepareTiming(Items.IRON_PICKAXE);
                level.setBlockAndUpdate(target,Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(second,Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(pad.offset(4,1,0),Blocks.STONE.defaultBlockState());
                departure=miner.position();
                phase=11;
            } else if (phase==11 && level.isEmptyBlock(pad.offset(4,1,0))) {
                check(miner.position().distanceToSqr(departure)>1 && count(Items.COBBLESTONE)==1,"miner did not walk to the distant block");
                clearDrops();
                miner.setNoAi(true);
                phase=2; ticks=0;
            } else if (phase==2 && ticks==4) {
                prepareTiming(Items.IRON_PICKAXE);
                level.setBlockAndUpdate(second,Blocks.AIR.defaultBlockState());
                phase=3;
            } else if (phase==3 && ticks==59) {
                check(level.getBlockState(target).is(Blocks.STONE),"block broke before the first delay");
                miner.removeLeash();
                phase=4; ticks=0;
            } else if (phase==4 && ticks>=25) {
                check(level.getBlockState(target).is(Blocks.STONE) && total()==0,"unleashed miner completed pending break");
                miner.setNoAi(true);
                miner.snapTo(Vec3.atBottomCenterOf(pad.above()));
                knot=LeashFenceKnotEntity.getOrCreateKnot(level,knotPos);
                miner.setLeashedTo(knot,true);
                level.setBlockAndUpdate(target,Blocks.GLASS.defaultBlockState());
                level.setBlockAndUpdate(second,Blocks.STONE.defaultBlockState());
                level.setBlockAndUpdate(pad,Blocks.STONE.defaultBlockState());
                miner.setNoAi(false);
                phase=5; ticks=0;
            } else if (phase==5 && level.isEmptyBlock(pad)) {
                check(level.getBlockState(target).is(Blocks.GLASS) && level.getBlockState(second).is(Blocks.STONE),"miner broke through an invalid obstruction");
                check(count(Items.COBBLESTONE)==1,"downward mine did not drop cobblestone");
                miner.setNoAi(true);
                level.setBlockAndUpdate(chestPos,Blocks.CHEST.defaultBlockState());
                chest=(ChestBlockEntity)level.getBlockEntity(chestPos);
                carrier=new Goblin(WitcheryEntities.GOBLIN.get(),level);
                carrier.snapTo(Vec3.atBottomCenterOf(pad.offset(-2,1,0)));
                carrier.setPersistenceRequired();
                check(level.addFreshEntity(carrier),"carrier spawn failed");
                carrier.setLeashedTo(knot,true);
                phase=6; ticks=0;
            } else if (phase==6) {
                int stored=0;
                for(int i=0;i<chest.getContainerSize();i++) if(chest.getItem(i).is(Items.COBBLESTONE)) stored+=chest.getItem(i).getCount();
                if (stored==1) {
                    check(count(Items.COBBLESTONE)==0 && carrier.getMainHandItem().isEmpty(),"second goblin duplicated mining drop");
                    return true;
                }
            }
            return false;
        }

        int count(Item item) { return drops().stream().filter(e -> e.getItem().is(item)).mapToInt(e -> e.getItem().getCount()).sum(); }
        int total() { return drops().stream().mapToInt(e -> e.getItem().getCount()).sum(); }
        List<ItemEntity> drops() { return level.getEntitiesOfClass(ItemEntity.class,area); }
        String describeDrops() { return drops().stream().map(e -> e.getItem().toString()).toList().toString(); }
        void clearDrops() {
            drops().forEach(ItemEntity::discard);
            level.getEntitiesOfClass(ExperienceOrb.class,area).forEach(ExperienceOrb::discard);
        }
        void finish(RuntimeException error) {
            if (miner!=null) { miner.removeLeash(); miner.discard(); }
            if (carrier!=null) { carrier.removeLeash(); carrier.discard(); }
            if (knot!=null) knot.discard();
            if (chest!=null && !chest.isRemoved()) chest.clearContent();
            for (BlockPos pos : BlockPos.betweenClosed(from,to)) level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
            clearDrops();
            if (error==null) source.sendSuccess(() -> Component.literal("Goblin dig PASSED"),true);
            else { Witchery.LOGGER.error("Goblin dig FAILED",error); source.sendFailure(Component.literal("Goblin dig FAILED: "+error.getMessage())); }
        }
    }

    private static final class TestGoblin extends Goblin {
        private final RandomSource fixed = new LegacyRandomSource(0) {
            @Override public int nextInt(int bound) { return bound==360 ? 270 : super.nextInt(bound); }
            @Override public double nextDouble() { return .99; }
        };
        TestGoblin(ServerLevel level) { super(WitcheryEntities.GOBLIN.get(),level); }
        @Override public RandomSource getRandom() { return fixed==null ? super.getRandom() : fixed; }
    }

    private static final class Rolls extends LegacyRandomSource {
        final double[] values;
        int used;
        Rolls(double... values) { super(0); this.values=values; }
        @Override public double nextDouble() {
            check(used<values.length,"unexpected drop roll");
            return values[used++];
        }
    }
    private static void check(boolean condition,String reason) { if(!condition) throw new IllegalStateException(reason); }
}
