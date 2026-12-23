package com.witcheryport.infusion;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.block.BundleType;
import com.witcheryport.block.RowanDoorBlock;
import com.witcheryport.block.WickerBundleBlock;
import com.witcheryport.block.entity.BrazierBlockEntity;
import com.witcheryport.block.entity.CauldronBlockEntity;
import com.witcheryport.block.entity.KettleBlockEntity;
import com.witcheryport.dimension.TormentSelfTest;
import com.witcheryport.entity.DarkMark;
import com.witcheryport.entity.HornedHuntsman;
import com.witcheryport.entity.LordOfTorment;
import com.witcheryport.entity.SpellProjectile;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryDimensions;
import com.witcheryport.registry.WitcheryEffects;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;

/** The real branch-use path, with stationary fixtures in an empty area. */
public final class BranchSpellsSelfTest {
    private static final AABB MAZE_TEST_BOUNDS = new AABB(-24, 10, 5, 40, 92, 70);
    private final ServerLevel level;
    private final BlockPos base;
    private final BlockPos wall;
    private final FakePlayer caster;
    private final ItemStack branch = new ItemStack(WitcheryItems.ALL.get("mysticbranch").get());
    private final List<String> failures = new ArrayList<>();

    private BranchSpellsSelfTest(ServerLevel level, BlockPos base) {
        this.level = level;
        this.base = base;
        wall = base.offset(0, 1, 5);
        caster = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "BranchSpellsTest")) {
            @Override
            public boolean canHarmPlayer(Player target) {
                // NeoForge fake players always return false. Simulate a connected caster's vanilla PvP checks.
                var team = getTeam();
                return level().isPvpAllowed() && (team == null || !team.isAlliedTo(target.getTeam()) || team.isAllowFriendlyFire());
            }
        };
        caster.connection.markClientLoaded();
        caster.setGameMode(GameType.SURVIVAL);
        caster.setInvulnerable(false);
        caster.snapTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5, 0, 0);
        caster.setItemInHand(InteractionHand.MAIN_HAND, branch);
        Infusions.infuse(caster, Infusions.LIGHT, 1000);
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos base = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 55);
        var min = base.offset(-11, -11, -11);
        var max = base.offset(11, 11, 11);
        if (!level.hasChunksAt(min, max)) {
            source.sendFailure(Component.literal("Branch spell selftest needs a loaded test area"));
            return 0;
        }
        AABB area = AABB.encapsulatingFullBlocks(min, max);
        if (!level.getEntities((Entity) null, area).isEmpty()
                || BlockPos.betweenClosedStream(min, max).anyMatch(pos -> !level.isEmptyBlock(pos))) {
            source.sendFailure(Component.literal("Branch spell selftest needs empty sky"));
            return 0;
        }
        var test = new BranchSpellsSelfTest(level, base);
        boolean hot = level.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, base);
        try {
            if (hot) {
                test.hotWater();
            } else {
                test.blocks();
                test.selfAndWorld();
                test.creatures();
                test.darkMagic();
            }
        } catch (RuntimeException exception) {
            Witchery.LOGGER.error("Branch spell self-test exception", exception);
            test.failures.add(exception.toString());
        } finally {
            if (test.caster.level().players().contains(test.caster)) {
                test.caster.level().removePlayerImmediately(test.caster, Entity.RemovalReason.DISCARDED);
            } else {
                test.caster.discard();
            }
            for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
                if (!level.isEmptyBlock(pos)) {
                    level.removeBlock(pos, false);
                }
            }
            level.getEntities((Entity) null, area).forEach(Entity::discard);
        }
        String scope = hot ? "Branch spell hot-dimension self-test" : "Branch spell self-test";
        String result = test.failures.isEmpty() ? scope + ": all checks passed" : scope + " FAILED: " + String.join("; ", test.failures);
        if (test.failures.isEmpty()) {
            Witchery.LOGGER.info(result);
            source.sendSuccess(() -> Component.literal(result), false);
            return 1;
        }
        Witchery.LOGGER.error(result);
        source.sendFailure(Component.literal(result));
        return 0;
    }

    private void hotWater() {
        place(wall, Blocks.STONE);
        var worship = WitcheryEffects.ALL.get("worship");
        caster.addEffect(new MobEffectInstance(worship, 1000, 1));
        BlockPos at = wall.north();
        verify("Aguamenti levels one and two cannot place water in a hot dimension",
                cast("UURRD", center(wall), 1) && cast("UUURRDD", center(wall), 2) && level.isEmptyBlock(at));
        verify("Aguamenti level three places just one water cell in a hot dimension",
                cast("UUUURRDDD", center(wall), 4) && level.getBlockState(at).is(Blocks.WATER) && level.isEmptyBlock(at.west()));
        place(at, Blocks.AIR);
        place(wall, block("cauldron"));
        verify("Aguamenti level three fills a cauldron in a hot dimension",
                cast("UUUURRDDD", center(wall), 4)
                && level.getBlockEntity(wall) instanceof CauldronBlockEntity cauldron && cauldron.isFilled());
    }

    private void blocks() {
        place(wall, block("brazier"));
        place(wall.below(), Blocks.STONE);
        var brazier = (BrazierBlockEntity) level.getBlockEntity(wall);
        verify("Incendio rejects a brazier without fuel", cast("LUUDD", center(wall), 1) && !brazier.isBurning() && level.isEmptyBlock(wall.north()));
        brazier.addIngredient(new ItemStack(Items.GLOWSTONE_DUST));
        brazier.addIngredient(new ItemStack(Items.GUNPOWDER));
        brazier.addIngredient(new ItemStack(WitcheryItems.ALL.get("ingredient_quicklime").get()));
        verify("Incendio ignites a stocked brazier", cast("LUUDD", center(wall), 1) && brazier.isBurning());
        place(wall, block("cauldron"));
        verify("Aguamenti fills a cauldron", cast("UURRD", center(wall), 1)
                && level.getBlockEntity(wall) instanceof CauldronBlockEntity cauldron && cauldron.isFilled());
        place(wall, block("kettle"));
        verify("Aguamenti fills a kettle", cast("UURRRD", center(wall), 1)
                && level.getBlockEntity(wall) instanceof KettleBlockEntity kettle && kettle.isFilled());
        place(wall, Blocks.STONE);
        var side = wall.west();
        cast("UUURRDD", center(wall), 1);
        verify("a drawn level-two glyph without Worship places one water cell", level.getBlockState(wall.north()).is(Blocks.WATER)
                && level.isEmptyBlock(wall.north().west()));
        place(wall.north(), Blocks.AIR);
        var worship = WitcheryEffects.ALL.get("worship");
        caster.addEffect(new MobEffectInstance(worship, 1000, 0));
        verify("Worship I unlocks a level-two water cross", cast("UUURRDD", center(wall), 2)
                && level.getBlockState(wall.north().west()).is(Blocks.WATER));
        for (var direction : net.minecraft.core.Direction.values()) {
            BlockPos pos = wall.north().relative(direction);
            if (level.getBlockState(pos).is(Blocks.WATER)) {
                place(pos, Blocks.AIR);
            }
        }
        place(wall.north(), Blocks.AIR);

        place(wall, Blocks.DIRT);
        verify("Cave Inimicum converts dirt to stone", cast("ULUUR", center(wall), 1) && level.getBlockState(wall).is(Blocks.STONE));
        place(side, Blocks.STONE);
        verify("Defodio clears the level-two face", cast("UUULLDDR", center(wall), 6)
                && level.isEmptyBlock(wall) && level.isEmptyBlock(side));
        place(wall, Blocks.BEDROCK);
        verify("Defodio cannot destroy bedrock", cast("UULD", center(wall), 3) && level.getBlockState(wall).is(Blocks.BEDROCK));
        place(wall, Blocks.CHEST);
        verify("Defodio preserves block entities", cast("UULD", center(wall), 3) && level.getBlockState(wall).is(Blocks.CHEST));

        var door = Blocks.OAK_DOOR.defaultBlockState();
        level.setBlock(wall, door, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        level.setBlock(wall.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        verify("Colloportus converts both halves to rowan", cast("LLDDR", center(wall), 1)
                && level.getBlockState(wall).is(block("rowanwooddoor")) && level.getBlockState(wall.above()).is(block("rowanwooddoor")));
        var doorHit = new BlockHitResult(center(wall), Direction.NORTH, wall, false);
        verify("Colloportus locks the converted door against unkeyed interaction",
                !level.getBlockState(wall).useWithoutItem(level, caster, doorHit).consumesAction()
                && !level.getBlockState(wall).getValue(DoorBlock.OPEN)
                && level.getBlockState(wall.above()).getValue(RowanDoorBlock.LOCKED));
        var key = new ItemStack(WitcheryItems.ALL.get("ingredient_doorkey").get());
        key.set(WitcheryComponents.BOUND_LOCATION, GlobalPos.of(level.dimension(), wall));
        caster.getInventory().setItem(9, key);
        verify("a bound key opens the converted door for its holder",
                level.getBlockState(wall).useWithoutItem(level, caster, doorHit).consumesAction()
                && level.getBlockState(wall).getValue(DoorBlock.OPEN));
        level.getBlockState(wall).useWithoutItem(level, caster, doorHit);
        caster.getInventory().setItem(9, ItemStack.EMPTY);
        verify("Alohomora opens both halves of the rowan door", cast("RURRD", center(wall), 1)
                && level.getBlockState(wall).getOptionalValue(DoorBlock.OPEN).orElse(false)
                && level.getBlockState(wall.above()).getOptionalValue(DoorBlock.OPEN).orElse(false));
        place(wall, Blocks.STONE);
        verify("Lumos lights the struck face", cast("DDDR", center(wall), 1) && level.getBlockState(wall.north()).is(block("glowglobe")));
        place(base.offset(2, 0, 2), Blocks.STONE);
        place(base.offset(2, 1, 2), Blocks.TORCH);
        place(base.offset(11, 0, 0), Blocks.STONE);
        place(base.offset(11, 1, 0), Blocks.TORCH);
        verify("Nox removes nearby lights and preserves lights outside its cube", cast("UURDRU", center(wall), 50)
                && level.isEmptyBlock(wall.north()) && level.isEmptyBlock(base.offset(2, 1, 2))
                && level.getBlockState(base.offset(11, 1, 0)).is(Blocks.TORCH));

        BlockPos surface = base.south(2);
        place(surface, Blocks.STONE);
        Vec3 top = center(surface).add(0, 0.5, 0);
        verify("Flagrate draws infernal chalk", cast("RURLUR", top, 1) && level.getBlockState(surface.above()).is(block("circleglyphinfernal")));
        place(surface.above(), Blocks.AIR);
        verify("Protego makes a three-by-three shield", cast("DDU", top, 1)
                && level.getBlockState(surface.above()).is(block("barrier"))
                && level.getBlockState(surface.east().above(3)).is(block("barrier"))
                && level.getBlockState(surface.west().above(3)).is(block("barrier")));
        for (BlockPos pos : BlockPos.betweenClosed(surface.west().above(), surface.east().above(3))) {
            place(pos, Blocks.AIR);
        }
        place(surface, Blocks.AIR);
        place(wall, Blocks.AIR);
        caster.removeEffect(worship);
        wickerFigure();
    }

    private void wickerFigure() {
        var bundle = block("wickerbundle").defaultBlockState().setValue(WickerBundleBlock.BUNDLE_TYPE, BundleType.BLOODIED);
        var foot = wall.below();
        for (int height = 0; height <= 6; height++) {
            int arm = height >= 2 && height <= 4 ? 1 : 0;
            for (int across = -arm; across <= 1 + arm; across++) {
                level.setBlockAndUpdate(foot.offset(across, height, 0), bundle);
            }
        }
        BlockPos missing = foot.east().above(5);
        place(missing, Blocks.AIR);
        AABB area = new AABB(foot).inflate(8);
        verify("Incendio leaves an incomplete wicker figure untouched", cast("LUUDD", center(wall), 1)
                && level.getBlockState(wall).is(block("wickerbundle"))
                && level.getEntitiesOfClass(HornedHuntsman.class, area).isEmpty());
        level.setBlockAndUpdate(missing, bundle);
        verify("Incendio kindles the complete figure and summons one Huntsman", cast("LUUDD", center(wall), 1)
                && level.getEntitiesOfClass(HornedHuntsman.class, area).size() == 1
                && !level.getBlockState(wall).is(block("wickerbundle")));
        level.getEntitiesOfClass(HornedHuntsman.class, area).forEach(Entity::discard);
        for (BlockPos pos : BlockPos.betweenClosed(foot.west(), foot.east(2).above(6))) {
            place(pos, Blocks.AIR);
        }
    }

    private void selfAndWorld() {
        caster.setHealth(10);
        caster.getFoodData().setFoodLevel(20);
        verify("Episkey heals five and consumes five food", cast("RULDDR", center(wall), 1)
                && caster.getHealth() == 15 && caster.getFoodData().getFoodLevel() == 15);
        verify("a strength-three drawing falls back without Worship", cast("RRUULLDDDDRR", center(wall), 1));
        var worship = WitcheryEffects.ALL.get("worship");
        caster.addEffect(new MobEffectInstance(worship, 1000, 0));
        verify("Worship I cannot unlock strength three", cast("RRUULLDDDDRR", center(wall), 1));
        caster.removeEffect(worship);
        caster.addEffect(new MobEffectInstance(worship, 1000, 1));
        verify("Worship II unlocks the quadruple cost at strength three", cast("RRUULLDDDDRR", center(wall), 4));
        caster.removeEffect(worship);
        caster.setHealth(caster.getMaxHealth());
        caster.removeAllEffects();

        var weather = level.getWeatherData();
        int clear = weather.getClearWeatherTime();
        int rain = weather.getRainTime();
        int thunder = weather.getThunderTime();
        boolean raining = weather.isRaining();
        boolean thundering = weather.isThundering();
        float rainLevel = level.getRainLevel(1);
        float thunderLevel = level.thunderLevel;
        try {
            level.getServer().setWeatherParameters(0, 1000, true, true);
            level.setRainLevel(1);
            level.setThunderLevel(1);
            verify("Meteolojinx ends rain and thunder", cast("UUURRDURRDD", center(wall), 100)
                    && !weather.isRaining() && !weather.isThundering());
        } finally {
            weather.setClearWeatherTime(clear);
            weather.setRainTime(rain);
            weather.setThunderTime(thunder);
            weather.setRaining(raining);
            weather.setThundering(thundering);
            level.setRainLevel(rainLevel);
            level.setThunderLevel(thunderLevel);
        }
    }

    private void creatures() {
        var target = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
        if (target == null) {
            throw new IllegalStateException("could not create zombie fixture");
        }
        target.setNoAi(true);
        target.setNoGravity(true);
        target.setPersistenceRequired();
        target.snapTo(wall.getX() + 0.5, wall.getY() - 1, wall.getZ() + 0.5, 0, 0);
        level.addFreshEntity(target);
        Vec3 aim = target.getEyePosition().add(0, -0.4, 0);
        verify("Confundus applies nausea to a direct hit", cast("LLUUR", aim, 1) && target.hasEffect(MobEffects.NAUSEA));
        verify("Impedimenta applies slowness II", cast("LLR", aim, 1)
                && target.hasEffect(MobEffects.SLOWNESS) && target.getEffect(MobEffects.SLOWNESS).getAmplifier() == 1);
        target.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, 100));
        verify("Ennervate clears slowness, fatigue and nausea", cast("ULURLUR", aim, 1)
                && !target.hasEffect(MobEffects.SLOWNESS) && !target.hasEffect(MobEffects.NAUSEA) && !target.hasEffect(MobEffects.MINING_FATIGUE));
        verify("Stupefy applies long and strong slowness", cast("RRULUR", aim, 5) && target.hasEffect(MobEffects.SLOWNESS)
                && target.getEffect(MobEffects.SLOWNESS).getAmplifier() == 9 && target.getEffect(MobEffects.SLOWNESS).getDuration() == 6000);
        verify("Flipendo pushes along the shot", cast("RRL", aim, 1) && target.getDeltaMovement().z > 0.5);
        verify("Attraho pulls toward the caster", cast("UUURRDL", aim, 1) && target.getDeltaMovement().z < -0.3);
        target.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        verify("Expelliarmus drops the held sword once", cast("UUD", aim, 1) && target.getMainHandItem().isEmpty()
                && level.getEntitiesOfClass(ItemEntity.class, target.getBoundingBox().inflate(2), drop -> drop.getItem().is(Items.IRON_SWORD)).size() == 1);
        target.discard();
        place(wall, Blocks.STONE);
        Vec3 nearFace = center(wall).add(0, 0, -0.55);
        var token = new ItemEntity(level, nearFace.x, nearFace.y, nearFace.z, new ItemStack(Items.DIAMOND));
        level.addFreshEntity(token);
        verify("Accio brings drops near impact to the caster", cast("LURRD", center(wall), 1) && token.distanceToSqr(caster) < 2);
        token.discard();
    }

    private void darkMagic() {
        var mob = EntityTypes.COW.create(level, EntitySpawnReason.COMMAND);
        if (mob == null) {
            throw new IllegalStateException("could not create cow fixture");
        }
        mob.setNoAi(true);
        mob.setNoGravity(true);
        mob.setPersistenceRequired();
        mob.snapTo(wall.getX() + 0.5, wall.getY(), wall.getZ() - 0.25, 0, 0);
        level.addFreshEntity(mob);
        Vec3 aim = mob.getEyePosition().add(0, -0.5, 0);
        verify("an ordinary infusion cannot cast Imperio", refused("RDDDD", aim) && !InfernalPowers.isEnslavedBy(mob, caster));
        Infusions.infuse(caster, Infusions.INFERNAL, 1000);
        verify("Imperio binds a valid creature", cast("RDDDD", aim, 10) && InfernalPowers.isEnslavedBy(mob, caster));
        float health = mob.getHealth();
        verify("Crucio damages a creature", cast("DLDDR", aim, 5) && mob.getHealth() == health - 4);
        mob.invulnerableTime = 0;
        verify("Avada Kedavra strikes a susceptible creature", cast("DDRRUULLLLDDR", aim, 101) && !mob.isAlive());
        mob.discard();

        verify("Carnosa Diem requires knowledge", refused("RRUDD", center(wall)));
        drink("brewsoulhunger");
        verify("Carnosa Diem exchanges two health for a net gain of nine charges",
                cast("RRUDD", center(wall), -9) && caster.getHealth() == caster.getMaxHealth() - 2);
        caster.invulnerableTime = 0;
        caster.setHealth(caster.getMaxHealth());

        drink("brewsoulanguish");
        var target = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
        if (target == null) {
            throw new IllegalStateException("could not create pig fixture");
        }
        target.setNoAi(true);
        target.setNoGravity(true);
        target.snapTo(wall.getX() + 0.5, wall.getY(), wall.getZ() - 0.15, 0, 0);
        level.addFreshEntity(target);
        Vec3 targetPoint = target.getEyePosition().add(0, -0.25, 0);
        float start = target.getHealth();
        verify("Ignianima applies demonic damage based on caster health", cast("LLUDD", targetPoint, 2) && target.getHealth() == start - 2);
        target.discard();
        tormentum();

        drink("brewsoulfear");
        verify("Morsmordre creates one Dark Mark", cast("UULRR", center(wall), 20)
                && level.getEntitiesOfClass(DarkMark.class, new AABB(wall).inflate(6)).size() == 1);

        var imp = WitcheryEntities.IMP.get().create(level, EntitySpawnReason.COMMAND);
        if (imp == null) {
            throw new IllegalStateException("could not create imp fixture");
        }
        imp.snapTo(wall.getX() + 0.5, wall.getY(), wall.getZ() + 0.5, 0, 0);
        level.addFreshEntity(imp);
        caster.setGameMode(GameType.CREATIVE);
        for (String gift : List.of("brewsoulhunger", "brewsoulfear", "brewsoulanguish", "contracttorment")) {
            caster.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_BLOCK));
            imp.interact(caster, InteractionHand.MAIN_HAND, Vec3.ZERO);
            verify("Imp gift " + gift, level.getEntitiesOfClass(ItemEntity.class, new AABB(wall).inflate(3),
                    drop -> drop.getItem().is(WitcheryItems.ALL.get("ingredient_" + gift).get())).size() == 1);
        }
    }

    private void tormentum() {
        var maze = level.getServer().getLevel(WitcheryDimensions.TORMENT);
        if (maze == null) throw new IllegalStateException("Tormentum self-test needs the Torment dimension");
        long start = level.getServer().overworld().getGameTime();
        long duration = 36_000;
        var clock = level.getServer().getWorldData().overworldData();
        var origin = center(wall);
        place(wall.below(), Blocks.STONE);
        place(wall.below(2), Blocks.STONE);
        var first = spellTarget("TormentSpellA", origin.add(1.7, -1.6, -1.7));
        var second = spellTarget("TormentSpellB", origin.add(-1.7, 0, 0.5));
        var outside = spellTarget("TormentSpellOut", origin.add(2.6, 0, 0));
        var fakePlayers = List.of(first, second, outside);
        var rules = level.getGameRules();
        boolean pvp = level.isPvpAllowed();
        var scoreboard = level.getScoreboard();
        var bosses = maze.getEntitiesOfClass(LordOfTorment.class, MAZE_TEST_BOUNDS);
        try {
            drink("brewsoultorment");
            verify("Tormentum miss spends charges without cooldown",
                    cast("DDLRR", caster.getEyePosition().add(0, 8, 0), 25) && readyForTormentum());
            rules.set(GameRules.PVP, false, level.getServer());
            verify("Tormentum spends charges on a PvP-denied hit", cast("DDLRR", origin, 25));
            fakePlayers.forEach(TormentSelfTest::pulse);
            verify("Tormentum PvP off protects other players",
                    first.level() == level && second.level() == level && readyForTormentum());

            rules.set(GameRules.PVP, true, level.getServer());
            first.setGameMode(GameType.CREATIVE);
            second.setGameMode(GameType.SPECTATOR);
            verify("Tormentum fires near protected targets", cast("DDLRR", origin, 25));
            fakePlayers.forEach(TormentSelfTest::pulse);
            verify("Tormentum spares creative and spectator targets",
                    first.level() == level && second.level() == level && readyForTormentum());
            first.setGameMode(GameType.SURVIVAL);
            second.setGameMode(GameType.SURVIVAL);

            var team = scoreboard.addPlayerTeam("Torment" + caster.getId());
            try {
                team.setAllowFriendlyFire(false);
                for (var player : List.of(caster, first, second)) scoreboard.addPlayerToTeam(player.getScoreboardName(), team);
                verify("Tormentum fires near teammates", cast("DDLRR", origin, 25));
                fakePlayers.forEach(TormentSelfTest::pulse);
                verify("Tormentum respects team friendly fire",
                        first.level() == level && second.level() == level && readyForTormentum());
            } finally {
                scoreboard.removePlayerTeam(team);
            }

            Consumer<EntityTravelToDimensionEvent> deny = event -> {
                if (fakePlayers.contains(event.getEntity()) && event.getDimension() == WitcheryDimensions.TORMENT) event.setCanceled(true);
            };
            NeoForge.EVENT_BUS.addListener(deny);
            try {
                verify("Tormentum queues a transfer without starting cooldown", cast("DDLRR", origin, 25) && readyForTormentum());
                fakePlayers.forEach(TormentSelfTest::pulse);
                verify("Tormentum failed transfers leave cooldown clear",
                        first.level() == level && second.level() == level && readyForTormentum());
            } finally {
                NeoForge.EVENT_BUS.unregister(deny);
            }

            first.getRandom().setSeed(1);
            int firstFloor = first.getRandom().nextInt(6);
            first.getRandom().setSeed(1);
            int secondFloor;
            long seed = 2;
            do {
                second.getRandom().setSeed(seed++);
                secondFloor = second.getRandom().nextInt(6);
            } while (secondFloor == firstFloor);
            second.getRandom().setSeed(seed - 1);
            verify("Tormentum player-only impact is deferred", cast("DDLRR", origin, 25)
                    && first.level() == level && second.level() == level && readyForTormentum());
            TormentSelfTest.pulse(first);
            verify("Tormentum reaches the corner of the impact cube", first.level() == maze
                    && first.getBlockY() == 12 + 15 * firstFloor
                    && SpellKnowledge.remaining(caster, "tormentum") == duration);
            clock.setGameTime(start + 1);
            TormentSelfTest.pulse(second);
            TormentSelfTest.pulse(outside);
            verify("Tormentum transfers a second player and spares the player outside the cube",
                    second.level() == maze && second.getBlockY() == 12 + 15 * secondFloor && outside.level() == level);
            verify("Tormentum later arrival starts no boss and does not extend cooldown",
                    maze.getEntitiesOfClass(LordOfTorment.class, MAZE_TEST_BOUNDS).equals(bosses)
                    && SpellKnowledge.remaining(caster, "tormentum") == duration - 1);

            clock.setGameTime(start + duration - 1);
            verify("Tormentum refuses the tick before expiry", refused("DDLRR", origin));
            clock.setGameTime(start + duration);
            var mob = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
            var boss = WitcheryEntities.LORDOFTORMENT.get().create(level, EntitySpawnReason.COMMAND);
            if (mob == null || boss == null) throw new IllegalStateException("could not create Tormentum fixtures");
            mob.setNoAi(true);
            mob.setNoGravity(true);
            mob.setPersistenceRequired();
            mob.snapTo(origin.add(-1.6, -1, -1));
            boss.setNoAi(true);
            boss.snapTo(origin.add(-1.6, -1, 0.4));
            level.addFreshEntity(mob);
            level.addFreshEntity(boss);
            outside.snapTo(origin.add(1.6, -1, -1));
            var dropArea = new AABB(wall).inflate(3);
            var existingDrops = level.getEntitiesOfClass(ItemEntity.class, dropArea);
            verify("Tormentum is accepted at the exact expiry tick", cast("DDLRR", origin, 25));
            verify("Tormentum removes an ordinary mob without loot", mob.isRemoved()
                    && existingDrops.containsAll(level.getEntitiesOfClass(ItemEntity.class, dropArea)));
            verify("Tormentum spares a boss near the mob", boss.isAlive());
            verify("Tormentum starts cooldown immediately when a mob vanishes", SpellKnowledge.remaining(caster, "tormentum") == duration);
            TormentSelfTest.pulse(outside);
            verify("Tormentum mixed impact also transfers the player", outside.level() == maze);
            boss.discard();

            clock.setGameTime(start + duration * 2);
            rules.set(GameRules.PVP, false, level.getServer());
            level.addNewPlayer(caster);
            caster.snapTo(origin.add(0, -0.5, -2));
            verify("Tormentum can strike its own caster with PvP off", cast("DDLRR", origin, 25));
            TormentSelfTest.pulse(caster);
            verify("Tormentum sends the caster to the maze", caster.level() == maze);
            if (caster.level() == maze) {
                caster.teleportTo(level, base.getX() + 0.5, base.getY(), base.getZ() + 0.5, Set.of(), 0, 0, true);
                caster.snapTo(Vec3.atBottomCenterOf(base));
            }
            tormentumInMaze(maze);
        } finally {
            clock.setGameTime(start);
            rules.set(GameRules.PVP, pvp, level.getServer());
            fakePlayers.forEach(player -> player.level().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED));
        }
    }

    private boolean readyForTormentum() {
        return SpellKnowledge.remaining(caster, "tormentum") <= 0;
    }

    private void tormentumInMaze(ServerLevel maze) {
        var test = new BranchSpellsSelfTest(maze, new BlockPos(8, 110, 8));
        var pig = EntityTypes.PIG.create(maze, EntitySpawnReason.COMMAND);
        if (pig == null) throw new IllegalStateException("could not create Tormentum maze fixture");
        pig.setNoAi(true);
        pig.setNoGravity(true);
        pig.setPersistenceRequired();
        pig.snapTo(center(test.wall).add(0, -0.5, 0));
        test.caster.snapTo(pig.position().add(0, 0, -2));
        maze.addFreshEntity(pig);
        var collided = new AtomicBoolean();
        Consumer<ProjectileImpactEvent> onImpact = event -> {
            if (event.getProjectile().getOwner() == test.caster && event.getRayTraceResult() instanceof EntityHitResult hit
                    && hit.getEntity() == pig) collided.set(true);
        };
        NeoForge.EVENT_BUS.addListener(onImpact);
        try {
            test.drink("brewsoultorment");
            verify("Tormentum inside the maze has no effect even on a mob",
                    test.cast("DDLRR", pig.getEyePosition().add(0, -0.15, 0), 25)
                    && collided.get() && pig.isAlive() && test.readyForTormentum() && test.failures.isEmpty());
        } finally {
            NeoForge.EVENT_BUS.unregister(onImpact);
            pig.discard();
            test.caster.discard();
        }
    }

    private FakePlayer spellTarget(String name, Vec3 pos) {
        var player = TormentSelfTest.player(level, new GameProfile(UUID.randomUUID(), name));
        player.connection.markClientLoaded();
        player.setGameMode(GameType.SURVIVAL);
        player.snapTo(pos);
        level.addNewPlayer(player);
        return player;
    }

    private void drink(String ingredient) {
        var item = WitcheryItems.ALL.get("ingredient_" + ingredient).get();
        var bottle = new ItemStack(item);
        verify("drinking " + ingredient + " consumes it", item.finishUsingItem(bottle, level, caster).isEmpty());
    }

    private boolean cast(String glyph, Vec3 aim, int cost) {
        int before = Infusions.charges(caster);
        boolean cast = draw(glyph, aim);
        var shots = level.getEntitiesOfClass(SpellProjectile.class, caster.getBoundingBox().inflate(12), shot -> shot.getOwner() == caster);
        for (var shot : shots) {
            for (int tick = 0; tick < 35 && !shot.isRemoved(); tick++) {
                level.tickNonPassenger(shot);
            }
            shot.discard();
        }
        return cast && Infusions.charges(caster) == before - cost;
    }

    private boolean refused(String glyph, Vec3 aim) {
        int before = Infusions.charges(caster);
        return !draw(glyph, aim) && Infusions.charges(caster) == before;
    }

    private boolean draw(String glyph, Vec3 aim) {
        caster.setXRot(0);
        caster.setYRot(0);
        branch.getItem().use(level, caster, InteractionHand.MAIN_HAND);
        for (int i = 0; i < glyph.length(); i++) {
            switch (glyph.charAt(i)) {
                case 'U' -> caster.setXRot(caster.getXRot() - 8);
                case 'D' -> caster.setXRot(caster.getXRot() + 8);
                case 'L' -> caster.setYRot(caster.getYRot() - 8);
                case 'R' -> caster.setYRot(caster.getYRot() + 8);
                default -> throw new IllegalArgumentException(glyph);
            }
            branch.getItem().onUseTick(level, caster, branch, 36000 - i);
        }
        caster.lookAt(EntityAnchorArgument.Anchor.EYES, aim);
        boolean result = branch.getItem().releaseUsing(branch, level, caster, 36000 - glyph.length());
        caster.stopUsingItem();
        return result;
    }

    private void place(BlockPos pos, Block block) {
        level.setBlockAndUpdate(pos, block.defaultBlockState());
    }

    private static Block block(String name) {
        return WitcheryBlocks.ALL.get(name).get();
    }

    private static Vec3 center(BlockPos pos) {
        return Vec3.atCenterOf(pos);
    }

    private void verify(String description, boolean condition) {
        if (!condition) {
            failures.add(description);
        }
    }
}
