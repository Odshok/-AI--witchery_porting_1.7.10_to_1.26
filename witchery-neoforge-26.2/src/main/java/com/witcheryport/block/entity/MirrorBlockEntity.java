package com.witcheryport.block.entity;

import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.witcheryport.block.MirrorBlock;
import com.witcheryport.dimension.MirrorWorld;
import com.witcheryport.registry.WitcheryBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

public final class MirrorBlockEntity extends BlockEntity {
    public record Link(UUID id, GlobalPos destination, boolean connected, boolean demonKilled) {
        public static final Codec<Link> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.CODEC.fieldOf("id").forGetter(Link::id),
                GlobalPos.CODEC.fieldOf("destination").forGetter(Link::destination),
                Codec.BOOL.optionalFieldOf("connected", true).forGetter(Link::connected),
                Codec.BOOL.optionalFieldOf("demon_killed", false).forGetter(Link::demonKilled)
        ).apply(instance, Link::new));
    }

    private @Nullable Link link;
    private long readyAt;

    public MirrorBlockEntity(BlockPos pos, BlockState state) {
        super(WitcheryBlockEntities.MIRROR.get(), pos, state);
    }

    public @Nullable Link link() {
        return link;
    }

    public void setLink(Link value) {
        link = value;
        setChanged();
    }

    public boolean ready(long time) {
        return time >= readyAt;
    }

    public void delay(long time) {
        readyAt = time + 60;
        setChanged();
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (state.getValue(MirrorBlock.PART) == MirrorBlock.Part.UPPER && level instanceof ServerLevel server
                && state.getBlock() instanceof MirrorBlock mirror && !mirror.isInner() && link != null) {
            MirrorWorld.disconnect(server, pos, link);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.storeNullable("link", Link.CODEC, link);
        if (readyAt > 0) output.putLong("ready_at", readyAt);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        link = input.read("link", Link.CODEC).orElse(null);
        readyAt = input.getLongOr("ready_at", 0);
    }
}
