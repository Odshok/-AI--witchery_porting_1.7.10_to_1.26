package com.witcheryport.ritual;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;

import com.witcheryport.Witchery;
import com.witcheryport.curse.Curses;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.ritual.rite.BlightRite;
import com.witcheryport.ritual.rite.BlindnessRite;
import com.witcheryport.ritual.rite.CurseCreatureRite;
import com.witcheryport.ritual.rite.SummonCreatureRite;
import com.witcheryport.ritual.rite.BarrierCircleRite;
import com.witcheryport.ritual.rite.CookItemRite;
import com.witcheryport.ritual.rite.PushCircleRite;
import com.witcheryport.ritual.rite.EclipseRite;
import com.witcheryport.ritual.rite.FertilityRite;
import com.witcheryport.ritual.rite.RaiseColumnRite;
import com.witcheryport.ritual.rite.StormRite;
import com.witcheryport.ritual.rite.SummonItemRite;
import com.witcheryport.ritual.rite.SummonItemRite.Binding;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * All rituals the circle can perform. Ported from the legacy {@code WitcheryRecipes} (ritual ids kept). Rituals whose
 * rites need systems that are not ported yet (creatures, infusions, curses, teleportation...) are listed at the end.
 */
public final class RiteRegistry {
    private static List<Ritual> rituals;

    private RiteRegistry() {
    }

    public static synchronized List<Ritual> all() {
        if (rituals == null) {
            rituals = new ArrayList<>();
            registerAll();
        }
        return Collections.unmodifiableList(rituals);
    }

    // --- tiny DSL ---

    private static Item item(String id) {
        Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
        if (item == Items.AIR) {
            Witchery.LOGGER.error("Ritual references unknown item {}", id);
        }
        return item;
    }

    private static Sacrifice items(String... ids) {
        List<Item> list = new ArrayList<>();
        for (String id : ids) {
            list.add(item(id));
        }
        return new Sacrifice.Items(list);
    }

    private static Sacrifice optional(String id) {
        return new Sacrifice.OptionalItem(item(id));
    }

    private static Sacrifice power(float amount) {
        return new Sacrifice.Power(amount, 20);
    }

    private static Sacrifice all(Sacrifice... parts) {
        return new Sacrifice.All(List.of(parts));
    }

    private static Circle ring(int ritual, int otherwhere, int infernal) {
        return new Circle(ritual, otherwhere, infernal);
    }

    private static EnumSet<Ritual.Trait> none() {
        return EnumSet.noneOf(Ritual.Trait.class);
    }

    private static void add(int id, String name, Rite rite, Sacrifice sacrifice, EnumSet<Ritual.Trait> traits, Circle... rings) {
        rituals.add(new Ritual(id, name, rite, sacrifice, traits, List.of(rings)));
    }

    private static SummonItemRite summon(String itemId, int count, Binding binding) {
        return new SummonItemRite(() -> item(itemId), count, binding);
    }

    // --- rituals ---

    private static void registerAll() {
        String waystone = "witchery:ingredient_waystone";
        String bound = "witchery:ingredient_waystonebound";
        String enderDew = "witchery:ingredient_enderdew";
        String charged = "witchery:ingredient_attunedstonecharged";
        String ashWood = "witchery:ingredient_ashwood";

        add(2, "witchery.rite.bindwaystone", summon(bound, 1, Binding.LOCATION),
                all(items(waystone, enderDew, "minecraft:glowstone_dust"), power(500)), none(), ring(16, 0, 0));
        add(3, "witchery.rite.chargestone", summon(charged, 1, Binding.NONE),
                all(items("witchery:ingredient_attunedstone", "minecraft:glowstone_dust", "minecraft:redstone", ashWood, "witchery:ingredient_quicklime"),
                        power(2000)),
                none(), ring(16, 0, 0), ring(28, 0, 0));
        add(14, "witchery.rite.storm", new StormRite(0, 3, 8),
                all(items("minecraft:wooden_sword", ashWood), optional(bound), power(1000)), none(), ring(16, 0, 0));
        add(15, "witchery.rite.stormlarge", new StormRite(3, 7, 18),
                all(items("minecraft:stone_sword", ashWood), optional(bound), power(2000)), none(), ring(16, 0, 0));
        add(16, "witchery.rite.stormportable", new StormRite(3, 7, 18),
                items("minecraft:iron_sword", ashWood, charged), none(), ring(16, 0, 0));
        add(17, "witchery.rite.eclipse", new EclipseRite(),
                all(items("minecraft:stone_axe", "witchery:ingredient_quicklime"), power(3000)), EnumSet.of(Ritual.Trait.ONLY_AT_DAY), ring(16, 0, 0));
        add(18, "witchery.rite.eclipseportable", new EclipseRite(),
                items("minecraft:iron_axe", "witchery:ingredient_quicklime", charged), EnumSet.of(Ritual.Trait.ONLY_AT_DAY), ring(16, 0, 0));
        add(31, "witchery.rite.infusionsky", summon("witchery:ingredient_broomenchanted", 1, Binding.NONE),
                all(items("witchery:ingredient_broom", "witchery:ingredient_flyingointment"), power(3000)),
                EnumSet.of(Ritual.Trait.ONLY_AT_NIGHT), ring(16, 0, 0), ring(28, 0, 0));
        add(32, "witchery.rite.necrostone", summon("witchery:ingredient_necrostone", 1, Binding.NONE),
                all(items("witchery:ingredient_attunedstone", "minecraft:bone", "minecraft:rotten_flesh", ashWood, "minecraft:iron_sword",
                        "witchery:ingredient_spectraldust"), power(1000)),
                EnumSet.of(Ritual.Trait.ONLY_AT_NIGHT), ring(16, 0, 0));
        add(34, "witchery.rite.bindwaystonecopy", summon(bound, 2, Binding.COPY_LOCATION),
                all(items(bound, waystone, enderDew, "minecraft:redstone"), power(500)), none(), ring(16, 0, 0));
        add(41, "witchery.rite.bindwaystoneportable", summon(bound, 1, Binding.LOCATION),
                items(waystone, enderDew, ashWood, charged), none(), ring(16, 0, 0));
        add(42, "witchery.rite.bindwaystonecopyportable", summon(bound, 2, Binding.COPY_LOCATION),
                items(bound, waystone, enderDew, "witchery:ingredient_quicklime", charged), none(), ring(16, 0, 0));
        add(50, "witchery.rite.infusiontree", summon("witchery:mysticbranch", 1, Binding.NONE),
                all(items("witchery:ingredient_entbranch", "witchery:ingredient_mysticunguent"), power(3000)),
                EnumSet.of(Ritual.Trait.ONLY_AT_NIGHT), ring(16, 0, 0), ring(28, 0, 0));
        add(57, "witchery.rite.infusionfuture", summon("witchery:crystalball", 1, Binding.NONE),
                all(items("witchery:ingredient_quartzsphere", "minecraft:gold_ingot", "witchery:ingredient_happenstanceoil"), power(2000)),
                EnumSet.of(Ritual.Trait.ONLY_AT_NIGHT), ring(28, 0, 0));
        add(61, "witchery.rite.infusionseerstone", summon("witchery:ingredient_seerstone", 1, Binding.NONE),
                all(items("witchery:ingredient_quartzsphere", "minecraft:obsidian", "witchery:ingredient_happenstanceoil"), power(2000)),
                EnumSet.of(Ritual.Trait.ONLY_AT_NIGHT), ring(16, 0, 0));
        add(82, "witchery.rite.spectralstone", summon("witchery:spectralstone", 1, Binding.NONE),
                all(items("witchery:ingredient_necrostone", "witchery:ingredient_brewcongealedspirit", "witchery:ingredient_condensedfear",
                        "witchery:ingredient_spectraldust", "witchery:boline"), power(6000)),
                EnumSet.of(Ritual.Trait.ONLY_AT_NIGHT), ring(16, 0, 0));

        String hintOfRebirth = "witchery:ingredient_hintofrebirth";
        String diamondVapour = "witchery:ingredient_diamondvapour";
        String quicklime = "witchery:ingredient_quicklime";
        String gypsum = "witchery:ingredient_gypsum";
        String brewOfSprouting = "witchery:ingredient_brewsprouting";

        add(35, "witchery.rite.fertility", new FertilityRite(50, 15),
                all(items("minecraft:bone_meal", hintOfRebirth, diamondVapour, quicklime, gypsum, "witchery:ingredient_mutandis"), power(3000)),
                none(), ring(16, 0, 0));
        add(36, "witchery.rite.fertilityportable", new FertilityRite(50, 15),
                items("minecraft:bone_meal", hintOfRebirth, diamondVapour, quicklime, gypsum, "witchery:ingredient_mutandisextremis", charged),
                none(), ring(16, 0, 0));
        add(20, "witchery.rite.raiseearth", new RaiseColumnRite(4, 8),
                all(items(brewOfSprouting, "minecraft:cactus", "minecraft:gunpowder"), optional(bound)), none(), ring(16, 0, 0));
        add(46, "witchery.rite.raiseearth", new RaiseColumnRite(6, 8),
                items(brewOfSprouting, "minecraft:cactus", "minecraft:redstone"), none(), ring(28, 0, 0));
        add(47, "witchery.rite.raiseearth", new RaiseColumnRite(9, 8),
                items(brewOfSprouting, "minecraft:cactus", "minecraft:glowstone_dust"), none(), ring(40, 0, 0));
        add(51, "witchery.rite.cookfood", new CookItemRite(5.0F, 0.08),
                all(items("minecraft:blaze_rod", ashWood, "minecraft:coal"), power(1000)), none(), ring(0, 0, 16));
        add(58, "witchery.rite.cookfood", new CookItemRite(5.0F, 0.16),
                items(charged, "minecraft:blaze_rod", ashWood, "minecraft:blaze_powder"), none(), ring(0, 0, 16));

        add(8, "witchery.rite.protection", new PushCircleRite(4, 0.8F, false),
                all(items("minecraft:feather", "minecraft:redstone"), power(500)), none(), ring(16, 0, 0));
        add(9, "witchery.rite.imprisonment", new PushCircleRite(4, 0.8F, true),
                all(items("minecraft:slime_ball", "minecraft:redstone"), power(500)), none(), ring(16, 0, 0));
        add(10, "witchery.rite.barrier", new BarrierCircleRite(4, 5, 1.2F, false, 0),
                all(items("minecraft:obsidian", "minecraft:redstone"), optional(bound), power(500)), none(), ring(16, 0, 0));
        add(11, "witchery.rite.barrierlarge", new BarrierCircleRite(6, 6, 1.4F, true, 0),
                all(items("minecraft:obsidian", "minecraft:glowstone_dust"), optional(bound), power(1000)), none(), ring(28, 0, 0));
        add(12, "witchery.rite.barrierportable", new BarrierCircleRite(6, 4, 0.0F, true, 60),
                items("minecraft:obsidian", charged), none(), ring(16, 0, 0));

        String taglock = "witchery:taglockkit";
        String exhale = "witchery:ingredient_exhaleofthehornedone";
        String breath = "witchery:ingredient_breathofthegoddess";
        String grotesque = "witchery:ingredient_brewgrotesque";
        String love = "witchery:ingredient_brewlove";
        String depths = "witchery:ingredient_brewdepths";
        String redstoneSoup = "witchery:ingredient_redstonesoup";
        String reek = "witchery:ingredient_reekofmisfortune";
        String diamond = "minecraft:diamond";
        EnumSet<Ritual.Trait> inStorm = EnumSet.of(Ritual.Trait.ONLY_IN_STORM);

        add(25, "witchery.rite.summonwither", new SummonCreatureRite(EntityTypes.WITHER),
                all(items("minecraft:wither_skeleton_skull", "witchery:ingredient_diamondvapour", "minecraft:ender_pearl"), new Sacrifice.Living(EntityTypes.VILLAGER),
                        power(4000)),
                none(), ring(0, 0, 28), ring(0, 0, 40));
        add(26, "witchery.rite.summonwitherexpensive", new SummonCreatureRite(EntityTypes.WITHER),
                items("minecraft:wither_skeleton_skull", diamond, "minecraft:ender_pearl", "witchery:ingredient_attunedstone", charged),
                none(), ring(0, 0, 28), ring(0, 0, 40));
        add(40, "witchery.rite.summonwitch", new SummonCreatureRite(EntityTypes.WITCH),
                all(items("witchery:ingredient_diamondvapour", exhale, "minecraft:magma_cream", "witchery:arthana", "minecraft:fermented_spider_eye"), power(2000)),
                none(), ring(0, 0, 16));
        add(37, "witchery.rite.curseblight", new BlightRite(80, 15),
                items(charged, redstoneSoup, reek, "minecraft:fermented_spider_eye", "minecraft:glistering_melon_slice", "minecraft:rotten_flesh", diamond),
                none(), ring(0, 0, 28));
        add(38, "witchery.rite.curseblindness", new BlindnessRite(80, 15),
                items(charged, redstoneSoup, reek, exhale, "witchery:ingredient_brewink", "minecraft:poisonous_potato", "minecraft:spider_eye", diamond),
                none(), ring(0, 0, 16));

        add(48, "witchery.rite.cursecreature1", new CurseCreatureRite(true, Curses.CURSED, 1),
                all(items(taglock, exhale, "minecraft:fermented_spider_eye", "minecraft:gunpowder", grotesque), power(2000)), inStorm, ring(0, 0, 28));
        add(49, "witchery.rite.removecurse1", new CurseCreatureRite(false, Curses.CURSED, 1),
                all(items(taglock, breath, "minecraft:spider_eye", "minecraft:gunpowder", love), power(2000)), none(), ring(16, 0, 0));
        add(52, "witchery.rite.curseinsanity1", new CurseCreatureRite(true, Curses.INSANITY, 1),
                all(items(taglock, exhale, "minecraft:poisonous_potato", "minecraft:sugar", grotesque), power(2000)), inStorm, ring(0, 0, 28));
        add(53, "witchery.rite.removeinsanity1", new CurseCreatureRite(false, Curses.INSANITY, 1),
                all(items(taglock, breath, "minecraft:potato", "minecraft:sugar", love), power(2000)), none(), ring(16, 0, 0));
        add(59, "witchery.rite.cursesinking1", new CurseCreatureRite(true, Curses.SINKING, 1),
                all(items(taglock, exhale, "minecraft:ink_sac", "minecraft:nether_wart", grotesque), power(2000)), inStorm, ring(0, 0, 28));
        add(60, "witchery.rite.removesinking1", new CurseCreatureRite(false, Curses.SINKING, 1),
                all(items(taglock, breath, "minecraft:bone_meal", "minecraft:nether_wart", depths), power(2000)), none(), ring(16, 0, 0));
        add(62, "witchery.rite.curseoverheating", new CurseCreatureRite(true, Curses.OVERHEATING, 1),
                all(items(taglock, exhale, "witchery:ingredient_infernalblood", "minecraft:blaze_rod", grotesque), power(2000)), inStorm, ring(0, 0, 28));
        add(63, "witchery.rite.cureoverheating", new CurseCreatureRite(false, Curses.OVERHEATING, 1),
                all(items(taglock, breath, "witchery:ingredient_icyneedle", "minecraft:blaze_rod", depths), power(2000)), none(), ring(16, 0, 0));
        add(78, "witchery.rite.cursenightmare", new CurseCreatureRite(true, Curses.WAKING_NIGHTMARE, 1),
                all(items(taglock, exhale, "witchery:ingredient_mellifluoushunger", "witchery:ingredient_tormentedtwine", diamond, grotesque), power(10000)),
                inStorm, ring(0, 0, 28));
        add(79, "witchery.rite.curenightmare", new CurseCreatureRite(false, Curses.WAKING_NIGHTMARE, 1),
                all(items(taglock, breath, "minecraft:golden_carrot", "witchery:ingredient_tormentedtwine", love), power(2000)), none(), ring(16, 0, 0));

        EnumSet<Ritual.Trait> atNight = EnumSet.of(Ritual.Trait.ONLY_AT_NIGHT);
        add(92, "witchery.rite.wolfcurse.book", new com.witcheryport.ritual.rite.WolfCurseRite(true),
                all(items(taglock, exhale, "witchery:wolfhead", "witchery:ingredient_wolfsbane", diamond, grotesque), power(10000)), atNight, ring(0, 0, 28));
        // the last rituals: prior incarnation, curse poppets, climate change, manifest, fetish binding, vampire cure
        String necro = "witchery:ingredient_necrostone";
        String dust = "witchery:ingredient_spectraldust";
        String stone = "witchery:ingredient_attunedstone";
        add(44, "witchery.rite.priorincarnation", new com.witcheryport.ritual.rite.LateRites.PriorIncarnation(5, 16),
                items(necro, "witchery:ingredient_dogtongue", "minecraft:bone", dust, charged), none(), ring(0, 0, 16));
        add(56, "witchery.rite.corruptvoodooprotection", new com.witcheryport.ritual.rite.LateRites.CursePoppets(),
                all(items(taglock, exhale, "witchery:poppet_protectvoodoo", "minecraft:blaze_powder", dust), power(7000)), none(), ring(0, 0, 28));
        add(64, "witchery.rite.climatechange", new com.witcheryport.ritual.rite.LateRites.ClimateChange(16),
                items("minecraft:spider_eye", "witchery:ingredient_toeoffrog", "witchery:ingredient_batwool", "witchery:ingredient_dogtongue",
                        "witchery:ingredient_owletswing", stone, charged), none(), ring(40, 0, 0));
        add(69, "witchery.rite.manifest", new com.witcheryport.ritual.rite.LateRites.Manifest(5, 150, 25),
                all(items(dust, "witchery:ingredient_mellifluoushunger", necro, "minecraft:golden_pickaxe", "witchery:arthana", "minecraft:gunpowder"), power(5000)),
                none(), ring(0, 16, 0));
        for (String[] fetish : new String[][] {{"84", "scarecrow"}, {"85", "trent"}, {"86", "witchsladder"}}) {
            add(Integer.parseInt(fetish[0]), "witchery.rite.bindfetish", new com.witcheryport.ritual.rite.LateRites.BindSpiritsToFetish(5),
                    all(items("witchery:" + fetish[1], stone, necro, "witchery:boline"), power(6000)), none(), ring(28, 0, 0));
        }
        add(94, "witchery.rite.vampirecure.book", new com.witcheryport.ritual.rite.LateRites.RemoveVampirism(),
                all(items(taglock, breath, "witchery:silversword", "witchery:garlic", diamond, love), power(10000)), none(), ring(16, 0, 0));
        add(93, "witchery.rite.wolfcure.book", new com.witcheryport.ritual.rite.WolfCurseRite(false),
                all(items(taglock, breath, "witchery:silversword", "witchery:ingredient_wolfsbane", diamond, love), power(10000)), atNight, ring(16, 0, 0));

        String refinedEvil = "witchery:ingredient_refinedevil";
        // the imp needs a coven witch at the circle (see Coven)
        add(23, "witchery.rite.summondemon", new SummonCreatureRite(WitcheryEntities.DEMON.get()),
                all(items(refinedEvil, "minecraft:blaze_powder", "minecraft:ender_pearl"), new Sacrifice.Living(EntityTypes.VILLAGER), power(3000)),
                none(), ring(0, 0, 40));
        add(24, "witchery.rite.summondemonexpensive", new SummonCreatureRite(WitcheryEntities.DEMON.get()),
                all(items(refinedEvil, "minecraft:blaze_rod", "minecraft:ender_pearl", "witchery:ingredient_attunedstone", charged), power(3000)),
                none(), ring(0, 0, 40));
        add(87, "witchery.rite.summonimp", new SummonCreatureRite(WitcheryEntities.IMP.get(), true),
                all(items(refinedEvil, "witchery:ingredient_infernalblood", "minecraft:ender_pearl", "witchery:ingredient_attunedstone"), power(5000)),
                none(), ring(0, 0, 28));

        add(66, "witchery.rite.rainoffrogs", new com.witcheryport.ritual.rite.RainOfToadsRite(5, 16, 10),
                items(charged, redstoneSoup, reek, "witchery:ingredient_toeoffrog", "minecraft:water_bucket", "witchery:ingredient_belladonna"),
                none(), ring(0, 0, 28));

        add(33, "witchery.rite.summonfamiliar", new SummonCreatureRite(WitcheryEntities.FAMILIAR.get(), false, true),
                all(items("witchery:ingredient_dropofluck", "minecraft:porkchop", "minecraft:gold_ingot", "witchery:arthana"), power(2000)),
                none(), ring(16, 0, 0));
        add(54, "witchery.rite.bindfamiliar", new com.witcheryport.ritual.rite.BindFamiliarRite(7),
                all(items("witchery:ingredient_tearofthegoddess", "witchery:ingredient_odourofpurity", "witchery:ingredient_whiffofmagic", "minecraft:diamond",
                        "witchery:ingredient_infernalblood"), power(8000)),
                none(), ring(28, 0, 0));
        add(55, "witchery.rite.callfamiliar", new com.witcheryport.ritual.rite.CallFamiliarRite(7),
                all(items(breath, "witchery:ingredient_hintofrebirth", "witchery:ingredient_whiffofmagic"), power(1000)),
                none(), ring(28, 0, 0));

        // teleports, banishing, ores, animals, spectral stones, waystones of players, mirror, brews
        add(5, "witchery.rite.teleporttowaystone", new com.witcheryport.ritual.rite.MiscRites.TeleportToWaystone(3), items(bound), none(), ring(0, 16, 0));
        add(91, "witchery.rite.teleporttowaystone", new com.witcheryport.ritual.rite.MiscRites.TeleportToWaystone(3),
                items("witchery:ingredient_waystonecreaturebound"), none(), ring(0, 16, 0));
        add(6, "witchery.rite.teleportentity", new com.witcheryport.ritual.rite.MiscRites.TeleportEntity(3),
                all(items(waystone, "witchery:taglockkit", enderDew, "minecraft:iron_pickaxe"), power(3000)), none(), ring(0, 28, 0));
        add(7, "witchery.rite.teleportironore", new com.witcheryport.ritual.rite.MiscRites.TransposeOres(8, 30, net.minecraft.world.level.block.Blocks.IRON_ORE,
                net.minecraft.world.level.block.Blocks.GOLD_ORE),
                items("minecraft:ender_pearl", "minecraft:iron_ingot", "minecraft:blaze_rod", "witchery:ingredient_diamondvapour", charged), none(), ring(0, 40, 0));
        add(21, "witchery.rite.banishdemonportable", new com.witcheryport.ritual.rite.MiscRites.BanishDemon(9), items("minecraft:blaze_rod", waystone, charged), none(),
                ring(16, 0, 0));
        add(22, "witchery.rite.banishdemon", new com.witcheryport.ritual.rite.MiscRites.BanishDemon(9), all(items("minecraft:blaze_rod", waystone), power(2000)), none(),
                ring(16, 0, 0));
        add(68, "witchery.rite.callbeasts", new com.witcheryport.ritual.rite.MiscRites.CallCreatures(64.0F),
                all(items("minecraft:milk_bucket", "minecraft:hay_block", "minecraft:apple", "minecraft:beef", "minecraft:cod", "minecraft:red_mushroom", "minecraft:carrot",
                        "minecraft:wheat_seeds"), power(6000)),
                none(), ring(0, 40, 0));
        add(83, "witchery.rite.bindspectral", new com.witcheryport.ritual.rite.MiscRites.SummonSpectralStone(5),
                all(items("witchery:spectralstone", "witchery:ingredient_spectraldust", "witchery:boline"), power(5000)), none(), ring(28, 0, 0));
        add(88, "witchery.rite.bindwaystonetoplayer", summon(bound, 1, Binding.ENTITY), all(items(waystone, enderDew, "minecraft:slime_ball", "minecraft:snowball"), power(500)),
                none(), ring(16, 0, 0));
        add(89, "witchery.rite.bindwaystonetoplayer", summon(bound, 1, Binding.ENTITY), items(waystone, enderDew, "minecraft:slime_ball", "witchery:ingredient_icyneedle", charged),
                none(), ring(16, 0, 0));
        add(90, "witchery.rite.bindstatuetoplayer", summon("witchery:statueofworship", 1, Binding.ENTITY),
                all(items("witchery:statueofworship", "witchery:ingredient_belladonna", "minecraft:poppy", "minecraft:dandelion"), power(4000)), none(), ring(16, 0, 0));
        add(95, "witchery.rite.infusionmirror", summon("witchery:mirror", 1, Binding.NONE),
                all(items("witchery:ingredient_brewhollowtears", "minecraft:gold_ingot", "minecraft:glass_pane"), new Sacrifice.Living(WitcheryEntities.DEMON.get()), power(2000)),
                none(), ring(28, 0, 0));
        add(80, "witchery.rite.infusebrewsoaring", summon("witchery:ingredient_brewsoaring", 1, Binding.NONE),
                all(items("witchery:ingredient_infusionbase", "witchery:ingredient_broom", "minecraft:feather", "witchery:arthana"), new Sacrifice.Living(WitcheryEntities.OWL.get()),
                        power(3000)),
                none(), ring(16, 0, 0), ring(28, 0, 0));
        add(81, "witchery.rite.infusebrewgrave", summon("witchery:ingredient_brewgrave", 1, Binding.NONE),
                all(items("witchery:ingredient_infusionbase", "minecraft:bone", "witchery:ingredient_web", "witchery:ingredient_necrostone"),
                        new Sacrifice.Living(EntityTypes.ZOMBIE), power(3000)),
                none(), ring(16, 0, 0), ring(28, 0, 0));

        // land: volcano, nature's power, forestation, hell on earth
        String sprouting = "witchery:ingredient_brewsprouting";
        String wicker = "witchery:wickerbundle";
        String entBranch = "witchery:ingredient_entbranch";
        add(13, "witchery.rite.volcano", new com.witcheryport.ritual.rite.LandRites.Volcano(8, 8),
                items("minecraft:stone", "minecraft:magma_cream", "minecraft:golden_sword", charged), none(), ring(0, 0, 16));
        add(77, "witchery.rite.volcano", new com.witcheryport.ritual.rite.LandRites.Volcano(8, 8),
                all(items("minecraft:cobblestone", "minecraft:magma_cream", "minecraft:golden_sword"), optional(bound), power(2000)), none(), ring(0, 0, 16));
        add(43, "witchery.rite.naturespower", new com.witcheryport.ritual.rite.LandRites.NaturesPower(14, 8, 150, 2),
                items(sprouting, "witchery:witchsapling", "witchery:witchsapling_alder", "witchery:witchsapling_hawthorn", "minecraft:oak_sapling", "minecraft:spruce_sapling",
                        "minecraft:birch_sapling", charged),
                none(), ring(28, 0, 0));
        String[] saplingItems = { "minecraft:oak_sapling", "minecraft:spruce_sapling", "minecraft:birch_sapling", "minecraft:jungle_sapling", "witchery:witchsapling",
                "witchery:witchsapling_alder", "witchery:witchsapling_hawthorn" };
        for (int i = 0; i < saplingItems.length; i++) {
            Identifier blockId = Identifier.parse(saplingItems[i]);
            add(70 + i, "witchery.rite.forestation",
                    new com.witcheryport.ritual.rite.LandRites.Forestation(20, 8, 60, () -> BuiltInRegistries.BLOCK.getValue(blockId)),
                    all(items(saplingItems[i], wicker, sprouting, entBranch), optional(bound), power(4000)), none(), ring(28, 0, 0));
        }
        add(39, "witchery.rite.hellonearth", new com.witcheryport.ritual.rite.LandRites.HellOnEarth(20, 15, 200.0F),
                all(items(redstoneSoup, "witchery:ingredient_demonheart", waystone, "minecraft:nether_star"), new Sacrifice.Living(EntityTypes.VILLAGER), optional(bound), power(5000)),
                EnumSet.of(Ritual.Trait.ONLY_OVERWORLD, Ritual.Trait.ONLY_AT_NIGHT), ring(0, 0, 16), ring(0, 28, 0), ring(0, 0, 40));

        add(65, "witchery.rite.iceshell", new com.witcheryport.ritual.rite.LandRites.SphereShell(8, () -> BuiltInRegistries.BLOCK.getValue(Identifier.parse("witchery:perpetualice"))),
                items("minecraft:diamond_sword", "witchery:ingredient_frozenheart", charged), none(), ring(16, 0, 0));
        add(19, "witchery.rite.partearth", new com.witcheryport.ritual.rite.LandRites.PartEarth(60, 1, 10), items("witchery:ingredient_brewerosion"), none(), ring(16, 0, 0));

        add(1, "witchery.rite.bindcircle", new com.witcheryport.ritual.rite.GlyphRites.BindCircleToTalisman(), all(items("witchery:circletalisman", "minecraft:redstone"), power(1000)), none());
        add(45, "witchery.rite.bindcircleportable", new com.witcheryport.ritual.rite.GlyphRites.BindCircleToTalisman(),
                items("witchery:circletalisman", "minecraft:glowstone_dust", charged), none());
        add(67, "witchery.rite.glyphictransform", new com.witcheryport.ritual.rite.GlyphRites.GlyphicTransformation(),
                all(items("witchery:ingredient_gypsum", "witchery:arthana"), power(1000)), none());

        add(96, "witchery.rite.summonreflection", new SummonCreatureRite(WitcheryEntities.REFLECTION.get()),
                all(items("witchery:mirror", enderDew, "minecraft:blaze_rod", "witchery:ingredient_quartzsphere"), power(5000)), none(), ring(0, 0, 40));

        // infusions: a potion of regeneration (any potion here) recharges, the four spirits infuse
        add(4, "witchery.rite.infusionrecharge", new com.witcheryport.ritual.rite.InfusionRites.RechargeInfusion(10, 4, 40.0F, 0),
                all(items("minecraft:potion"), power(4000)), none(), ring(16, 0, 0), ring(28, 0, 0));
        add(27, "witchery.rite.infusionlight", new com.witcheryport.ritual.rite.InfusionRites.InfusePlayers(com.witcheryport.infusion.Infusions.LIGHT, 200, 4),
                all(items("witchery:ingredient_ghostofthelight"), power(2000)), none(), ring(16, 0, 0), ring(28, 0, 0));
        add(28, "witchery.rite.infusionearth", new com.witcheryport.ritual.rite.InfusionRites.InfusePlayers(com.witcheryport.infusion.Infusions.OVERWORLD, 200, 4),
                all(items("witchery:ingredient_souloftheworld"), power(4000)), none(), ring(16, 0, 0), ring(28, 0, 0));
        add(29, "witchery.rite.infusionender", new com.witcheryport.ritual.rite.InfusionRites.InfusePlayers(com.witcheryport.infusion.Infusions.OTHERWHERE, 200, 4),
                all(items("witchery:ingredient_spiritofotherwhere"), power(4000)), none(), ring(0, 16, 0), ring(0, 28, 0));
        add(30, "witchery.rite.infusionhell", new com.witcheryport.ritual.rite.InfusionRites.InfusePlayers(com.witcheryport.infusion.Infusions.INFERNAL, 200, 4),
                all(items("witchery:ingredient_infernalanimus"), power(4000)), none(), ring(0, 0, 16), ring(0, 0, 28));

        // TODO: the other 43 legacy rituals need systems that are not ported yet: creature summoning, curses, infusions,
        // forestation, volcano, column, barriers and protection circles, teleportation, familiars, fetishes, climate,
        // sphere and nbt rites, cooking, fertility, blight, blindness, and rituals sacrificing living creatures.
    }
}
