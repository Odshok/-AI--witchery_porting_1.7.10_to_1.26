package com.witcheryport.entity;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryItems;
import java.util.ArrayList;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import org.jspecify.annotations.Nullable;

/** Legacy goblin harvests use the standard break permission and drop hooks with a dedicated fake player. */
@EventBusSubscriber(modid = Witchery.MODID)
final class GoblinMining {
    private static final GameProfile NORMAL_MINER = new GameProfile(UUID.fromString("ab06acb0-0cdb-11e4-9191-0800200c9a66"), "[Minecraft]");
    private static final GameProfile KOBOLDITE_MINER = new GameProfile(UUID.fromString("24818ae0-0cde-11e4-9191-0800200c9a66"), "[Minecraft]");
    private static final TagKey<Block> DIGGABLE = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(Witchery.MODID,"goblin_diggable"));
    private static final ThreadLocal<Harvest> ACTIVE = new ThreadLocal<>();

    private GoblinMining() {}

    static boolean hasPickaxe(Goblin goblin) {
        return goblin.isAlive() && !goblin.isBaby() && goblin.isLeashed() && !goblin.isTrading()
                && goblin.getMainHandItem().is(ItemTags.PICKAXES);
    }

    static boolean isKoboldite(ItemStack stack) {
        return stack.is(WitcheryItems.ALL.get("kobolditepickaxe").get());
    }

    static boolean mineable(Goblin goblin, BlockPos pos, BlockState state) {
        if (!hasPickaxe(goblin) || !goblin.level().hasChunkAt(pos) || !goblin.level().isInWorldBounds(pos)
                || !state.is(DIGGABLE) || state.hasBlockEntity() || state.getDestroySpeed(goblin.level(), pos) < 0) return false;
        return !state.requiresCorrectToolForDrops() || goblin.getMainHandItem().isCorrectToolForDrops(state);
    }

    static boolean inReach(Goblin goblin, BlockPos pos) {
        return goblin.distanceToSqr(Vec3.atCenterOf(pos)) <= 6.25;
    }

    static @Nullable BlockHitResult clip(Goblin goblin, Vec3 end) {
        Vec3 start = goblin.getEyePosition();
        BlockPos a = BlockPos.containing(start), b = BlockPos.containing(end);
        BlockPos min = new BlockPos(Math.min(a.getX(),b.getX()), Math.min(a.getY(),b.getY()), Math.min(a.getZ(),b.getZ()));
        BlockPos max = new BlockPos(Math.max(a.getX(),b.getX()), Math.max(a.getY(),b.getY()), Math.max(a.getZ(),b.getZ()));
        if (!goblin.level().hasChunksAt(min,max)) return null;
        BlockHitResult hit = goblin.level().clip(new ClipContext(start,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,goblin));
        return hit.getType()==HitResult.Type.BLOCK ? hit : null;
    }

    static boolean visible(Goblin goblin, BlockPos pos) {
        BlockHitResult hit = clip(goblin,Vec3.atCenterOf(pos));
        return hit!=null && hit.getBlockPos().equals(pos);
    }

    /** The tool is copied for the normal loot context; original goblin work did not wear its tool. */
    static boolean harvest(Goblin goblin, BlockPos pos, BlockState expected, RandomSource random) {
        if (!(goblin.level() instanceof ServerLevel level) || ACTIVE.get()!=null || !ready(goblin,pos,expected)
                || !EventHooks.canEntityGrief(level,goblin)) return false;
        ItemStack held = goblin.getMainHandItem().copy();
        boolean koboldite = isKoboldite(held);
        FakePlayer miner = FakePlayerFactory.get(level,koboldite ? KOBOLDITE_MINER : NORMAL_MINER);
        ItemStack previous = miner.getMainHandItem();
        miner.setItemInHand(InteractionHand.MAIN_HAND,held.copy());
        miner.snapTo(goblin.position(),goblin.getYRot(),goblin.getXRot());
        try {
            if (!permitted(level,miner,pos,expected)) return false;
            if (CommonHooks.fireBlockBreak(level,miner.gameMode.getGameModeForPlayer(),miner,pos,expected).isCanceled()
                    || !ready(goblin,pos,expected) || !ItemStack.matches(held,goblin.getMainHandItem())
                    || !ItemStack.matches(held,miner.getMainHandItem()) || !permitted(level,miner,pos,expected)
                    || !EventHooks.canEntityGrief(level,goblin)) return false;
            Block block = expected.getBlock();
            // Mirror the normal block lifecycle after the single break event, without mining-tool wear.
            ACTIVE.set(new Harvest(level,miner,pos,koboldite,random));
            BlockState adjusted = block.playerWillDestroy(level,pos,expected,miner);
            if (!adjusted.onDestroyedByPlayer(level,pos,miner,held.copy(),true,level.getFluidState(pos))) return false;
            block.destroy(level,pos,adjusted);
            block.playerDestroy(level,miner,pos,adjusted,null,held.copy());
            return true;
        } finally {
            ACTIVE.remove();
            miner.setItemInHand(InteractionHand.MAIN_HAND,previous);
        }
    }

    private static boolean ready(Goblin goblin, BlockPos pos, BlockState expected) {
        return mineable(goblin,pos,expected) && goblin.level().getBlockState(pos)==expected
                && inReach(goblin,pos) && visible(goblin,pos);
    }

    private static boolean permitted(ServerLevel level, FakePlayer miner, BlockPos pos, BlockState state) {
        return miner.mayBuild() && level.mayInteract(miner,pos) && !miner.blockActionRestricted(level,pos,miner.gameMode.getGameModeForPlayer())
                && state.canHarvestBlock(level,pos,miner) && miner.getMainHandItem().canDestroyBlock(state,level,pos,miner);
    }

    /** This handler cannot affect ordinary players, other fake players, or a nested break at a different position. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void drops(BlockDropsEvent event) {
        Harvest harvest = ACTIVE.get();
        if (harvest==null || harvest.handled || event.isCanceled() || event.getBreaker()!=harvest.miner
                || event.getLevel()!=harvest.level || !event.getPos().equals(harvest.pos)) return;
        harvest.handled = true;
        boolean oreBlock = event.getState().is(Tags.Blocks.ORES);
        boolean ore = oreBlock;
        var result = new ArrayList<ItemEntity>();
        for (ItemEntity entity : event.getDrops()) {
            ItemStack stack = entity.getItem();
            boolean oreDrop = stack.is(Tags.Items.ORES) || stack.is(Tags.Items.RAW_MATERIALS);
            ore |= oreDrop;
            ItemStack smelted = ItemStack.EMPTY;
            if (harvest.koboldite && (oreBlock || oreDrop)) {
                var input = new SingleRecipeInput(stack.copyWithCount(1));
                smelted = harvest.level.recipeAccess().getRecipeFor(RecipeType.SMELTING,input,harvest.level)
                        .map(recipe -> recipe.value().assemble(input)).orElse(ItemStack.EMPTY);
            }
            if (!smelted.isEmpty() && harvest.random.nextDouble()<0.5) {
                int multiplier = harvest.random.nextDouble()<0.25 ? 3 : 2;
                int remaining = smelted.getCount()*stack.getCount()*multiplier;
                while (remaining>0) {
                    int count = Math.min(remaining,smelted.getMaxStackSize());
                    result.add(drop(harvest.level,entity.position(),smelted.copyWithCount(count)));
                    remaining -= count;
                }
            } else result.add(entity);
        }
        double chance = ore ? (harvest.koboldite ? 0.08 : 0.05) : (harvest.koboldite ? 0.02 : 0.01);
        if (harvest.random.nextDouble()<chance) {
            result.add(drop(harvest.level,Vec3.atCenterOf(harvest.pos),new ItemStack(WitcheryItems.ALL.get("ingredient_kobolditedust").get())));
        }
        event.getDrops().clear();
        event.getDrops().addAll(result);
    }

    private static ItemEntity drop(ServerLevel level, Vec3 spot, ItemStack stack) {
        ItemEntity entity = new ItemEntity(level,spot.x,spot.y,spot.z,stack);
        entity.setDefaultPickUpDelay();
        return entity;
    }

    private static final class Harvest {
        final ServerLevel level;
        final FakePlayer miner;
        final BlockPos pos;
        final boolean koboldite;
        final RandomSource random;
        boolean handled;

        Harvest(ServerLevel level, FakePlayer miner, BlockPos pos, boolean koboldite, RandomSource random) {
            this.level=level;
            this.miner=miner;
            this.pos=pos;
            this.koboldite=koboldite;
            this.random=random;
        }
    }
}
