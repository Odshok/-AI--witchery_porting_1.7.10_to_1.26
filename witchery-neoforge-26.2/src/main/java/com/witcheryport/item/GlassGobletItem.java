package com.witcheryport.item;

import com.witcheryport.entity.Follower;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryEffects;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.vampire.CoffinBlock;
import com.witcheryport.vampire.Vampirism;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The glass goblet. The birth of a vampire: kill a chicken with a boline over the ritual (a skull in a ring of string with
 * red dust, torches at the corners, all under the open night sky) while a goblet is in your hotbar to fill it with chicken
 * blood, then use the goblet on the skull to call Elle, who leads to the lava of the nether to meet Lilith. A level 9 vampire
 * fills a goblet with their own blood (125 blood power), and drinking a goblet of vampire blood turns a mortal into a vampire.
 * A level 9 vampire can also turn a drained, transfixed villager next to a coffin into a vampire with their own goblet,
 * which raises them to level 10.
 */
public class GlassGobletItem extends Item {
    public static final String CHICKEN = "chicken";
    public static final String LILITH = "Lilith";

    private static final int[][] STRING_RING = {{0, -3}, {1, -3}, {2, -3}, {2, -2}, {3, -2}, {3, -1}, {3, 0}, {3, 1}, {3, 2}, {2, 2},
        {2, 3}, {1, 3}, {0, 3}, {-1, 3}, {-2, 3}, {-2, 2}, {-3, 2}, {-3, 1}, {-3, 0}};

    public GlassGobletItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static boolean hasBlood(ItemStack stack) {
        return stack.has(WitcheryComponents.BLOOD_OWNER.get());
    }

    public static String bloodOwner(ItemStack stack) {
        String owner = stack.get(WitcheryComponents.BLOOD_OWNER.get());
        return owner == null ? "" : owner;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
            Vec3 eye = player.getEyePosition();
            BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(player.getLookAngle().scale(2.0)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
            if (hit.getType() == HitResult.Type.BLOCK && level.getBlockState(hit.getBlockPos()).is(Blocks.SKELETON_SKULL)) {
                if (com.witcheryport.Config.ALLOW_VAMPIRE_RITUAL.get()
                        && bloodOwner(stack).equals(CHICKEN) && level.dimension() == Level.OVERWORLD && isRitual(level, hit.getBlockPos()) && level.canSeeSky(hit.getBlockPos())
                        && !level.isBrightOutside() && !elleNear(serverLevel, hit.getBlockPos(), 32)) {
                    summonElle(serverLevel, serverPlayer, hit.getBlockPos());
                    stack.remove(WitcheryComponents.BLOOD_OWNER.get());
                } else {
                    message(serverPlayer, "item.witchery.glassgoblet.seemswrong");
                }
                return InteractionResult.SUCCESS;
            }
        }
        if (hasBlood(stack)) {
            player.startUsingItem(hand);
            return InteractionResult.CONSUME;
        }
        if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
            if (Vampirism.level(player) >= 9) {
                if (Vampirism.spendBlood(player, 125, true)) {
                    stack.set(WitcheryComponents.BLOOD_OWNER.get(), player.getGameProfile().name());
                    serverLevel.sendParticles(new DustParticleOptions(0xAA0000, 1.0F), player.getX(), player.getY() + player.getBbHeight() * 0.85, player.getZ(), 12, 0.3, 0.1, 0.3, 0.0);
                    serverLevel.playSound(null, player.blockPosition(), SoundEvents.GENERIC_DRINK.value(), SoundSource.PLAYERS, 0.8F, 0.8F);
                } else {
                    message(serverPlayer, "item.witchery.glassgoblet.notenoughblood");
                }
            } else {
                message(serverPlayer, Vampirism.isVampire(player) ? "item.witchery.glassgoblet.nothighenoughlevel" : "item.witchery.glassgoblet.nothinghappens");
            }
        }
        return InteractionResult.SUCCESS;
    }

    private static void summonElle(ServerLevel level, ServerPlayer player, BlockPos skull) {
        var bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
        if (bolt != null) {
            bolt.snapTo(skull.getX() + 0.5, skull.getY() + 0.05, skull.getZ() + 0.5);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
        level.removeBlock(skull, false);
        Follower follower = WitcheryEntities.FOLLOWER.get().create(level, EntitySpawnReason.TRIGGERED);
        if (follower != null) {
            follower.setFollowerType(0);
            follower.setPersistenceRequired();
            follower.snapTo(skull.getX() + 0.5, skull.getY() + 1.05, skull.getZ() + 0.5);
            follower.tame(player);
            level.addFreshEntity(follower);
        }
        level.sendParticles(new DustParticleOptions(0xAA0000, 1.0F), skull.getX() + 0.5, skull.getY() + 1.05, skull.getZ() + 0.5, 30, 0.5, 1.0, 0.5, 0.0);
        player.sendSystemMessage(Component.translatable("item.witchery.glassgoblet.lilithquest").withStyle(ChatFormatting.RED));
    }

    private static boolean elleNear(ServerLevel level, BlockPos pos, double range) {
        return !level.getEntitiesOfClass(Follower.class, new AABB(pos).inflate(range), f -> f.getFollowerType() == 0).isEmpty();
    }

    /** The place of the birth ritual: a skull, a broken ring of string, red dust around it, torches at the corners and a clear floor and sky-space. */
    public static boolean isRitual(Level level, BlockPos skull) {
        if (!level.getBlockState(skull).is(Blocks.SKELETON_SKULL)) {
            return false;
        }
        for (int[] offset : STRING_RING) {
            if (!level.getBlockState(skull.offset(offset[0], 0, offset[1])).is(Blocks.TRIPWIRE)) {
                return false;
            }
        }
        for (int dx = -3; dx <= 3; dx += 6) {
            for (int dz = -3; dz <= 3; dz += 6) {
                if (!level.getBlockState(skull.offset(dx, 0, dz)).is(Blocks.TORCH)) {
                    return false;
                }
            }
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if ((dx != 0 || dz != 0) && !level.getBlockState(skull.offset(dx, 0, dz)).is(Blocks.REDSTONE_WIRE)) {
                    return false;
                }
            }
        }
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                BlockPos floor = skull.offset(dx, -1, dz);
                if (!level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP) || !level.getBlockState(skull.offset(dx, 1, dz)).isAir()
                        || !level.getBlockState(skull.offset(dx, 2, dz)).isAir()) {
                    return false;
                }
            }
        }
        return true;
    }

    /** A chicken killed with a boline in the ritual fills a goblet from the hotbar with chicken blood. */
    public static void collectChickenBlood(ServerPlayer player, LivingEntity chicken) {
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.getItem() instanceof GlassGobletItem && !hasBlood(stack)) {
                BlockPos at = chicken.blockPosition();
                for (BlockPos pos : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
                    if (isRitual(player.level(), pos)) {
                        stack.set(WitcheryComponents.BLOOD_OWNER.get(), CHICKEN);
                        player.level().sendParticles(new DustParticleOptions(0xAA0000, 1.0F), chicken.getX(), chicken.getY() + chicken.getBbHeight() * 0.85, chicken.getZ(),
                                10, 0.3, 0.2, 0.3, 0.0);
                        return;
                    }
                }
                return;
            }
        }
    }

    /** Level 9 vampires' last step: a transfixed, drained villager beside a coffin becomes a vampire; the goblet is spent. */
    public static boolean tryConvertToVampire(ServerPlayer player, LivingEntity target, ItemStack goblet) {
        ServerLevel level = player.level();
        var paralysed = target.getEffect(WitcheryEffects.ALL.get("paralysed"));
        BlockPos home;
        if (paralysed == null || paralysed.getAmplifier() < 5) {
            message(player, "item.witchery.glassgoblet.targetnottransfixed");
        } else if (Vampirism.villagerBlood(target) != 0) {
            message(player, "item.witchery.glassgoblet.targetnotdrained");
        } else if ((home = CoffinBlock.findHome(level, target.blockPosition(), 4)) == null) {
            message(player, "item.witchery.glassgoblet.nocoffinnear");
        } else {
            var vampire = WitcheryEntities.VAMPIRE.get().create(level, EntitySpawnReason.TRIGGERED);
            if (vampire != null) {
                vampire.setPersistenceRequired();
                vampire.setCoffin(home);
                vampire.snapTo(target.getX(), target.getY(), target.getZ(), target.getYRot(), target.getXRot());
                if (!level.addFreshEntity(vampire)) return false;
                target.discard();
                level.playSound(null, vampire.blockPosition(), SoundEvents.ZOMBIE_VILLAGER_CONVERTED, SoundSource.HOSTILE, 1.0F, 1.0F);
                if (Vampirism.level(player) == 9 && Vampirism.canLevelUp(player) && bloodOwner(goblet).equals(player.getGameProfile().name())) {
                    Vampirism.levelUp(player);
                }
                level.sendParticles(new DustParticleOptions(0xAA0000, 1.0F), vampire.getX(), vampire.getY() + 1, vampire.getZ(), 16, 0.4, 0.8, 0.4, 0.0);
                goblet.remove(WitcheryComponents.BLOOD_OWNER.get());
                return true;
            }
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_SNARE.value(), SoundSource.PLAYERS, 0.5F, 1.0F);
        return false;
    }

    private static void message(ServerPlayer player, String key) {
        player.sendSystemMessage(Component.translatable(key).withStyle(ChatFormatting.RED), true);
        player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_SNARE.value(), SoundSource.PLAYERS, 0.5F, 1.0F);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return hasBlood(stack) ? 32 : 0;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return hasBlood(stack) ? ItemUseAnimation.DRINK : ItemUseAnimation.NONE;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        if (level instanceof ServerLevel serverLevel && user instanceof ServerPlayer player && hasBlood(stack)) {
            serverLevel.playSound(null, player.blockPosition(), SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, 0.5F, 1.0F);
            if (!Vampirism.isVampire(player) && !bloodOwner(stack).equals(CHICKEN)) {
                if (Vampirism.blood(player) == 0) {
                    Vampirism.setLevel(player, 1);
                    serverLevel.sendParticles(ParticleTypes.SMOKE, player.getX(), player.getY() + 1.5, player.getZ(), 30, 0.4, 0.6, 0.4, 0.02);
                } else if (Vampirism.isInSunlight(player)) {
                    player.igniteForSeconds(5.0F);
                } else {
                    player.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 600, 0));
                    player.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 600, 1));
                }
            }
            stack.remove(WitcheryComponents.BLOOD_OWNER.get());
        }
        return stack;
    }
}
