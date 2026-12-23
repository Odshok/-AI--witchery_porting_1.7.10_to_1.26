package com.witcheryport.entity;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryEntities;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** A village built in the loaded sky tests real POIs, interaction, AI and breeding. */
@EventBusSubscriber(modid = Witchery.MODID)
public final class GoblinVillageSelfTest {
    private static final String TAG = "witchery_village_fixture";
    private static final UUID PLAYER = UUID.fromString("72f99d50-460f-4bb5-bba4-37c3a78a551b");
    private static final List<Run> RUNS = new ArrayList<>();
    private GoblinVillageSelfTest() {}

    public static int run(CommandSourceStack source, String mode) {
        ServerLevel level = source.getLevel();
        BlockPos pad = BlockPos.containing(source.getPosition()).atY(level.getMaxY()-30);
        BlockPos from = pad.offset(-43,0,-12), to = pad.offset(12,5,12);
        BlockPos bell = pad.offset(0,1,-2);
        AABB villageArea = new AABB(bell).inflate(32);
        if (!level.hasChunksAt(bell.offset(-32,0,-32), bell.offset(32,0,32))
                || (!mode.equals("resume") && !level.getEntitiesOfClass(Goblin.class,villageArea,Goblin::isAlive).isEmpty())
                || !level.hasChunksAt(from,to) || !level.isPositionEntityTicking(pad)
                || RUNS.stream().anyMatch(run -> run.level==level)
                || (!mode.equals("resume") && BlockPos.betweenClosedStream(from,to).anyMatch(pos -> !level.isEmptyBlock(pos)))) {
            source.sendFailure(Component.literal("Goblin village needs an isolated loaded sky fixture"));
            return 0;
        }
        Run run = new Run(source,pad,from,to,mode);
        try {
            run.setup();
            RUNS.add(run);
            source.sendSuccess(() -> Component.literal("Goblin village "+mode+" scheduled"),true);
            return 1;
        } catch (RuntimeException error) { run.finish(error); return 0; }
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        var iterator = RUNS.iterator();
        while(iterator.hasNext()) {
            Run run=iterator.next();
            if(run.source.getServer()!=event.getServer()) continue;
            try {
                if(!run.tick()) continue;
                run.finish(null);
            } catch(RuntimeException error) { run.finish(error); }
            iterator.remove();
        }
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent event) {
        RUNS.removeIf(run -> run.source.getServer()==event.getServer());
    }

    private static final class Run {
        final CommandSourceStack source;
        final ServerLevel level;
        final BlockPos pad,from,to,bell;
        final AABB area;
        final String mode;
        final List<Entity> made = new ArrayList<>();
        final net.minecraft.core.Holder<net.minecraft.world.clock.WorldClock> clock;
        final long oldTime;
        final int oldClear,oldRain,oldThunder;
        final boolean wasRaining,wasThundering;
        FakePlayer player;
        TestGoblin primary,other,third;
        Villager villager;
        VillageGuard guard;
        Mob attacker;
        int phase,ticks;
        double guardDistance;
        boolean saved;

        Run(CommandSourceStack source,BlockPos pad,BlockPos from,BlockPos to,String mode) {
            this.source=source;
            level=source.getLevel();
            this.pad=pad; this.from=from; this.to=to; this.mode=mode;
            bell=pad.offset(0,1,-2);
            area=AABB.encapsulatingFullBlocks(from,to).inflate(1);
            clock=level.dimensionType().defaultClock().orElseThrow();
            oldTime=level.clockManager().getTotalTicks(clock);
            var weather=source.getServer().getWeatherData();
            oldClear=weather.getClearWeatherTime(); oldRain=weather.getRainTime(); oldThunder=weather.getThunderTime();
            wasRaining=weather.isRaining(); wasThundering=weather.isThundering();
        }

        void time(int value) { level.clockManager().setTotalTicks(clock,oldTime-Math.floorMod(oldTime,24000L)+value); }

        void setup() {
            if(mode.equals("resume")) {
                var goblins=level.getEntitiesOfClass(Goblin.class,area,g -> g.entityTags().contains(TAG));
                check(goblins.size()==1,"saved resident missing or duplicated");
                Goblin goblin=goblins.getFirst();
                made.add(goblin);
                check(goblin.isPersistenceRequired() && goblin.getProfession()==1,"saved resident lost profession or persistence");
                check(GoblinVillageData.get(level).reputation(bell,PLAYER)==1,"saved village reputation changed");
                source.sendSuccess(() -> Component.literal("Goblin village resumed UUID="+goblin.getUUID()),true);
                phase=99;
                return;
            }
            source.getServer().setWeatherParameters(6000,0,false,false);
            time(1000);
            for(BlockPos pos:BlockPos.betweenClosed(from,to.atY(pad.getY()))) level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(bell,Blocks.BELL.defaultBlockState());
            // Nine roofed beds yield floor(9 * .35) = 3 goblins. All are actual POIs, with space to approach.
            for(int x=5;x<=9;x+=2) for(int z=-3;z<=3;z+=3) {
                placeBed(pad.offset(x,1,z));
            }
            for(BlockPos pos:BlockPos.betweenClosed(pad.offset(4,3,-5),pad.offset(11,3,5))) level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
            primary=spawn(pad.offset(-40,1,0));
            primary.setProfession(1);
            primary.setAge(6000);
            player=new FakePlayer(level,new GameProfile(PLAYER,"GoblinVillageTest"));
            player.snapTo(primary.position());
            primary.interact(player,InteractionHand.MAIN_HAND,Vec3.ZERO);
            check(!primary.isTrading(),"field goblin opened trading");
            check(primary.removeWhenFarAway(20000)==!com.witcheryport.Config.HOBGOBLIN_DESPAWN_BLOCK.get(),"field despawn setting ignored");
            primary.snapTo(Vec3.atBottomCenterOf(pad.above()));
            player.snapTo(primary.position());
        }

        void placeBed(BlockPos foot) {
            var state=Blocks.BED.white().defaultBlockState().setValue(BedBlock.FACING,Direction.EAST);
            level.setBlockAndUpdate(foot,state.setValue(BedBlock.PART,BedPart.FOOT));
            level.setBlockAndUpdate(foot.east(),state.setValue(BedBlock.PART,BedPart.HEAD));
        }

        TestGoblin spawn(BlockPos pos) {
            TestGoblin goblin=new TestGoblin(level);
            goblin.snapTo(Vec3.atBottomCenterOf(pos));
            goblin.setNoAi(true);
            goblin.addTag(TAG);
            check(level.addFreshEntity(goblin),"goblin spawn failed");
            made.add(goblin);
            return goblin;
        }

        void trade() {
            var outcome=primary.interact(player,InteractionHand.MAIN_HAND,Vec3.ZERO);
            check(primary.getTradingPlayer()==player,"village goblin refused trading: result="+outcome+" village="+primary.village()+" age="+primary.getAge()+" pos="+primary.blockPosition());
            check(primary.isPersistenceRequired(),"resident did not become persistent");
            var offer=primary.getOffers().getLast();
            int uses=offer.getUses();
            var menu=new MerchantMenu(1,player.getInventory(),primary);
            try {
                menu.setSelectionHint(primary.getOffers().size()-1);
                menu.getSlot(0).set(offer.getCostA().copy());
                menu.getSlot(1).set(offer.getCostB().copy());
                ItemStack result=menu.quickMoveStack(player,2);
                check(ItemStack.isSameItemSameComponents(result,offer.getResult()) && offer.getUses()==uses+1,"actual goblin merchant transaction failed");
            } finally { menu.removed(player); primary.setTradingPlayer(null); }
        }

        boolean tick() {
            ticks++;
            check(ticks<800,"timeout in phase "+phase+" dark="+level.isDarkOutside()+" rain="+level.isRaining()+" primary="+(primary==null?"none":primary.blockPosition()) + " village=" + (primary==null?"none":primary.village())
                    + " target=" + (guard==null?"none":guard.getTarget()) + " attacker=" + (attacker==null?"none":attacker.blockPosition()));
            if(phase==99) return true;
            if(phase==0 && ticks>=10) {
                var village=primary.village();
                if(village==null && ticks<140) return false;
                check(village!=null,"village POIs not discovered: direct="+GoblinVillage.find(level,primary.blockPosition())+" bell="+level.getPoiManager().getType(bell)+" head="+level.getPoiManager().getType(pad.offset(6,1,0))+" block="+level.getBlockState(pad.offset(6,1,0)));
                check(village.center().equals(bell) && village.homes().size()==9,"wrong housing census: "+village);
                trade();
                phase=1; ticks=0;
            } else if(phase==1 && ticks>=45) {
                var data=GoblinVillageData.get(level);
                check(data.reputation(bell,PLAYER)==1,"last offer did not improve village reputation");
                if(mode.equals("save")) {
                    saved=true;
                    source.sendSuccess(() -> Component.literal("Goblin village save ready UUID="+primary.getUUID()+" reputation=1"),true);
                    return true;
                }
                primary.setAge(-24000);
                check(primary.hurtServer(level,player.damageSources().playerAttack(player),1),"child hit did not apply");
                check(data.reputation(bell,PLAYER)==-2 && data.isAggressor(bell,PLAYER,level.getGameTime()),"child assault was not remembered");
                primary.setAge(6000);
                attacker=EntityTypes.PIG.create(level,EntitySpawnReason.COMMAND);
                check(attacker!=null,"neutral attacker spawn failed");
                attacker.snapTo(Vec3.atBottomCenterOf(pad.offset(2,1,-1)));
                attacker.setNoAi(true);
                attacker.setNoGravity(true);
                attacker.setPersistenceRequired();
                level.addFreshEntity(attacker); made.add(attacker);
                primary.invulnerableTime=0;
                check(primary.hurtServer(level,attacker.damageSources().mobAttack(attacker),1),"neutral assault failed");
                check(data.isAggressor(bell,attacker.getUUID(),level.getGameTime()),"adult assault was not remembered");
                guard=new VillageGuard(WitcheryEntities.VILLAGEGUARD.get(),level);
                guard.snapTo(Vec3.atBottomCenterOf(pad.offset(3,1,1)));
                guard.setPersistenceRequired();
                level.addFreshEntity(guard); made.add(guard);
                phase=15; ticks=0;
            } else if(phase==15 && guard.getTarget()==attacker) {
                guard.setNoAi(true);
                attacker.discard();
                guard.setTarget(null);
                primary.setLastHurtByMob(null);
                primary.setTarget(null);
                primary.snapTo(Vec3.atBottomCenterOf(pad.above()));
                guard.snapTo(Vec3.atBottomCenterOf(pad.offset(2,1,-1)));
                other=spawn(pad.offset(-1,1,0)); other.setAge(6000);
                villager=EntityTypes.VILLAGER.create(level,EntitySpawnReason.COMMAND);
                check(villager!=null,"villager creation failed");
                villager.snapTo(Vec3.atBottomCenterOf(pad.offset(3,1,0))); villager.setNoAi(true); villager.setPersistenceRequired();
                level.addFreshEntity(villager); made.add(villager);
                guardDistance=primary.distanceToSqr(guard);
                primary.setNoAi(false);
                phase=2; ticks=0;
            } else if(phase==2 && ticks>=20 && primary.distanceToSqr(guard)>guardDistance+4) {
                check(primary.getTarget()!=villager,"two goblins attacked villager");
                third=spawn(primary.blockPosition().offset(1,0,0)); third.setAge(6000);
                other.snapTo(primary.position().add(0,0,1));
                phase=3; ticks=0;
            } else if(phase==3 && primary.getTarget()==villager) {
                third.discard();
                phase=4; ticks=0;
            } else if(phase==4 && ticks>=10 && primary.getTarget()!=villager) {
                guard.discard(); villager.discard(); other.discard();
                primary.setNoAi(true);
                primary.snapTo(Vec3.atBottomCenterOf(pad.offset(-5,1,0)));
                primary.setTarget(null);
                time(14000);
                primary.setNoAi(false);
                phase=5; ticks=0;
            } else if(phase==5 && ticks>=10 && !level.canSeeSky(primary.blockPosition())) {
                primary.discard();
                source.getServer().setWeatherParameters(6000,0,false,false);
            time(1000);
                primary=spawn(pad.offset(0,1,2)); other=spawn(pad.offset(1,1,2));
                other.matingRoll=1;
                primary.setNoAi(false); other.setNoAi(false);
                phase=18; ticks=0;
            } else if(phase==18 && ticks>=330) {
                check(level.getEntitiesOfClass(Goblin.class,area).size()==2,"one willing parent produced a child");
                primary.discard(); other.discard();
                primary=spawn(pad.offset(0,1,2)); other=spawn(pad.offset(1,1,2));
                primary.setNoAi(false); other.setNoAi(false);
                phase=16; ticks=0;
            } else if(phase==16 && ticks>=250) {
                check(level.getEntitiesOfClass(Goblin.class,area).size()==2,"child before 300 ticks");
                level.setBlockAndUpdate(pad.offset(9,1,3),Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(pad.offset(10,1,3),Blocks.AIR.defaultBlockState());
                phase=17; ticks=0;
            } else if(phase==17 && ticks>=100) {
                check(level.getEntitiesOfClass(Goblin.class,area).size()==2,"pair bred after housing became full");
                placeBed(pad.offset(9,1,3));
                phase=6; ticks=0;
            } else if(phase==6) {
                var goblins=level.getEntitiesOfClass(Goblin.class,area);
                if(goblins.size()==3) {
                    Goblin baby=goblins.stream().filter(Goblin::isBaby).findFirst().orElseThrow();
                    made.add(baby);
                    check(ticks>=299 && primary.getAge()>=5900 && other.getAge()>=5900 && baby.getAge()>=-24000 && baby.getAge()<=-23900,"birth or age timing incorrect");
                    primary.setAge(0); other.setAge(0);
                    phase=7; ticks=0;
                }
            } else if(phase==7 && ticks>=330) {
                check(level.getEntitiesOfClass(Goblin.class,area).size()==3,"filled village produced another child");
                return true;
            }
            return false;
        }

        void finish(RuntimeException error) {
            if(player!=null) player.discard();
            if(!saved) {
                made.forEach(Entity::discard);
                level.getEntitiesOfClass(Goblin.class,area).forEach(Entity::discard);
                level.getEntitiesOfClass(ExperienceOrb.class,area).forEach(Entity::discard);
                for(BlockPos pos:BlockPos.betweenClosed(from,to)) level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
                GoblinVillageData.get(level).clearFixture(bell,PLAYER);
            }
            level.clockManager().setTotalTicks(clock,oldTime);
            var weather=source.getServer().getWeatherData();
            weather.setClearWeatherTime(oldClear); weather.setRainTime(oldRain); weather.setThunderTime(oldThunder);
            weather.setRaining(wasRaining); weather.setThundering(wasThundering);
            if(error==null) source.sendSuccess(() -> Component.literal("Goblin village "+mode+" PASSED"),true);
            else { Witchery.LOGGER.error("Goblin village "+mode+" FAILED",error); source.sendFailure(Component.literal("Goblin village "+mode+" FAILED: "+error.getMessage())); }
        }
    }

    private static final class TestGoblin extends Goblin {
        int matingRoll;
        private final RandomSource fixed=new LegacyRandomSource(0) {
            @Override public int nextInt(int bound) { return bound==500 ? matingRoll : super.nextInt(bound); }
        };
        TestGoblin(ServerLevel level) { super(WitcheryEntities.GOBLIN.get(),level); }
        @Override public RandomSource getRandom() { return fixed==null ? super.getRandom() : fixed; }
    }
    private static void check(boolean condition,String reason) { if(!condition) throw new IllegalStateException(reason); }
}
