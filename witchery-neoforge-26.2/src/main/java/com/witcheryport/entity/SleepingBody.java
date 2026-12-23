package com.witcheryport.entity;

import java.util.UUID;
import com.witcheryport.dimension.Dreaming;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

public final class SleepingBody extends PathfinderMob {
    private static final EntityDataAccessor<ResolvableProfile> OWNER =
            SynchedEntityData.defineId(SleepingBody.class, EntityDataSerializers.RESOLVABLE_PROFILE);

    public SleepingBody(EntityType<? extends SleepingBody> type, Level level) {
        super(type, level);
        setNoAi(true);
        setNoGravity(true);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(OWNER, ResolvableProfile.Static.EMPTY);
    }

    public void bind(ServerPlayer player) {
        entityData.set(OWNER, ResolvableProfile.createResolved(player.getGameProfile()));
        setCustomName(player.getName());
        setHealth(player.getHealth());
        setPos(player.getBlockX() + 0.5, player.getY(), player.getBlockZ() + 0.5);
    }

    public ResolvableProfile profile() { return entityData.get(OWNER); }
    public UUID owner() { return profile().partialProfile().id(); }

    public boolean belongsTo(ServerPlayer player) {
        return player.getUUID().equals(owner()) && Dreaming.owns(player, getUUID());
    }

    private ServerPlayer dreamer(ServerLevel level) {
        for (ServerLevel world : level.getServer().getAllLevels()) {
            if (world.getEntity(owner()) instanceof ServerPlayer player) return player;
        }
        return null;
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel level && tickCount % 20 == 0) {
            ServerPlayer player = dreamer(level);
            if (player != null && !belongsTo(player)) discard();
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        ServerPlayer player = dreamer(level);
        if (!(source.getEntity() instanceof ServerPlayer attacker && attacker.isCreative())
                && (player == null || !belongsTo(player))) return false;
        return super.hurtServer(level, source, damage);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel level && isDeadOrDying()) {
            ServerPlayer player = dreamer(level);
            if (player != null && belongsTo(player)) Dreaming.wake(player);
            discard();
        }
    }

    @Override public boolean isPushable() { return false; }
    @Override public void move(MoverType type, Vec3 delta) {}

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.store("DreamOwner", ResolvableProfile.CODEC, profile());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        input.read("DreamOwner", ResolvableProfile.CODEC).ifPresent(profile -> entityData.set(OWNER, profile));
    }
}
