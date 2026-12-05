package com.witcheryport.block.entity;

import java.util.ArrayList;
import java.util.List;

import com.witcheryport.block.CircleBlock;
import com.witcheryport.registry.WitcheryBlockEntities;
import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.Circle;
import com.witcheryport.ritual.RiteRegistry;
import com.witcheryport.ritual.Ritual;
import com.witcheryport.ritual.RitualStep;

import net.minecraft.ChatFormatting;
import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Runs the rituals started at a circle. Right-clicking the circle block reads the glyph rings around it and the items
 * lying on them, queues every ritual that matches, and then the first queued ritual runs one step per tick until it
 * completes or is aborted. Running rituals are not saved: a ritual in progress is lost if the chunk unloads.
 */
public class CircleBlockEntity extends BlockEntity {
    /** The three rings, as legacy rows of 17: '.' nothing, a = 16 glyphs, b = 28, c = 40. */
    private static final String[] PATTERN = {
            ".................",
            ".....ccccccc.....",
            "....c.......c....",
            "...c..bbbbb..c...",
            "..c..b.....b..c..",
            ".c..b..aaa..b..c.",
            ".c.b..a...a..b.c.",
            ".c.b.a.....a.b.c.",
            ".c.b.a.....a.b.c.",
            ".c.b.a.....a.b.c.",
            ".c.b..a...a..b.c.",
            ".c..b..aaa..b..c.",
            "..c..b.....b..c..",
            "...c..bbbbb..c...",
            "....c.......c....",
            ".....ccccccc.....",
            "................."
    };
    private static final int CENTRE = PATTERN.length / 2;

    /** Rituals taking their turn: the first one runs a step each tick. */
    private final List<ActiveRitual> activeRituals = new ArrayList<>();
    /** Rituals whose current step keeps going on its own (growing effects, protective fields); they all run every tick. */
    private final List<ActiveRitual> upkeepRituals = new ArrayList<>();
    private boolean abortNext;
    private long ticks;

    public CircleBlockEntity(BlockPos pos, BlockState state) {
        super(WitcheryBlockEntities.CIRCLE.get(), pos, state);
    }

    public boolean isRitualActive() {
        return !activeRituals.isEmpty() || !upkeepRituals.isEmpty();
    }

    /** Right-click: stop whatever is running, otherwise start every ritual that matches what lies on the circle. */
    public int activate(ServerLevel level, @Nullable Player player) {
        return activate(level, player, -1);
    }

    /** As {@link #activate(ServerLevel, Player)}; a coven size of 0 or more overrides the coven of the player (test command). */
    public int activate(ServerLevel level, @Nullable Player player, int covenOverride) {
        if (isRitualActive()) {
            if (!activeRituals.isEmpty()) {
                abortNext = true;
            }
            upkeepRituals.clear();
            level.setBlock(worldPosition, getBlockState().setValue(CircleBlock.ACTIVE, false), 3);
            level.playSound(null, worldPosition, SoundEvents.NOTE_BLOCK_SNARE.value(), SoundSource.BLOCKS, 1.0F, 1.0F);
            return 0;
        }
        if (com.witcheryport.power.PowerSources.isAreaNulled(level, worldPosition)) {
            // a void bramble within 32 blocks smothers the magic of the circle
            level.playSound(null, worldPosition, SoundEvents.NOTE_BLOCK_SNARE.value(), SoundSource.BLOCKS, 1.0F, 1.0F);
            return 0;
        }

        Circle small = new Circle(16);
        Circle medium = new Circle(28);
        Circle large = new Circle(40);
        Circle[] rings = {small, medium, large};
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int row = 0; row < PATTERN.length; row++) {
            for (int col = 0; col < PATTERN[row].length(); col++) {
                char kind = PATTERN[row].charAt(col);
                if (kind == '.') {
                    continue;
                }
                cursor.set(worldPosition.getX() - CENTRE + col, worldPosition.getY(), worldPosition.getZ() - CENTRE + row);
                rings[kind - 'a'].addGlyph(level.getBlockState(cursor));
            }
        }

        AABB bounds = new AABB(worldPosition.getX() - CENTRE, worldPosition.getY() - 1, worldPosition.getZ() - CENTRE, worldPosition.getX() + CENTRE + 1,
                worldPosition.getY() + 2, worldPosition.getZ() + CENTRE + 1);
        List<ItemEntity> items = new ArrayList<>(level.getEntitiesOfClass(ItemEntity.class, bounds));
        // what grasspers around the circle hold counts as offered too (the ritual takes it from them, Sacrifice)
        for (GrassperBlockEntity grassper : GrassperBlockEntity.around(level, worldPosition)) {
            BlockPos at = grassper.getBlockPos();
            items.add(new ItemEntity(level, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, grassper.getStack().copy()));
        }

        boolean isDay = level.isBrightOutside();
        boolean isRaining = level.isRainingAt(worldPosition);
        boolean isThundering = level.isThundering();
        int started = 0;
        int covenSize = covenOverride >= 0 ? covenOverride : player == null ? 0 : com.witcheryport.coven.Coven.size(player);
        boolean summonCoven = covenSize > 0 && player != null;
        for (Ritual ritual : RiteRegistry.all()) {
            if (ritual.isMatch(level, worldPosition, List.of(rings), items, isDay, isRaining, isThundering)) {
                List<RitualStep> steps = ritual.createSteps(bounds);
                if (!steps.isEmpty()) {
                    if (summonCoven) {
                        // the coven comes first, once, before the first ritual that is started
                        steps.addAll(0, com.witcheryport.coven.CovenSummonStep.stepsFor(worldPosition, covenSize));
                        summonCoven = false;
                    }
                    com.witcheryport.Witchery.LOGGER.debug("Ritual {} ({}) started at {}", ritual.id(), ritual.name(), worldPosition);
                    activeRituals.add(new ActiveRitual(ritual, steps, player == null ? null : player.getUUID(), covenSize));
                    started++;
                }
            }
        }
        if (started > 0) {
            level.setBlock(worldPosition, getBlockState().setValue(CircleBlock.ACTIVE, true), 3);
        } else {
            if (player != null) {
                player.sendSystemMessage(Component.translatable("witchery.rite.unknownritual").withStyle(ChatFormatting.RED));
            }
            level.playSound(null, worldPosition, SoundEvents.NOTE_BLOCK_SNARE.value(), SoundSource.BLOCKS, 1.0F, 1.0F);
        }
        return started;
    }

    /** A circle moved with its block (e.g. lifted by a raised column) takes over the rituals still running. */
    public void adoptRituals(CircleBlockEntity from) {
        activeRituals.addAll(from.activeRituals);
        from.activeRituals.clear();
        upkeepRituals.addAll(from.upkeepRituals);
        from.upkeepRituals.clear();
        abortNext = from.abortNext;
        ticks = from.ticks;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, CircleBlockEntity circle) {
        circle.ticks++;
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        // a ritual can be left with no steps when its circle was carried away by a column that finished on this tick
        circle.activeRituals.removeIf(done -> done.steps().isEmpty());
        circle.upkeepRituals.removeIf(done -> done.steps().isEmpty());
        circle.runUpkeep(serverLevel, pos);
        if (!circle.activeRituals.isEmpty()) {
            ActiveRitual ritual = circle.activeRituals.get(0);
            RitualStep.Result result;
            try {
                result = ritual.steps().get(0).run(serverLevel, pos, circle.ticks, ritual);
            } catch (RuntimeException e) {
                // a faulty rite must never take the server down: abort the ritual and give the offerings back
                com.witcheryport.Witchery.LOGGER.error("Ritual {} failed at {}", ritual.ritual().id(), pos, e);
                result = RitualStep.Result.ABORTED_REFUND;
            }
            ritual.updateLocation(serverLevel);
            if (circle.abortNext) {
                circle.abortNext = false;
                result = RitualStep.Result.ABORTED_REFUND;
                circle.activeRituals.clear();
            }
            switch (result) {
                case COMPLETED -> {
                    if (!ritual.steps().isEmpty()) {
                        ritual.steps().remove(0);
                    }
                    if (ritual.steps().isEmpty()) {
                        circle.activeRituals.remove(ritual);
                    }
                }
                case ABORTED, ABORTED_REFUND -> {
                    com.witcheryport.Witchery.LOGGER.debug("Ritual {} aborted ({}) in step {}", ritual.ritual().id(), result, ritual.steps().get(0).getClass().getName());
                    circle.activeRituals.remove(ritual);
                    serverLevel.playSound(null, pos, SoundEvents.NOTE_BLOCK_SNARE.value(), SoundSource.BLOCKS, 1.0F, 1.0F);
                    if (result == RitualStep.Result.ABORTED_REFUND) {
                        for (RitualStep.SacrificedItem sacrificed : ritual.sacrificedItems()) {
                            serverLevel.addFreshEntity(new ItemEntity(serverLevel, sacrificed.location().getX() + 0.5, sacrificed.location().getY() + 0.5,
                                    sacrificed.location().getZ() + 0.5, sacrificed.stack().copy()));
                        }
                    }
                }
                case UPKEEP -> {
                    // from now on this ritual runs every tick next to the others
                    circle.activeRituals.remove(ritual);
                    circle.upkeepRituals.add(ritual);
                }
                case STARTING -> {
                    // still waiting for its moment
                }
            }
        }
        if (circle.isRemoved()) {
            return;
        }
        if (!circle.isRitualActive() && state.getValue(CircleBlock.ACTIVE)) {
            level.setBlock(pos, state.setValue(CircleBlock.ACTIVE, false), 3);
        }
    }

    /** Runs the first step of every upkeep ritual; finished or aborted ones end (nothing is refunded once they ran). */
    private void runUpkeep(ServerLevel level, BlockPos pos) {
        for (ActiveRitual ritual : new ArrayList<>(upkeepRituals)) {
            RitualStep.Result result;
            try {
                result = ritual.steps().get(0).run(level, pos, ticks, ritual);
            } catch (RuntimeException e) {
                com.witcheryport.Witchery.LOGGER.error("Upkeep of ritual {} failed at {}", ritual.ritual().id(), pos, e);
                result = RitualStep.Result.ABORTED;
            }
            ritual.updateLocation(level);
            switch (result) {
                case COMPLETED -> ritual.steps().clear();
                case ABORTED, ABORTED_REFUND -> {
                    ritual.steps().clear();
                    level.playSound(null, pos, SoundEvents.NOTE_BLOCK_SNARE.value(), SoundSource.BLOCKS, 1.0F, 1.0F);
                }
                default -> {
                    // UPKEEP and STARTING: keep going
                }
            }
        }
        upkeepRituals.removeIf(done -> done.steps().isEmpty());
    }
}
