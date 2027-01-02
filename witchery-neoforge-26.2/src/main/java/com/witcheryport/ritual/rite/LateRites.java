package com.witcheryport.ritual.rite;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.witcheryport.familiar.Familiar;
import com.witcheryport.infusion.FetishEffect;
import com.witcheryport.item.DeathsHandItem;
import com.witcheryport.item.FetishItem;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryComponents.BoundEntity;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.Rite;
import com.witcheryport.ritual.RiteState;
import com.witcheryport.ritual.RitualStep;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SpellParticleOption;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The last rituals to be ported: manifest, prior incarnation, curse poppets, vampire cure, spirits into a fetish, climate change. */
public final class LateRites {
    private LateRites() {
    }

    private static void effects(ServerLevel level, BlockPos pos, net.minecraft.core.particles.ParticleOptions particle, net.minecraft.sounds.SoundEvent sound) {
        level.sendParticles(particle, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 30, 0.8, 0.8, 0.8, 0.05);
        level.playSound(null, pos, sound, SoundSource.BLOCKS, 1.0F, 1.0F);
    }

    /** Every player in the circle gets {@code value + covenSize * covenBonus} seconds of manifestation. */
    public static class Manifest implements Rite {
        private final int radius;
        private final int value;
        private final int covenBonus;

        public Manifest(int radius, int value, int covenBonus) {
            this.radius = radius;
            this.value = value;
            this.covenBonus = covenBonus;
        }

        @Override
        public void addSteps(List<RitualStep> steps) {
            steps.add(new RitualStep(false) {
                @Override
                protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                    if (ticks % 20 != 0) {
                        return Result.STARTING;
                    }
                    boolean bound = false;
                    Vec3 center = Vec3.atLowerCornerOf(pos);
                    AABB bounds = new AABB(center.add(-radius, 0, -radius), center.add(radius, 1, radius));
                    for (Player player : level.getEntitiesOfClass(Player.class, bounds)) {
                        if (player.position().distanceToSqr(center) > radius * radius) continue;
                        player.setData(RiteState.MANIFEST.get(), value + ritual.covenSize() * covenBonus);
                        bound = true;
                    }
                    if (!bound) {
                        return Result.ABORTED_REFUND;
                    }
                    effects(level, pos, SpellParticleOption.create(ParticleTypes.INSTANT_EFFECT, 0xFFFFFF, 1.0F),
                            SoundEvents.FIRE_EXTINGUISH);
                    return Result.COMPLETED;
                }
            });
        }
    }

    /** Gives back what a player's death dropped and lost to despawning, if they died near the altar. */
    public static class PriorIncarnation implements Rite {
        private final int radius;
        private final int aoe;

        public PriorIncarnation(int radius, int aoe) {
            this.radius = radius;
            this.aoe = aoe;
        }

        @Override
        public void addSteps(List<RitualStep> steps) {
            steps.add(new RitualStep(false) {
                @Override
                protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                    if (!RiteState.recoveryAllowed(level)) {
                        ritual.sendMessage(level, "witchery.rite.disabled");
                        return Result.ABORTED_REFUND;
                    }
                    if (ticks % 20 != 0) {
                        return Result.STARTING;
                    }
                    Vec3 centre = Vec3.atLowerCornerOf(pos);
                    boolean found = false;
                    AABB bounds = new AABB(centre.add(-radius, 0, -radius), centre.add(radius, 1, radius));
                    for (Player player : level.getEntitiesOfClass(Player.class, bounds)) {
                        if (player.position().distanceToSqr(centre) > radius * radius || !player.hasData(RiteState.PRIOR)) continue;
                        RiteState.Prior prior = player.getData(RiteState.PRIOR.get());
                        if (prior.items().isEmpty() || prior.death().isEmpty() || prior.death().get().distanceToSqr(centre) > aoe * aoe) {
                            continue;
                        }
                        for (ItemStack stack : prior.items()) {
                            level.addFreshEntity(new ItemEntity(level, centre.x, centre.y, centre.z, stack.copy()));
                        }
                        var skeleton = EntityTypes.SKELETON.create(level, EntitySpawnReason.MOB_SUMMONED);
                        if (skeleton != null) {
                            skeleton.snapTo(centre.x, pos.getY(), centre.z);
                            skeleton.setCustomName(player.getName());
                            level.addFreshEntity(skeleton);
                        }
                        player.removeData(RiteState.PRIOR);
                        found = true;
                    }
                    effects(level, pos, found ? ParticleTypes.EXPLOSION : ParticleTypes.SMOKE, found ? SoundEvents.FIRE_EXTINGUISH : SoundEvents.NOTE_BLOCK_SNARE.value());
                    return Result.COMPLETED;
                }
            });
        }
    }

    /** The creature a sacrificed taglock kit is bound to, or null. */
    private static LivingEntity boundVictim(ServerLevel level, ActiveRitual ritual) {
        for (RitualStep.SacrificedItem sacrificed : ritual.sacrificedItems()) {
            BoundEntity bound = sacrificed.stack().get(WitcheryComponents.BOUND_ENTITY.get());
            if (bound != null) {
                return com.witcheryport.item.Taglocks.find(level.getServer(), bound.id());
            }
        }
        return null;
    }

    /**
     * Curse of the corrupt poppet: strips the victim of up to ten anti-voodoo poppets (carried or on shelves), so that
     * curses can reach them, unless a poppet protection poppet stops it. Needs a cat that masters curses.
     */
    public static class CursePoppets implements Rite {
        @Override
        public void addSteps(List<RitualStep> steps) {
            steps.add(new RitualStep(false) {
                @Override
                protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                    if (ticks % 20 != 0) {
                        return Result.STARTING;
                    }
                    ServerPlayer master = ritual.getInitiatingPlayer(level);
                    if (master == null || !Familiar.hasCurseMastery(master)) {
                        ritual.sendMessage(level, "witchery.rite.requirescursemastery");
                        return Result.ABORTED_REFUND;
                    }
                    LivingEntity victim = boundVictim(level, ritual);
                    if (victim == null) {
                        ritual.sendMessage(level, "witchery.rite.victimnotfound");
                        return Result.ABORTED_REFUND;
                    }
                    corrupt(master, victim);
                    effects(level, pos, ParticleTypes.FLAME, SoundEvents.ENDER_DRAGON_GROWL);
                    return Result.COMPLETED;
                }
            });
        }

        /** Anti-voodoo poppets the rite destroys at most (legacy 10). */
        public static final int MAX_DESTROYED = 10;

        /**
         * The rite's effect on its victim (legacy poppetProtectionActivated and destroyAntiVoodooPoppets): a poppet
         * protection poppet of the victim (worn by 350) stops it and lightning strikes the caster; otherwise up to ten
         * anti-voodoo poppets bound to the victim are destroyed, carried or on shelves. Returns how many were destroyed,
         * or -1 when the victim was protected. Only players carry poppets.
         */
        public static int corrupt(@org.jspecify.annotations.Nullable ServerPlayer master, LivingEntity victim) {
            if (!(victim instanceof Player player)) {
                return 0;
            }
            if (com.witcheryport.poppet.Poppets.find(com.witcheryport.item.PoppetItem.Type.POPPET_PROTECTION, player,
                    com.witcheryport.poppet.Poppets.VOODOO_PROTECTION_DAMAGE) != null) {
                com.witcheryport.poppet.Poppets.strikeWithLightning(master);
                return -1;
            }
            int destroyed = 0;
            while (destroyed < MAX_DESTROYED && com.witcheryport.poppet.Poppets.find(com.witcheryport.item.PoppetItem.Type.ANTI_VOODOO, player,
                    com.witcheryport.item.PoppetItem.MAX_DAMAGE) != null) {
                destroyed++;
            }
            return destroyed;
        }
    }

    /** Cures a vampire (three times in four; otherwise the cure fails and the rite burns). Needs a cat familiar and a full coven. */
    public static class RemoveVampirism implements Rite {
        @Override
        public void addSteps(List<RitualStep> steps) {
            steps.add(new RitualStep(false) {
                @Override
                protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                    if (ticks % 20 != 0) {
                        return Result.STARTING;
                    }
                    ServerPlayer master = ritual.getInitiatingPlayer(level);
                    if (master == null || !Familiar.hasCurseMastery(master)) {
                        ritual.sendMessage(level, "witchery.rite.wolfcurse.requirescat");
                        return Result.ABORTED_REFUND;
                    }
                    if (ritual.covenSize() < 6) {
                        ritual.sendMessage(level, "witchery.rite.wolfcurse.requiresfullcoven");
                        return Result.ABORTED_REFUND;
                    }
                    LivingEntity victim = boundVictim(level, ritual);
                    if (!(victim instanceof Player player) || !com.witcheryport.vampire.Vampirism.isVampire(player)) {
                        ritual.sendMessage(level, "witchery.rite.wolfcurse.notactive");
                        return Result.ABORTED_REFUND;
                    }
                    if (player.distanceToSqr(Vec3.atCenterOf(pos)) > 64.0) {
                        ritual.sendMessage(level, "witchery.rite.wolfcurse.toofar");
                        return Result.ABORTED_REFUND;
                    }
                    boolean cursed = level.getRandom().nextInt(4) == 0;
                    if (!cursed) {
                        com.witcheryport.vampire.Vampirism.setLevel(player, 0);
                    }
                    effects(level, pos, cursed ? ParticleTypes.FLAME : ParticleTypes.HAPPY_VILLAGER, cursed ? SoundEvents.ENDER_DRAGON_GROWL : SoundEvents.PLAYER_LEVELUP);
                    return Result.COMPLETED;
                }
            });
        }
    }

    /** Binds the spirits around the altar into the sacrificed fetish; the effect is stored on the item. */
    public static class BindSpiritsToFetish implements Rite {
        private final int radius;

        public BindSpiritsToFetish(int radius) {
            this.radius = radius;
        }

        @Override
        public void addSteps(List<RitualStep> steps) {
            steps.add(new RitualStep(false) {
                @Override
                protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                    if (ticks % 20 != 0) {
                        return Result.STARTING;
                    }
                    AABB box = new AABB(Vec3.atLowerCornerOf(pos.offset(-radius, -radius, -radius)),
                            Vec3.atLowerCornerOf(pos.offset(radius, radius, radius)));
                    var spirits = level.getEntitiesOfClass(com.witcheryport.entity.Spirit.class, box, Mob::isAlive);
                    var spectres = level.getEntitiesOfClass(com.witcheryport.entity.Spectre.class, box, Mob::isAlive);
                    var banshees = level.getEntitiesOfClass(com.witcheryport.entity.Banshee.class, box, Mob::isAlive);
                    var poltergeists = level.getEntitiesOfClass(com.witcheryport.entity.Poltergeist.class, box, Mob::isAlive);
                    ItemStack fetish = ItemStack.EMPTY;
                    for (RitualStep.SacrificedItem sacrificed : ritual.sacrificedItems()) {
                        if (sacrificed.stack().getItem() instanceof FetishItem) {
                            fetish = sacrificed.stack().copyWithCount(1);
                            break;
                        }
                    }
                    if (fetish.isEmpty()) {
                        return Result.ABORTED_REFUND;
                    }
                    FetishEffect chosen = null;
                    for (FetishEffect effect : FetishEffect.values()) {
                        if (effect.spirits <= spirits.size() && effect.spectres <= spectres.size() && effect.banshees <= banshees.size()
                                && effect.poltergeists <= poltergeists.size()) {
                            chosen = effect;
                            break;
                        }
                    }
                    if (chosen == null) {
                        return Result.ABORTED_REFUND;
                    }
                    consume(level, chosen.spirits, spirits);
                    consume(level, chosen.spectres, spectres);
                    consume(level, chosen.banshees, banshees);
                    consume(level, chosen.poltergeists, poltergeists);
                    if (chosen == FetishEffect.DEATH) {
                        summonDeath(level, pos);
                    } else {
                        fetish.set(WitcheryComponents.SPIRIT_EFFECT.get(), chosen.id);
                        ItemEntity drop = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5, fetish);
                        drop.setDeltaMovement(0, 0.3, 0);
                        level.addFreshEntity(drop);
                        effects(level, pos, ParticleTypes.WITCH, SoundEvents.FIRE_EXTINGUISH);
                    }
                    return Result.COMPLETED;
                }
            });
        }

        private static void summonDeath(ServerLevel level, BlockPos pos) {
            Vec3 arrival = Vec3.atBottomCenterOf(pos).add(0, 0.1, 0);
            for (ServerPlayer player : level.players()) {
                if (player.isAlive() && player.getMainHandItem().getItem() instanceof DeathsHandItem
                        && DeathsHandItem.wearsSet(player)) {
                    player.teleport(new TeleportTransition(level, arrival, Vec3.ZERO, player.getYRot(), player.getXRot(),
                            TeleportTransition.DO_NOTHING));
                    deathEffects(level, pos);
                    return;
                }
            }

            var death = WitcheryEntities.DEATH.get().create(level, EntitySpawnReason.MOB_SUMMONED);
            if (death != null) {
                death.snapTo(arrival);
                death.setPersistenceRequired();
                level.addFreshEntity(death);
                deathEffects(level, pos);
            }
        }

        private static void deathEffects(ServerLevel level, BlockPos pos) {
            effects(level, pos, SpellParticleOption.create(ParticleTypes.INSTANT_EFFECT, 0xFFFFFF, 1.0F),
                    SoundEvents.WITHER_SPAWN);
        }

        private static void consume(ServerLevel level, int count, List<? extends Mob> list) {
            for (int i = 0; i < count; i++) {
                Mob mob = list.get(i);
                level.sendParticles(ParticleTypes.PORTAL, mob.getX(), mob.getY() + 1, mob.getZ(), 16, 0.3, 0.6, 0.3, 0.1);
                mob.discard();
            }
        }
    }

    /** What an item on the ground makes of the climate: three biomes of the kind, and any weather it brings. */
    private record Focus(String[] biomes, String weather) {
    }

    private static final Map<String, Focus> FOCI = Map.ofEntries(
            Map.entry("minecraft:oak_sapling", new Focus(new String[] {"forest", "birch_forest", "dark_forest"}, "")),
            Map.entry("minecraft:short_grass", new Focus(new String[] {"plains", "sunflower_plains", "meadow"}, "")),
            Map.entry("minecraft:obsidian", new Focus(new String[] {"windswept_hills", "jagged_peaks", "stony_peaks"}, "")),
            Map.entry("minecraft:stone", new Focus(new String[] {"windswept_hills", "windswept_forest", "windswept_gravelly_hills"}, "")),
            Map.entry("minecraft:slime_ball", new Focus(new String[] {"swamp", "mangrove_swamp", "swamp"}, "")),
            Map.entry("minecraft:water_bucket", new Focus(new String[] {"ocean", "deep_ocean", "warm_ocean"}, "")),
            Map.entry("minecraft:cactus", new Focus(new String[] {"desert", "desert", "badlands"}, "sun")),
            Map.entry("witchery:ingredient_icyneedle", new Focus(new String[] {"snowy_plains", "ice_spikes", "frozen_ocean"}, "rain")),
            Map.entry("minecraft:jungle_sapling", new Focus(new String[] {"jungle", "sparse_jungle", "bamboo_jungle"}, "")),
            Map.entry("minecraft:netherrack", new Focus(new String[] {"badlands", "eroded_badlands", "wooded_badlands"}, "")),
            Map.entry("minecraft:sand", new Focus(new String[] {"beach", "desert", "snowy_beach"}, "")),
            Map.entry("minecraft:red_mushroom", new Focus(new String[] {"mushroom_fields", "mushroom_fields", "mushroom_fields"}, "")),
            Map.entry("minecraft:skeleton_skull", new Focus(new String[] {"cherry_grove", "flower_forest", "dark_forest"}, "")));

    /** Actual outcomes of the climate rite for this focus, in glowstone order. */
    public static List<String> climateTargets(String itemId) {
        Focus focus = FOCI.get(itemId);
        return focus == null ? List.of() : List.of(focus.biomes());
    }

    /** Names of the biomes the foci point at that the registry does not know (for the self test). */
    public static List<String> missingBiomes(ServerLevel level) {
        List<String> missing = new ArrayList<>();
        var registry = level.registryAccess().lookupOrThrow(Registries.BIOME);
        for (Focus focus : FOCI.values()) {
            for (String name : focus.biomes()) {
                if (registry.get(ResourceKey.create(Registries.BIOME, Identifier.withDefaultNamespace(name))).isEmpty()) {
                    missing.add(name);
                }
            }
        }
        return missing;
    }

    /**
     * Rewrites the biomes around the altar (radius radius * (coven - 3)) after five seconds of upkeep, to the biome of the item
     * lying nearby; glowstone dust picks a rarer biome of the kind. A coven of four is needed. Overworld only.
     */
    public static class ClimateChange implements Rite {
        private final int radius;

        public ClimateChange(int radius) {
            this.radius = radius;
        }

        @Override
        public void addSteps(List<RitualStep> steps) {
            steps.add(new RitualStep(false) {
                private int stage;
                private boolean activated;

                @Override
                protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                    if (!activated) {
                        if (ticks % 20 != 0) {
                            return Result.STARTING;
                        }
                        activated = true;
                        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 1.0F);
                    }
                    if (!com.witcheryport.Config.ALLOW_BIOME_MODIFICATION_RITUALS.get()
                            || level.dimension() != net.minecraft.world.level.Level.OVERWORLD) {
                        ritual.sendMessage(level, "witchery.rite.disabled");
                        return Result.ABORTED_REFUND;
                    }
                    if (ritual.covenSize() < 4) {
                        ritual.sendMessage(level, "witchery.rite.coventoosmall");
                        return Result.ABORTED_REFUND;
                    }
                    if (ticks % 20 != 0) {
                        return Result.UPKEEP;
                    }
                    stage++;
                    if (stage < 5) {
                        level.sendParticles(ParticleTypes.WITCH, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, stage * 6, stage * 1.0, stage * 0.7, stage * 1.0, 0.05);
                        return Result.UPKEEP;
                    }
                    level.sendParticles(ParticleTypes.EXPLOSION, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 6, 3.0, 1.5, 3.0, 0.0);
                    Focus focus = null;
                    int glowstone = 0;
                    for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(8, 2, 8))) {
                        String id = BuiltInRegistries.ITEM.getKey(item.getItem().getItem()).toString();
                        if (id.equals("minecraft:glowstone_dust")) {
                            glowstone += item.getItem().getCount();
                        } else if (focus == null && FOCI.containsKey(id)) {
                            focus = FOCI.get(id);
                        }
                    }
                    if (focus == null) {
                        ritual.sendMessage(level, "witchery.rite.missingbiomefoci");
                        return Result.ABORTED_REFUND;
                    }
                    int index = glowstone > 0 ? Math.min(glowstone, focus.biomes().length) - 1 : level.getRandom().nextInt(Math.min(3, focus.biomes().length));
                    Holder<Biome> biome = level.registryAccess().lookupOrThrow(Registries.BIOME)
                            .getOrThrow(ResourceKey.create(Registries.BIOME, Identifier.withDefaultNamespace(focus.biomes()[index])));
                    com.witcheryport.ritual.BiomePainter.paint(level, pos, radius * (ritual.covenSize() - 3), biome, false);
                    weather(level, focus.weather());
                    return Result.COMPLETED;
                }
            });
        }

        private static void setWeather(ServerLevel level, int clear, int rain, boolean raining) {
            net.minecraft.world.level.saveddata.WeatherData data = level.getWeatherData();
            data.setClearWeatherTime(clear);
            data.setRainTime(rain);
            data.setThunderTime(rain);
            data.setRaining(raining);
            data.setThundering(false);
        }

        private static void weather(ServerLevel level, String weather) {
            int duration = (300 + level.getRandom().nextInt(600)) * 20;
            switch (weather) {
                case "sun" -> {
                    if (level.isRaining() || level.isThundering()) {
                        setWeather(level, duration, 0, false);
                    }
                }
                case "rain" -> {
                    if (!level.isRaining()) {
                        setWeather(level, 0, duration, true);
                    }
                }
                default -> {
                }
            }
        }
    }
}
