package com.witcheryport.dimension;

import com.witcheryport.Witchery;
import com.witcheryport.block.DreamCatcherBlock;
import com.witcheryport.entity.Demon;
import com.witcheryport.entity.Nightmare;
import com.witcheryport.item.DreamWeaveItem;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryDimensions;
import com.witcheryport.registry.WitcheryEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = Witchery.MODID)
public final class Nightmares {
    public static final int DREAM = 0, NIGHTMARE = 1, DEMONIC = 2;
    private static final int CHECK_INTERVAL = 100;

    private Nightmares() {}

    static int select(ServerLevel home, BlockPos center, boolean apple, double roll, double demonicRoll) {
        if (apple) return NIGHTMARE;
        int pools = 0, cotton = 0, hearts = 0, fires = 0;
        boolean catcher = false;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-8, -8, -8), center.offset(8, 8, 8))) {
            var state = home.getBlockState(pos);
            if (state.isAir()) continue;
            if (state.is(WitcheryBlocks.ALL.get("dreamcatcher").get())
                    && state.getValue(DreamCatcherBlock.WEAVE) == DreamWeaveItem.Weave.NIGHTMARES) catcher = true;
            else if (pools < 3 && state.is(WitcheryBlocks.ALL.get("spiritflowing").get()) && state.getFluidState().isSource()) pools++;
            else if (cotton < 2 && state.is(WitcheryBlocks.ALL.get("somniancotton").get())) cotton++;
            else if (hearts < 2 && state.is(WitcheryBlocks.ALL.get("demonheart").get())) hearts++;
            else if (fires < 3 && state.is(Blocks.FIRE)) fires++;
        }
        // WorldProviderDreamWorld discards all environmental modifiers without this particular weave.
        double danger = hearts * 0.35 + fires * 0.1;
        double chance = catcher ? 0.998 - 0.5 - (pools + cotton) * 0.1 + danger : 0.998;
        if (roll >= chance) return DREAM;
        return catcher && pools > 0 && hearts > 0 && demonicRoll < danger ? DEMONIC : NIGHTMARE;
    }

    public static int sky(Level level) {
        return level.dimension() == WitcheryDimensions.SPIRIT_WORLD && level.hasData(Dreaming.SKY) ? level.getData(Dreaming.SKY) : DREAM;
    }

    static void updateSky(ServerLevel level) {
        int kind = DREAM;
        // The original provider stops at the first player having a nightmare.
        for (ServerPlayer player : level.players()) {
            kind = Dreaming.kind(player);
            if (kind != DREAM) break;
        }
        if (kind != sky(level)) {
            level.setData(Dreaming.SKY, kind);
            level.environmentAttributes().invalidateTickCache();
            level.updateSkyBrightness();
        }
    }

    @SubscribeEvent
    static void skyTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension() == WitcheryDimensions.SPIRIT_WORLD
                && level.getGameTime() % 20 == 0) updateSky(level);
    }

    @SubscribeEvent
    static void playerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount > 0 && player.tickCount % CHECK_INTERVAL == 0) {
            pulse(player, System.currentTimeMillis());
        }
    }

    public static void killed(ServerPlayer victim) {
        victim.setData(Dreaming.LAST_KILL, System.currentTimeMillis());
    }

    static void pulse(ServerPlayer player, long now) {
        ServerLevel level = player.level();
        if (level.dimension() != WitcheryDimensions.SPIRIT_WORLD || !player.isAlive()) return;
        int kind = Dreaming.kind(player);
        if (kind == DREAM) return;
        if (kind == DEMONIC) hazard(player, level.getRandom().nextDouble());
        if (player.hasData(Dreaming.LAST_KILL) && now - player.getData(Dreaming.LAST_KILL) <= 30000L) return;
        if (!level.getEntitiesOfClass(Nightmare.class, bounds(player),
                n -> n.isAlive() && player.getUUID().equals(n.getVictim())).isEmpty()) return;
        spawn(player, false);
    }

    private static AABB bounds(ServerPlayer player) {
        return AABB.ofSize(player.position(), 36, 36, 36);
    }

    static void hazard(ServerPlayer player, double roll) {
        ServerLevel level = player.level();
        if (roll < 0.65) {
            double x = player.getX() - 2 + level.getRandom().nextInt(5);
            double z = player.getZ() - 2 + level.getRandom().nextInt(5);
            double y = player.getY() + 15;
            if (roll < 0.5) {
                level.addFreshEntity(new SmallFireball(level, x, y, z, new Vec3(0, -0.2, 0)));
            } else {
                LargeFireball fireball = new LargeFireball(EntityTypes.FIREBALL, level);
                fireball.setPos(x, y, z);
                fireball.setDeltaMovement(0, -0.1, 0);
                level.addFreshEntity(fireball);
            }
        } else if (roll < 0.75) {
            var mobs = level.getEntitiesOfClass(Mob.class, bounds(player),
                    mob -> mob.isAlive() && mob.getType().getCategory() == MobCategory.MONSTER);
            if (mobs.size() < 10 && mobs.stream().filter(Demon.class::isInstance).count() < 2) spawn(player, true);
        }
    }

    // Legacy Infusion.spawnCreature chooses X and Z separately and searches vertically from the victim.
    private static int offset(RandomSource random, int min, int max) {
        int n = random.nextInt((max - min) * 2 + 1);
        return n - max + (n > max - min ? min * 2 : 0);
    }

    private static void spawn(ServerPlayer player, boolean demon) {
        ServerLevel level = player.level();
        int min = demon ? 4 : 2;
        BlockPos at = player.blockPosition().offset(offset(level.getRandom(), min, min + 4), 0, offset(level.getRandom(), min, min + 4));
        for (int i = 0; i < 8 && !level.isEmptyBlock(at); i++) at = at.above();
        while (at.getY() > level.getMinY() && level.isEmptyBlock(at.below())) at = at.below();
        if (at.getY() <= level.getMinY() || !level.isEmptyBlock(at) || !level.isEmptyBlock(at.above())
                || demon && !level.isEmptyBlock(at.above(2))) return;
        Mob mob = (demon ? WitcheryEntities.DEMON.get() : WitcheryEntities.NIGHTMARE.get()).create(level, EntitySpawnReason.MOB_SUMMONED);
        if (mob == null) return;
        mob.setPos(Vec3.atBottomCenterOf(at).add(0, 0.05, 0));
        if (mob instanceof Nightmare nightmare) {
            nightmare.setVictim(player.getUUID());
            nightmare.setTarget(player);
        }
        if (level.addFreshEntity(mob) && demon) {
            level.sendParticles(ParticleTypes.SMOKE, mob.getX(), mob.getY() + 1, mob.getZ(), 16, 0.5, 1, 0.5, 0.01);
            level.playSound(null, at, SoundEvents.WITHER_DEATH, SoundSource.HOSTILE, 1, 1);
        }
    }
}
