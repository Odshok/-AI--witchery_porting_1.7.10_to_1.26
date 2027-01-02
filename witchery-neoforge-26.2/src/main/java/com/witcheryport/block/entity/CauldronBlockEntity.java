package com.witcheryport.block.entity;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.witcheryport.brew.BrewAction;
import com.witcheryport.brew.BrewData;
import com.witcheryport.brew.Brewing;
import com.witcheryport.brew.BrewRitual;
import com.witcheryport.power.PowerSources;
import com.witcheryport.registry.WitcheryBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * The Witch's Cauldron: holds up to three buckets of water. Over a fire it comes to the boil in five seconds; ingredients
 * thrown into the boiling water make a brew (see {@link Brewing}); with the altar's power behind it the brew can be bottled.
 */
public class CauldronBlockEntity extends BlockEntity {
    public static final int CAPACITY = 3000;
    private static final int TICKS_TO_BOIL = 100;

    private int water;
    private BrewData brew = BrewData.EMPTY;
    private int heated;
    private boolean powered;
    private int ritualTicks;
    private ItemStack ritualStack = ItemStack.EMPTY;
    private net.minecraft.core.@Nullable GlobalPos ritualTarget;
    private java.util.@Nullable UUID taglocked;

    public CauldronBlockEntity(BlockPos pos, BlockState state) {
        super(WitcheryBlockEntities.CAULDRON.get(), pos, state);
    }

    public int getWater() {
        return water;
    }

    public boolean isFilled() {
        return water > 0;
    }

    public boolean isBoiling() {
        return heated >= TICKS_TO_BOIL;
    }

    public boolean isPowered() {
        return powered;
    }

    public BrewData getBrew() {
        return brew;
    }

    public boolean hasBrew() {
        return !brew.items().isEmpty();
    }

    public float fillFraction() {
        return water / (float) CAPACITY;
    }

    /** The colour of the liquid (ARGB): the brew's, or plain water's. */
    public int getColor() {
        return brew.color() == 0 ? 0xFF3F76E4 : 0xFF000000 | (brew.color() & 0xFFFFFF);
    }

    /** Altar power the brew in the pot asks for when it is bottled. */
    public int getPower() {
        return Brewing.power(brew.items());
    }

    /** Pours in water: more than the pot holds, or into a brew, is refused. Returns how much went in. */
    public int fill(int amount) {
        if (hasBrew() || water >= CAPACITY) {
            return 0;
        }
        int added = Math.min(amount, CAPACITY - water);
        water += added;
        changed();
        return added;
    }

    /** Takes out water, or the brew with it, down to nothing. */
    public int drain(int amount) {
        int taken = Math.min(amount, water);
        water -= taken;
        if (water == 0) {
            brew = BrewData.EMPTY;
            powered = false;
            heated = 0;
            ritualTicks = 0;
            ritualStack = ItemStack.EMPTY;
            ritualTarget = null;
            taglocked = null;
        }
        changed();
        return taken;
    }

    /** Throws an ingredient in: it joins the brew if the rules of brewing allow it (a ritual ingredient only into a full pot). */
    public boolean addItem(BrewAction action) {
        return addItem(action, ItemStack.EMPTY);
    }

    public boolean addItem(BrewAction action, ItemStack thrown) {
        if (!isFilled() || !isBoiling()) {
            return false;
        }
        if (action instanceof BrewRitual.Action ritual) {
            if (BrewRitual.pending(brew.items()) != null || !ritual.canAdd(brew.items(), water == CAPACITY)) {
                return false;
            }
            ritualStack = thrown.copyWithCount(1);
            ritualTicks = 0;
            if (ritual.kind == BrewRitual.Kind.ENTITY_TARGET) {
                var bound = thrown.get(com.witcheryport.registry.WitcheryComponents.BOUND_ENTITY.get());
                taglocked = bound == null ? null : bound.id();
            }
        } else if (BrewRitual.pending(brew.items()) != null || !Brewing.canAdd(brew.items(), action)) {
            return false;
        }
        if (action.key.equals("witchery:ingredient_waystonebound")) {
            ritualTarget = thrown.get(com.witcheryport.registry.WitcheryComponents.BOUND_LOCATION.get());
        }
        brew = Brewing.add(brew, action, Brewing.itemOf(action, thrown));
        powered = false;
        changed();
        return true;
    }

    public boolean isRitualInProgress() {
        return ritualTicks > 0;
    }

    /** The ingredients lost in a bad mix: the pot is emptied. */
    public void spoil() {
        drain(water);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, CauldronBlockEntity cauldron) {
        boolean sync = false;
        if (cauldron.isFilled() && level.getBlockState(pos.below()).is(BlockTags.FIRE)) {
            if (cauldron.heated < TICKS_TO_BOIL) {
                sync = ++cauldron.heated == TICKS_TO_BOIL;
                if (!sync) {
                    level.blockEntityChanged(pos);
                }
            }
        } else if (cauldron.heated > 0) {
            cauldron.heated = 0;
            cauldron.powered = false;
            sync = true;
        }
        if (cauldron.isBoiling() && level.getGameTime() % 20 == 7) {
            sync |= cauldron.refreshRitualPower(level, pos);
        }
        if (level.getGameTime() % 10 == 8 && level instanceof net.minecraft.server.level.ServerLevel server) {
            sync |= cauldron.ritualPulse(server, pos);
        }
        if (sync) {
            cauldron.changed();
        }
    }

    /** Refreshes altar readiness for the current mixture. Returns whether the indicator changed. */
    public boolean refreshRitualPower(Level level, BlockPos pos) {
        boolean was = powered;
        int power = getPower();
        powered = power == 0 || PowerSources.currentPowerNear(level, pos) >= power;
        return was != powered;
    }

    /**
     * Legacy TileEntityCauldron ritual update, every half second: a full, boiling, powered pot ended with a ritual ingredient
     * counts up for ten seconds, then pays the brew's power (ritual circles of glyphs around the pot make it cheaper, infernal
     * ones cheaper still) and works the ritual, a pulse at a time. Losing the heat or the power on the way spoils the brew.
     */
    public boolean ritualPulse(net.minecraft.server.level.ServerLevel level, BlockPos pos) {
        int before = ritualTicks;
        BrewRitual.Action pending = BrewRitual.pending(brew.items());
        if (pending == null || !isBoiling() || !powered || water != CAPACITY) {
            if (ritualTicks > 20) {
                fail(level, pos, 0x888800);
                drain(water);
                return true;
            }
            ritualTicks = 0;
            return before != 0;
        }
        ritualTicks++;
        if (ritualTicks <= 20) {
            return true;
        }
        int config = com.witcheryport.ritual.CircleConfig.read(level, pos);
        int small = com.witcheryport.ritual.CircleConfig.ringKind(config, 1);
        int medium = com.witcheryport.ritual.CircleConfig.ringKind(config, 2);
        int needed = getPower();
        // legacy: paid on every pulse; the first shortfall waits a pulse, the second spoils the brew
        if (needed != 0 && !PowerSources.consume(level, pos, BrewRitual.powerCost(needed, small, medium))) {
            if (ritualTicks > 21) {
                fail(level, pos, 0x888800);
                drain(water);
            }
            return true;
        }
        BrewRitual.Status status = BrewRitual.update(level, pos, brew, covenNear(level, pos), ritualTicks - 20, ritualTarget, taglocked);
        switch (status) {
            case ONGOING -> {
            }
            case COMPLETE -> {
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.WITCH, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, 8, 0.25, 0.5, 0.25, 0.0);
                level.playSound(null, pos, net.minecraft.sounds.SoundEvents.FIRE_EXTINGUISH, net.minecraft.sounds.SoundSource.BLOCKS, 0.5F, 2.6F);
                drain(water);
            }
            default -> {
                // the ritual ingredient comes back out and the brew waits
                int color = switch (status) {
                    case FAILED_DISTANCE -> 0x00A800;
                    case FAILED_INVALID_CIRCLES -> 0x880000;
                    default -> 0x880088;
                };
                fail(level, pos, color);
                List<String> items = new ArrayList<>(brew.items());
                items.remove(items.size() - 1);
                brew = new BrewData(items, brew.color());
                ItemStack back = ritualStack.isEmpty() ? new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(
                        net.minecraft.resources.Identifier.parse(pending.key))) : ritualStack;
                level.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, back));
                ritualStack = ItemStack.EMPTY;
                ritualTicks = 0;
            }
        }
        return true;
    }

    private static void fail(net.minecraft.server.level.ServerLevel level, BlockPos pos, int rgb) {
        level.sendParticles(net.minecraft.core.particles.ColorParticleOption.create(net.minecraft.core.particles.ParticleTypes.ENTITY_EFFECT, 0xFF000000 | rgb),
                pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, 8, 0.25, 0.5, 0.25, 0.0);
        level.playSound(null, pos, net.minecraft.sounds.SoundEvents.ITEM_PICKUP, net.minecraft.sounds.SoundSource.BLOCKS, 0.5F, 0.5F);
    }

    /** Coven witches (owned) near the pot, and every brewer with a coven after the first. */
    private static int covenNear(net.minecraft.server.level.ServerLevel level, BlockPos pos) {
        net.minecraft.world.phys.AABB around = new net.minecraft.world.phys.AABB(pos).inflate(6.0);
        int count = (int) level.getEntitiesOfClass(com.witcheryport.entity.CovenWitch.class, around, witch -> witch.getOwner() != null).size();
        boolean first = true;
        for (net.minecraft.world.entity.player.Player player : level.getEntitiesOfClass(net.minecraft.world.entity.player.Player.class, around)) {
            if (com.witcheryport.coven.Coven.size(player) > 0) {
                if (first) {
                    first = false;
                } else {
                    count++;
                }
            }
        }
        return count;
    }

    /** For the self test: as if the pot had boiled over a fire with the altar's power behind it. */
    public void primeForTest() {
        heated = TICKS_TO_BOIL;
        powered = true;
    }

    public int getRitualTicks() {
        return ritualTicks;
    }

    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("Water", water);
        output.putInt("Heated", heated);
        output.putBoolean("Powered", powered);
        output.putInt("BrewColor", brew.color());
        output.putString("BrewItems", String.join("|", brew.items()));
        output.putInt("RitualTicks", ritualTicks);
        if (!ritualStack.isEmpty()) {
            output.store("RitualStack", ItemStack.CODEC, ritualStack);
        }
        if (ritualTarget != null) {
            output.store("RitualTarget", net.minecraft.core.GlobalPos.CODEC, ritualTarget);
        }
        if (taglocked != null) {
            output.store("Taglocked", net.minecraft.core.UUIDUtil.CODEC, taglocked);
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        water = input.getIntOr("Water", 0);
        heated = input.getIntOr("Heated", 0);
        powered = input.getBooleanOr("Powered", false);
        String items = input.getStringOr("BrewItems", "");
        List<String> list = new ArrayList<>();
        for (String key : items.split("\\|")) {
            if (!key.isEmpty()) {
                list.add(key);
            }
        }
        brew = new BrewData(list, input.getIntOr("BrewColor", 0));
        ritualTicks = input.getIntOr("RitualTicks", 0);
        ritualStack = input.read("RitualStack", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        ritualTarget = input.read("RitualTarget", net.minecraft.core.GlobalPos.CODEC).orElse(null);
        taglocked = input.read("Taglocked", net.minecraft.core.UUIDUtil.CODEC).orElse(null);
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }
}
