package com.witcheryport.entity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/** A village is a loaded cluster of bed POIs, centred on its meeting bell when present. */
record GoblinVillage(BlockPos center, List<BlockPos> homes) {
    private static final int RANGE = 32;

    boolean contains(BlockPos pos) { return center.distSqr(pos) <= RANGE * RANGE; }

    int homeRadius() {
        double radius = 32;
        for (BlockPos home : homes) radius = Math.max(radius,Math.sqrt(center.distSqr(home)));
        return (int)(radius * .6);
    }

    boolean hasRoom(ServerLevel level) {
        if (!GoblinVillageData.get(level).canBreed(center,level.getGameTime())) return false;
        long available = homes.stream().filter(home -> isHome(level,home)).count();
        int capacity = (int)(available * .35);
        int population = level.getEntitiesOfClass(Goblin.class,new AABB(center).inflate(RANGE),
                g -> g.isAlive() && contains(g.blockPosition())).size();
        return population < capacity;
    }

    static @Nullable GoblinVillage find(ServerLevel level, BlockPos origin) {
        Sites nearby = sites(level,origin);
        if (nearby.homes.isEmpty()) return null;
        BlockPos anchor = nearby.bells.stream().min(Comparator.<BlockPos>comparingDouble(origin::distSqr).thenComparingLong(BlockPos::asLong))
                .orElseGet(() -> nearby.homes.stream().min(Comparator.comparingLong(BlockPos::asLong)).orElseThrow());
        var homes = sites(level,anchor).homes;
        if (homes.isEmpty()) return null;
        homes.sort(Comparator.comparingLong(BlockPos::asLong));
        return new GoblinVillage(anchor,List.copyOf(homes));
    }

    private static boolean isHome(ServerLevel level,BlockPos pos) {
        if(!level.hasChunkAt(pos)) return false;
        var state=level.getBlockState(pos);
        return state.getBlock() instanceof BedBlock && state.getValue(BedBlock.PART)==BedPart.HEAD;
    }

    private static Sites sites(ServerLevel level, BlockPos center) {
        Sites result = new Sites();
        var manager = level.getPoiManager();
        for (int x=(center.getX()-RANGE)>>4; x<=(center.getX()+RANGE)>>4; x++) {
            for (int z=(center.getZ()-RANGE)>>4; z<=(center.getZ()+RANGE)>>4; z++) {
                if(level.getChunkSource().getChunkNow(x,z)==null) continue;
                manager.getInChunk(type -> type.is(PoiTypes.HOME) || type.is(PoiTypes.MEETING),new ChunkPos(x,z),PoiManager.Occupancy.ANY)
                        .filter(record -> record.getPos().distSqr(center)<=RANGE*RANGE).forEach(record -> {
                            BlockPos pos=record.getPos();
                            var state=level.getBlockState(pos);
                            if(record.getPoiType().is(PoiTypes.HOME) && isHome(level,pos)) result.homes.add(pos);
                            else if(record.getPoiType().is(PoiTypes.MEETING) && state.is(Blocks.BELL)) result.bells.add(pos);
                        });
            }
        }
        return result;
    }

    private static final class Sites {
        final List<BlockPos> homes=new ArrayList<>();
        final List<BlockPos> bells=new ArrayList<>();
    }

    /** Cache POI discovery for the original 70–119 ticks, but refresh after leaving the known area. */
    static final class Tracker {
        private @Nullable GoblinVillage village;
        private @Nullable BlockPos checkedAt;
        private long nextCheck;

        @Nullable GoblinVillage get(Mob mob) {
            if (!(mob.level() instanceof ServerLevel level)) return null;
            BlockPos pos=mob.blockPosition();
            long now=level.getGameTime();
            if(checkedAt==null || checkedAt.distSqr(pos)>RANGE*RANGE || (village!=null && !village.contains(pos)) || now>=nextCheck) {
                village=find(level,pos);
                checkedAt=pos.immutable();
                RandomSource random=mob.getRandom();
                nextCheck=now+70+random.nextInt(50);
            }
            return village;
        }
    }
}
