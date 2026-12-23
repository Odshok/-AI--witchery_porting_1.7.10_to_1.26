package com.witcheryport.worldgen;

import com.mojang.serialization.Codec;
import com.witcheryport.Config;
import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryEntities;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure.GenerationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

public enum WitchBuilding implements StringRepresentable {
    SHACK("shack", 7, 10, 4, new BlockPos(4, 1, 3)),
    COVEN("coven", 11, 4, 10, new BlockPos(7, 1, 4)),
    GOBLIN_HUT("goblin_hut", 7, 7, 1, new BlockPos(2, 1, 2));

    public static final Codec<WitchBuilding> CODEC = StringRepresentable.fromEnum(WitchBuilding::values);
    private static final ResourceKey<StructureProcessorList> SAND = ResourceKey.create(Registries.PROCESSOR_LIST,
            Identifier.fromNamespaceAndPath(Witchery.MODID, "coven_sand"));
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    final Identifier template;
    private final String name;
    final int size;
    final int height;
    final int residentChance;
    private final BlockPos residentPosition;

    WitchBuilding(String name, int size, int height, int residentChance, BlockPos residentPosition) {
        this.name = name;
        this.template = Identifier.fromNamespaceAndPath(Witchery.MODID, name);
        this.size = size;
        this.height = height;
        this.residentChance = residentChance;
        this.residentPosition = residentPosition;
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    boolean enabled() {
        return switch (this) {
            case SHACK -> Config.GENERATE_SHACKS.get();
            case COVEN -> Config.GENERATE_COVENS.get();
            case GOBLIN_HUT -> Config.GENERATE_HOBGOBLIN_HUTS.get();
        };
    }

    boolean residentRoll(RandomSource random) {
        return this == GOBLIN_HUT || random.nextInt(residentChance) != 0;
    }

    /**
     * These buildings fit in their centered start chunk. Require the whole footprint to be writable,
     * so we can reject a wet corner before modifying terrain or creating loot and a resident.
     * Command fixtures may straddle chunks if the caller has already loaded the entire area.
     */
    boolean place(ServerLevelAccessor level, BlockPos min, Rotation rotation, boolean sand,
                  BoundingBox clip, RandomSource random, boolean spawnResident) {
        StructureTemplate structure = level.getLevel().getStructureManager().get(template).orElse(null);
        BlockPos max = min.offset(size - 1, height - 1, size - 1);
        if (structure == null || !level.isInsideBuildHeight(min) || !level.isInsideBuildHeight(max)
                || !clip.isInside(min) || !clip.isInside(max) || !level.hasChunksAt(min, max)
                || !dryCorners(level, min)) {
            return false;
        }
        BlockPos origin = structure.getZeroPositionWithTransform(min, Mirror.NONE, rotation);
        StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(rotation).setBoundingBox(clip)
                .setKnownShape(this != GOBLIN_HUT).setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING);
        if (this == COVEN && sand) {
            level.registryAccess().lookupOrThrow(Registries.PROCESSOR_LIST).getOrThrow(SAND).value()
                    .list().forEach(settings::addProcessor);
        }

        // The cloned hut fills the whole square, while the other buildings fill only occupied foundations.
        List<BlockPos> foundation = new ArrayList<>();
        if (this == GOBLIN_HUT) {
            for (int x = 0; x < size; x++) {
                for (int z = 0; z < size; z++) foundation.add(min.offset(x, 0, z));
            }
        } else {
            List<StructureTemplate.StructureBlockInfo> blocks = new ArrayList<>(
                    structure.filterBlocks(origin, settings, this == SHACK ? Blocks.COBBLESTONE : Blocks.GRASS_BLOCK));
            if (this == COVEN) {
                blocks.addAll(structure.filterBlocks(origin, settings, Blocks.SPAWNER));
                blocks.addAll(structure.filterBlocks(origin, settings, Blocks.DISPENSER));
            }
            for (var block : blocks) {
                if (block.pos().getY() == min.getY()) foundation.add(block.pos());
            }
        }
        BlockState fill = (sand ? Blocks.SAND : Blocks.DIRT).defaultBlockState();
        for (BlockPos base : foundation) {
            BlockPos.MutableBlockPos below = base.below().mutable();
            while (below.getY() >= level.getMinY() && clip.isInside(below)
                    && !level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) {
                level.setBlock(below, fill, FLAGS);
                below.move(Direction.DOWN);
            }
        }
        if (!structure.placeInWorld(level, origin, origin, settings, random, FLAGS)) return false;
        if (this == GOBLIN_HUT) {
            // Legacy fill-down starts at Y=0 after drawing the schematic, leaving solid steps and posts intact.
            for (BlockPos base : foundation) {
                if (level.getBlockState(base).isAir()) level.setBlock(base, fill, FLAGS);
            }
            if (spawnResident) {
                BlockPos pos = StructureTemplate.calculateRelativePosition(settings, residentPosition).offset(origin);
                var goblin = WitcheryEntities.GOBLIN.get().create(level.getLevel(), EntitySpawnReason.STRUCTURE);
                if (goblin != null) {
                    goblin.snapTo(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 0, 0);
                    goblin.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.STRUCTURE, null);
                    goblin.setProfession(random.nextInt(5));
                    goblin.setPersistenceRequired();
                    level.addFreshEntity(goblin);
                }
            }
        } else if (spawnResident) {
            BlockPos pos = StructureTemplate.calculateRelativePosition(settings, residentPosition).offset(origin);
            var witch = WitcheryEntities.COVEN_WITCH.get().create(level.getLevel(), EntitySpawnReason.STRUCTURE);
            if (witch != null) {
                witch.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
                witch.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.STRUCTURE, null);
                witch.setSkin(random.nextInt(5));
                witch.setPersistenceRequired();
                level.addFreshEntity(witch);
            }
        }
        return true;
    }

    // The start must refuse this site before vanilla selects the winning entry in the shared set.
    boolean dryCorners(GenerationContext context, BlockPos min) {
        for (int x : new int[]{0, size - 1}) {
            for (int z : new int[]{0, size - 1}) {
                var column = context.chunkGenerator().getBaseColumn(min.getX() + x, min.getZ() + z,
                        context.heightAccessor(), context.randomState());
                if (!dryColumn(min.getY(), context.heightAccessor().getMinY(), column::getBlock,
                        y -> column.getBlock(y).blocksMotion())) return false;
            }
        }
        return true;
    }

    private boolean dryCorners(ServerLevelAccessor level, BlockPos min) {
        for (int x : new int[]{0, size - 1}) {
            for (int z : new int[]{0, size - 1}) {
                BlockPos corner = min.offset(x, 0, z);
                if (!dryColumn(min.getY(), level.getMinY(), y -> level.getBlockState(corner.atY(y)),
                        y -> level.getBlockState(corner.atY(y)).isFaceSturdy(level, corner.atY(y), Direction.UP))) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean dryColumn(int baseY, int minY, IntFunction<BlockState> stateAt, IntPredicate supported) {
        if (!stateAt.apply(baseY).getFluidState().isEmpty()) return false;
        for (int down = 1; down <= 10; down++) {
            int y = baseY - down;
            if (y < minY || !stateAt.apply(y).getFluidState().isEmpty()) return false;
            if (supported.test(y)) return true;
        }
        return false;
    }
}
