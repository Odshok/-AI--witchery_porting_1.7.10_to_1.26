package com.witcheryport.ritual;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Config;
import com.witcheryport.Witchery;
import com.witcheryport.block.AreaMarkers;
import com.witcheryport.block.entity.AltarBlockEntity;
import com.witcheryport.block.entity.AreaMarkerBlockEntity;
import com.witcheryport.block.entity.CircleBlockEntity;
import com.witcheryport.curse.Curses;
import com.witcheryport.entity.Werewolves;
import com.witcheryport.entity.WitchHunter;
import com.witcheryport.familiar.Familiar;
import com.witcheryport.item.PoppetItem;
import com.witcheryport.item.Taglocks;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryComponents.BoundEntity;
import com.witcheryport.werewolf.WerewolfPlayer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.DoublePredicate;

/** Runs registered ritual recipes through a real circle, including the actual sacrifice and refund stages. */
public final class CurseMarkerSelfTest {
    private static final String DAMPENING = "witchery.rite.blackmagicdampening";
    private static final String VOODOO = "witchery.rite.voodooprotectionactivated";
    private static final List<CurseSpec> CURSES = List.of(
            new CurseSpec(Curses.CURSED, rite(48, 2000, true, "minecraft:fermented_spider_eye", "minecraft:gunpowder", "ingredient_brewgrotesque"),
                    rite(49, 2000, false, "minecraft:spider_eye", "minecraft:gunpowder", "ingredient_brewlove")),
            new CurseSpec(Curses.INSANITY, rite(52, 2000, true, "minecraft:poisonous_potato", "minecraft:sugar", "ingredient_brewgrotesque"),
                    rite(53, 2000, false, "minecraft:potato", "minecraft:sugar", "ingredient_brewlove")),
            new CurseSpec(Curses.SINKING, rite(59, 2000, true, "minecraft:ink_sac", "minecraft:nether_wart", "ingredient_brewgrotesque"),
                    rite(60, 2000, false, "minecraft:bone_meal", "minecraft:nether_wart", "ingredient_brewdepths")),
            new CurseSpec(Curses.OVERHEATING, rite(62, 2000, true, "ingredient_infernalblood", "minecraft:blaze_rod", "ingredient_brewgrotesque"),
                    rite(63, 2000, false, "ingredient_icyneedle", "minecraft:blaze_rod", "ingredient_brewdepths")),
            new CurseSpec(Curses.WAKING_NIGHTMARE, rite(78, 10000, true, "ingredient_mellifluoushunger", "ingredient_tormentedtwine",
                    "minecraft:diamond", "ingredient_brewgrotesque"),
                    rite(79, 2000, false, "minecraft:golden_carrot", "ingredient_tormentedtwine", "ingredient_brewlove")));
    private static final RiteSpec WOLF_CURSE = rite(92, 10000, true, "wolfhead", "ingredient_wolfsbane", "minecraft:diamond", "ingredient_brewgrotesque");
    private static final RiteSpec WOLF_CURE = rite(93, 10000, false, "silversword", "ingredient_wolfsbane", "minecraft:diamond", "ingredient_brewlove");
    private static final CurseSpec MISFORTUNE = CURSES.getFirst();

    private CurseMarkerSelfTest() {}

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition()).atY(level.getMaxY()-25);
        if (!level.dimension().equals(Level.OVERWORLD) || !level.hasChunksAt(at.offset(-10, 0, -10), at.offset(45, 0, 10))
                || !Werewolves.isFullMoon(level, Vec3.atCenterOf(at))) {
            source.sendFailure(Component.literal("Curse selftest needs a loaded Overworld sky fixture and a full moon night at " + at));
            return 0;
        }
        try (Fixture fixture = new Fixture(level, at)) {
            fixture.setup();
            fixture.clothing();
            fixture.markers();
            fixture.poppetsAndBuffs();
            fixture.cures();
            fixture.wolfRites();
            fixture.directPoppet();
            if (!fixture.failures.isEmpty()) {
                Witchery.LOGGER.error("Curse marker selftest failed: {}", fixture.failures);
                source.sendFailure(Component.literal("Curse marker selftest failed: " + String.join("; ", fixture.failures)));
                return 0;
            }
            Witchery.LOGGER.info("Curse marker selftest passed at {}", at);
            source.sendSuccess(() -> Component.literal("Curse marker selftest passed"), false);
            return 1;
        } catch (RuntimeException error) {
            Witchery.LOGGER.error("Curse marker selftest failed at {}", at, error);
            source.sendFailure(Component.literal("Curse marker selftest failed: " + error.getMessage()));
            return 0;
        }
    }

    private record RiteSpec(int id, int power, boolean curse, List<String> ingredients) {}
    private record CurseSpec(String key, RiteSpec cast, RiteSpec cure) {}
    private record Outcome(boolean refund, boolean spent, boolean hunter, List<String> messages) {}

    private static RiteSpec rite(int id, int power, boolean curse, String... ingredients) {
        return new RiteSpec(id, power, curse, List.of(ingredients));
    }

    private static ItemStack stack(String id) {
        var item = BuiltInRegistries.ITEM.getValue(Identifier.parse(id.contains(":") ? id : "witchery:" + id));
        if (item == null) throw new IllegalStateException("unknown item " + id);
        return new ItemStack(item);
    }

    private static final class Fixture implements AutoCloseable {
        private final ServerLevel level;
        private final BlockPos at, marker, altarPos;
        private final AABB offeringsArea, effectArea;
        private final List<BlockPos> created = new ArrayList<>();
        private final List<LivingEntity> creatures = new ArrayList<>();
        private final List<TestPlayer> players = new ArrayList<>();
        private final List<String> failures = new ArrayList<>();
        private final boolean originalDirected, originalTeleport;
        private final int originalDirectedRadius, originalTeleportRadius;
        private final int clearTime, rainTime, thunderTime;
        private final boolean raining, thundering;
        private final float rainLevel, thunderLevel;
        private TestPlayer master, victim;
        private CircleBlockEntity circle;
        private AltarBlockEntity altar;
        private boolean ready;

        Fixture(ServerLevel level, BlockPos at) {
            this.level = level;
            this.at = at;
            marker = at.east(40);
            altarPos = at.offset(7, 0, 6);
            offeringsArea = new AABB(at).inflate(8, 2, 8);
            effectArea = new AABB(Vec3.atLowerCornerOf(at.offset(-10, -5, -10)), Vec3.atLowerCornerOf(at.offset(46, 5, 10)));
            originalDirected = Config.DECURSE_DIRECTED_ENABLED.get();
            originalTeleport = Config.DECURSE_TELEPORT_PULL_ENABLED.get();
            originalDirectedRadius = Config.DECURSE_DIRECTED_PROTECT_RADIUS.get();
            originalTeleportRadius = Config.DECURSE_TELEPORT_PULL_PROTECT_RADIUS.get();
            var weather = level.getWeatherData();
            clearTime = weather.getClearWeatherTime();
            rainTime = weather.getRainTime();
            thunderTime = weather.getThunderTime();
            raining = weather.isRaining();
            thundering = weather.isThundering();
            rainLevel = level.getRainLevel(1);
            thunderLevel = level.thunderLevel;
        }

        void setup() {
            require(level.getEntitiesOfClass(ItemEntity.class, offeringsArea).isEmpty()
                    && level.getEntitiesOfClass(LightningBolt.class, effectArea).isEmpty(), "empty test area");
            require(level.isEmptyBlock(marker) && level.isEmptyBlock(marker.east(1)) && level.isEmptyBlock(at.north(8)),
                    "empty marker fixtures");
            for (int x = -5; x <= 5; x++) {
                for (int z = -5; z <= 5; z++) {
                    int ax = Math.abs(x), az = Math.abs(z);
                    boolean small = ax == 3 && az <= 1 || az == 3 && ax <= 1 || ax == 2 && az == 2;
                    boolean medium = ax == 5 && az <= 2 || az == 5 && ax <= 2 || ax == 3 && az == 4 || ax == 4 && az == 3;
                    if (small || medium) {
                        BlockPos glyph = at.offset(x, 0, z);
                        place(glyph.below(), Blocks.STONE.defaultBlockState());
                        place(glyph, WitcheryBlocks.ALL.get(small ? "circleglyphritual" : "circleglyphinfernal").get().defaultBlockState());
                    }
                }
            }
            place(at.below(), Blocks.STONE.defaultBlockState());
            place(at, WitcheryBlocks.ALL.get("circle").get().defaultBlockState());
            circle = (CircleBlockEntity) level.getBlockEntity(at);
            place(altarPos, WitcheryBlocks.ALL.get("altar").get().defaultBlockState());
            altar = (AltarBlockEntity) level.getBlockEntity(altarPos);
            master = join("CurseCaster", at.west(7));
            victim = join("CurseVictim", marker.above(2));
            Config.DECURSE_DIRECTED_PROTECT_RADIUS.set(32);
            Config.DECURSE_TELEPORT_PULL_PROTECT_RADIUS.set(32);
            level.getServer().setWeatherParameters(0, 10000, true, true);
            level.setRainLevel(1);
            level.setThunderLevel(1);
            require(level.isThundering() && Werewolves.isFullMoon(level, Vec3.atCenterOf(at)), "full moon and thunder");
            ready = true;
        }

        void clothing() {
            flags(false, false);
            for (int i = 0; i < CURSES.size(); i++) {
                CurseSpec spec = CURSES.get(i);
                reset(victim, at.east(7));
                wearHunterSet();
                chooseRoll(victim.getRandom(), roll -> roll < 0.9);
                ItemStack doll = doll(victim, 0);
                victim.getInventory().setItem(0, doll);
                Outcome result = perform(spec.cast(), victim, 0);
                boolean immune = i == 0 || i == CURSES.size()-1;
                String label = "clothing " + spec.cast().id();
                outcome(label, result, immune, immune ? DAMPENING : null, true);
                expect(label + " curse level", Curses.level(victim, spec.key()) == (immune ? 0 : 1));
                expect(label + " poppet unchanged", !doll.isEmpty() && doll.getDamageValue() == 0);
            }
            reset(victim, at.east(7));
            wearHunterSet();
            victim.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            outcome("partial clothing", perform(MISFORTUNE.cast(), victim, 0), false, null, true);
            expect("partial clothing does not stop misfortune", Curses.level(victim, MISFORTUNE.key()) == 1);
            reset(victim, at.east(7));
            wearHunterSet();
            chooseRoll(victim.getRandom(), roll -> roll >= 0.9);
            outcome("full clothing failed roll", perform(MISFORTUNE.cast(), victim, 0), false, null, true);
            expect("full clothing is probabilistic", Curses.level(victim, MISFORTUNE.key()) == 1);
        }

        void markers() {
            marker(marker, "decursedirected");
            flags(true, true);
            require(!AreaMarkers.isProtected(master, AreaMarkers.Cause.DIRECTED_CURSE), "circle outside target marker");
            for (CurseSpec spec : CURSES) {
                reset(victim, marker.above(2));
                ItemStack doll = doll(victim, 0);
                victim.getInventory().setItem(0, doll);
                Curses.set(victim, spec.key(), 2);
                Outcome result = perform(spec.cast(), victim, 6);
                String label = "inside " + spec.cast().id();
                outcome(label, result, true, DAMPENING, true);
                expect(label + " prior level preserved", Curses.level(victim, spec.key()) == 2);
                expect(label + " poppet unworn", !doll.isEmpty() && doll.getDamageValue() == 0);

                reset(victim, at.east(7));
                outcome("outside " + spec.cast().id(), perform(spec.cast(), victim, 0), false, null, true);
                expect("outside curse " + spec.cast().id(), Curses.level(victim, spec.key()) == 1);

                flags(false, true);
                reset(victim, marker.above(2));
                outcome("disabled " + spec.cast().id(), perform(spec.cast(), victim, 0), false, null, true);
                expect("disabled curse " + spec.cast().id(), Curses.level(victim, spec.key()) == 1);
                flags(true, true);
            }
            var mob = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
            require(mob != null, "living mob");
            mob.setNoGravity(true);
            mob.setNoAi(true);
            mob.setPersistenceRequired();
            mob.snapTo(Vec3.atBottomCenterOf(marker.above(2)));
            require(level.addFreshEntity(mob), "loaded ritual mob");
            creatures.add(mob);
            outcome("protected mob", perform(MISFORTUNE.cast(), mob, 0), true, DAMPENING, true);
            expect("protected mob not cursed", !Curses.hasAny(mob));
            mob.snapTo(Vec3.atBottomCenterOf(at.east(7)));
            outcome("unprotected mob", perform(MISFORTUNE.cast(), mob, 0), false, null, true);
            expect("unprotected mob cursed", Curses.level(mob, MISFORTUNE.key()) == 1);

            // The marker remembers a killer from 12.7. Only that marker's protection is lost.
            ((AreaMarkerBlockEntity) level.getBlockEntity(marker)).rememberKiller(victim.getUUID());
            reset(victim, marker.above(2));
            outcome("excluded killer", perform(MISFORTUNE.cast(), victim, 0), false, null, true);
            expect("killer cursed inside marked statue", Curses.level(victim, MISFORTUNE.key()) == 1);
            marker(marker.east(1), "decursedirected");
            reset(victim, marker.above(2));
            outcome("unmarked overlapping statue", perform(MISFORTUNE.cast(), victim, 0), true, DAMPENING, true);
            expect("another statue still protects killer", !Curses.hasAny(victim));
            level.removeBlock(marker.east(1), false);
            level.removeBlock(marker, false);
            marker(marker, "decurseteleport");
            reset(victim, marker.above(2));
            outcome("teleport-only marker", perform(MISFORTUNE.cast(), victim, 0), false, null, true);
            expect("teleport marker does not stop curse", Curses.level(victim, MISFORTUNE.key()) == 1);
            level.removeBlock(marker, false);
            marker(at.north(8), "decursedirected");
            reset(victim, marker.above(2));
            outcome("marker by circle only", perform(MISFORTUNE.cast(), victim, 0), false, null, true);
            expect("caster's protection does not reach distant victim", Curses.level(victim, MISFORTUNE.key()) == 1);
            level.removeBlock(at.north(8), false);
        }

        void poppetsAndBuffs() {
            flags(false, false);
            reset(victim, at.east(7));
            ItemStack doll = doll(victim, 0);
            victim.getInventory().setItem(0, doll);
            outcome("one ordinary protection", perform(MISFORTUNE.cast(), victim, 0), false, VOODOO, true);
            expect("ordinary curse spent one protection", doll.getDamageValue() == 350 && !Curses.hasAny(victim));

            reset(victim, at.east(7));
            ItemStack protection = doll(victim, 0);
            victim.getInventory().setItem(0, protection);
            outcome("coven three protections", perform(MISFORTUNE.cast(), victim, 3), false, VOODOO, true);
            expect("coven wears three protections", victim.getInventory().getItem(0).isEmpty() && !Curses.hasAny(victim));
            reset(victim, at.east(7));
            victim.getInventory().setItem(0, doll(victim, 700));
            outcome("only one protection against six coven members", perform(MISFORTUNE.cast(), victim, 6), false, null, true);
            expect("partial poppet protection, level three", victim.getInventory().getItem(0).isEmpty()
                    && Curses.level(victim, MISFORTUNE.key()) == 3);

            Cat cat = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
            require(cat != null, "cat fixture");
            cat.setNoAi(true);
            cat.setNoGravity(true);
            cat.setPersistenceRequired();
            cat.setTame(true, false);
            cat.setOwner(master);
            cat.snapTo(Vec3.atBottomCenterOf(at.west(7).above(1)));
            require(level.addFreshEntity(cat), "loaded familiar cat");
            creatures.add(cat);
            require(Familiar.bind(master, cat) && Familiar.hasCurseMastery(master), "active cat familiar");
            reset(victim, at.east(7));
            victim.getInventory().setItem(0, doll(victim, 0));
            outcome("cat familiar three protections", perform(MISFORTUNE.cast(), victim, 0), false, VOODOO, true);
            expect("cat wears three protections", victim.getInventory().getItem(0).isEmpty() && !Curses.hasAny(victim));
            reset(victim, at.east(7));
            outcome("cat and full coven", perform(MISFORTUNE.cast(), victim, 6), false, null, true);
            expect("cat and full coven level four", Curses.level(victim, MISFORTUNE.key()) == 4);
        }

        void cures() {
            flags(true, true);
            marker(marker, "decursedirected");
            for (CurseSpec spec : CURSES) {
                reset(victim, marker.above(2));
                wearHunterSet();
                ItemStack doll = doll(victim, 0);
                victim.getInventory().setItem(0, doll);
                for (int attempt = 0; attempt < 24; attempt++) {
                    Curses.set(victim, spec.key(), 1);
                    victim.addEffect(new MobEffectInstance(MobEffects.POISON, 600));
                    victim.addEffect(new MobEffectInstance(MobEffects.SPEED, 600));
                    outcome("cure " + spec.cure().id(), perform(spec.cure(), victim, 6), false, null, false);
                    int remaining = Curses.level(victim, spec.key());
                    expect("cure level " + spec.cure().id(), remaining == 0 || remaining == 2);
                    if (remaining == 0) break;
                }
                expect("cure succeeds within protected area " + spec.cure().id(), !Curses.has(victim, spec.key())
                        && !victim.hasEffect(MobEffects.POISON) && victim.hasEffect(MobEffects.SPEED));
                expect("cure leaves anti-voodoo intact " + spec.cure().id(), !doll.isEmpty() && doll.getDamageValue() == 0);
            }
        }

        void wolfRites() {
            require(Familiar.hasCurseMastery(master), "wolf rite familiar");
            reset(victim, marker.above(2));
            wearHunterSet();
            chooseRoll(victim.getRandom(), value -> value < 0.9);
            outcome("wolf curse hunter clothes", perform(WOLF_CURSE, victim, 6), true, DAMPENING, true);
            expect("clothing stops wolf curse", WerewolfPlayer.level(victim) == 0);
            reset(victim, marker.above(2));
            victim.getInventory().setItem(0, doll(victim, 0));
            outcome("wolf curse anti-voodoo", perform(WOLF_CURSE, victim, 6), true, VOODOO, true);
            expect("wolf curse needs three protections and refunds", victim.getInventory().getItem(0).isEmpty()
                    && WerewolfPlayer.level(victim) == 0);
            reset(victim, marker.above(2));
            require(AreaMarkers.isProtected(victim, AreaMarkers.Cause.DIRECTED_CURSE), "active directed marker");
            outcome("wolf curse ignores directed marker", perform(WOLF_CURSE, victim, 6), false, null, true);
            expect("wolf curse still infects", WerewolfPlayer.level(victim) == 1);
            ItemStack doll = doll(victim, 0);
            victim.getInventory().setItem(0, doll);
            for (int attempt = 0; attempt < 24 && WerewolfPlayer.level(victim) > 0; attempt++) {
                outcome("wolf cure", perform(WOLF_CURE, victim, 6), false, null, false);
            }
            expect("wolf cure inside marker succeeds", WerewolfPlayer.level(victim) == 0 && doll.getDamageValue() == 0);
        }

        void directPoppet() {
            reset(victim, marker.above(2));
            require(AreaMarkers.isProtected(victim, AreaMarkers.Cause.DIRECTED_CURSE), "direct voodoo target protected from directed curse");
            ItemStack voodoo = bound("poppet_voodoo", victim);
            master.setItemInHand(InteractionHand.MAIN_HAND, voodoo);
            master.setShiftKeyDown(false);
            master.setYRot(0);
            master.setXRot(0);
            voodoo.getItem().use(level, master, InteractionHand.MAIN_HAND);
            voodoo.getItem().releaseUsing(voodoo, level, master, 40);
            master.stopUsingItem();
            expect("direct voodoo pushes through marker", victim.getDeltaMovement().lengthSqr() > 0.1
                    && voodoo.getDamageValue() == PoppetItem.VOODOO_USE_DAMAGE);
            victim.setDeltaMovement(Vec3.ZERO);
            ItemStack protection = doll(victim, 0);
            victim.getInventory().setItem(0, protection);
            voodoo.getItem().use(level, master, InteractionHand.MAIN_HAND);
            voodoo.getItem().releaseUsing(voodoo, level, master, 40);
            master.stopUsingItem();
            expect("ordinary anti-voodoo still blocks direct poppet", victim.getDeltaMovement().lengthSqr() == 0
                    && protection.getDamageValue() == 350 && voodoo.getDamageValue() == PoppetItem.VOODOO_USE_DAMAGE + 350);
        }

        private Outcome perform(RiteSpec spec, LivingEntity target, int coven) {
            master.messages.clear();
            master.removeData(WitchHunter.HUNTER_TRIGGER);
            chooseRoll(master.getRandom(), value -> value < 0.1);
            List<ItemStack> offered = new ArrayList<>();
            offered.add(bound("taglockkit", target));
            offered.add(stack(spec.curse() ? "ingredient_exhaleofthehornedone" : "ingredient_breathofthegoddess"));
            for (String id : spec.ingredients()) offered.add(stack(id));
            altar.chargeForTest(spec.power());
            for (ItemStack item : offered) {
                var drop = new ItemEntity(level, at.getX()+0.5, at.getY()+0.5, at.getZ()+0.5, item.copy());
                drop.setNoGravity(true);
                drop.setPickUpDelay(32767);
                require(level.addFreshEntity(drop), "offered item for " + spec.id());
            }
            try {
                require(circle.activate(level, master, coven) == 1, "actual rite " + spec.id() + " matches");
                for (int i = 0; i < 600 && circle.isRitualActive(); i++) {
                    CircleBlockEntity.serverTick(level, at, level.getBlockState(at), circle);
                }
                require(!circle.isRitualActive(), "rite " + spec.id() + " finished");
                var results = level.getEntitiesOfClass(ItemEntity.class, offeringsArea);
                boolean refund = results.size() == offered.size() && offered.stream().allMatch(item -> results.stream()
                        .anyMatch(result -> ItemStack.matches(result.getItem(), item)));
                expect("rite " + spec.id() + " consumed altar power", altar.getPower() == 0);
                return new Outcome(refund, results.isEmpty(), master.getData(WitchHunter.HUNTER_TRIGGER.get()).isPending(),
                        List.copyOf(master.messages));
            } finally {
                clearDrops();
            }
        }

        private void outcome(String label, Outcome result, boolean refund, String message, boolean hunter) {
            expect(label + " offerings (" + result + ")", refund ? result.refund() && !result.spent() : result.spent());
            expect(label + " message " + result.messages(), result.messages().equals(message == null ? List.of() : List.of(message)));
            expect(label + " hunter response", result.hunter() == hunter);
        }

        private void reset(TestPlayer target, BlockPos pos) {
            for (String curse : Curses.ALL) Curses.set(target, curse, 0);
            target.removeAllEffects();
            WerewolfPlayer.setLevel(target, 0);
            target.getInventory().clearContent();
            for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
                target.setItemSlot(slot, ItemStack.EMPTY);
            }
            target.snapTo(Vec3.atBottomCenterOf(pos));
            target.setDeltaMovement(Vec3.ZERO);
        }

        private void wearHunterSet() {
            victim.setItemSlot(EquipmentSlot.HEAD, stack("hunterhat"));
            victim.setItemSlot(EquipmentSlot.CHEST, stack("huntercoat"));
            victim.setItemSlot(EquipmentSlot.LEGS, stack("hunterlegs"));
            victim.setItemSlot(EquipmentSlot.FEET, stack("hunterboots"));
        }

        private TestPlayer join(String name, BlockPos pos) {
            TestPlayer player = new TestPlayer(level, name);
            player.snapTo(Vec3.atBottomCenterOf(pos));
            level.addNewPlayer(player);
            var map = level.getServer().getPlayerList().getPlayersByUUID();
            require(map.putIfAbsent(player.getUUID(), player) == null, "registered test player");
            players.add(player);
            return player;
        }

        private void marker(BlockPos pos, String id) {
            require(level.isEmptyBlock(pos), "empty marker at " + pos);
            place(pos, WitcheryBlocks.ALL.get(id).get().defaultBlockState());
        }

        private void place(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
            require(level.isEmptyBlock(pos) && level.setBlockAndUpdate(pos, state), "empty placed fixture " + pos);
            created.add(pos);
        }

        private void clearDrops() {
            level.getEntitiesOfClass(ItemEntity.class, offeringsArea).forEach(Entity::discard);
            level.getEntitiesOfClass(LightningBolt.class, effectArea).forEach(Entity::discard);
        }

        private void flags(boolean directed, boolean teleport) {
            Config.DECURSE_DIRECTED_ENABLED.set(directed);
            Config.DECURSE_TELEPORT_PULL_ENABLED.set(teleport);
        }

        private void expect(String label, boolean condition) {
            if (!condition) failures.add(label);
        }

        @Override
        public void close() {
            if (ready) clearDrops();
            creatures.forEach(Entity::discard);
            for (TestPlayer player : players) {
                level.getServer().getPlayerList().getPlayersByUUID().remove(player.getUUID(), player);
                level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            }
            for (int i = created.size()-1; i >= 0; i--) level.removeBlock(created.get(i), false);
            flags(originalDirected, originalTeleport);
            Config.DECURSE_DIRECTED_PROTECT_RADIUS.set(originalDirectedRadius);
            Config.DECURSE_TELEPORT_PULL_PROTECT_RADIUS.set(originalTeleportRadius);
            var weather = level.getWeatherData();
            weather.setClearWeatherTime(clearTime);
            weather.setRainTime(rainTime);
            weather.setThunderTime(thunderTime);
            weather.setRaining(raining);
            weather.setThundering(thundering);
            level.setRainLevel(rainLevel);
            level.setThunderLevel(thunderLevel);
        }
    }

    private static ItemStack bound(String id, LivingEntity target) {
        ItemStack item = stack(id);
        Taglocks.set(item, 1, new BoundEntity(target.getUUID(), target.getPlainTextName()));
        return item;
    }

    private static ItemStack doll(LivingEntity target, int damage) {
        ItemStack doll = bound("poppet_protectvoodoo", target);
        doll.setDamageValue(damage);
        return doll;
    }

    private static void chooseRoll(RandomSource random, DoublePredicate predicate) {
        for (long seed = 0; seed < 10000; seed++) {
            random.setSeed(seed);
            if (predicate.test(random.nextDouble())) {
                random.setSeed(seed);
                return;
            }
        }
        throw new IllegalStateException("could not select test random roll");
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
        public void sendSystemMessage(Component text, boolean actionBar) {
            if (messages != null && text.getContents() instanceof TranslatableContents translated) {
                messages.add(translated.getKey());
            }
        }
    }
}
