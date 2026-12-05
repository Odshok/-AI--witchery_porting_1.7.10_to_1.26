package com.witcheryport.entity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryDamage;
import com.witcheryport.registry.WitcheryEntities;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class BossAttackSelfTest {
    private static final int IGNIANIMA = 0xFFE760;
    private static final int EXPELLIARMUS = 0xFF8D02;
    private static final int ATTRAHO = 0x513726;

    private BossAttackSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos pad = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 28);
        BlockPos min = pad.offset(-3, -1, -3);
        BlockPos max = pad.offset(3, 5, 11);
        if (!level.hasChunksAt(min, max) || BlockPos.betweenClosedStream(min, max).anyMatch(pos -> !level.isEmptyBlock(pos))) {
            source.sendFailure(Component.literal("Boss attack self-test needs a loaded area of empty sky"));
            return 0;
        }

        var test = new Suite(level, pad, AABB.encapsulatingFullBlocks(min, max));
        try {
            test.leonard();
            test.lilith();
            test.torment();
            String message = "Boss attack self-test passed in " + level.dimension().identifier();
            Witchery.LOGGER.info(message);
            source.sendSuccess(() -> Component.literal(message), false);
            return 1;
        } catch (RuntimeException error) {
            Witchery.LOGGER.error("Boss attack self-test FAILED", error);
            source.sendFailure(Component.literal("Boss attack self-test FAILED: " + error.getMessage()));
            return 0;
        } finally {
            test.clean();
        }
    }

    private static final class Suite {
        private final ServerLevel level;
        private final BlockPos pad;
        private final AABB area;
        private final List<Entity> fixtures = new ArrayList<>();
        private final List<BlockPos> blocks = new ArrayList<>();

        Suite(ServerLevel level, BlockPos pad, AABB area) {
            this.level = level;
            this.pad = pad;
            this.area = area;
        }

        private void leonard() {
            Leonard boss = spawn(WitcheryEntities.LEONARD.get(), pad);
            Mob target = spawn(EntityTypes.COW, pad.south(8));
            boss.setHealth(boss.getMaxHealth());
            checkAi(boss, target, shot -> shot instanceof SpellProjectile);
            checkSpellSelection(boss, target, Set.of(IGNIANIMA, EXPELLIARMUS, 0xFFF999, 0x5E79FF, 0xFFE900), false);
            var shot = chooseShot(boss, target, spellColor(IGNIANIMA));
            check(target.getHealth() == target.getMaxHealth(), "Leonard's cast waits for flight and collision");
            impact(shot);
            check(target.getHealth() == target.getMaxHealth() - 2
                    && target.getLastDamageSource() != null && target.getLastDamageSource().getEntity() == boss
                    && target.getLastDamageSource().is(WitcheryDamage.DEMONIC), "Leonard's Ignianima causes attributed demonic damage");

            target.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WOODEN_SWORD));
            impact(chooseShot(boss, target, spellColor(EXPELLIARMUS)));
            List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, area, item -> item.getItem().is(Items.WOODEN_SWORD));
            fixtures.addAll(drops);
            check(target.getMainHandItem().isEmpty() && drops.size() == 1, "Leonard's Expelliarmus disarms the target once");
            clean();
        }

        private void lilith() {
            Lilith boss = spawn(WitcheryEntities.LILITH.get(), pad);
            Mob target = spawn(EntityTypes.COW, pad.south(8));
            boss.setHealth(boss.getMaxHealth() - 30);
            checkAi(boss, target, shot -> shot instanceof LargeFireball || shot instanceof SpellProjectile);
            checkSpellSelection(boss, target, Set.of(IGNIANIMA, ATTRAHO, 0xFFF999, 0x5E79FF, 0xFFE900), true);
            var pull = chooseShot(boss, target, spellColor(ATTRAHO));
            placeWall();
            impact(pull);
            check(target.getDeltaMovement().equals(Vec3.ZERO) && pull.getZ() < target.getZ() - 3,
                    "the wall intercepts Lilith's spell outside its area of effect");
            removeWall();
            impact(chooseShot(boss, target, spellColor(ATTRAHO)));
            check(target.getDeltaMovement().z < -0.5, "Lilith's Attraho pulls the victim toward her");
            target.discard();

            FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "BossReflection"));
            fixtures.add(player);
            player.snapTo(target.getX(), target.getY(), target.getZ(), 180, 0);
            var ball = chooseShot(boss, player, LargeFireball.class::isInstance);
            ball.setPos(boss.getX(), boss.getY(0.5), boss.getZ() + 4);
            float wounded = boss.getMaxHealth() - 30;
            boss.setHealth(wounded);
            boss.tickCount = 20;
            boss.bossTick(level);
            check(boss.getHealth() == wounded + 5, "Lilith normally regenerates five health on her healing tick");
            player.attack(ball);
            check(ball.getOwner() == player && ball.getDeltaMovement().z < 0, "a player can reflect Lilith's large fireball");
            impact(ball);
            boss.setHealth(wounded);
            boss.tickCount = 40;
            boss.bossTick(level);
            check(boss.getHealth() == wounded, "the returned large fireball suppresses Lilith's regeneration");
            clean();
        }

        private void torment() {
            LordOfTorment boss = spawn(WitcheryEntities.LORDOFTORMENT.get(), pad);
            Mob target = spawn(EntityTypes.BLAZE, pad.south(8));
            boss.setHealth(boss.getMaxHealth());
            checkAi(boss, target, shot -> shot instanceof SpellProjectile);
            Set<Integer> counts = new HashSet<>();
            for (int i = 0; i < 80; i++) {
                var volley = fire(boss, target);
                int flames = (int) volley.stream().filter(Soulfire.class::isInstance).count();
                check(volley.stream().filter(spellColor(IGNIANIMA)).count() == 1 && volley.size() == 1 + flames
                        && (flames == 3 || flames == 9), "every volley has an Ignianima and three or nine Soulfire shots");
                counts.add(flames);
                volley.forEach(Entity::discard);
            }
            check(counts.equals(Set.of(3, 9)), "the Lord of Torment sometimes fires a larger volley");
            Projectile fire = chooseShot(boss, target, Soulfire.class::isInstance);
            impact(fire);
            var damage = target.getLastDamageSource();
            check(target.getHealth() == target.getMaxHealth() - 6 && damage != null && damage.is(WitcheryDamage.DEMONIC)
                    && damage.getEntity() == boss && damage.getDirectEntity() == fire,
                    "Soulfire's demonic hit reaches a fire-immune target and credits its owner and projectile");

            target.discard();
            target = spawn(EntityTypes.COW, pad.south(8));
            placeWall();
            var volley = fire(boss, target);
            for (Projectile shot : volley) {
                impact(shot);
                check(shot.getZ() < target.getZ() - 3, "the wall stops every member of the volley");
            }
            check(target.getHealth() == target.getMaxHealth(), "the target behind the wall stays unharmed");
            removeWall();
            impact(chooseShot(boss, target, spellColor(IGNIANIMA)));
            check(target.getHealth() == target.getMaxHealth() - 2 && target.getLastHurtByMob() == boss,
                    "the Lord's accompanying spell hits and credits him");

            target.discard();
            target = spawn(EntityTypes.COW, pad.south(8));
            var fireball = chooseShot(boss, target, Soulfire.class::isInstance);
            impact(fireball);
            check(target.isOnFire() && target.getHealth() < target.getMaxHealth(), "Soulfire also burns an ordinary creature");
            check(boss.hurtServer(level, WitcheryDamage.demonic(level, fireball, target), 30)
                    && boss.getHealth() == boss.getMaxHealth() - 8, "demonic damage has the Lord's original eight-point cap");
            clean();
        }

        private void checkAi(Mob boss, Mob target, Predicate<Projectile> expected) {
            boss.getRandom().setSeed(7814);
            Vec3 start = boss.position();
            boss.setNoAi(false);
            boss.setTarget(target);
            boolean attacked = false;
            for (int tick = 0; tick < 200 && !attacked; tick++) {
                level.tickNonPassenger(boss);
                var shots = shots(boss);
                attacked = shots.stream().anyMatch(expected);
                shots.forEach(Entity::discard);
            }
            boss.setNoAi(true);
            boss.setTarget(null);
            boss.setDeltaMovement(Vec3.ZERO);
            boss.snapTo(start.x, start.y, start.z, 0, 0);
            check(attacked, boss.getName().getString() + " uses its ranged attack in combat");
        }

        private <T extends Mob & RangedAttackMob> void checkSpellSelection(T boss, Mob target, Set<Integer> colors, boolean canReflect) {
            Set<Integer> seen = new HashSet<>();
            boolean idle = false;
            boolean large = false;
            for (int i = 0; i < 400; i++) {
                var shots = fire(boss, target);
                check(shots.size() <= 1, "Leonard and Lilith cast at most once per attack attempt");
                idle |= shots.isEmpty();
                for (Projectile shot : shots) {
                    if (shot instanceof SpellProjectile spell) seen.add(spell.color());
                    else if (shot instanceof LargeFireball && canReflect) large = true;
                    else throw new IllegalStateException("unexpected ranged attack " + shot.getType());
                    shot.discard();
                }
            }
            check(idle && seen.equals(colors) && large == canReflect, "the boss uses its own spell repertoire and attack branches");
        }

        private <T extends Mob & RangedAttackMob> Projectile chooseShot(T boss, LivingEntity target, Predicate<Projectile> match) {
            for (int i = 0; i < 400; i++) {
                var shots = fire(boss, target);
                Projectile chosen = shots.stream().filter(match).findFirst().orElse(null);
                for (Projectile shot : shots) {
                    if (shot != chosen) shot.discard();
                }
                if (chosen != null) return chosen;
            }
            throw new IllegalStateException("expected attack did not spawn");
        }

        private static Predicate<Projectile> spellColor(int color) {
            return shot -> shot instanceof SpellProjectile spell && spell.color() == color;
        }

        private <T extends Mob & RangedAttackMob> List<Projectile> fire(T boss, LivingEntity target) {
            boss.performRangedAttack(target, 0);
            var volley = shots(boss);
            fixtures.addAll(volley);
            return volley;
        }

        private List<Projectile> shots(Mob boss) {
            var shots = level.getEntitiesOfClass(Projectile.class, area, Projectile::isAlive);
            for (Projectile shot : shots) {
                check(shot.getOwner() == boss, "every projectile has the casting boss as its owner");
            }
            return shots;
        }

        private void impact(Projectile shot) {
            for (int i = 0; i < 35 && !shot.isRemoved(); i++) level.tickNonPassenger(shot);
            check(shot.isRemoved() && area.contains(shot.position()), "the projectile hits and disappears within the test lane: " + shot);
        }

        private void placeWall() {
            for (int y = 0; y < 4; y++) {
                BlockPos pos = pad.south(3).above(y);
                level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
                blocks.add(pos);
                blocks.add(pos.north()); // Soulfire can place fire on the near face.
            }
        }

        private void removeWall() {
            for (BlockPos pos : blocks) level.removeBlock(pos, false);
            blocks.clear();
        }

        private <T extends Mob> T spawn(EntityType<T> type, BlockPos pos) {
            T mob = type.create(level, EntitySpawnReason.COMMAND);
            if (mob == null) throw new IllegalStateException("could not create " + type);
            mob.snapTo(Vec3.atBottomCenterOf(pos));
            mob.setNoGravity(true);
            mob.setNoAi(true);
            mob.setPersistenceRequired();
            fixtures.add(mob);
            check(level.addFreshEntity(mob), "spawned " + type);
            return mob;
        }

        private void clean() {
            fixtures.forEach(Entity::discard);
            fixtures.clear();
            removeWall();
        }

        private static void check(boolean passed, String behavior) {
            if (!passed) throw new IllegalStateException(behavior);
        }
    }
}
