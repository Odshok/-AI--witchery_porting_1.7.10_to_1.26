package com.witcheryport.registry;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

import com.witcheryport.Witchery;
import com.witcheryport.entity.Banshee;
import com.witcheryport.entity.Broom;
import com.witcheryport.entity.BrewDroplet;
import com.witcheryport.entity.InfernoSplatter;
import com.witcheryport.entity.ThrownBrew;
import com.witcheryport.entity.SpellProjectile;
import com.witcheryport.entity.DarkMark;
import com.witcheryport.entity.CovenWitch;
import com.witcheryport.entity.Demon;
import com.witcheryport.entity.Ent;
import com.witcheryport.entity.HornedHuntsman;
import com.witcheryport.entity.Treefyd;
import com.witcheryport.entity.Goblin;
import com.witcheryport.entity.GoblinGulg;
import com.witcheryport.entity.GoblinMog;
import com.witcheryport.entity.Vampire;
import com.witcheryport.entity.Hellhound;
import com.witcheryport.entity.Mandrake;
import com.witcheryport.entity.Mindrake;
import com.witcheryport.entity.Nightmare;
import com.witcheryport.entity.Poltergeist;
import com.witcheryport.entity.Spectre;
import com.witcheryport.entity.IllusionCreeper;
import com.witcheryport.entity.IllusionSpider;
import com.witcheryport.entity.IllusionZombie;
import com.witcheryport.entity.Imp;
import com.witcheryport.entity.AttackBat;
import com.witcheryport.entity.MirrorFace;
import com.witcheryport.entity.Owl;
import com.witcheryport.entity.ParasyticLouse;
import com.witcheryport.entity.PlaceholderMob;
import com.witcheryport.entity.SpectralFamiliar;
import com.witcheryport.entity.Toad;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class WitcheryEntities {
    public static final DeferredRegister.Entities ENTITIES = DeferredRegister.createEntities(Witchery.MODID);

    /** Legacy entities that are projectiles, effects or other non-living objects; registered when ported. */
    private static final List<String> NON_LIVING = List.of("broom", "brew", "brew2", "spelleffect", "bolt", "soulfire", "darkmark", "item", "droplet",
            "splatter", "grenade", "eye");

    /** Entities that have been ported for real, with their attributes. */
    public static final Map<String, Supplier<AttributeSupplier>> REAL_ATTRIBUTES = new LinkedHashMap<>();

    public static final DeferredHolder<EntityType<?>, EntityType<Broom>> BROOM = ENTITIES.registerEntityType("broom",
            Broom::new, MobCategory.MISC, builder -> builder.sized(1.2F, 0.5F).clientTrackingRange(8).updateInterval(1));

    /** The flung brew bottle (legacy "brew" entity). */
    public static final DeferredHolder<EntityType<?>, EntityType<ThrownBrew>> BREW = ENTITIES.registerEntityType("brew",
            ThrownBrew::new, MobCategory.MISC, b -> b.sized(0.25F, 0.25F).clientTrackingRange(4).updateInterval(10));
    public static final DeferredHolder<EntityType<?>, EntityType<BrewDroplet>> DROPLET = ENTITIES.registerEntityType("droplet",
            BrewDroplet::new, MobCategory.MISC, b -> b.sized(0.25F, 0.25F).clientTrackingRange(4).updateInterval(3).noSummon());
    public static final DeferredHolder<EntityType<?>, EntityType<InfernoSplatter>> SPLATTER = ENTITIES.registerEntityType("splatter",
            InfernoSplatter::new, MobCategory.MISC, b -> b.sized(0.25F, 0.25F).clientTrackingRange(4).updateInterval(3).noSummon().fireImmune());
    public static final DeferredHolder<EntityType<?>, EntityType<SpellProjectile>> SPELL = ENTITIES.registerEntityType("spelleffect",
            SpellProjectile::new, MobCategory.MISC, b -> b.sized(0.5F, 0.5F).clientTrackingRange(4).updateInterval(3).noSave().noSummon());
    public static final DeferredHolder<EntityType<?>, EntityType<com.witcheryport.entity.Soulfire>> SOULFIRE = ENTITIES.registerEntityType("soulfire",
            com.witcheryport.entity.Soulfire::new, MobCategory.MISC, b -> b.sized(0.3125F, 0.3125F).clientTrackingRange(4).updateInterval(3).fireImmune());
    public static final DeferredHolder<EntityType<?>, EntityType<DarkMark>> DARK_MARK = ENTITIES.registerEntityType("darkmark",
            DarkMark::new, MobCategory.MISC, b -> b.sized(2.0F, 2.0F).clientTrackingRange(8).fireImmune());
    public static final DeferredHolder<EntityType<?>, EntityType<com.witcheryport.entity.ScryingEye>> EYE = ENTITIES.registerEntityType("eye",
            com.witcheryport.entity.ScryingEye::new, MobCategory.MISC, b -> b.sized(0, 0).clientTrackingRange(10)
                    .updateInterval(1).noSave().noSummon().fireImmune());
    public static final DeferredHolder<EntityType<?>, EntityType<com.witcheryport.entity.DuplicationGrenade>> GRENADE = ENTITIES.registerEntityType("grenade",
            com.witcheryport.entity.DuplicationGrenade::new, MobCategory.MISC, b -> b.sized(0.25F, 0.25F).clientTrackingRange(4).updateInterval(2));
    public static final DeferredHolder<EntityType<?>, EntityType<com.witcheryport.entity.BoltProjectile>> BOLT = ENTITIES.registerEntityType("bolt",
            com.witcheryport.entity.BoltProjectile::new, MobCategory.MISC, b -> b.sized(0.5F, 0.5F).clientTrackingRange(8).updateInterval(2));
    public static final DeferredHolder<EntityType<?>, EntityType<IllusionCreeper>> ILLUSION_CREEPER = ENTITIES.registerEntityType("illusioncreeper",
            IllusionCreeper::new, MobCategory.MONSTER, b -> b.sized(0.6F, 1.7F));
    public static final DeferredHolder<EntityType<?>, EntityType<IllusionSpider>> ILLUSION_SPIDER = ENTITIES.registerEntityType("illusionspider",
            IllusionSpider::new, MobCategory.MONSTER, b -> b.sized(1.4F, 0.9F));
    public static final DeferredHolder<EntityType<?>, EntityType<IllusionZombie>> ILLUSION_ZOMBIE = ENTITIES.registerEntityType("illusionzombie",
            IllusionZombie::new, MobCategory.MONSTER, b -> b.sized(0.6F, 1.95F));
    public static final DeferredHolder<EntityType<?>, EntityType<Toad>> TOAD = ENTITIES.registerEntityType("toad", Toad::new, MobCategory.CREATURE,
            b -> b.sized(0.8F, 0.8F));
    public static final DeferredHolder<EntityType<?>, EntityType<Owl>> OWL = ENTITIES.registerEntityType("owl", Owl::new, MobCategory.CREATURE,
            b -> b.sized(0.6F, 0.8F));
    public static final DeferredHolder<EntityType<?>, EntityType<SpectralFamiliar>> FAMILIAR = ENTITIES.registerEntityType("familiar", SpectralFamiliar::new,
            MobCategory.CREATURE, b -> b.sized(0.8F, 0.8F));
    public static final DeferredHolder<EntityType<?>, EntityType<ParasyticLouse>> LOUSE = ENTITIES.registerEntityType("louse", ParasyticLouse::new,
            MobCategory.MONSTER, b -> b.sized(0.3F, 0.7F));
    public static final DeferredHolder<EntityType<?>, EntityType<MirrorFace>> MIRRORFACE = ENTITIES.registerEntityType("mirrorface", MirrorFace::new,
            MobCategory.MISC, b -> b.sized(0.5F, 0.5F));
    public static final DeferredHolder<EntityType<?>, EntityType<AttackBat>> ATTACKBAT = ENTITIES.registerEntityType("attackbat", AttackBat::new,
            MobCategory.AMBIENT, b -> b.sized(0.5F, 0.9F));
    public static final DeferredHolder<EntityType<?>, EntityType<Imp>> IMP = ENTITIES.registerEntityType("imp", Imp::new, MobCategory.MONSTER,
            b -> b.sized(0.4F, 1.3F).fireImmune());
    public static final DeferredHolder<EntityType<?>, EntityType<Demon>> DEMON = ENTITIES.registerEntityType("demon", Demon::new, MobCategory.MONSTER,
            b -> b.sized(1.0F, 2.9F).fireImmune());

    public static final DeferredHolder<EntityType<?>, EntityType<Spectre>> SPECTRE = ENTITIES.registerEntityType("spectre", Spectre::new, MobCategory.MONSTER,
            b -> b.sized(0.6F, 1.8F));
    public static final DeferredHolder<EntityType<?>, EntityType<Banshee>> BANSHEE = ENTITIES.registerEntityType("banshee", Banshee::new, MobCategory.MONSTER,
            b -> b.sized(0.6F, 1.8F));
    public static final DeferredHolder<EntityType<?>, EntityType<Poltergeist>> POLTERGEIST = ENTITIES.registerEntityType("poltergeist", Poltergeist::new,
            MobCategory.MONSTER, b -> b.sized(0.6F, 1.8F));
    public static final DeferredHolder<EntityType<?>, EntityType<com.witcheryport.entity.SleepingBody>> CORPSE =
            ENTITIES.registerEntityType("corpse", com.witcheryport.entity.SleepingBody::new, MobCategory.MISC,
                    b -> b.sized(1.2F, 0.5F).noSummon());

    public static final DeferredHolder<EntityType<?>, EntityType<Nightmare>> NIGHTMARE = ENTITIES.registerEntityType("nightmare", Nightmare::new,
            MobCategory.MONSTER, b -> b.sized(0.6F, 1.8F).fireImmune());
    public static final DeferredHolder<EntityType<?>, EntityType<Hellhound>> HELLHOUND = ENTITIES.registerEntityType("hellhound", Hellhound::new,
            MobCategory.MONSTER, b -> b.sized(0.9F, 0.9F).fireImmune());
    public static final DeferredHolder<EntityType<?>, EntityType<Mandrake>> MANDRAKE = ENTITIES.registerEntityType("mandrake", Mandrake::new,
            MobCategory.MONSTER, b -> b.sized(0.6F, 0.9F));
    public static final DeferredHolder<EntityType<?>, EntityType<Mindrake>> MINDRAKE = ENTITIES.registerEntityType("mindrake", Mindrake::new,
            MobCategory.MONSTER, b -> b.sized(0.6F, 0.8F));

    public static final DeferredHolder<EntityType<?>, EntityType<Goblin>> GOBLIN = ENTITIES.registerEntityType("goblin", Goblin::new, MobCategory.CREATURE,
            b -> b.sized(0.6F, 0.95F));
    public static final DeferredHolder<EntityType<?>, EntityType<GoblinMog>> GOBLINMOG = ENTITIES.registerEntityType("goblinmog", GoblinMog::new,
            MobCategory.MONSTER, b -> b.sized(0.8F, 1.8F).fireImmune());
    public static final DeferredHolder<EntityType<?>, EntityType<GoblinGulg>> GOBLINGULG = ENTITIES.registerEntityType("goblingulg", GoblinGulg::new,
            MobCategory.MONSTER, b -> b.sized(0.8F, 1.8F).fireImmune());
    public static final DeferredHolder<EntityType<?>, EntityType<Vampire>> VAMPIRE = ENTITIES.registerEntityType("vampire", Vampire::new,
            MobCategory.MONSTER, b -> b.sized(0.6F, 1.8F));

    public static final DeferredHolder<EntityType<?>, EntityType<Treefyd>> TREEFYD = ENTITIES.registerEntityType("treefyd", Treefyd::new, MobCategory.MONSTER,
            b -> b.sized(0.6F, 1.2F));
    public static final DeferredHolder<EntityType<?>, EntityType<Ent>> ENT = ENTITIES.registerEntityType("ent", Ent::new, MobCategory.MONSTER,
            b -> b.sized(1.2F, 3.0F));
    public static final DeferredHolder<EntityType<?>, EntityType<HornedHuntsman>> HORNEDHUNTSMAN = ENTITIES.registerEntityType("hornedhuntsman",
            HornedHuntsman::new, MobCategory.MONSTER, b -> b.sized(1.4F, 3.2F).fireImmune());

    public static final DeferredHolder<EntityType<?>, EntityType<com.witcheryport.entity.Wolfman>> WOLFMAN = ENTITIES.registerEntityType("wolfman",
            com.witcheryport.entity.Wolfman::new, MobCategory.MONSTER, b -> b.sized(0.6F, 1.8F));
    public static final DeferredHolder<EntityType<?>, EntityType<com.witcheryport.entity.WerewolfVillager>> WEREVILLAGER = ENTITIES.registerEntityType(
            "werevillager", com.witcheryport.entity.WerewolfVillager::new, MobCategory.CREATURE, b -> b.sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10));

    public static final DeferredHolder<EntityType<?>, EntityType<com.witcheryport.entity.Death>> DEATH = ENTITIES.registerEntityType("death",
            com.witcheryport.entity.Death::new, MobCategory.MONSTER, b -> b.sized(0.6F, 1.8F).fireImmune());
    public static final DeferredHolder<EntityType<?>, EntityType<com.witcheryport.entity.DeathHorse>> DEATHHORSE = ENTITIES.registerEntityType("deathhorse",
            com.witcheryport.entity.DeathHorse::new, MobCategory.CREATURE, b -> b.sized(1.3964844F, 1.6F).eyeHeight(1.52F).passengerAttachments(1.44375F).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<com.witcheryport.entity.Spirit>> SPIRIT = ENTITIES.registerEntityType("spirit",
            com.witcheryport.entity.Spirit::new, MobCategory.AMBIENT, b -> b.sized(0.25F, 0.25F));
    public static final DeferredHolder<EntityType<?>, EntityType<com.witcheryport.entity.LostSoul>> LOSTSOUL = ENTITIES.registerEntityType("lostsoul",
            com.witcheryport.entity.LostSoul::new, MobCategory.MONSTER, b -> b.sized(0.25F, 0.25F));
    public static final DeferredHolder<EntityType<?>, EntityType<com.witcheryport.entity.LordOfTorment>> LORDOFTORMENT = ENTITIES.registerEntityType("lordoftorment",
            com.witcheryport.entity.LordOfTorment::new, MobCategory.MONSTER, b -> b.sized(0.6F, 1.9F).fireImmune());

    public static final DeferredHolder<EntityType<?>, EntityType<com.witcheryport.entity.WitchHunter>> WITCHHUNTER = ENTITIES.registerEntityType("witchhunter",
            com.witcheryport.entity.WitchHunter::new, MobCategory.CREATURE, b -> b.sized(0.6F, 1.8F));
    public static final DeferredHolder<EntityType<?>, EntityType<com.witcheryport.entity.VillageGuard>> VILLAGEGUARD = ENTITIES.registerEntityType("villageguard",
            com.witcheryport.entity.VillageGuard::new, MobCategory.CREATURE, b -> b.sized(0.6F, 1.8F));
    public static final DeferredHolder<EntityType<?>, EntityType<com.witcheryport.entity.BabaYaga>> BABAYAGA = ENTITIES.registerEntityType("babayaga",
            com.witcheryport.entity.BabaYaga::new, MobCategory.MONSTER, b -> b.sized(0.6F, 1.95F));
    public static final DeferredHolder<EntityType<?>, EntityType<com.witcheryport.entity.Leonard>> LEONARD = ENTITIES.registerEntityType("leonard",
            com.witcheryport.entity.Leonard::new, MobCategory.MONSTER, b -> b.sized(0.6F, 1.8F).fireImmune());
    public static final DeferredHolder<EntityType<?>, EntityType<com.witcheryport.entity.Lilith>> LILITH = ENTITIES.registerEntityType("lilith",
            com.witcheryport.entity.Lilith::new, MobCategory.MONSTER, b -> b.sized(0.8F, 2.5F).fireImmune());
    public static final DeferredHolder<EntityType<?>, EntityType<com.witcheryport.entity.Follower>> FOLLOWER = ENTITIES.registerEntityType("follower",
            com.witcheryport.entity.Follower::new, MobCategory.CREATURE, b -> b.sized(0.6F, 1.8F));

    public static final DeferredHolder<EntityType<?>, EntityType<com.witcheryport.entity.WingedMonkey>> WINGEDMONKEY = ENTITIES.registerEntityType("wingedmonkey",
            com.witcheryport.entity.WingedMonkey::new, MobCategory.CREATURE, b -> b.sized(0.6F, 0.8F));
    public static final DeferredHolder<EntityType<?>, EntityType<com.witcheryport.entity.Reflection>> REFLECTION = ENTITIES.registerEntityType("reflection",
            com.witcheryport.entity.Reflection::new, MobCategory.MONSTER, b -> b.sized(0.6F, 1.8F).fireImmune());
    public static final DeferredHolder<EntityType<?>, EntityType<com.witcheryport.entity.WitchCat>> WITCHCAT = registerWitchCat("witchcat");
    public static final DeferredHolder<EntityType<?>, EntityType<com.witcheryport.entity.WitchCat>> LEGACY_CAT = registerWitchCat("cat");

    public static final DeferredHolder<EntityType<?>, EntityType<CovenWitch>> COVEN_WITCH = ENTITIES.registerEntityType("covenwitch", CovenWitch::new,
            MobCategory.CREATURE, b -> b.sized(0.6F, 1.95F));

    static {
        REAL_ATTRIBUTES.put("illusioncreeper", () -> IllusionCreeper.createIllusionAttributes().build());
        REAL_ATTRIBUTES.put("illusionspider", () -> IllusionSpider.createIllusionAttributes().build());
        REAL_ATTRIBUTES.put("illusionzombie", () -> IllusionZombie.createIllusionAttributes().build());
        REAL_ATTRIBUTES.put("toad", () -> Toad.createAttributes().build());
        REAL_ATTRIBUTES.put("louse", () -> ParasyticLouse.createAttributes().build());
        REAL_ATTRIBUTES.put("mirrorface", () -> MirrorFace.createAttributes().build());
        REAL_ATTRIBUTES.put("darkmark", () -> net.minecraft.world.entity.Mob.createMobAttributes().build());
        REAL_ATTRIBUTES.put("attackbat", () -> AttackBat.createAttributes().build());
        REAL_ATTRIBUTES.put("owl", () -> Owl.createAttributes().build());
        REAL_ATTRIBUTES.put("familiar", () -> SpectralFamiliar.createAttributes().build());
        REAL_ATTRIBUTES.put("imp", () -> Imp.createAttributes().build());
        REAL_ATTRIBUTES.put("demon", () -> Demon.createAttributes().build());
        REAL_ATTRIBUTES.put("goblin", () -> Goblin.createAttributes().build());
        REAL_ATTRIBUTES.put("goblinmog", () -> GoblinMog.createAttributes().build());
        REAL_ATTRIBUTES.put("goblingulg", () -> GoblinGulg.createAttributes().build());
        REAL_ATTRIBUTES.put("vampire", () -> Vampire.createAttributes().build());
        REAL_ATTRIBUTES.put("treefyd", () -> Treefyd.createAttributes().build());
        REAL_ATTRIBUTES.put("ent", () -> Ent.createAttributes().build());
        REAL_ATTRIBUTES.put("hornedhuntsman", () -> HornedHuntsman.createAttributes().build());
        REAL_ATTRIBUTES.put("wolfman", () -> com.witcheryport.entity.Wolfman.createAttributes().build());
        REAL_ATTRIBUTES.put("werevillager", () -> net.minecraft.world.entity.npc.villager.Villager.createAttributes().build());
        REAL_ATTRIBUTES.put("death", () -> com.witcheryport.entity.Death.createAttributes().build());
        REAL_ATTRIBUTES.put("deathhorse", () -> net.minecraft.world.entity.animal.equine.AbstractHorse.createBaseHorseAttributes().build());
        REAL_ATTRIBUTES.put("spirit", () -> com.witcheryport.entity.Spirit.createAttributes().build());
        REAL_ATTRIBUTES.put("lostsoul", () -> com.witcheryport.entity.LostSoul.createAttributes().build());
        REAL_ATTRIBUTES.put("lordoftorment", () -> com.witcheryport.entity.LordOfTorment.createAttributes().build());
        REAL_ATTRIBUTES.put("witchhunter", () -> com.witcheryport.entity.WitchHunter.createAttributes().build());
        REAL_ATTRIBUTES.put("villageguard", () -> com.witcheryport.entity.VillageGuard.createAttributes().build());
        REAL_ATTRIBUTES.put("babayaga", () -> com.witcheryport.entity.BabaYaga.createAttributes().build());
        REAL_ATTRIBUTES.put("leonard", () -> com.witcheryport.entity.Leonard.createAttributes().build());
        REAL_ATTRIBUTES.put("lilith", () -> com.witcheryport.entity.Lilith.createAttributes().build());
        REAL_ATTRIBUTES.put("follower", () -> com.witcheryport.entity.Follower.createAttributes().build());
        REAL_ATTRIBUTES.put("wingedmonkey", () -> com.witcheryport.entity.WingedMonkey.createAttributes().build());
        REAL_ATTRIBUTES.put("reflection", () -> com.witcheryport.entity.Reflection.createAttributes().build());
        REAL_ATTRIBUTES.put("witchcat", () -> net.minecraft.world.entity.animal.feline.Cat.createAttributes().build());
        REAL_ATTRIBUTES.put("cat", REAL_ATTRIBUTES.get("witchcat"));
        REAL_ATTRIBUTES.put("covenwitch", () -> CovenWitch.createAttributes().build());
        REAL_ATTRIBUTES.put("spectre", () -> Spectre.createAttributes().build());
        REAL_ATTRIBUTES.put("banshee", () -> Banshee.createAttributes().build());
        REAL_ATTRIBUTES.put("poltergeist", () -> Poltergeist.createAttributes().build());
        REAL_ATTRIBUTES.put("corpse", () -> com.witcheryport.entity.SleepingBody.createAttributes().build());
        REAL_ATTRIBUTES.put("nightmare", () -> Nightmare.createAttributes().build());
        REAL_ATTRIBUTES.put("hellhound", () -> Hellhound.createAttributes().build());
        REAL_ATTRIBUTES.put("mandrake", () -> Mandrake.createAttributes().build());
        REAL_ATTRIBUTES.put("mindrake", () -> Mindrake.createAttributes().build());
    }

    public static final Map<String, DeferredHolder<EntityType<?>, EntityType<PlaceholderMob>>> LIVING = new LinkedHashMap<>();

    static {
        for (String legacy : LegacyContent.ENTITIES) {
            String name = legacy.toLowerCase(Locale.ROOT);
            if (NON_LIVING.contains(name) || REAL_ATTRIBUTES.containsKey(name)) {
                continue;
            }
            LIVING.put(name, ENTITIES.registerEntityType(name, PlaceholderMob::new, MobCategory.CREATURE, b -> b.sized(0.6F, 1.8F)));
        }
    }

    private static DeferredHolder<EntityType<?>, EntityType<com.witcheryport.entity.WitchCat>> registerWitchCat(String name) {
        return ENTITIES.registerEntityType(name, com.witcheryport.entity.WitchCat::new, MobCategory.CREATURE,
                builder -> builder.sized(0.6F, 0.7F).eyeHeight(0.35F).clientTrackingRange(8));
    }

    private WitcheryEntities() {
    }
}
