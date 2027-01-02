package com.witcheryport.entity;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.feline.CatVariants;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * The witch cat: a black cat that is tamed with raw fish like any cat. A cat that is a familiar is fire immune (the bond
 * itself lives on the player, see the familiar system, which treats every cat alike). TODO: following the owner across
 * dimensions, the bonus armour of a familiar cat.
 */
public class WitchCat extends Cat {
    private static final EntityDataAccessor<Boolean> DATA_FAMILIAR = SynchedEntityData.defineId(WitchCat.class, EntityDataSerializers.BOOLEAN);

    public WitchCat(EntityType<? extends Cat> type, Level level) {
        super(type, level);
        setBlackCoat();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder entityData) {
        super.defineSynchedData(entityData);
        entityData.define(DATA_FAMILIAR, false);
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, @Nullable SpawnGroupData groupData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, groupData);
        setBlackCoat();
        return data;
    }

    private void setBlackCoat() {
        registryAccess().lookupOrThrow(Registries.CAT_VARIANT).get(CatVariants.ALL_BLACK)
                .ifPresent(variant -> applyImplicitComponent(DataComponents.CAT_VARIANT, variant));
    }

    public boolean isFamiliar() {
        return entityData.get(DATA_FAMILIAR);
    }

    public void setFamiliar(boolean familiar) {
        entityData.set(DATA_FAMILIAR, familiar);
    }

    @Override
    public boolean fireImmune() {
        return isFamiliar() || super.fireImmune();
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Familiar", isFamiliar());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setFamiliar(input.getBooleanOr("Familiar", false));
    }
}
