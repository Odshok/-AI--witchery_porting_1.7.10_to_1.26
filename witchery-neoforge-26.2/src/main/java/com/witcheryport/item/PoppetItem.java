package com.witcheryport.item;

import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * A poppet (legacy ItemPoppet, one item per former metadata type). The bound creature is the taglock at index 1
 * ({@code bound_entity}); a vampiric poppet also holds a second one ({@code bound_target}). Poppets that are spent whole
 * when they save their owner have no durability; the others wear down from 1000 (legacy WITCDamage) and break at the end.
 */
public class PoppetItem extends Item {
    public static final int MAX_DAMAGE = 1000;

    /** The legacy poppet types, in metadata order. */
    public enum Type {
        UNBOUND("poppet", false, Rarity.COMMON),
        EARTH("poppet_protectearth", true, Rarity.UNCOMMON),
        WATER("poppet_protectwater", true, Rarity.UNCOMMON),
        FIRE("poppet_protectfire", true, Rarity.UNCOMMON),
        STARVATION("poppet_protectstarvation", true, Rarity.UNCOMMON),
        TOOL("poppet_protecttool", true, Rarity.UNCOMMON),
        DEATH("poppet_protectdeath", true, Rarity.RARE),
        ANTI_VOODOO("poppet_protectvoodoo", false, Rarity.UNCOMMON),
        VOODOO("poppet_voodoo", false, Rarity.UNCOMMON),
        VAMPIRIC("poppet_vampiric", false, Rarity.RARE),
        POPPET_PROTECTION("poppet_protectpoppet", false, Rarity.RARE),
        ARMOR("poppet_protectarmor", true, Rarity.UNCOMMON);

        public final String id;
        /** Spent whole when it works (legacy setDestroyOnUse); otherwise it takes damage. */
        public final boolean destroyOnUse;
        public final Rarity rarity;

        Type(String id, boolean destroyOnUse, Rarity rarity) {
            this.id = id;
            this.destroyOnUse = destroyOnUse;
            this.rarity = rarity;
        }

        /** The plain poppet is never used up, so only the poppets that wear down have durability. */
        public boolean hasDurability() {
            return !destroyOnUse && this != UNBOUND;
        }

        public static @Nullable Type byId(String id) {
            for (Type type : values()) {
                if (type.id.equals(id)) {
                    return type;
                }
            }
            return null;
        }
    }

    private final Type type;

    public PoppetItem(Type type, Properties properties) {
        super(configure(type, properties));
        this.type = type;
    }

    private static Properties configure(Type type, Properties properties) {
        properties = type.hasDurability() ? properties.durability(MAX_DAMAGE).setNoCombineRepair() : properties.stacksTo(1);
        return properties.rarity(type.rarity);
    }

    public Type getType() {
        return type;
    }

    /** The poppet type of a stack, or null when it is not a poppet. */
    public static @Nullable Type typeOf(ItemStack stack) {
        return stack.getItem() instanceof PoppetItem poppet ? poppet.type : null;
    }

    public static boolean is(ItemStack stack, Type type) {
        return typeOf(stack) == type;
    }

    /**
     * Spends the poppet once it has worked (legacy PoppetType.applyDamageOnUse): a poppet that is used up whole is
     * removed, any other takes {@code damage} and breaks at {@link #MAX_DAMAGE}. Returns true when the stack is gone.
     */
    public static boolean spend(ItemStack stack, int damage) {
        Type type = typeOf(stack);
        if (type == null) {
            return false;
        }
        if (type.destroyOnUse || !stack.isDamageableItem()) {
            stack.shrink(1);
            return true;
        }
        return addDamage(stack, damage);
    }

    /** Wears the poppet down by {@code damage}; at {@link #MAX_DAMAGE} it breaks. Returns true when the stack is gone. */
    public static boolean addDamage(ItemStack stack, int damage) {
        if (!stack.isDamageableItem()) {
            return false;
        }
        int total = Math.min(stack.getDamageValue() + damage, stack.getMaxDamage());
        stack.setDamageValue(total);
        if (total >= stack.getMaxDamage()) {
            stack.shrink(1);
            return true;
        }
        return false;
    }

    // ---- the voodoo poppet (legacy ItemPoppet.onItemRightClick / onPlayerStoppedUsing / onUpdate) ----

    /** Wear of one voodoo push or needle prick. */
    public static final int VOODOO_USE_DAMAGE = 10;
    public static final net.minecraft.resources.ResourceKey<net.minecraft.world.damagesource.DamageType> POPPET_DAMAGE = net.minecraft.resources.ResourceKey.create(
            net.minecraft.core.registries.Registries.DAMAGE_TYPE, net.minecraft.resources.Identifier.fromNamespaceAndPath(com.witcheryport.Witchery.MODID, "poppet"));

    @Override
    public net.minecraft.world.InteractionResult use(net.minecraft.world.level.Level level, net.minecraft.world.entity.player.Player player,
            net.minecraft.world.InteractionHand hand) {
        if (type == Type.VOODOO) {
            player.startUsingItem(hand);
            return net.minecraft.world.InteractionResult.CONSUME;
        }
        return super.use(level, player, hand);
    }

    @Override
    public int getUseDuration(ItemStack stack, net.minecraft.world.entity.LivingEntity user) {
        return type == Type.VOODOO ? 80 : 0;
    }

    @Override
    public net.minecraft.world.item.ItemUseAnimation getUseAnimation(ItemStack stack) {
        return type == Type.VOODOO ? net.minecraft.world.item.ItemUseAnimation.BOW : super.getUseAnimation(stack);
    }

    /**
     * Letting go of a drawn voodoo poppet. Looking at lava sets the bound creature on fire for 10 seconds and burns the
     * poppet; otherwise it is pushed the way the user looks, the harder the longer the poppet was drawn (whole seconds);
     * sneaking with a bone needle (or in creative) pricks it for half a heart that armour does not stop instead.
     * Anti-voodoo poppets of the victim turn every one of these away. DEVIATION: the legacy mod checked the user's hunter
     * clothes for magic protection here; the victim's are checked, as for drowning.
     */
    @Override
    public boolean releaseUsing(ItemStack stack, net.minecraft.world.level.Level level, net.minecraft.world.entity.LivingEntity entity, int remainingTime) {
        if (type != Type.VOODOO || !(level instanceof net.minecraft.server.level.ServerLevel server)
                || !(entity instanceof net.minecraft.world.entity.player.Player player)) {
            return false;
        }
        net.minecraft.world.entity.LivingEntity target = Taglocks.find(server.getServer(), stack, 1);
        if (target == null) {
            return false;
        }
        com.witcheryport.entity.WitchHunter.blackMagicPerformed(player);
        net.minecraft.world.phys.BlockHitResult hit = getPlayerPOVHitResult(level, player, net.minecraft.world.level.ClipContext.Fluid.ANY);
        if (hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && level.getFluidState(hit.getBlockPos()).is(net.minecraft.tags.FluidTags.LAVA)) {
            if (!blocked(player, stack, target)) {
                target.igniteForSeconds(10.0F);
            }
            addDamage(stack, MAX_DAMAGE);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), net.minecraft.sounds.SoundEvents.FIRE_EXTINGUISH,
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.4F, 2.0F + level.getRandom().nextFloat() * 0.4F);
            return true;
        }
        if (!player.isShiftKeyDown()) {
            if (!blocked(player, stack, target)) {
                int seconds = (getUseDuration(stack, player) - remainingTime) / 20;
                net.minecraft.world.phys.Vec3 look = player.getLookAngle();
                target.setDeltaMovement(look.x * 0.9 * seconds, look.y * 0.3 * seconds, look.z * 0.9 * seconds);
                target.hurtMarked = true;
                addDamage(stack, VOODOO_USE_DAMAGE);
            }
            return true;
        }
        boolean creative = player.getAbilities().instabuild;
        int needle = creative ? -1 : findBoneNeedle(player);
        if ((creative || needle >= 0) && !com.witcheryport.poppet.Poppets.voodooProtection(player, stack, target, 1)) {
            target.hurtServer((net.minecraft.server.level.ServerLevel) target.level(), poppetDamage(target.level(), player), 0.5F);
            if (!creative) {
                player.getInventory().getItem(needle).shrink(1);
                addDamage(stack, VOODOO_USE_DAMAGE);
            }
        }
        return true;
    }

    private static boolean blocked(net.minecraft.world.entity.player.Player player, ItemStack stack, net.minecraft.world.entity.LivingEntity target) {
        return com.witcheryport.poppet.Poppets.hunterMagicProtection(target) || com.witcheryport.poppet.Poppets.voodooProtection(player, stack, target, 1);
    }

    private static int findBoneNeedle(net.minecraft.world.entity.player.Player player) {
        net.minecraft.world.item.Item needle = com.witcheryport.registry.WitcheryItems.ALL.get("ingredient_boneneedle").get();
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).is(needle)) {
                return slot;
            }
        }
        return -1;
    }

    /** A prick of the voodoo needle: magic from the user that armour does not stop (legacy PoppetDamageSource). */
    public static net.minecraft.world.damagesource.DamageSource poppetDamage(net.minecraft.world.level.Level level, net.minecraft.world.entity.Entity user) {
        return new net.minecraft.world.damagesource.DamageSource(
                level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE).getOrThrow(POPPET_DAMAGE), user);
    }

    /** A voodoo poppet in the hands of someone drowning drowns its creature too. */
    @Override
    public void inventoryTick(ItemStack stack, net.minecraft.server.level.ServerLevel level, net.minecraft.world.entity.Entity owner,
            net.minecraft.world.entity.@Nullable EquipmentSlot slot) {
        if (type == Type.VOODOO && owner.isEyeInFluid(net.minecraft.tags.FluidTags.WATER) && owner.getAirSupply() <= 0) {
            drown(level, stack, owner);
        }
    }

    /** The drowning of the voodoo poppet's creature (legacy onUpdate): bubbles around it and one point of drowning. */
    public static void drown(net.minecraft.server.level.ServerLevel level, ItemStack stack, net.minecraft.world.entity.Entity holder) {
        net.minecraft.world.entity.LivingEntity target = Taglocks.find(level.getServer(), stack, 1);
        net.minecraft.world.entity.player.Player player = holder instanceof net.minecraft.world.entity.player.Player p ? p : null;
        if (target == null || !target.isAlive()) {
            return;
        }
        boolean protectedByClothes = com.witcheryport.poppet.Poppets.hunterMagicProtection(target);
        if (!protectedByClothes && com.witcheryport.poppet.Poppets.voodooProtection(player, stack, target, 1)) {
            return;
        }
        com.witcheryport.entity.WitchHunter.blackMagicPerformed(player);
        boolean invulnerable = target instanceof net.minecraft.world.entity.player.Player p && p.getAbilities().invulnerable;
        if (!protectedByClothes && !target.canBreatheUnderwater()
                && !target.hasEffect(net.minecraft.world.effect.MobEffects.WATER_BREATHING) && !invulnerable
                && target.level() instanceof net.minecraft.server.level.ServerLevel targetLevel) {
            targetLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.BUBBLE, target.getX(), target.getY() + target.getBbHeight() / 2, target.getZ(),
                    8, 0.5, 0.5, 0.5, 0.0);
            target.hurtServer(targetLevel, targetLevel.damageSources().drown(), 1.0F);
        }
        target.clearFire();
    }

    /** The name with the bound creature: "Voodoo Poppet (Steve)", a vampiric one "(A -> B)" (legacy getItemStackDisplayName). */
    @Override
    public Component getName(ItemStack stack) {
        Component base = super.getName(stack);
        String source = Taglocks.name(stack, 1);
        if (type == Type.VAMPIRIC) {
            String target = Taglocks.name(stack, 2);
            if (source.isEmpty() && target.isEmpty()) {
                return base;
            }
            return Component.empty().append(base).append(" (" + or(source) + " -> " + or(target) + ")");
        }
        return source.isEmpty() ? base : Component.empty().append(base).append(" (" + source + ")");
    }

    private static String or(String name) {
        return name.isEmpty() ? "??" : name;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
        builder.accept(bindingLine(stack, type == Type.VAMPIRIC));
    }

    /** "Bound to: Steve" (a vampiric poppet "Steve -> Pig") or "Unbound" (legacy addInformation). */
    static Component bindingLine(ItemStack stack, boolean two) {
        String source = Taglocks.name(stack, 1);
        String target = two ? Taglocks.name(stack, 2) : "";
        if (source.isEmpty() && target.isEmpty()) {
            return Component.translatable("witchery.taglock.unbound");
        }
        return Component.translatable("witchery.taglock.boundto", two ? or(source) + " -> " + or(target) : source);
    }
}
