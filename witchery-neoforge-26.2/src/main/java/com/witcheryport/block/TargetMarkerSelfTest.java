package com.witcheryport.block;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Config;
import com.witcheryport.Witchery;
import com.witcheryport.block.entity.AltarBlockEntity;
import com.witcheryport.block.entity.AreaMarkerBlockEntity;
import com.witcheryport.block.entity.CauldronBlockEntity;
import com.witcheryport.block.entity.CircleBlockEntity;
import com.witcheryport.brew.BrewData;
import com.witcheryport.brew.BrewRitual;
import com.witcheryport.brew.Brewing;
import com.witcheryport.entity.BrewDroplet;
import com.witcheryport.entity.ThrownBrew;
import com.witcheryport.item.Taglocks;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryComponents.BoundEntity;
import com.witcheryport.registry.WitcheryEffects;
import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.CircleConfig;
import com.witcheryport.ritual.RiteRegistry;
import com.witcheryport.ritual.RitualStep;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Exercises the registered pull rite and real cauldron completion/refund paths against the placed statues. */
public final class TargetMarkerSelfTest {
    private static final String DAMPENING = "witchery.rite.blackmagicdampening";
    private static final String VOODOO = "witchery.rite.voodooprotectionactivated";
    private static final String DIRECTED = "decursedirected";
    private static final String TELEPORT = "decurseteleport";
    private static final List<String> BASE_BREW = List.of("witchery:ingredient_mandrakeroot", "minecraft:nether_wart",
            "witchery:ingredient_tearofthegoddess", "witchery:ingredient_diamondvapour", "minecraft:spider_eye");

    private TargetMarkerSelfTest() {}

    public static int run(CommandSourceStack source, boolean pull) {
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 48);
        String label = pull ? "Pull marker selftest" : "Brew marker selftest";
        BlockPos min = at.offset(-18, -2, -18), max = at.offset(48, 36, 18);
        if (!level.dimension().equals(Level.OVERWORLD) || !level.hasChunksAt(min, max)
                || !level.getEntitiesOfClass(Entity.class, AABB.encapsulatingFullBlocks(min, max)).isEmpty()) {
            source.sendFailure(Component.literal(label + " requires loaded empty sky near " + at));
            return 0;
        }
        try (Fixture fixture = new Fixture(level, at, pull)) {
            fixture.setup();
            fixture.matrix();
            fixture.priority();
            fixture.otherWorld();
            if (!pull) fixture.brewFailuresAndDispersals();
            if (!fixture.failures.isEmpty()) throw new IllegalStateException(String.join("; ", fixture.failures));
            Witchery.LOGGER.info("{} passed at {}", label, at);
            source.sendSuccess(() -> Component.literal(label + " passed"), false);
            return 1;
        } catch (RuntimeException error) {
            Witchery.LOGGER.error("{} FAILED", label, error);
            source.sendFailure(Component.literal(label + " FAILED: " + error.getMessage()));
            return 0;
        }
    }

    private static final class Fixture implements AutoCloseable {
        private final ServerLevel level;
        private final BlockPos at, target, wolf, mandrake, overlap, casterMarker, fetish;
        private final AABB drops, area;
        private final boolean pull;
        private final boolean oldDirected = Config.DECURSE_DIRECTED_ENABLED.get(), oldTeleport = Config.DECURSE_TELEPORT_PULL_ENABLED.get();
        private final int oldDirectedRadius = Config.DECURSE_DIRECTED_PROTECT_RADIUS.get(), oldTeleportRadius = Config.DECURSE_TELEPORT_PULL_PROTECT_RADIUS.get();
        private final List<BlockPos> created = new ArrayList<>();
        private final List<String> failures = new ArrayList<>();
        private final List<TestPlayer> players = new ArrayList<>();
        private TestPlayer caster, victim;
        private CircleBlockEntity circle;
        private CauldronBlockEntity pot;
        private AltarBlockEntity altar;

        Fixture(ServerLevel level, BlockPos at, boolean pull) {
            this.level = level;
            this.at = at;
            this.pull = pull;
            target = at.east(24);
            wolf = target.west(8);
            mandrake = target.east(8);
            overlap = target.south(2);
            casterMarker = at.north(10);
            fetish = target.north(2);
            drops = new AABB(at).inflate(8, 3, 8);
            area = new AABB(at.offset(-18, -2, -18)).minmax(new AABB(at.offset(48, 36, 18)));
        }

        void setup() {
            for (int row = 0; row < 17; row++) {
                for (int col = 0; col < 17; col++) {
                    if (CircleConfig.PATTERN[row].charAt(col) != '2') continue;
                    BlockPos glyph = at.offset(col - 8, 0, row - 8);
                    place(glyph.below(), Blocks.STONE.defaultBlockState());
                    place(glyph, block(pull ? "circleglyphotherwhere" : "circleglyphritual"));
                }
            }
            place(at.below(), Blocks.STONE.defaultBlockState());
            place(at, block(pull ? "circle" : "cauldron"));
            if (pull) circle = (CircleBlockEntity) level.getBlockEntity(at);
            else pot = (CauldronBlockEntity) level.getBlockEntity(at);
            BlockPos power = at.offset(7, 0, 6);
            place(power, block("altar"));
            altar = (AltarBlockEntity) level.getBlockEntity(power);
            caster = join("MarkerCaster", at.west(6));
            victim = join("MarkerVictim", target);
            radii(12, 12);
        }

        void matrix() {
            for (boolean directed : List.of(false, true)) {
                for (boolean teleport : List.of(false, true)) {
                    flags(directed, teleport);
                    marker(wolf, DIRECTED);
                    cast("wolf " + directed + "/" + teleport, !pull && directed);
                    marker(wolf, null);
                    marker(mandrake, TELEPORT);
                    cast("mandrake " + directed + "/" + teleport, teleport);
                    marker(wolf, DIRECTED);
                    cast("both " + directed + "/" + teleport, teleport || !pull && directed);
                    marker(wolf, null);
                    marker(mandrake, null);
                }
            }
            flags(true, true);
            marker(wolf, DIRECTED);
            marker(mandrake, TELEPORT);
            radii(12, 6);
            cast("only directed radius reaches target", !pull);
            radii(6, 12);
            cast("only teleport radius reaches target", true);
            radii(6, 6);
            cast("outside both radii", false);
            radii(12, 12);
            ((AreaMarkerBlockEntity) level.getBlockEntity(wolf)).rememberKiller(victim.getUUID());
            ((AreaMarkerBlockEntity) level.getBlockEntity(mandrake)).rememberKiller(victim.getUUID());
            cast("killer excluded from both statues", false);
            marker(overlap, TELEPORT);
            cast("overlapping unmarked statue protects killer", true);
            marker(wolf, null);
            marker(mandrake, null);
            marker(overlap, null);
            marker(casterMarker, TELEPORT);
            cast("statue at caster only", false);
            marker(casterMarker, null);
        }

        void priority() {
            marker(mandrake, TELEPORT);
            place(fetish, block("scarecrow"));
            ItemStack enchanted = stack("scarecrow");
            enchanted.set(WitcheryComponents.SPIRIT_EFFECT.get(), 1);
            level.getBlockEntity(fetish).applyComponentsFromItemStack(enchanted);

            reset();
            ItemStack doll = doll();
            perform("marker before anti-voodoo", true, DAMPENING, () -> {});
            expect("marker preserves enhanced poppet", doll.getDamageValue() == 0);

            reset();
            doll = doll();
            wearHunterSet();
            perform("clothes plus marker and poppet", true, DAMPENING, () -> {});
            expect("clothing and marker preserve poppet", doll.getDamageValue() == 0);

            reset();
            doll = doll();
            perform("statue removed during preparation", true, VOODOO, () -> marker(mandrake, null));
            expect("removed marker allows poppet wear", doll.getDamageValue() == 350);

            marker(mandrake, TELEPORT);
            reset();
            perform("statue removed during preparation without poppet", false, null, () -> marker(mandrake, null));
            cast("repeat after completed ritual", false);

            if (pull) {
                reset();
                doll = doll();
                marker(mandrake, TELEPORT);
                victim.addEffect(new MobEffectInstance(WitcheryEffects.ALL.get("enderinhibition"), 600));
                perform("marker before ender inhibition and poppet", true, DAMPENING, () -> {});
                expect("inhibited target's poppet not worn", doll.getDamageValue() == 0);
                marker(mandrake, null);
                reset();
                level.removeBlock(fetish, false);
                doll = doll();
                perform("ordinary poppet cannot stop pull", false, null, () -> {});
                expect("ordinary poppet unchanged", doll.getDamageValue() == 0);
                reset();
                victim.addEffect(new MobEffectInstance(WitcheryEffects.ALL.get("enderinhibition"), 600));
                perform("ender inhibition remains effective", true, null, () -> {});
                reset();
                marker(mandrake, TELEPORT);
                ItemStack waystone = stack("ingredient_waystonebound");
                BlockPos destination = target.west(6);
                waystone.set(WitcheryComponents.BOUND_LOCATION.get(), GlobalPos.of(level.dimension(), destination));
                expect("local waystone still moves protected player",
                        rite(5, victim.blockPosition(), waystone) == RitualStep.Result.COMPLETED
                                && victim.position().distanceTo(Vec3.atBottomCenterOf(destination)) < 0.01);
                marker(mandrake, null);
            }
        }

        void otherWorld() {
            ServerLevel nether = level.getServer().getLevel(Level.NETHER);
            require(nether != null, "Nether loaded");
            BlockPos pos = target.atY(nether.getMaxY() - 12);
            BlockPos statue = pos.north(2);
            require(nether.hasChunkAt(pos) && nether.hasChunkAt(statue) && nether.isEmptyBlock(pos)
                    && nether.isEmptyBlock(pos.above()) && nether.isEmptyBlock(statue), "empty loaded Nether fixture near " + pos);
            var pig = EntityTypes.PIG.create(nether, EntitySpawnReason.COMMAND);
            require(pig != null, "create Nether target");
            try {
                pig.setNoGravity(true);
                pig.setNoAi(true);
                pig.setPersistenceRequired();
                pig.snapTo(Vec3.atBottomCenterOf(pos));
                require(nether.addFreshEntity(pig), "add Nether target");
                require(nether.setBlockAndUpdate(statue, block(TELEPORT)), "place Nether marker");
                ItemStack kit = stack("taglockkit");
                Taglocks.set(kit, 1, new BoundEntity(pig.getUUID(), pig.getPlainTextName()));
                if (pull) {
                    caster.messages.clear();
                    expect("marker protects target in another dimension", rite(6, at, kit) == RitualStep.Result.ABORTED_REFUND
                            && pig.level() == nether && pig.position().equals(Vec3.atBottomCenterOf(pos))
                            && caster.messages.equals(List.of(DAMPENING)));
                } else {
                    BrewData directed = data(BASE_BREW, "witchery:taglockkit");
                    expect("cross-dimensional target fails before protection", BrewRitual.update(level, at, directed, 6, 1, null, pig.getUUID())
                            == BrewRitual.Status.FAILED_DISTANCE && !pig.hasEffect(MobEffects.POISON));
                }
            } finally {
                var found = Taglocks.find(level.getServer(), pig.getUUID());
                if (found != null) found.discard();
                pig.discard();
                nether.removeBlock(statue, false);
            }
        }

        private RitualStep.Result rite(int id, BlockPos pos, ItemStack offering) {
            var recipe = RiteRegistry.all().stream().filter(r -> r.id() == id).findFirst().orElseThrow();
            var steps = recipe.createSteps(new AABB(pos).inflate(3));
            var ritual = new ActiveRitual(recipe, steps, caster.getUUID(), 0);
            ritual.sacrificedItems().add(new RitualStep.SacrificedItem(offering, pos));
            return steps.getLast().run(level, pos, 20, ritual);
        }

        void brewFailuresAndDispersals() {
            marker(mandrake, TELEPORT);
            reset();
            ItemStack doll = doll();
            BrewData directed = data(BASE_BREW, "witchery:taglockkit");
            expect("missing target fails despite marker", BrewRitual.update(level, at, directed, 0, 1, null, UUID.randomUUID()) == BrewRitual.Status.FAILED);
            GlobalPos foreign = GlobalPos.of(Level.NETHER, target);
            expect("missing target precedes wrong dimension", BrewRitual.update(level, at, directed, 0, 1, foreign, UUID.randomUUID()) == BrewRitual.Status.FAILED);
            expect("wrong dimension fails despite marker", BrewRitual.update(level, at, directed, 0, 1, foreign, victim.getUUID()) == BrewRitual.Status.FAILED_DISTANCE);
            victim.snapTo(Vec3.atBottomCenterOf(at.east(38)));
            expect("distance failure before protection", BrewRitual.update(level, at, directed, 0, 1, null, victim.getUUID()) == BrewRitual.Status.FAILED_DISTANCE);
            victim.snapTo(Vec3.atBottomCenterOf(target));
            List<String> hellgate = new ArrayList<>(BASE_BREW.subList(0, 4));
            hellgate.add("witchery:ingredient_refinedevil");
            BrewData gated = data(hellgate, "witchery:taglockkit");
            expect("invalid circle before protection", BrewRitual.update(level, at, gated, 0, 1, null, victim.getUUID()) == BrewRitual.Status.FAILED_INVALID_CIRCLES);
            BrewData transpose = data(BASE_BREW.subList(0, 4), "minecraft:ender_pearl", "witchery:taglockkit");
            expect("invalid transposition circle", BrewRitual.update(level, at, transpose, 0, 1, null, victim.getUUID()) == BrewRitual.Status.FAILED_INVALID_CIRCLES);
            expect("out of range before invalid circle", BrewRitual.update(level, at, gated, 0, 1, foreign, victim.getUUID()) == BrewRitual.Status.FAILED_DISTANCE);
            ItemStack taglock = bound("taglockkit");
            prepareBrew(hellgate, taglock.copy(), 1.4 - 0.2);
            pot.ritualPulse(level, at);
            expect("invalid circle returns the bound taglock and retains the brew", pot.getWater() == 3000
                    && pot.getBrew().items().equals(hellgate) && !pot.isRitualInProgress() && items().size() == 1
                    && ItemStack.matches(items().getFirst().getItem(), taglock));
            pot.drain(pot.getWater());
            clearDrops();
            CircleConfig.convertRing(level, at, 2, 3);
            expect("valid infernal circle completes protected hellgate", BrewRitual.update(level, at, gated, 0, 1, null, victim.getUUID()) == BrewRitual.Status.COMPLETE
                    && !victim.hasEffect(WitcheryEffects.ALL.get("hellishaura")));
            CircleConfig.convertRing(level, at, 2, 2);
            Vec3 before = victim.position();
            expect("valid otherwhere circle completes protected transposition", BrewRitual.update(level, at, transpose, 0, 1, null, victim.getUUID()) == BrewRitual.Status.COMPLETE
                    && victim.position().equals(before));
            CircleConfig.convertRing(level, at, 2, 1);
            expect("errors preserve poppet and effects", doll.getDamageValue() == 0 && !victim.hasEffect(MobEffects.POISON));

            // The same poison still reaches a protected target from a thrown bottle and from a location ritual.
            victim.getInventory().clearContent();
            BrewData poison = data(BASE_BREW, "minecraft:gunpowder");
            ItemStack bottle = Brewing.bottle(poison, stack("brewbottle"));
            caster.setItemInHand(InteractionHand.MAIN_HAND, bottle);
            bottle.getItem().use(level, caster, InteractionHand.MAIN_HAND);
            List<ThrownBrew> projectiles = level.getEntitiesOfClass(ThrownBrew.class, area);
            require(projectiles.size() == 1 && caster.getItemInHand(InteractionHand.MAIN_HAND).isEmpty(), "throw consumes the splash bottle");
            ThrownBrew projectile = projectiles.getFirst();
            projectile.snapTo(victim.position().add(0, 3, 0));
            projectile.setDeltaMovement(0, -0.5, 0);
            for (int i = 0; i < 80 && projectile.isAlive(); i++) projectile.tick();
            expect("thrown brew hits protected target", projectile.isRemoved() && victim.hasEffect(MobEffects.POISON));
            victim.removeAllEffects();
            BrewData splash = data(poison.items(), "witchery:ingredient_dogtongue");
            GlobalPos location = GlobalPos.of(level.dimension(), target);
            expect("location ritual reaches protected target", BrewRitual.update(level, at, splash, 0, 1, location, null) == BrewRitual.Status.COMPLETE
                    && victim.hasEffect(MobEffects.POISON));
            victim.removeAllEffects();
            BrewData rain = data(List.of("witchery:ingredient_wormwood"), BASE_BREW.toArray(String[]::new));
            rain = Brewing.add(rain, Brewing.actionFor("witchery:ingredient_dogtongue"));
            expect("rain ritual still runs", BrewRitual.update(level, at, rain, 0, 1, location, null) == BrewRitual.Status.ONGOING);
            List<BrewDroplet> droplets = level.getEntitiesOfClass(BrewDroplet.class, area);
            require(!droplets.isEmpty(), "rain spawns droplets around protected target");
            var drop = droplets.getFirst();
            drop.snapTo(victim.position().add(0, 3, 0));
            for (int i = 0; i < 80 && drop.isAlive(); i++) drop.tick();
            expect("rain droplet hits protected target", drop.isRemoved() && victim.hasEffect(MobEffects.POISON));
            level.getEntitiesOfClass(BrewDroplet.class, area).forEach(Entity::discard);
        }

        private void cast(String label, boolean immune) {
            reset();
            perform(label, immune, immune ? DAMPENING : null, () -> {});
        }

        private void perform(String label, boolean immune, String message, Runnable duringPreparation) {
            if (pull) pull(label, immune, message, duringPreparation);
            else brew(label, immune, duringPreparation);
        }

        private void pull(String label, boolean immune, String message, Runnable duringPreparation) {
            List<ItemStack> offered = List.of(bound("taglockkit"), stack("ingredient_waystone"), stack("ingredient_enderdew"), stack("minecraft:iron_pickaxe"));
            caster.messages.clear();
            altar.chargeForTest(3000);
            Vec3 start = victim.position();
            for (ItemStack item : offered) {
                ItemEntity drop = new ItemEntity(level, at.getX()+0.5, at.getY()+0.5, at.getZ()+0.5, item.copy());
                drop.setNoGravity(true);
                drop.setPickUpDelay(32767);
                require(level.addFreshEntity(drop), "offer item");
            }
            require(circle.activate(level, caster, 0) == 1, "registered pull rite matches");
            for (int i = 0; i < 600 && circle.isRitualActive() && !items().isEmpty(); i++) tickCircle();
            require(circle.isRitualActive() && items().isEmpty(), "offerings sacrificed before application");
            duringPreparation.run();
            for (int i = 0; i < 600 && circle.isRitualActive(); i++) tickCircle();
            List<ItemEntity> returned = items();
            expect(label + " ritual ended & power spent", !circle.isRitualActive() && altar.getPower() == 0);
            expect(label + " coordinates/dimension", victim.level() == level
                    && victim.position().distanceTo(immune ? start : Vec3.atBottomCenterOf(at.above())) < 0.01);
            expect(label + " offerings", immune ? returned.size() == offered.size() && offered.stream().allMatch(item -> returned.stream()
                    .anyMatch(drop -> ItemStack.matches(drop.getItem(), item))) : returned.isEmpty());
            expect(label + " message " + caster.messages, caster.messages.equals(message == null ? List.of() : List.of(message)));
            clearDrops();
        }

        private void tickCircle() {
            CircleBlockEntity.serverTick(level, at, level.getBlockState(at), circle);
        }

        private void brew(String label, boolean immune, Runnable duringPreparation) {
            prepareBrew(BASE_BREW, bound("taglockkit"), 1.4 - 0.2);
            duringPreparation.run();
            pot.ritualPulse(level, at);
            expect(label + " effect", victim.hasEffect(MobEffects.POISON) != immune);
            expect(label + " cauldron consumed all ingredients and power", !pot.isFilled() && !pot.hasBrew()
                    && !pot.isRitualInProgress() && items().isEmpty() && altar.getPower() == 0);
            pot.drain(pot.getWater());
            clearDrops();
        }

        private void prepareBrew(List<String> ingredients, ItemStack catalyst, double powerScale) {
            require(pot.fill(3000) == 3000, "empty cauldron");
            pot.primeForTest();
            for (String id : ingredients) throwIntoPot(stack(id));
            throwIntoPot(catalyst);
            pot.primeForTest();
            int cost = (int) Math.floor(pot.getPower() * powerScale);
            altar.chargeForTest(cost);
            for (int i = 0; i < 20; i++) pot.ritualPulse(level, at);
            require(pot.isFilled() && pot.getRitualTicks() == 20 && !victim.hasEffect(MobEffects.POISON), "cauldron is preparing");
        }

        private void throwIntoPot(ItemStack stack) {
            ItemEntity drop = new ItemEntity(level, at.getX()+0.5, at.getY()+0.5, at.getZ()+0.5, stack);
            level.getBlockState(at).entityInside(level, at, drop, InsideBlockEffectApplier.NOOP, true);
            require(drop.isRemoved() && drop.getItem().isEmpty(), "cauldron consumed ingredient " + stack);
        }

        private ItemStack doll() {
            ItemStack doll = bound("poppet_protectvoodoo");
            victim.getInventory().setItem(0, doll);
            return doll;
        }

        private ItemStack bound(String name) {
            ItemStack item = stack(name);
            Taglocks.set(item, 1, new BoundEntity(victim.getUUID(), victim.getPlainTextName()));
            return item;
        }

        private void reset() {
            victim.snapTo(Vec3.atBottomCenterOf(target));
            victim.removeAllEffects();
            victim.getInventory().clearContent();
            for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
                victim.setItemSlot(slot, ItemStack.EMPTY);
            }
        }

        private void wearHunterSet() {
            victim.setItemSlot(EquipmentSlot.HEAD, stack("hunterhat"));
            victim.setItemSlot(EquipmentSlot.CHEST, stack("huntercoat"));
            victim.setItemSlot(EquipmentSlot.LEGS, stack("hunterlegs"));
            victim.setItemSlot(EquipmentSlot.FEET, stack("hunterboots"));
            for (long seed = 0; seed < 10000; seed++) {
                victim.getRandom().setSeed(seed);
                if (victim.getRandom().nextDouble() < 0.9) {
                    victim.getRandom().setSeed(seed);
                    return;
                }
            }
            throw new IllegalStateException("no hunter protection roll");
        }

        private TestPlayer join(String name, BlockPos pos) {
            TestPlayer player = new TestPlayer(level, name);
            player.snapTo(Vec3.atBottomCenterOf(pos));
            level.addNewPlayer(player);
            require(level.getServer().getPlayerList().getPlayersByUUID().putIfAbsent(player.getUUID(), player) == null, "register player");
            players.add(player);
            return player;
        }

        private void marker(BlockPos pos, String id) {
            if (id == null) level.removeBlock(pos, false);
            else place(pos, block(id));
        }

        private void place(BlockPos pos, BlockState state) {
            require(level.isEmptyBlock(pos) && level.setBlockAndUpdate(pos, state), "empty block fixture at " + pos);
            created.add(pos);
        }

        private List<ItemEntity> items() {
            return level.getEntitiesOfClass(ItemEntity.class, drops);
        }

        private void clearDrops() {
            items().forEach(Entity::discard);
            level.getEntitiesOfClass(LightningBolt.class, area).forEach(Entity::discard);
        }

        private void expect(String label, boolean success) {
            if (!success) failures.add(label);
        }

        @Override
        public void close() {
            clearDrops();
            level.getEntitiesOfClass(BrewDroplet.class, area).forEach(Entity::discard);
            level.getEntitiesOfClass(ThrownBrew.class, area).forEach(Entity::discard);
            for (TestPlayer player : players) {
                level.getServer().getPlayerList().getPlayersByUUID().remove(player.getUUID(), player);
                level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            }
            for (int i = created.size()-1; i >= 0; i--) level.removeBlock(created.get(i), false);
            flags(oldDirected, oldTeleport);
            radii(oldDirectedRadius, oldTeleportRadius);
        }
    }

    private static BrewData data(List<String> first, String... rest) {
        BrewData brew = BrewData.EMPTY;
        for (String id : first) brew = Brewing.add(brew, Brewing.actionFor(id));
        for (String id : rest) brew = Brewing.add(brew, Brewing.actionFor(id));
        return brew;
    }

    private static BlockState block(String name) {
        return WitcheryBlocks.ALL.get(name).get().defaultBlockState();
    }

    private static ItemStack stack(String name) {
        return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(name.contains(":") ? name : "witchery:" + name)));
    }

    private static void flags(boolean directed, boolean teleport) {
        Config.DECURSE_DIRECTED_ENABLED.set(directed);
        Config.DECURSE_TELEPORT_PULL_ENABLED.set(teleport);
    }

    private static void radii(int directed, int teleport) {
        Config.DECURSE_DIRECTED_PROTECT_RADIUS.set(directed);
        Config.DECURSE_TELEPORT_PULL_PROTECT_RADIUS.set(teleport);
    }

    private static void require(boolean passed, String label) {
        if (!passed) throw new IllegalStateException(label);
    }

    private static final class TestPlayer extends FakePlayer {
        private final List<String> messages = new ArrayList<>();

        TestPlayer(ServerLevel level, String name) {
            super(level, new GameProfile(UUID.randomUUID(), name));
            connection.markClientLoaded();
            gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
            setNoGravity(true);
        }

        @Override
        public ServerPlayer teleport(TeleportTransition transition) {
            var result = super.teleport(transition);
            if (result == this && transition.newLevel() == level()) snapTo(transition.position());
            return result;
        }

        @Override
        public void sendSystemMessage(Component text, boolean actionBar) {
            if (messages != null && text.getContents() instanceof TranslatableContents translated) messages.add(translated.getKey());
        }
    }
}
