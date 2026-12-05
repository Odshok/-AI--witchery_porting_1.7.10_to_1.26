package com.witcheryport.block;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryEffects;
import com.witcheryport.registry.WitcheryEntities;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = Witchery.MODID)
public final class TrapSelfTest {
    private static final List<Run> RUNS = new ArrayList<>();

    private TrapSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 24);
        AABB area = AABB.encapsulatingFullBlocks(at.offset(-2, -1, -2), at.offset(4, 2, 2));
        if (!level.hasChunksAt(at.offset(-2, 0, -2), at.offset(4, 0, 2))
                || !level.isPositionEntityTicking(at) || !level.isPositionEntityTicking(at.east(4))
                || occupied(level, at) || !level.getEntities(null, area).isEmpty()
                || RUNS.stream().anyMatch(run -> run.level == level && run.area.intersects(area))) {
            source.sendFailure(Component.literal("Trap self-test needs empty, ticking sky at " + at.toShortString()));
            return 0;
        }
        Run run = new Run(source, level, at, area, new FakePlayer(level, new GameProfile(UUID.randomUUID(), "TrapTest")));
        try {
            for (int x = -1; x <= 3; x++) level.setBlockAndUpdate(at.offset(x, -1, 0), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(at, run.bear.defaultBlockState());
            level.setBlockAndUpdate(at.east(3), run.wolf.defaultBlockState());
            var sheep = EntityTypes.SHEEP.create(level, EntitySpawnReason.COMMAND);
            var stranger = WitcheryEntities.WOLFMAN.get().create(level, EntitySpawnReason.COMMAND);
            check(sheep != null && stranger != null, "test animals could be created");
            run.sheep = sheep;
            run.stranger = stranger;
            for (var mob : List.of(sheep, stranger)) {
                mob.setNoAi(true);
                mob.setNoGravity(true);
                mob.setPersistenceRequired();
            }
            sheep.snapTo(Vec3.atBottomCenterOf(at));
            stranger.snapTo(Vec3.atBottomCenterOf(at.east(3)));
            check(level.addFreshEntity(sheep) && level.addFreshEntity(stranger), "test animals enter the area");
            check(run.closed(at) && run.closed(at.east(3)), "both traps start closed");
            run.click(at);
            run.click(at.east(3));
            run.click(at.east(3));
            check(!run.closed(at) && run.closed(at.east(3)), "right click toggles each trap");
            run.click(at.east(3));
            RUNS.add(run);
            source.sendSuccess(() -> Component.literal("Trap self-test scheduled"), false);
            return 1;
        } catch (RuntimeException error) {
            run.fail(error);
            run.cleanup();
            return 0;
        }
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        RUNS.removeIf(run -> {
            if (run.level.getServer() != event.getServer()) return false;
            try {
                return run.advance();
            } catch (RuntimeException error) {
                run.fail(error);
                run.cleanup();
                return true;
            }
        });
    }

    private static final class Run {
        private final CommandSourceStack source;
        private final ServerLevel level;
        private final BlockPos at;
        private final AABB area;
        private final FakePlayer user;
        private final TrapBlock bear = (TrapBlock) WitcheryBlocks.ALL.get("beartrap").get();
        private final TrapBlock wolf = (TrapBlock) WitcheryBlocks.ALL.get("wolftrap").get();
        private LivingEntity sheep;
        private LivingEntity stranger;
        private int ticks;
        private float healthAfterCatch;

        Run(CommandSourceStack source, ServerLevel level, BlockPos at, AABB area, FakePlayer user) {
            this.source = source;
            this.level = level;
            this.at = at;
            this.area = area;
            this.user = user;
        }

        private boolean advance() {
            ticks++;
            var paralysis = WitcheryEffects.ALL.get("paralysed");
            if (ticks <= 20) check(!closed(at) && sheep.getHealth() == sheep.getMaxHealth(), "the arming delay prevents immediate damage");
            if (ticks == 24) {
                var effect = sheep.getEffect(paralysis);
                check(closed(at) && sheep.getHealth() == sheep.getMaxHealth() - 4
                        && effect != null && effect.getAmplifier() == 2 && effect.getDuration() >= 595,
                        "standing on an armed beartrap closes it and inflicts four damage and thirty seconds of paralysis");
                check(!closed(at.east(3)) && stranger.getHealth() == stranger.getMaxHealth() && !stranger.hasEffect(paralysis),
                        "a wolfman unrelated to this wolftrap cannot spring it");
                healthAfterCatch = sheep.getHealth();
            }
            if (ticks == 47) {
                check(sheep.getHealth() == healthAfterCatch, "a closed trap never hits again");
                sheep.snapTo(at.getX() + 0.1, at.getY() + 0.5, at.getZ() + 0.1, 0, 0);
                click(at);
            }
            if (ticks < 71) return false;
            check(!closed(at) && sheep.getHealth() == healthAfterCatch, "a creature above the pressure plate cannot spring it");
            level.destroyBlock(at, true);
            level.destroyBlock(at.east(3), true);
            var drops = level.getEntitiesOfClass(ItemEntity.class, area);
            check(drops.stream().anyMatch(drop -> drop.getItem().is(bear.asItem()))
                    && drops.stream().noneMatch(drop -> drop.getItem().is(wolf.asItem())), "only the ordinary trap drops when broken");
            String result = "Trap self-test passed in " + level.dimension().identifier();
            Witchery.LOGGER.info(result);
            source.sendSuccess(() -> Component.literal(result), false);
            cleanup();
            return true;
        }

        private boolean closed(BlockPos pos) {
            return level.getBlockState(pos).getValue(TrapBlock.SPRUNG);
        }

        private void click(BlockPos pos) {
            var stack = new ItemStack(Items.STICK);
            user.setItemInHand(InteractionHand.MAIN_HAND, stack);
            level.getBlockState(pos).useItemOn(stack, level, user, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        }

        private void fail(RuntimeException error) {
            Witchery.LOGGER.error("Trap self-test FAILED", error);
            source.sendFailure(Component.literal("Trap self-test FAILED: " + error.getMessage()));
        }

        private void cleanup() {
            if (sheep != null) sheep.discard();
            if (stranger != null) stranger.discard();
            user.discard();
            for (int x = -1; x <= 3; x++) level.setBlockAndUpdate(at.offset(x, -1, 0), Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(at.east(3), Blocks.AIR.defaultBlockState());
            level.getEntitiesOfClass(ItemEntity.class, area).forEach(Entity::discard);
        }
    }

    private static boolean occupied(ServerLevel level, BlockPos at) {
        return BlockPos.betweenClosedStream(at.offset(-2, -1, -2), at.offset(4, 2, 2)).anyMatch(pos -> !level.isEmptyBlock(pos));
    }

    private static void check(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }
}
