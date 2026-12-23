package com.witcheryport.dimension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.witcheryport.Witchery;
import com.witcheryport.entity.SleepingBody;
import com.witcheryport.registry.WitcheryDimensions;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.ritual.RiteState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

@EventBusSubscriber(modid = Witchery.MODID)
public final class Dreaming {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Witchery.MODID);
    private static final Set<String> INTO_DREAM = Set.of("ingredient_icyneedle", "ingredient_mutandis");
    private static final Set<String> INTO_HOME = Set.of("ingredient_icyneedle", "somniancotton", "ingredient_disturbedcotton",
            "ingredient_mellifluoushunger", "ingredient_brewflowingspirit", "ingredient_subduedspirit");

    private Dreaming() {}

    static final Supplier<AttachmentType<Long>> LAST_KILL = ATTACHMENTS.register("last_nightmare_kill",
            () -> AttachmentType.<Long>builder(() -> 0L).serialize(Codec.LONG.fieldOf("time")).copyOnDeath().build());
    static final Supplier<AttachmentType<Integer>> SKY = ATTACHMENTS.register("dream_sky",
            () -> AttachmentType.<Integer>builder(() -> 0).sync(net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());

    private record Body(UUID id, BlockPos pos, boolean apple, int kind) {
        static final Codec<Body> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.CODEC.fieldOf("id").forGetter(Body::id),
                BlockPos.CODEC.fieldOf("pos").forGetter(Body::pos),
                Codec.BOOL.fieldOf("apple").forGetter(Body::apple),
                Codec.INT.optionalFieldOf("nightmare", -1).forGetter(Body::kind)).apply(i, Body::new));
    }

    // Only the inactive side is serialized. The active side is always the player's vanilla inventory.
    private record Rest(List<ItemStack> slots, float health, CompoundTag food, Optional<Body> body) {
        static final Codec<Rest> CODEC = RecordCodecBuilder.create(i -> i.group(
                ItemStack.OPTIONAL_CODEC.listOf().fieldOf("slots").forGetter(Rest::slots),
                Codec.FLOAT.fieldOf("health").forGetter(Rest::health),
                CompoundTag.CODEC.fieldOf("food").forGetter(Rest::food),
                Body.CODEC.optionalFieldOf("body").forGetter(Rest::body)).apply(i, Rest::new));
    }

    private static final Supplier<AttachmentType<Optional<Rest>>> REST = ATTACHMENTS.register("dream_rest",
            () -> AttachmentType.<Optional<Rest>>builder(Optional::empty)
                    .serialize(Rest.CODEC.optionalFieldOf("rest")).copyOnDeath().build());
    private static final Supplier<AttachmentType<String>> REQUEST = ATTACHMENTS.register("dream_request",
            () -> AttachmentType.<String>builder(() -> "").serialize(Codec.STRING.fieldOf("action")).build());

    private static Optional<Body> body(ServerPlayer player) {
        return player.hasData(REST) ? player.getData(REST).flatMap(Rest::body) : Optional.empty();
    }

    public static int kind(ServerPlayer player) {
        return body(player).map(b -> b.kind >= 0 ? b.kind : b.apple ? Nightmares.NIGHTMARE : Nightmares.DREAM)
                .orElse(Nightmares.DREAM);
    }

    public static boolean owns(ServerPlayer player, UUID id) {
        return body(player).filter(b -> b.id.equals(id)).isPresent();
    }

    public static boolean ghost(ServerPlayer player) {
        return player.hasData(RiteState.MANIFEST_GHOST) && player.getData(RiteState.MANIFEST_GHOST);
    }

    public static boolean canSleep(ServerPlayer player) {
        return player.level().dimension() == Level.OVERWORLD && !ghost(player) && body(player).isEmpty()
                && !player.hasData(REQUEST) && player.level().getServer().getLevel(WitcheryDimensions.SPIRIT_WORLD) != null;
    }

    // Wait until vanilla has finished replacing the consumed stack in the original hand.
    public static void sleep(ServerPlayer player, boolean apple) {
        if (canSleep(player)) player.setData(REQUEST, apple ? "apple" : "brew");
    }

    public static void wake(ServerPlayer player) {
        if (body(player).isPresent()) player.setData(REQUEST, "wake");
    }

    public static void needle(ServerPlayer player) {
        if (ghost(player)) player.setData(REQUEST, "return");
        else if (body(player).isPresent()) wake(player);
        else player.hurtServer(player.level(), player.damageSources().playerAttack(player), 1);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void lethal(LivingDamageEvent.Pre event) {
        if (event.getEntity() instanceof ServerPlayer player && !player.isCreative()
                && event.getNewDamage() >= player.getHealth() && body(player).isPresent()) {
            event.setNewDamage(0);
            wake(player);
        }
    }

    @SubscribeEvent
    static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && body(player).isPresent()
                && player.level().dimension() != WitcheryDimensions.SPIRIT_WORLD && !ghost(player)) wake(player);
    }

    @SubscribeEvent
    static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive() || !player.hasData(REQUEST)) return;
        String action = player.removeData(REQUEST);
        switch (action) {
            case "apple", "brew" -> {
                if (canSleep(player)) enter(player, action.equals("apple"));
            }
            case "return" -> {
                if (ghost(player)) SpiritManifestation.returnToSpirit(player);
            }
            case "wake" -> body(player).ifPresent(b -> awaken(player, b));
        }
    }

    private static void enter(ServerPlayer player, boolean apple) {
        ServerLevel home = player.level();
        ServerLevel spirit = home.getServer().getLevel(WitcheryDimensions.SPIRIT_WORLD);
        SleepingBody sleeper = WitcheryEntities.CORPSE.get().create(home, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
        if (sleeper == null || spirit == null) return;
        sleeper.bind(player);
        if (!home.addFreshEntity(sleeper)) return;
        int kind = Nightmares.select(home, player.blockPosition(), apple, home.getRandom().nextDouble(), home.getRandom().nextDouble());
        Body location = new Body(sleeper.getUUID(), player.blockPosition(), apple, kind);
        if (!SpiritManifestation.move(player, spirit, location.pos)) {
            sleeper.discard();
            return;
        }
        exchange(player, Optional.of(location));
        Nightmares.updateSky(spirit);
    }

    private static void awaken(ServerPlayer player, Body location) {
        if (ghost(player)) {
            SpiritManifestation.returnToSpirit(player);
            if (ghost(player)) {
                wake(player);
                return;
            }
        }
        ServerLevel home = player.level().getServer().overworld();
        if (!SpiritManifestation.move(player, home, location.pos)) {
            wake(player);
            return;
        }
        exchange(player, Optional.empty());
        ServerLevel spirit = home.getServer().getLevel(WitcheryDimensions.SPIRIT_WORLD);
        if (spirit != null) Nightmares.updateSky(spirit);
        player.clearFire();
        player.fallDistance = 0;
        if (home.getEntity(location.id) instanceof SleepingBody sleeper && player.getUUID().equals(sleeper.owner())) {
            sleeper.discard();
        }
    }

    private static void exchange(ServerPlayer player, Optional<Body> body) {
        boolean entering = body.isPresent();
        var inventory = player.getInventory();
        var food = player.getFoodData();
        TagValueOutput hunger = TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
        food.addAdditionalSaveData(hunger);
        var previous = player.getData(REST);
        List<ItemStack> slots = new ArrayList<>();
        List<ItemStack> transfer = new ArrayList<>();
        Set<String> allowed = entering ? INTO_DREAM : INTO_HOME;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.removeItemNoUpdate(i);
            if (!stack.isEmpty() && allowed.stream().anyMatch(id -> stack.is(WitcheryItems.ALL.get(id).get()))) {
                transfer.add(stack);
                slots.add(ItemStack.EMPTY);
            } else {
                slots.add(stack);
            }
        }
        player.setData(REST, Optional.of(new Rest(slots, Math.max(player.getHealth(), entering ? 1 : 10),
                hunger.buildResult(), body)));
        previous.ifPresent(rest -> {
            for (int i = 0; i < rest.slots.size(); i++) inventory.setItem(i, rest.slots.get(i));
            player.setHealth(rest.health);
            food.readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING, player.registryAccess(), rest.food));
            if (entering) food.eat(16, 0.8F);
        });
        transfer.forEach(inventory::placeItemBackInInventory);
        player.inventoryMenu.broadcastChanges();
    }
}
