package com.witcheryport.entity;

import java.util.List;

import com.witcheryport.Witchery;
import com.witcheryport.effect.WitchEffectEvents;
import com.witcheryport.infusion.Infusions;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.vampire.Vampirism;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/** One of the four bolt appearances, with a separate powered nullifying variant. */
@EventBusSubscriber(modid = Witchery.MODID)
public final class BoltProjectile extends AbstractArrow {
    public enum Kind {
        WOODEN("ingredient_boltstake"),
        NULLIFYING("ingredient_boltantimagic"),
        POWERED_NULLIFYING("ingredient_boltantimagic"),
        HOLY("ingredient_boltholy"),
        SILVER("ingredient_boltstake");

        private static final Kind[] BY_LEGACY_ID = values();
        private final String recoveryItem;

        Kind(String recoveryItem) {
            this.recoveryItem = recoveryItem;
        }

        public ItemStack recover() {
            return new ItemStack(WitcheryItems.ALL.get(recoveryItem).get());
        }

        private static Kind byId(int id) {
            return id >= 0 && id < BY_LEGACY_ID.length ? BY_LEGACY_ID[id] : WOODEN;
        }
    }

    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(BoltProjectile.class, EntityDataSerializers.INT);

    public BoltProjectile(EntityType<? extends BoltProjectile> type, Level level) {
        super(type, level);
    }

    public BoltProjectile(Level level, LivingEntity owner, Kind kind, ItemStack weapon) {
        super(WitcheryEntities.BOLT.get(), owner, level, kind.recover(), weapon.isEmpty() ? null : weapon);
        setKind(kind);
        setBaseDamage(2.0);
    }

    public Kind kind() {
        return Kind.byId(entityData.get(KIND));
    }

    private void setKind(Kind kind) {
        entityData.set(KIND, kind.ordinal());
    }

    public static boolean isHolyTarget(LivingEntity target) {
        return target.is(EntityTypeTags.UNDEAD) || target instanceof Vampire
                || target instanceof Player player && Vampirism.isVampire(player) || WitchEffectEvents.isDemonic(target);
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        if (!level().isClientSide() && kind() == Kind.POWERED_NULLIFYING && hit.getEntity() instanceof LivingEntity living) {
            for (MobEffectInstance effect : List.copyOf(living.getActiveEffects())) {
                var type = effect.getEffect();
                if (!type.equals(MobEffects.POISON) && !type.equals(MobEffects.WITHER) && !type.equals(MobEffects.FIRE_RESISTANCE)) {
                    living.removeEffect(type);
                }
            }
            if (living instanceof Player player) Infusions.drain(player, 0.5F);
        }
        super.onHitEntity(hit);
    }

    /** Scale the final rolled projectile damage before armor and other reductions. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getSource().getDirectEntity() instanceof BoltProjectile bolt && bolt.kind() == Kind.HOLY
                && isHolyTarget(event.getEntity())) {
            event.setAmount((float) Math.floor(event.getAmount() * 1.5));
        }
    }

    @Override
    protected void doPostHurtEffects(LivingEntity target) {
        // Legacy bolts can land subsequent hits within the usual damage cooldown.
        if (!level().isClientSide()) target.invulnerableTime = 0;
    }

    @Override
    protected ItemStack getDefaultPickupItem() {
        return kind().recover();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(KIND, Kind.WOODEN.ordinal());
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("boltType", kind().ordinal());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        setKind(Kind.byId(input.getIntOr("boltType", Kind.WOODEN.ordinal())));
        super.readAdditionalSaveData(input);
    }
}
