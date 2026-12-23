package com.witcheryport.worldgen;

import com.witcheryport.Config;
import com.witcheryport.Witchery;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.AlwaysTrueTest;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockMatchTest;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.PosAlwaysTrueTest;
import net.minecraft.world.level.levelgen.structure.templatesystem.ProcessorRule;
import net.minecraft.world.level.levelgen.structure.templatesystem.RuleProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.rule.blockentity.AppendStatic;

/** Wicker man placement, shared by commands and chunk generation. */
public final class WickerMan {
    static final Identifier TEMPLATE = Identifier.fromNamespaceAndPath(Witchery.MODID, "wicker_man");
    private static final ResourceKey<StructureProcessorList> SAND = ResourceKey.create(
            Registries.PROCESSOR_LIST, Identifier.fromNamespaceAndPath(Witchery.MODID, "wicker_man_sand"));
    private static final String ZOMBIE = "minecraft:zombie";
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private WickerMan() {}

    /**
     * The minimum corner is at foundation level. The caller chooses the site and soil.
     * Each clipped placement must receive the same structure-seeded random source,
     * so chunk generation order cannot change the selected spawner.
     */
    public static boolean place(ServerLevelAccessor level, BlockPos min, Rotation rotation,
                                boolean sand, BoundingBox clip, RandomSource random) {
        return place(level, min, rotation, sand, clip, random, Config.STRAWMAN_SPAWNER_RULES.get());
    }

    static boolean place(ServerLevelAccessor level, BlockPos min, Rotation rotation, boolean sand,
                         BoundingBox clip, RandomSource random, List<? extends String> rules) {
        StructureTemplate template = level.getLevel().getStructureManager().get(TEMPLATE).orElse(null);
        if (template == null || min.getY() < level.getMinY()
                || min.getY() + template.getSize().getY() - 1 > level.getMaxY()) {
            return false;
        }
        BlockPos origin = template.getZeroPositionWithTransform(min, Mirror.NONE, rotation);
        StructurePlaceSettings settings = new StructurePlaceSettings()
                .setRotation(rotation)
                .setBoundingBox(clip)
                .setKnownShape(true)
                .setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING);
        if (sand) {
            level.registryAccess().lookupOrThrow(Registries.PROCESSOR_LIST).getOrThrow(SAND).value()
                    .list().forEach(settings::addProcessor);
        }

        // Set SpawnData before the block entity is loaded. The vanilla spawner also
        // uses this data as its default spawn potential, including after a reload.
        CompoundTag entity = new CompoundTag();
        entity.putString("id", chooseSpawner(rules, random));
        CompoundTag spawnData = new CompoundTag();
        spawnData.put("entity", entity);
        CompoundTag spawnerNbt = new CompoundTag();
        spawnerNbt.put("SpawnData", spawnData);
        settings.addProcessor(new RuleProcessor(List.of(new ProcessorRule(
                new BlockMatchTest(Blocks.SPAWNER), AlwaysTrueTest.INSTANCE, PosAlwaysTrueTest.INSTANCE,
                Blocks.SPAWNER.defaultBlockState(), new AppendStatic(spawnerNbt)))));

        BlockState fill = (sand ? Blocks.SAND : Blocks.DIRT).defaultBlockState();
        List<StructureTemplate.StructureBlockInfo> foundation = new ArrayList<>(
                template.filterBlocks(origin, settings, Blocks.GRASS_BLOCK));
        foundation.addAll(template.filterBlocks(origin, settings, Blocks.SPAWNER));
        for (StructureTemplate.StructureBlockInfo block : foundation) {
            BlockPos.MutableBlockPos below = block.pos().below().mutable();
            while (below.getY() >= level.getMinY() && clip.isInside(below)
                    && !level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) {
                level.setBlock(below, fill, FLAGS);
                below.move(Direction.DOWN);
            }
        }
        return template.placeInWorld(level, origin, origin, settings, random, FLAGS);
    }

    static String chooseSpawner(List<? extends String> rules, RandomSource random) {
        if (rules.isEmpty()) return ZOMBIE;
        String rule = rules.get(random.nextInt(rules.size())).trim();
        if (rule.isEmpty()) return ZOMBIE;
        if (!rule.contains(":")) rule = rule.toLowerCase(Locale.ROOT);
        Identifier id = Identifier.tryParse(rule);
        return id != null && BuiltInRegistries.ENTITY_TYPE.getOptional(id).isPresent()
                ? id.toString() : ZOMBIE;
    }
}
