package com.witcheryport.item;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import com.witcheryport.Witchery;
import com.witcheryport.entity.BoltProjectile;
import com.witcheryport.entity.BoltProjectile.Kind;
import com.witcheryport.entity.WitchHunter;
import com.witcheryport.infusion.Infusions;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.connection.ConnectionType;

/** Server checks for the handbow's use path, ammo economy and in-world projectile behavior. */
public final class HandBowSelfTest {
    private static final GameProfile PROFILE = new GameProfile(UUID.fromString("80ff043c-8288-4f36-ba54-69821f10df37"), "[WitcheryHandbowTest]");
    private static final GameProfile TARGET_PROFILE = new GameProfile(UUID.fromString("2eea8180-7a3e-4b12-8e53-07056c800061"), "[WitcheryBoltTarget]");

    private HandBowSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 20);
        if (!level.hasChunkAt(at.offset(-8, 0, -8)) || !level.hasChunkAt(at.offset(8, 0, 8))) {
            source.sendFailure(Component.literal("Handbow selftest needs the chunks around " + at + " loaded"));
            return 0;
        }
        List<String> failures = new ArrayList<>();
        FakePlayer shooter = new FakePlayer(level, PROFILE);
        FakePlayer victim = new FakePlayer(level, TARGET_PROFILE);
        shooter.connection.markClientLoaded();
        victim.connection.markClientLoaded();
        victim.setInvulnerable(false);
        shooter.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        victim.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 4.5, 0, 0);
        level.getServer().schedule(level.getServer().wrapRunnable(() -> {
            try {
                recipes(level, failures);
                handbow(level, at, shooter, failures);
                impacts(level, at, shooter, victim, failures);
            } catch (RuntimeException exception) {
                Witchery.LOGGER.error("Handbow self-test exception", exception);
                failures.add(exception.toString());
            } finally {
                for (BoltProjectile bolt : bolts(level, at)) {
                    if (bolt.getOwner() == shooter) bolt.discard();
                }
                shooter.discard();
                victim.discard();
            }
            String result = failures.isEmpty() ? "Handbow self-test: all checks passed"
                    : "Handbow self-test FAILED: " + String.join("; ", failures);
            if (failures.isEmpty()) {
                Witchery.LOGGER.info(result);
                source.sendSuccess(() -> Component.literal(result), false);
            } else {
                Witchery.LOGGER.error(result);
                source.sendFailure(Component.literal(result));
            }
        }));
        source.sendSuccess(() -> Component.literal("Handbow self-test scheduled"), false);
        return 1;
    }

    private static void recipes(ServerLevel level, List<String> failures) {
        ItemStack iron = new ItemStack(Items.IRON_INGOT);
        ItemStack stick = new ItemStack(Items.STICK);
        ItemStack thread = new ItemStack(Items.STRING);
        ItemStack feather = new ItemStack(Items.FEATHER);
        ItemStack empty = ItemStack.EMPTY;
        check(failures, craft(level, iron, new ItemStack(Items.BOW), iron, thread, stick,
                stack("ingredient_boneneedle"), empty, iron, empty).is(stack("handbow").getItem()), "handbow recipe");
        check(failures, ItemStack.matches(craft(level, empty, thread, empty, stick, stick, stick, feather, feather, feather),
                stack("ingredient_boltstake").copyWithCount(9)), "wooden bolt recipe");
        ItemStack wooden = stack("ingredient_boltstake");
        ItemStack bone = new ItemStack(Items.BONE);
        ItemStack holy = stack("ingredient_boltholy");
        ItemStack belladonna = stack("ingredient_belladonna");
        check(failures, ItemStack.matches(craft(level, empty, thread, empty, wooden, wooden, wooden, empty, feather, empty),
                stack("ingredient_boltsplitting")), "splitting bolt recipe");
        check(failures, ItemStack.matches(craft(level, wooden, bone, wooden, wooden, new ItemStack(Items.GHAST_TEAR),
                wooden, wooden, bone, wooden), holy.copyWithCount(12)), "bone bolt recipe");
        check(failures, ItemStack.matches(craft(level, stack("ingredient_nullcatalyst"), belladonna, belladonna, holy, holy, holy,
                empty, empty, empty), stack("ingredient_boltantimagic").copyWithCount(3)), "nullifying bolt recipe");
        check(failures, ItemStack.matches(craft(level, empty, stack("ingredient_silverdust"), empty, wooden, wooden, wooden,
                empty, empty, empty), stack("ingredient_boltsilver").copyWithCount(3)), "silver bolt recipe");
    }

    private static ItemStack craft(ServerLevel level, ItemStack... items) {
        CraftingInput grid = CraftingInput.of(3, 3, List.of(items));
        return level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, grid, level)
                .map(recipe -> recipe.value().assemble(grid)).orElse(ItemStack.EMPTY);
    }

    private static void handbow(ServerLevel level, BlockPos at, FakePlayer player, List<String> failures) {
        ItemStack bow = stack("handbow");
        ItemStack wooden = stack("ingredient_boltstake").copyWithCount(2);
        ItemStack silver = stack("ingredient_boltsilver").copyWithCount(2);
        ItemStack split = stack("ingredient_boltsplitting");
        player.setItemInHand(InteractionHand.MAIN_HAND, bow);
        player.getInventory().setItem(1, wooden);
        player.getInventory().setItem(2, silver);
        HandBowItem item = (HandBowItem) bow.getItem();
        check(failures, !use(item, level, player, 20, false) && wooden.getCount() == 2, "unloaded bow cannot fire");
        check(failures, !use(item, level, player, 9, true) && wooden.getCount() == 2, "early release cannot load");
        check(failures, use(item, level, player, 10, true) && wooden.getCount() == 1 && bow.getDamageValue() == 0,
                "loading consumes one bolt without wearing the bow");
        check(failures, use(item, level, player, 10, true) && silver.getCount() == 1 && wooden.getCount() == 2,
                "switching to silver returns the already loaded wooden bolt");
        TagValueOutput savedBow = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        savedBow.store("bow", ItemStack.CODEC, bow);
        bow = TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), savedBow.buildResult())
                .read("bow", ItemStack.CODEC).orElseThrow();
        player.setItemInHand(InteractionHand.MAIN_HAND, bow);
        check(failures, use(item, level, player, 1, false) && bow.getDamageValue() == 2 && silver.getCount() == 1,
                "reloaded bow fires immediately and takes two wear without spending another bolt");
        List<BoltProjectile> shots = bolts(level, at);
        check(failures, shots.size() == 1 && shots.getFirst().kind() == Kind.SILVER, "saved bow shoots the selected silver bolt");
        shots.forEach(BoltProjectile::discard);
        check(failures, use(item, level, player, 10, true) && silver.isEmpty(), "next load prefers the last selected bolt");
        check(failures, use(item, level, player, 20, false), "charged bolt fires");
        check(failures, bolts(level, at).stream().allMatch(BoltProjectile::isCritArrow), "one second produces a critical shot");
        bolts(level, at).forEach(BoltProjectile::discard);
        player.getInventory().setItem(1, ItemStack.EMPTY);
        player.getInventory().setItem(3, split);
        check(failures, use(item, level, player, 10, true) && use(item, level, player, 1, false) && split.isEmpty(),
                "fallback loads and consumes the splitting bolt");
        shots = bolts(level, at);
        check(failures, shots.size() == 3 && shots.stream().anyMatch(b -> b.getDeltaMovement().x < -0.4)
                && shots.stream().anyMatch(b -> b.getDeltaMovement().x > 0.4), "splitting bolt launches a spread of three");
        shots.forEach(BoltProjectile::discard);
        check(failures, !use(item, level, player, 20, true) && bolts(level, at).isEmpty(), "no ammunition leaves the bow unloaded");

        ItemStack nullifying = stack("ingredient_boltantimagic").copyWithCount(2);
        player.getInventory().setItem(1, nullifying);
        check(failures, use(item, level, player, 10, true) && use(item, level, player, 1, false)
                && bolts(level, at).stream().anyMatch(b -> b.kind() == Kind.NULLIFYING), "ordinary clothes fire a weak nullifying bolt");
        bolts(level, at).forEach(BoltProjectile::discard);
        player.setItemSlot(EquipmentSlot.HEAD, stack("hunterhat"));
        player.setItemSlot(EquipmentSlot.CHEST, stack("huntercoat"));
        player.setItemSlot(EquipmentSlot.LEGS, stack("hunterlegs"));
        player.setItemSlot(EquipmentSlot.FEET, stack("hunterboots"));
        Infusions.infuse(player, Infusions.LIGHT, 20);
        check(failures, use(item, level, player, 10, true) && use(item, level, player, 1, false)
                && Infusions.charges(player) == 0 && bolts(level, at).stream().anyMatch(b -> b.kind() == Kind.POWERED_NULLIFYING),
                "full hunter set powers the bolt and spends the shooter's infusion");
        bolts(level, at).forEach(BoltProjectile::discard);
    }

    private static boolean use(HandBowItem item, ServerLevel level, FakePlayer player, int elapsed, boolean crouch) {
        player.setShiftKeyDown(crouch);
        ItemStack bow = player.getMainHandItem();
        if (!item.use(level, player, InteractionHand.MAIN_HAND).consumesAction()) return false;
        try {
            return item.releaseUsing(bow, level, player, item.getUseDuration(bow, player) - elapsed);
        } finally {
            player.stopUsingItem();
        }
    }

    private static void impacts(ServerLevel level, BlockPos at, FakePlayer shooter, FakePlayer victim, List<String> failures) {
        Mob zombie = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
        Mob wolf = WitcheryEntities.WOLFMAN.get().create(level, EntitySpawnReason.COMMAND);
        WitchHunter hunter = WitcheryEntities.WITCHHUNTER.get().create(level, EntitySpawnReason.COMMAND);
        if (zombie == null || wolf == null || hunter == null) throw new IllegalStateException("Could not create bolt fixtures");
        hunter.snapTo(shooter.getX(), shooter.getY(), shooter.getZ(), 0, 0);
        BlockPos wall = at.offset(0, 1, 3);
        var oldWall = level.getBlockState(wall);
        try {
            for (Mob target : List.of(zombie, wolf)) {
                target.setNoAi(true);
                target.setNoGravity(true);
                target.setPersistenceRequired();
                target.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 4.5, 0, 0);
            }
            check(failures, level.addFreshEntity(zombie), "zombie fixture spawned");
            float health = zombie.getHealth();
            BoltProjectile wooden = aimed(level, shooter, Kind.WOODEN);
            fly(wooden, 8);
            float ordinary = health - zombie.getHealth();
            zombie.setHealth(health);
            zombie.invulnerableTime = 0;
            zombie.setDeltaMovement(Vec3.ZERO);
            BoltProjectile holy = aimed(level, shooter, Kind.HOLY);
            fly(holy, 8);
            check(failures, ordinary > 0 && health - zombie.getHealth() > ordinary && holy.isRemoved(),
                    "bone bolt hits undead for increased damage and is consumed on impact");

            zombie.setHealth(health);
            zombie.invulnerableTime = 0;
            zombie.setDeltaMovement(Vec3.ZERO);
            shooter.setItemSlot(EquipmentSlot.CHEST, stack("quiverofmog"));
            shooter.setItemSlot(EquipmentSlot.LEGS, stack("gurdleofgulg"));
            shooter.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            fly(aimed(level, shooter, Kind.WOODEN), 8);
            check(failures, Math.abs(health - zombie.getHealth() - ordinary) < 0.01F && !zombie.hasEffect(MobEffects.BLINDNESS),
                    "goblin gear does not turn a handbow bolt into a magic arrow or an unarmed hit");

            zombie.setHealth(health);
            zombie.invulnerableTime = 0;
            zombie.setDeltaMovement(Vec3.ZERO);
            ItemStack enchanted = stack("handbow");
            var enchantments = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
            enchanted.enchant(enchantments.getOrThrow(Enchantments.POWER), 4);
            enchanted.enchant(enchantments.getOrThrow(Enchantments.PUNCH), 2);
            enchanted.enchant(enchantments.getOrThrow(Enchantments.FLAME), 1);
            shooter.setItemInHand(InteractionHand.MAIN_HAND, enchanted);
            shooter.getInventory().setItem(1, stack("ingredient_boltstake"));
            HandBowItem item = (HandBowItem) enchanted.getItem();
            if (!use(item, level, shooter, 10, true) || !use(item, level, shooter, 1, false)) {
                throw new IllegalStateException("Could not fire enchanted bow");
            }
            BoltProjectile enchantedBolt = bolts(level, at).getFirst();
            check(failures, enchantedBolt.isOnFire(), "Flame ignites handbow bolts");
            enchantedBolt.setDeltaMovement(0, 0, 1);
            fly(enchantedBolt, 8);
            check(failures, health - zombie.getHealth() > ordinary && zombie.isOnFire() && zombie.getDeltaMovement().z > 0.65,
                    "Power, Flame and Punch affect a real handbow impact");
            zombie.discard();

            check(failures, level.addFreshEntity(wolf), "werewolf fixture spawned");
            health = wolf.getHealth();
            fly(aimed(level, shooter, Kind.WOODEN), 8);
            ordinary = health - wolf.getHealth();
            wolf.setHealth(health);
            wolf.invulnerableTime = 0;
            wolf.setDeltaMovement(Vec3.ZERO);
            fly(aimed(level, shooter, Kind.SILVER), 8);
            check(failures, health - wolf.getHealth() > ordinary, "silver bolt receives the werewolf damage bonus");
            hunter.performRangedAttack(wolf, 1.0F);
            List<BoltProjectile> hunterShots = bolts(level, at).stream().filter(bolt -> bolt.getOwner() == hunter).toList();
            check(failures, hunterShots.size() == 1 && hunterShots.getFirst().kind() == Kind.SILVER
                    && hunterShots.getFirst().pickup == AbstractArrow.Pickup.DISALLOWED, "witch hunter fires unrecoverable silver bolts at werewolves");
            hunterShots.forEach(BoltProjectile::discard);
            wolf.discard();

            level.addNewPlayer(victim);
            Infusions.infuse(victim, Infusions.LIGHT, 20);
            victim.addEffect(new MobEffectInstance(MobEffects.SPEED, 200));
            victim.addEffect(new MobEffectInstance(MobEffects.POISON, 200));
            BoltProjectile weak = aimed(level, hunter, Kind.NULLIFYING);
            fly(weak, 8);
            check(failures, weak.isRemoved() && victim.hasEffect(MobEffects.SPEED) && Infusions.charges(victim) == 20,
                    "weak nullifying bolt does not remove effects or infusion");
            victim.invulnerableTime = 0;
            victim.setDeltaMovement(Vec3.ZERO);
            BoltProjectile powered = aimed(level, hunter, Kind.POWERED_NULLIFYING);
            fly(powered, 8);
            check(failures, !victim.hasEffect(MobEffects.SPEED) && victim.hasEffect(MobEffects.POISON)
                    && Infusions.charges(victim) == 10 && powered.isRemoved(), "powered bolt dispels ordinary effects and drains half maximum infusion");

            level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
            float beforeWall = victim.getHealth();
            BoltProjectile blocked = aimed(level, shooter, Kind.SILVER);
            blocked.pickup = AbstractArrow.Pickup.ALLOWED;
            fly(blocked, 12);
            check(failures, !blocked.isRemoved() && victim.getHealth() == beforeWall, "wall stops silver bolt before the target");
            TagValueOutput saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
            blocked.saveWithoutId(saved);
            BoltProjectile reloaded = WitcheryEntities.BOLT.get().create(level, EntitySpawnReason.LOAD);
            BoltProjectile replica = new BoltProjectile(WitcheryEntities.BOLT.get(), level);
            check(failures, reloaded != null && blocked.getEntityData().getNonDefaultValues() != null, "bolt has saved and tracked state");
            if (reloaded != null) {
                reloaded.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved.buildResult()));
                check(failures, reloaded.kind() == Kind.SILVER && reloaded.pickup == AbstractArrow.Pickup.ALLOWED,
                        "save preserves embedded bolt kind and pickup");
                reloaded.discard();
            }
            var tracked = blocked.getEntityData().getNonDefaultValues();
            if (tracked != null) {
                RegistryFriendlyByteBuf wire = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess(), ConnectionType.NEOFORGE);
                try {
                    ClientboundSetEntityDataPacket.STREAM_CODEC.encode(wire, new ClientboundSetEntityDataPacket(blocked.getId(), tracked));
                    replica.getEntityData().assignValues(ClientboundSetEntityDataPacket.STREAM_CODEC.decode(wire).packedItems());
                } finally {
                    wire.release();
                }
            }
            check(failures, replica.kind() == Kind.SILVER, "tracked state sends silver kind to the renderer");
            replica.discard();
            blocked.playerTouch(shooter);
            check(failures, blocked.isRemoved() && shooter.getInventory().contains(stack("ingredient_boltstake")),
                    "embedded silver bolt recovers as a wooden bolt");
            BoltProjectile expiring = aimed(level, shooter, Kind.HOLY);
            fly(expiring, 1220);
            check(failures, expiring.isRemoved(), "an embedded uncollected bolt despawns");
        } finally {
            zombie.discard();
            wolf.discard();
            for (BoltProjectile bolt : bolts(level, at)) {
                if (bolt.getOwner() == hunter) bolt.discard();
            }
            hunter.discard();
            level.setBlockAndUpdate(wall, oldWall);
        }
    }

    private static BoltProjectile aimed(ServerLevel level, LivingEntity shooter, Kind kind) {
        BoltProjectile bolt = new BoltProjectile(level, shooter, kind, ItemStack.EMPTY);
        bolt.setDeltaMovement(0, 0, 1);
        if (!level.addFreshEntity(bolt)) throw new IllegalStateException("Could not create " + kind + " bolt");
        return bolt;
    }

    private static void fly(BoltProjectile bolt, int ticks) {
        for (int i = 0; i < ticks && !bolt.isRemoved(); i++) bolt.tick();
    }

    private static List<BoltProjectile> bolts(ServerLevel level, BlockPos at) {
        return level.getEntitiesOfClass(BoltProjectile.class, new net.minecraft.world.phys.AABB(at).inflate(8));
    }

    private static ItemStack stack(String id) {
        return new ItemStack(WitcheryItems.ALL.get(id).get());
    }

    private static void check(List<String> failures, boolean passed, String scenario) {
        if (!passed) failures.add(scenario);
    }
}
