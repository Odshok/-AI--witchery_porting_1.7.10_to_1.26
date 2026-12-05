package com.witcheryport.entity;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** A harmless fake Spider that only its victim is chased by; see {@link Illusions}. */
public class IllusionSpider extends Spider implements Illusions.Illusion {
    private @Nullable UUID victim;

    public IllusionSpider(EntityType<? extends Spider> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createIllusionAttributes() {
        return Spider.createAttributes().add(Attributes.ATTACK_DAMAGE, 0.0).add(Attributes.MAX_HEALTH, 20.0);
    }

    @Override
    protected void registerGoals() {
        Illusions.addGoals(this);
    }

    @Override
    public @Nullable UUID victim() {
        return victim;
    }

    @Override
    public void setVictim(@Nullable UUID victim) {
        this.victim = victim;
    }

    @Override
    public void tick() {
        super.tick();
        Illusions.tick(this);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return false;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        Illusions.save(output, this);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        Illusions.load(input, this);
    }
}
