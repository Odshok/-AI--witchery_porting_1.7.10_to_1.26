package com.witcheryport.familiar;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.witcheryport.Witchery;
import com.witcheryport.entity.Owl;
import com.witcheryport.entity.Toad;
import com.witcheryport.registry.WitcheryEntities;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * The familiar of a player: a tamed cat, toad or owl bound by a ritual. The bond lives on the player (which creature, its
 * name, colour and whether it is out in the world); the creature itself is flagged so it gets tougher, shrugs off fire
 * and takes a share of the damage its master suffers. A cat helps with curses, a toad with brewing, an owl with brooms.
 */
public final class Familiar {
    public static final int NONE = 0;
    public static final int CAT = 1;
    public static final int TOAD = 2;
    public static final int OWL = 3;

    public static final float MAX_HEALTH = 50.0F;
    private static final float REDIRECT_FAR = 0.01F;
    private static final float REDIRECT_NEAR = 0.1F;
    private static final double NEAR_DISTANCE_SQ = 576.0;

    private static final String[] NAMES_TOAD = {"Casper", "Wart", "Langston", "Croaker", "Prince Charming", "Frog-n-stien", "Randolph", "Evileye",
            "Churchill", "Santa", "Dillinger", "Spuds"};
    private static final String[] NAMES_CAT = {"Pyewackett", "Salem", "Gobbolino", "Sabbath", "Norris", "Crookshanks", "Binx", "Voodoo", "Raven",
            "Simpkin", "Fishbone", "Kismet"};
    private static final String[] NAMES_OWL = {"Archimedes", "Dumbledornithologist", "Al Travis", "Baltimore", "Cornelius", "Hadwig", "Hoot", "Merlin",
            "Owl Capone", "Pigwidgeon", "Athena", "Albertine"};

    private static final Identifier ARMOR_ID = Identifier.fromNamespaceAndPath(Witchery.MODID, "familiar_armor");

    /** What a player has bound: the creature (when it is out), its kind, name and colour, and whether it is summoned. */
    public record Bond(Optional<UUID> entity, int type, String name, int color, boolean summoned) {
        public static final Bond EMPTY = new Bond(Optional.empty(), NONE, "", 0, false);

        public static final MapCodec<Bond> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                UUIDUtil.CODEC.optionalFieldOf("entity").forGetter(Bond::entity),
                Codec.INT.optionalFieldOf("type", NONE).forGetter(Bond::type),
                Codec.STRING.optionalFieldOf("name", "").forGetter(Bond::name),
                Codec.INT.optionalFieldOf("color", 0).forGetter(Bond::color),
                Codec.BOOL.optionalFieldOf("summoned", false).forGetter(Bond::summoned)).apply(i, Bond::new));
    }

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Witchery.MODID);

    /** On the player. */
    public static final Supplier<AttachmentType<Bond>> BOND = ATTACHMENTS.register("familiar",
            () -> AttachmentType.<Bond>builder(() -> Bond.EMPTY).serialize(Bond.CODEC).copyOnDeath().build());
    /** On the creature: it is somebody's familiar. */
    public static final Supplier<AttachmentType<Boolean>> FLAG = ATTACHMENTS.register("is_familiar",
            () -> AttachmentType.<Boolean>builder(() -> false).serialize(Codec.BOOL.fieldOf("flagged")).build());

    private Familiar() {
    }

    /** A creature whose colour (toad skin, owl feathers) is part of its bond. */
    public interface Coloured {
        int familiarColor();

        void setFamiliarColor(int color);
    }

    public static Bond bond(Player player) {
        return player.getData(BOND.get());
    }

    public static boolean isFamiliar(Entity entity) {
        return entity.getData(FLAG.get());
    }

    public static int typeOf(Entity entity) {
        if (entity instanceof Cat) {
            return CAT;
        }
        if (entity instanceof Toad) {
            return TOAD;
        }
        return entity instanceof Owl ? OWL : NONE;
    }

    public static boolean canBecomeFamiliar(Entity entity) {
        return entity instanceof TamableAnimal tamable && tamable.isTame() && typeOf(entity) != NONE && !(entity instanceof Toad toad && toad.isTemporary());
    }

    /** The kind of the familiar the player has out in the world (0 when there is none). */
    public static int activeType(Player player) {
        Bond bond = bond(player);
        return bond.summoned() ? bond.type() : NONE;
    }

    public static boolean hasActive(Player player) {
        return activeType(player) != NONE;
    }

    public static boolean hasCurseMastery(Player player) {
        return activeType(player) == CAT;
    }

    public static boolean hasBrewMastery(Player player) {
        return activeType(player) == TOAD;
    }

    public static boolean hasBroomMastery(Player player) {
        return activeType(player) == OWL;
    }

    /** Whether a kettle recipe that needs a familiar kind (0 = none needed) can be brewed by this player. */
    public static boolean isBrewableBy(int recipeFamiliar, Player player) {
        return recipeFamiliar == NONE || activeType(player) == recipeFamiliar;
    }

    public static @Nullable TamableAnimal find(MinecraftServer server, UUID id) {
        for (ServerLevel level : server.getAllLevels()) {
            if (level.getEntity(id) instanceof TamableAnimal tamable) {
                return tamable;
            }
        }
        return null;
    }

    /** The familiar creature of a player, wherever it is loaded. */
    public static @Nullable TamableAnimal entityOf(ServerPlayer player) {
        Bond bond = bond(player);
        if (bond.entity().isEmpty() || !bond.summoned()) {
            return null;
        }
        return find(player.level().getServer(), bond.entity().get());
    }

    public static boolean isBoundTo(Player player, Entity entity) {
        Optional<UUID> id = bond(player).entity();
        return id.isPresent() && id.get().equals(entity.getUUID());
    }

    /** Binds a tamed cat, toad or owl to its master; whatever was bound before is let go. */
    public static boolean bind(ServerPlayer player, TamableAnimal creature) {
        if (!canBecomeFamiliar(creature) || !creature.isOwnedBy(player)) {
            return false;
        }
        Bond old = bond(player);
        if (old.entity().isPresent() && !old.entity().get().equals(creature.getUUID())) {
            TamableAnimal previous = find(player.level().getServer(), old.entity().get());
            if (previous != null) {
                release(previous);
            }
        }
        int type = typeOf(creature);
        if (!creature.hasCustomName()) {
            String[] names = type == OWL ? NAMES_OWL : type == TOAD ? NAMES_TOAD : NAMES_CAT;
            creature.setCustomName(Component.literal(names[player.getRandom().nextInt(names.length)]));
        }
        int color = creature instanceof Coloured coloured ? coloured.familiarColor() : 0;
        empower(creature);
        player.setData(BOND.get(), new Bond(Optional.of(creature.getUUID()), type, creature.getCustomName().getString(), color, true));
        return true;
    }

    /** Fifty health and five more armour, immune to fire. */
    public static void empower(TamableAnimal creature) {
        creature.setData(FLAG.get(), true);
        AttributeInstance health = creature.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(MAX_HEALTH);
        }
        creature.setHealth(MAX_HEALTH);
        AttributeInstance armor = creature.getAttribute(Attributes.ARMOR);
        if (armor != null && !armor.hasModifier(ARMOR_ID)) {
            armor.addPermanentModifier(new AttributeModifier(ARMOR_ID, 5.0, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    /** A creature that stops being a familiar returns to an ordinary creature's strength. */
    public static void release(TamableAnimal creature) {
        creature.setData(FLAG.get(), false);
        AttributeInstance armor = creature.getAttribute(Attributes.ARMOR);
        if (armor != null) {
            armor.removeModifier(ARMOR_ID);
        }
        double normal = creature instanceof Cat ? 20.0 : 10.0;
        AttributeInstance health = creature.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(normal);
        }
        creature.setHealth((float) normal);
    }

    /** Sends the familiar away to wait (it stays bound) until the master calls it again. */
    public static void dismiss(ServerPlayer player, TamableAnimal creature) {
        if (!isBoundTo(player, creature)) {
            return;
        }
        if (creature instanceof Owl owl && owl.level() instanceof ServerLevel level && !owl.dropCargo(level)) {
            return;
        }
        Bond bond = bond(player);
        String name = creature.hasCustomName() ? creature.getCustomName().getString() : bond.name();
        int color = creature instanceof Coloured coloured ? coloured.familiarColor() : bond.color();
        player.setData(BOND.get(), new Bond(bond.entity(), bond.type(), name, color, false));
        if (creature.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.WITCH, creature.getX(), creature.getY() + 0.5, creature.getZ(), 16, 0.4, 0.5, 0.4, 0.1);
            level.playSound(null, creature.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.NEUTRAL, 1.0F, 1.0F);
        }
        creature.discard();
    }

    /** Calls a waiting familiar out of nowhere at a spot. */
    public static @Nullable TamableAnimal summon(ServerPlayer player, Vec3 pos) {
        Bond bond = bond(player);
        if (bond.type() == NONE || bond.summoned()) {
            return null;
        }
        ServerLevel level = player.level();
        EntityType<? extends TamableAnimal> type = switch (bond.type()) {
            case CAT -> EntityTypes.CAT;
            case TOAD -> WitcheryEntities.TOAD.get();
            case OWL -> WitcheryEntities.OWL.get();
            default -> null;
        };
        if (type == null) {
            return null;
        }
        TamableAnimal creature = type.create(level, EntitySpawnReason.MOB_SUMMONED);
        if (creature == null) {
            return null;
        }
        creature.setTame(true, false);
        creature.setOwner(player);
        creature.setCustomName(Component.literal(bond.name()));
        if (creature instanceof Coloured coloured) {
            coloured.setFamiliarColor(bond.color());
        }
        empower(creature);
        creature.setPos(pos.x, pos.y, pos.z);
        level.addFreshEntity(creature);
        level.sendParticles(ParticleTypes.WITCH, pos.x, pos.y + 0.5, pos.z, 16, 0.4, 0.5, 0.4, 0.1);
        level.playSound(null, creature.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.NEUTRAL, 1.0F, 1.0F);
        player.setData(BOND.get(), new Bond(Optional.of(creature.getUUID()), bond.type(), bond.name(), bond.color(), true));
        return creature;
    }

    /** The share of damage a master suffers that the familiar takes instead: a tenth when it is near, a hundredth when far. */
    public static float redirect(ServerPlayer player, float amount, net.minecraft.world.damagesource.DamageSource source) {
        Bond bond = bond(player);
        if (bond.entity().isEmpty()) {
            return amount;
        }
        float share = amount * REDIRECT_FAR;
        TamableAnimal familiar = find(player.level().getServer(), bond.entity().get());
        if (familiar != null && familiar.level() instanceof ServerLevel level) {
            if (familiar.level() == player.level() && familiar.distanceToSqr(player) <= NEAR_DISTANCE_SQ) {
                share = amount * REDIRECT_NEAR;
            }
            if (share >= 1.0F) {
                familiar.hurtServer(level, source, share);
            }
        }
        return amount - share;
    }
}
