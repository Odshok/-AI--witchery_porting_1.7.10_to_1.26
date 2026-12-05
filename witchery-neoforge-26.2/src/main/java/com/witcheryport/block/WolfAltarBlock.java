package com.witcheryport.block;

import com.mojang.serialization.MapCodec;
import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.werewolf.WerewolfPlayer;
import com.witcheryport.werewolf.WolfTrials;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The statue that grants wolf trials and trades gold for Moon Charms. */
public final class WolfAltarBlock extends FacingBlock {
    private static final MapCodec<WolfAltarBlock> CODEC = simpleCodec(WolfAltarBlock::new);
    private static final SoundEvent LORD = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Witchery.MODID, "mob.wolfman.lord"));
    private static final VoxelShape SHAPE = box(0, 0, 0, 16, 32, 16);
    private static final int CHARM_PRICE = 3;

    public WolfAltarBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (player instanceof ServerPlayer visitor) {
            visit(visitor, state, pos, stack);
        }
        return InteractionResult.SUCCESS_SERVER;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return useItemOn(ItemStack.EMPTY, state, level, pos, player, InteractionHand.MAIN_HAND, hit);
    }

    private static void visit(ServerPlayer player, BlockState state, BlockPos pos, ItemStack held) {
        ServerLevel level = player.level();
        int rank = WerewolfPlayer.level(player);
        var reward = Vec3.atBottomCenterOf(pos.relative(state.getValue(FACING))).add(0, 1.1, 0);
        player.connection.send(new ClientboundSoundPacket(Holder.direct(LORD), SoundSource.BLOCKS,
                player.getX(), player.getY(), player.getZ(), 1.0F, 1.0F, level.getRandom().nextLong()));
        boolean gold = held.is(Items.GOLD_INGOT);
        if (rank >= 1 && gold && held.getCount() >= CHARM_PRICE) {
            if (!drop(level, reward, "mooncharm")) return;
            held.shrink(CHARM_PRICE);
            if (rank == 1) {
                complete(player, reward, rank);
            } else {
                tell(player, "mooncharmcrafted");
                celebrate(level, reward, SoundEvents.EXPERIENCE_ORB_PICKUP);
            }
            return;
        }
        switch (rank) {
            case 0 -> {
                player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 1200));
                tell(player, "notworthy");
            }
            case 1 -> offer(player, reward, held, rank, CHARM_PRICE, gold);
            case 2 -> offer(player, reward, held, rank, 30,
                    held.is(Items.MUTTON) || held.is(WitcheryItems.ALL.get("ingredient_muttonraw").get()));
            case 3 -> offer(player, reward, held, rank, 10, held.is(WitcheryItems.ALL.get("ingredient_dogtongue").get()));
            case 4, 5, 6, 7, 8, 9 -> trial(player, reward, rank);
            case 10 -> tell(player, "level10complete");
        }
    }

    private static void offer(ServerPlayer player, Vec3 reward, ItemStack held, int rank, int cost, boolean matches) {
        if (!matches) {
            tell(player, key(rank, "begin"), cost);
        } else if (held.getCount() < cost) {
            tell(player, key(rank, "progress"), cost, cost - held.getCount());
        } else {
            held.shrink(cost);
            complete(player, reward, rank);
        }
    }

    private static void trial(ServerPlayer player, Vec3 reward, int rank) {
        var progress = WerewolfPlayer.get(player).trial();
        int required = WolfTrials.required(rank);
        if (!progress.started()) {
            if (rank == 4) {
                if (!drop(player.level(), reward, "hornofthehunt")) return;
                celebrate(player.level(), reward, SoundEvents.FIRE_EXTINGUISH);
            }
            WolfTrials.start(player);
            tell(player, key(rank, "begin"), required);
        } else if (progress.count() >= required) {
            complete(player, reward, rank);
        } else {
            tell(player, key(rank, "progress"), required, required - progress.count());
        }
    }

    private static void complete(ServerPlayer player, Vec3 reward, int rank) {
        WerewolfPlayer.setLevel(player, rank + 1);
        tell(player, key(rank, "complete"));
        celebrate(player.level(), reward, SoundEvents.PLAYER_LEVELUP);
    }

    private static boolean drop(ServerLevel level, Vec3 pos, String item) {
        var drop = new ItemEntity(level, pos.x, pos.y, pos.z, new ItemStack(WitcheryItems.ALL.get(item).get()), 0, 0, 0);
        return level.addFreshEntity(drop);
    }

    private static void celebrate(ServerLevel level, Vec3 pos, SoundEvent sound) {
        level.sendParticles(DustParticleOptions.REDSTONE, pos.x, pos.y, pos.z, 16, 0.2, 0.2, 0.2, 0.0);
        level.playSound(null, BlockPos.containing(pos), sound, SoundSource.BLOCKS, 1.0F, 1.0F);
    }

    private static String key(int currentRank, String phase) {
        return "level" + (currentRank + 1) + phase;
    }

    private static void tell(ServerPlayer player, String key, Object... args) {
        player.sendSystemMessage(Component.translatable("witchery.werewolf." + key, args).withStyle(ChatFormatting.GOLD));
    }
}
