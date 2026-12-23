package com.witcheryport.entity;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.witcheryport.Witchery;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** The shared legacy village standing survives world reloads, independently of individual villager gossip. */
final class GoblinVillageData extends SavedData {
    private record Key(BlockPos center,UUID player) {}
    private record Standing(BlockPos center,UUID player,int score) {
        static final Codec<Standing> CODEC=RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("center").forGetter(Standing::center),
                UUIDUtil.CODEC.fieldOf("player").forGetter(Standing::player),
                Codec.intRange(-30,10).fieldOf("score").forGetter(Standing::score)
        ).apply(i,Standing::new));
    }
    private record Cooldown(BlockPos center,long until) {
        static final Codec<Cooldown> CODEC=RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("center").forGetter(Cooldown::center),
                Codec.LONG.fieldOf("until").forGetter(Cooldown::until)
        ).apply(i,Cooldown::new));
    }
    private static final Codec<GoblinVillageData> CODEC=RecordCodecBuilder.create(i -> i.group(
            Standing.CODEC.listOf().optionalFieldOf("reputation",List.of()).forGetter(GoblinVillageData::standings),
            Cooldown.CODEC.listOf().optionalFieldOf("breeding",List.of()).forGetter(GoblinVillageData::cooldowns)
    ).apply(i,GoblinVillageData::new));
    private static final SavedDataType<GoblinVillageData> TYPE=new SavedDataType<>(
            Identifier.fromNamespaceAndPath(Witchery.MODID,"goblin_villages"),
            () -> new GoblinVillageData(List.of(),List.of()),CODEC);

    private final Map<Key,Integer> reputation=new HashMap<>();
    private final Map<Key,Long> aggressors=new HashMap<>();
    private final Map<BlockPos,Long> breeding=new HashMap<>();

    private GoblinVillageData(List<Standing> standings,List<Cooldown> cooldowns) {
        for(var entry:standings) reputation.put(new Key(entry.center,entry.player),entry.score);
        for(var entry:cooldowns) breeding.put(entry.center,entry.until);
    }

    static GoblinVillageData get(ServerLevel level) { return level.getDataStorage().computeIfAbsent(TYPE); }
    private List<Standing> standings() {
        return reputation.entrySet().stream().map(e -> new Standing(e.getKey().center,e.getKey().player,e.getValue())).toList();
    }
    private List<Cooldown> cooldowns() {
        return breeding.entrySet().stream().map(e -> new Cooldown(e.getKey(),e.getValue())).toList();
    }
    int reputation(BlockPos center,UUID player) { return reputation.getOrDefault(new Key(center,player),0); }
    void adjust(BlockPos center,UUID player,int change) {
        Key key=new Key(center,player);
        int score=Math.clamp(reputation.getOrDefault(key,0)+change,-30,10);
        if(score==0) reputation.remove(key); else reputation.put(key,score);
        setDirty();
    }
    void attacked(BlockPos center,UUID attacker,long now) {
        aggressors.entrySet().removeIf(entry -> entry.getValue()<=now);
        aggressors.put(new Key(center,attacker),now+300);
    }
    boolean isAggressor(BlockPos center,UUID attacker,long now) {
        return aggressors.getOrDefault(new Key(center,attacker),0L)>now;
    }
    boolean canBreed(BlockPos center,long now) { return breeding.getOrDefault(center,0L)<=now; }
    void blockBreeding(BlockPos center,long now) {
        breeding.put(center,now+3600);
        setDirty();
    }
    void clearFixture(BlockPos center,UUID player) {
        reputation.remove(new Key(center,player));
        aggressors.remove(new Key(center,player));
        breeding.remove(center);
        setDirty();
    }
}
