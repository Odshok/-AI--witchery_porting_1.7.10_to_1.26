package com.witcheryport.entity;

import com.witcheryport.registry.WitcheryEntities;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * A villager who carries the werewolf curse. It looks and trades like any villager, but on a full moon night (unless it
 * is a child or protected by wolfsbane) it turns into a {@link Wolfman}, keeping everything that makes it that villager.
 */
public class WerewolfVillager extends Villager {
    private boolean infectious;

    public WerewolfVillager(EntityType<? extends Villager> type, Level level) {
        super(type, level);
    }

    public void setInfectious(boolean infectious) {
        this.infectious = infectious;
    }

    public boolean isInfectious() {
        return infectious;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (tickCount % 100 == 3 && !isBaby() && Werewolves.isFullMoon(level, position()) && !Werewolves.hasWolfsbane(this)) {
            convertToWolfman(level);
        }
    }

    public void convertToWolfman(ServerLevel level) {
        Wolfman wolfman = Werewolves.create(level, WitcheryEntities.WOLFMAN.get(), null, this, w -> {
            w.setInfectious(infectious);
            w.setFormer(Werewolves.save(level, this));
            w.setPersistenceRequired();
        });
        if (wolfman != null) {
            Werewolves.replace(level, this, wolfman);
            level.playSound(null, wolfman.blockPosition(), Wolfman.HOWL, net.minecraft.sounds.SoundSource.HOSTILE, 1.0F, 1.0F);
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Infectious", infectious);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        infectious = input.getBooleanOr("Infectious", false);
    }
}
