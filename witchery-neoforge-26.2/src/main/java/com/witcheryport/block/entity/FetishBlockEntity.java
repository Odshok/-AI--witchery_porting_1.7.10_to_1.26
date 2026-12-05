package com.witcheryport.block.entity;

import java.util.Optional;

import com.witcheryport.block.FetishBlock;
import com.witcheryport.infusion.FetishAlarm;
import com.witcheryport.infusion.FetishEffect;
import com.witcheryport.infusion.FetishEffects;
import com.witcheryport.registry.WitcheryComponents.BoundEntity;
import com.witcheryport.registry.WitcheryBlockEntities;
import com.witcheryport.registry.WitcheryComponents;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public final class FetishBlockEntity extends BlockEntity {
    private static final String EFFECT_KEY = "spirit_effect";
    private static final String ALARM_KEY = "alarm";
    private static final long NEVER_ACTIVATED = Long.MIN_VALUE;
    private int spiritEffect;
    private FetishAlarm alarm = FetishAlarm.EMPTY;
    private long lastActivation = NEVER_ACTIVATED;
    private int ticks;

    public FetishBlockEntity(BlockPos pos, BlockState state) {
        super(WitcheryBlockEntities.FETISH.get(), pos, state);
    }

    public int spiritEffect() {
        return spiritEffect;
    }

    public void cycleMode() {
        alarm = alarm.cycle();
        setChanged();
    }

    public void toggleBinding(BoundEntity target, Optional<Identifier> type) {
        alarm = alarm.toggle(target, type);
        setChanged();
    }

    public void clearBindings() {
        alarm = alarm.clearBindings();
        setChanged();
    }

    public Component alarmDescription() {
        return alarm.description();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, FetishBlockEntity fetish) {
        if (!(level instanceof ServerLevel server) || ++fetish.ticks % 20 != 0) return;
        FetishEffect effect = FetishEffect.byId(fetish.spiritEffect);
        boolean powered = false;
        if (effect != null && effect.radius > 0) {
            var scan = FetishEffects.scan(server, pos, effect, fetish.alarm);
            powered = effect == FetishEffect.SCREAMER && scan.triggered();
            long now = level.getGameTime();
            if (scan.triggered() && (effect.cooldown == 0 || now > fetish.lastActivation + effect.cooldown)) {
                FetishEffects.activate(server, pos, state, effect, scan.targets());
                if (effect.cooldown != 0) {
                    fetish.lastActivation = now;
                    fetish.setChanged();
                }
            }
        }
        if (powered != state.getValue(FetishBlock.POWERED)) {
            level.setBlockAndUpdate(pos, state.setValue(FetishBlock.POWERED, powered));
            level.updateNeighborsAt(pos.below(), state.getBlock());
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        spiritEffect = input.getIntOr(EFFECT_KEY, 0);
        alarm = input.read(ALARM_KEY, FetishAlarm.CODEC).orElse(FetishAlarm.EMPTY);
        lastActivation = input.getLongOr("last_activation", NEVER_ACTIVATED);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (spiritEffect != 0) {
            output.putInt(EFFECT_KEY, spiritEffect);
        }
        if (!alarm.equals(FetishAlarm.EMPTY)) output.store(ALARM_KEY, FetishAlarm.CODEC, alarm);
        if (lastActivation != NEVER_ACTIVATED) output.putLong("last_activation", lastActivation);
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        spiritEffect = components.getOrDefault(WitcheryComponents.SPIRIT_EFFECT.get(), 0);
        alarm = components.getOrDefault(WitcheryComponents.FETISH_ALARM.get(), FetishAlarm.EMPTY);
        // The placement state already handles this component. Do not retain a stale copy after dyeing.
        components.get(DataComponents.DYED_COLOR);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (spiritEffect != 0) {
            components.set(WitcheryComponents.SPIRIT_EFFECT.get(), spiritEffect);
        }
        if (!alarm.equals(FetishAlarm.EMPTY)) components.set(WitcheryComponents.FETISH_ALARM.get(), alarm);
        DyeColor color = getBlockState().getValue(FetishBlock.COLOR);
        if (color != DyeColor.WHITE) {
            components.set(DataComponents.DYED_COLOR, new DyedItemColor(FetishBlock.dyeRgb(color)));
        }
    }
}
