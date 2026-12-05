package com.witcheryport.ritual;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.mojang.serialization.Codec;
import com.witcheryport.Witchery;
import com.witcheryport.block.entity.AltarBlockEntity;
import com.witcheryport.item.CreatureWaystoneItem;
import com.witcheryport.item.Taglocks;
import com.witcheryport.power.PowerSources;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryDimensions;
import com.witcheryport.registry.WitcheryEffects;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.ritual.rite.MiscRites;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.TriState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Glyph arrangements activated by a player's tossed item, independent of the golden glyph and its rites. */
@EventBusSubscriber(modid = Witchery.MODID)
public final class DroppedStoneRites {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Witchery.MODID);
    private static final DeferredHolder<AttachmentType<?>, AttachmentType<Boolean>> TOSSED =
            ATTACHMENTS.register("tossed_stone", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("active")).build());
    private static final List<BlockPos> TINY_RING = offsets(1);
    private static final List<BlockPos> TRAVEL_RING = offsets(2);

    private DroppedStoneRites() {
    }

    @SubscribeEvent
    static void toss(ItemTossEvent event) {
        ItemEntity item = event.getEntity();
        ItemStack stack = item.getItem();
        if (item.level() instanceof ServerLevel && (is(stack, "ingredient_waystone") || CreatureWaystoneItem.isBoundWaystone(stack)
                || is(stack, "ingredient_attunedstone") || is(stack, "ingredient_subduedspirit"))) {
            item.setData(TOSSED, true);
        }
    }

    @SubscribeEvent
    static void pickup(ItemEntityPickupEvent.Pre event) {
        ItemEntity item = event.getItemEntity();
        if (item.hasData(TOSSED) && item.distanceToSqr(event.getPlayer()) > 0.75 * 0.75) {
            event.setCanPickup(TriState.FALSE);
        }
    }

    @SubscribeEvent
    static void tick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof ItemEntity item) || !(item.level() instanceof ServerLevel level)
                || !item.isAlive() || !item.hasData(TOSSED) || item.getAge() <= 40 || item.getAge() % 40 != 0) {
            return;
        }
        BlockPos at = item.blockPosition();
        ItemStack stack = item.getItem();
        Block otherwhere = WitcheryBlocks.ALL.get("circleglyphotherwhere").get();
        if (CreatureWaystoneItem.isBoundWaystone(stack)) {
            for (BlockPos center : BlockPos.betweenClosed(at.offset(-1, 0, -1), at.offset(1, 0, 1))) {
                if (matches(level, center, otherwhere, TRAVEL_RING)) {
                    travel(level, item, center.immutable());
                    return;
                }
            }
        } else if (is(stack, "ingredient_waystone") && matches(level, at, otherwhere, TINY_RING)) {
            bind(level, item, at);
        } else if ((is(stack, "ingredient_attunedstone") || is(stack, "ingredient_subduedspirit"))
                && matches(level, at, WitcheryBlocks.ALL.get("circleglyphritual").get(), TINY_RING)) {
            var spirit = WitcheryEntities.SPIRIT.get().create(level, EntitySpawnReason.MOB_SUMMONED);
            if (spirit != null) {
                spirit.snapTo(item.position());
                spirit.setPersistenceRequired();
                spirit.beginErrand("Village", 2);
                if (level.addFreshEntity(spirit)) completeTiny(level, item, at, 1);
            }
        }
    }

    private static void bind(ServerLevel level, ItemEntity item, BlockPos center) {
        Vec3 origin = Vec3.atCenterOf(center);
        LivingEntity target = level.getEntitiesOfClass(LivingEntity.class, new AABB(origin, origin).inflate(2),
                        living -> living.isAlive() && !living.isSpectator() && horizontalDistanceSquared(living, origin) <= 4)
                .stream().min(Comparator.comparing((LivingEntity living) -> !(living instanceof Player))
                        .thenComparingDouble(living -> horizontalDistanceSquared(living, origin))).orElse(null);
        String resultId = target == null ? "ingredient_waystonebound" : "ingredient_waystonecreaturebound";
        ItemStack bound = new ItemStack(WitcheryItems.ALL.get(resultId).get(), target == null ? Math.min(8, item.getItem().getCount()) : 1);
        AltarBlockEntity altar = null;
        if (target == null) {
            bound.set(WitcheryComponents.BOUND_LOCATION.get(), GlobalPos.of(level.dimension(), center));
        } else {
            var sources = PowerSources.inRange(level, center);
            if (sources.isEmpty() || sources.getFirst().getPower() < 4000) {
                fizzle(level, center);
                return;
            }
            altar = sources.getFirst();
            Taglocks.set(bound, 1, new WitcheryComponents.BoundEntity(target.getUUID(), target.getName().getString()));
        }
        ItemEntity result = new ItemEntity(level, item.getX(), item.getY(), item.getZ(), bound);
        result.setDefaultPickUpDelay();
        if (!level.addFreshEntity(result)) return;
        if (altar != null && !altar.consumePower(4000)) {
            result.discard();
            fizzle(level, center);
            return;
        }
        completeTiny(level, item, center, bound.getCount());
    }

    private static void completeTiny(ServerLevel level, ItemEntity item, BlockPos center, int count) {
        spend(item, count);
        for (BlockPos offset : TINY_RING) level.removeBlock(center.offset(offset), false);
        level.sendParticles(ParticleTypes.POOF, center.getX() + 0.5, center.getY() + 0.5, center.getZ() + 0.5,
                16, 0.8, 0.2, 0.8, 0.03);
    }

    private static void spend(ItemEntity item, int count) {
        item.removeData(TOSSED);
        if (item.getItem().getCount() == count) {
            item.discard();
        } else {
            item.setItem(item.getItem().copyWithCount(item.getItem().getCount() - count));
        }
    }

    private static void travel(ServerLevel level, ItemEntity item, BlockPos center) {
        ItemStack stone = item.getItem().copyWithCount(1);
        spend(item, 1);
        Vec3 origin = Vec3.atCenterOf(center);
        List<Entity> travellers = level.getEntitiesOfClass(Entity.class, new AABB(origin, origin).inflate(4),
                entity -> entity.isAlive() && !entity.isSpectator() && horizontalDistanceSquared(entity, origin) <= 16
                        && (entity instanceof ItemEntity || entity instanceof LivingEntity living && !inhibited(living)));
        // Change dimensions outside the ticking item's call stack.
        level.getServer().schedule(level.getServer().wrapRunnable(() -> {
            var address = stone.get(WitcheryComponents.BOUND_LOCATION.get());
            LivingEntity target = address == null ? Taglocks.find(level.getServer(), stone, 1) : null;
            ServerLevel destinationLevel = address != null ? level.getServer().getLevel(address.dimension())
                    : target != null && target.isAlive() && target.level() instanceof ServerLevel targetLevel ? targetLevel : null;
            Vec3 destination = address != null ? Vec3.atBottomCenterOf(address.pos()) : target != null ? target.position() : null;
            if (destinationLevel == null || destination == null || restricted(level, destinationLevel)) {
                fizzle(level, center);
                return;
            }
            for (Entity entity : travellers) {
                if (entity.isAlive() && entity.level() == level && !MiscRites.teleport(entity, destinationLevel, destination)) {
                    fizzle(level, entity.blockPosition());
                }
            }
        }));
    }

    private static boolean restricted(ServerLevel from, ServerLevel to) {
        return from != to && (from.dimension().equals(WitcheryDimensions.SPIRIT_WORLD) || to.dimension().equals(WitcheryDimensions.SPIRIT_WORLD));
    }

    private static boolean inhibited(LivingEntity living) {
        var effect = living.getEffect(WitcheryEffects.ALL.get("enderinhibition"));
        return effect != null && effect.getAmplifier() >= 1;
    }

    private static boolean is(ItemStack stack, String id) {
        return stack.is(WitcheryItems.ALL.get(id).get());
    }

    private static double horizontalDistanceSquared(Entity entity, Vec3 origin) {
        return entity.distanceToSqr(origin.x, entity.getY(), origin.z);
    }

    private static boolean matches(ServerLevel level, BlockPos center, Block glyph, List<BlockPos> offsets) {
        return level.hasChunksAt(center.offset(-2, 0, -2), center.offset(2, 0, 2))
                && offsets.stream().allMatch(offset -> level.getBlockState(center.offset(offset)).is(glyph));
    }

    private static List<BlockPos> offsets(int radius) {
        List<BlockPos> offsets = new ArrayList<>();
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                if (Math.max(Math.abs(x), Math.abs(z)) == radius && (radius == 1 || Math.abs(x) + Math.abs(z) < 4)) {
                    offsets.add(new BlockPos(x, 0, z));
                }
            }
        }
        return List.copyOf(offsets);
    }

    private static void fizzle(ServerLevel level, BlockPos center) {
        level.sendParticles(ParticleTypes.SMOKE, center.getX() + 0.5, center.getY() + 0.5, center.getZ() + 0.5, 12, 0.3, 0.3, 0.3, 0);
        level.playSound(null, center, SoundEvents.NOTE_BLOCK_SNARE.value(), SoundSource.BLOCKS, 1.0F, 1.0F);
    }
}
