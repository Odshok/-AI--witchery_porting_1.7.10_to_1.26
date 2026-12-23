package com.witcheryport.mixin;

import com.witcheryport.worldgen.BookshopLoot;
import com.witcheryport.worldgen.VillageBuilding;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Fill the legacy village foundations and populate bookshop frames within the active chunk. */
@Mixin(SinglePoolElement.class)
public abstract class VillageBuildingFoundationMixin {
    @Inject(method = "place", at = @At("RETURN"))
    private void witchery$finishBuildingPlacement(StructureTemplateManager templates, WorldGenLevel level, StructureManager manager,
                                        ChunkGenerator generator, BlockPos position, BlockPos reference, Rotation rotation,
                                        BoundingBox clip, RandomSource random, LiquidSettings liquids, boolean keepJigsaws,
                                        CallbackInfoReturnable<Boolean> result) {
        VillageBuilding building = VillageBuilding.from((SinglePoolElement)(Object)this);
        if (!result.getReturnValue() || building == null) return;
        for (int x = building.floorX; x < building.floorX + building.width; x++) {
            for (int z = 1; z <= building.depth; z++) {
                BlockPos floor = StructureTemplate.transform(new BlockPos(x, 0, z), Mirror.NONE, rotation, BlockPos.ZERO).offset(position);
                if (!clip.isInside(floor)) continue;
                BlockPos.MutableBlockPos below = floor.below().mutable();
                while (below.getY() >= level.getMinY() && clip.isInside(below)
                        && !level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) {
                    level.setBlock(below, Blocks.COBBLESTONE.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    below.move(Direction.DOWN);
                }
            }
        }
        if (building == VillageBuilding.BOOKSHOP) {
            for (int x = 3; x <= 6; x++) {
                BlockPos anchor = StructureTemplate.transform(new BlockPos(x, 3, 5), Mirror.NONE, rotation, BlockPos.ZERO).offset(position);
                if (!clip.isInside(anchor)) continue;
                ItemFrame frame = new ItemFrame(level.getLevel(), anchor, rotation.rotate(Direction.NORTH));
                frame.setSilent(true);
                frame.setItem(BookshopLoot.pick(random, 3), false);
                frame.setSilent(false);
                level.addFreshEntity(frame);
            }
        }
    }
}
