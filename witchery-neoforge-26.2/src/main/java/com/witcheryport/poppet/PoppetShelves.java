package com.witcheryport.poppet;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.mojang.serialization.Codec;
import com.witcheryport.Witchery;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Where the poppet shelves of one level stand, so that the poppet search does not walk every block entity (the legacy
 * mod walked the loaded tile entity list of each world). A shelf adds itself when it loads and leaves when it is removed.
 */
public class PoppetShelves extends SavedData {
    private static final Codec<PoppetShelves> CODEC = BlockPos.CODEC.listOf().xmap(PoppetShelves::new, PoppetShelves::list);
    public static final SavedDataType<PoppetShelves> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(Witchery.MODID, "poppet_shelves"), PoppetShelves::new, CODEC);

    private final Set<BlockPos> positions = new LinkedHashSet<>();

    public PoppetShelves() {
    }

    private PoppetShelves(List<BlockPos> positions) {
        this.positions.addAll(positions);
    }

    public static PoppetShelves get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    /** A copy: the search may drop stale entries while it walks. */
    public List<BlockPos> list() {
        return new ArrayList<>(positions);
    }

    public void add(BlockPos pos) {
        if (positions.add(pos.immutable())) {
            setDirty();
        }
    }

    public void remove(BlockPos pos) {
        if (positions.remove(pos)) {
            setDirty();
        }
    }
}
