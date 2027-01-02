package com.witcheryport.registry;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.witcheryport.Witchery;
import com.witcheryport.block.WitchWood;
import com.witcheryport.block.WoodTypedBlock;
import com.witcheryport.item.ChalkItem;
import com.witcheryport.item.ClothesEquipment;
import com.witcheryport.item.PlaceOnAltarItem;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Placeholder item for every legacy item plus a block item for every block that has no same-named item. */
public final class WitcheryItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Witchery.MODID);

    public static final Map<String, DeferredItem<? extends Item>> ALL = new LinkedHashMap<>();

    /** Legacy food items: the witches' oven only bakes things that are food, so these need a food component. */
    private static final Map<String, FoodProperties> FOODS = Map.of(
            "ingredient_oddporkchopraw", new FoodProperties.Builder().nutrition(3).saturationModifier(0.3F).build(),
            "ingredient_oddporkchopcooked", new FoodProperties.Builder().nutrition(8).saturationModifier(0.8F).build(),
            "ingredient_muttonraw", new FoodProperties.Builder().nutrition(2).saturationModifier(0.3F).build(),
            "ingredient_muttoncooked", new FoodProperties.Builder().nutrition(6).saturationModifier(0.8F).build(),
            "stewraw", new FoodProperties.Builder().nutrition(4).saturationModifier(0.3F).build(),
            "stew", new FoodProperties.Builder().nutrition(8).saturationModifier(0.6F).build());


    /** Chalk items and the glyph block each one draws (the heart chalk places the circle itself). */
    private static final Map<String, String> CHALKS = Map.of(
            "chalkritual", "circleglyphritual", "chalkotherwhere", "circleglyphotherwhere", "chalkinfernal", "circleglyphinfernal", "chalkheart", "circle");
    /** Seed items that plant a Witchery herb (the legacy ItemWitchSeeds). */
    private static final Map<String, String> SEEDS = Map.of(
            "seedsbelladonna", "belladonna", "seedsmandrake", "mandrake", "seedsartichoke", "artichoke", "seedssnowbell", "snowbell",
            "seedswormwood", "wormwood", "seedsmindrake", "mindrake", "seedswolfsbane", "wolfsbane", "garlic", "garlicplant");

    /** The seed item that plants the herb block {@code crop}, or null. */
    public static @org.jspecify.annotations.Nullable Item seedOf(String crop) {
        return SEEDS.entrySet().stream().filter(e -> e.getValue().equals(crop)).findFirst().map(e -> ALL.get(e.getKey()).get()).orElse(null);
    }

    /** The original armor slots. Held and inventory charms use their own item behaviors. */
    private static final Map<String, net.minecraft.world.entity.EquipmentSlot> WEARABLES = new java.util.HashMap<>();

    static {
        String[] heads = {"witchhat", "babashat", "hunterhat", "hunterhatsilvered", "hunterhatgarlicked", "deathscowl", "kobolditehelm", "earmuffs", "vampirehat", "vampirehelmet"};
        String[] chests = {"witchrobe", "necromancerrobe", "quiverofmog", "huntercoat", "huntercoatsilvered", "huntercoatgarlicked", "deathsrobe",
                "vampirecoat", "vampirecoat_female", "vampirechaincoat", "vampirechaincoat_female"};
        String[] legs = {"bitingbelt", "barkbelt", "gurdleofgulg", "hunterlegs", "hunterlegssilvered", "hunterlegsgarlicked", "vampirelegs", "vampirelegs_kilt"};
        String[] feet = {"iceslippers", "rubyslippers", "seepingshoes", "hunterboots", "hunterbootssilvered", "hunterbootsgarlicked", "deathsfeet", "vampireboots"};
        for (String n : heads) WEARABLES.put(n, net.minecraft.world.entity.EquipmentSlot.HEAD);
        for (String n : chests) WEARABLES.put(n, net.minecraft.world.entity.EquipmentSlot.CHEST);
        for (String n : legs) WEARABLES.put(n, net.minecraft.world.entity.EquipmentSlot.LEGS);
        for (String n : feet) WEARABLES.put(n, net.minecraft.world.entity.EquipmentSlot.FEET);
    }

    public static boolean isClothing(String id) {
        return WEARABLES.containsKey(id);
    }

    /** Brews that are flung (the legacy ItemGeneral.Brew subitems). */
    private static final Set<String> THROWN_BREWS = Set.of("ingredient_brewvines", "ingredient_brewweb", "ingredient_brewthorns", "ingredient_brewink",
            "ingredient_brewsprouting", "ingredient_brewerosion", "ingredient_brewraising", "ingredient_brewlove", "ingredient_brewice", "ingredient_brewfrogstongue",
            "ingredient_brewcursedleaping", "ingredient_brewhitchcock", "ingredient_brewinfection", "ingredient_brewwasting", "ingredient_brewbats",
            "ingredient_brewrevealing", "ingredient_brewsubstitution", "ingredient_brewflowingspirit", "ingredient_brewhollowtears");

    /** Drinkable brews and what they do to the drinker. */
    private static final Map<String, java.util.List<net.minecraft.world.effect.MobEffectInstance>> DRINKS = Map.of(
            "ingredient_brewgrotesque", java.util.List.of(effect(net.minecraft.world.effect.MobEffects.NAUSEA, 600, 0), effect(net.minecraft.world.effect.MobEffects.WEAKNESS, 600, 0)),
            "ingredient_brewdepths", java.util.List.of(effect(net.minecraft.world.effect.MobEffects.WATER_BREATHING, 3600, 0), effect(net.minecraft.world.effect.MobEffects.DOLPHINS_GRACE, 3600, 0)),
            "ingredient_brewcongealedspirit", java.util.List.of(effect(net.minecraft.world.effect.MobEffects.RESISTANCE, 1200, 1), effect(net.minecraft.world.effect.MobEffects.SLOWNESS, 1200, 0)),
            "ingredient_brewsoaring", java.util.List.of(effect(WitcheryEffects.SOARING, 144000, 0)));

    private static net.minecraft.world.effect.MobEffectInstance effect(net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> type, int ticks, int amp) {
        return new net.minecraft.world.effect.MobEffectInstance(type, ticks, amp);
    }

    private static final java.util.List<String> SPAWN_EGGS = java.util.List.of("demon", "mandrake", "treefyd", "hornedhuntsman", "ent", "owl",
            "toad", "babayaga", "covenwitch", "nightmare", "spectre", "poltergeist", "banshee", "spirit", "death", "witchhunter", "lordoftorment",
            "imp", "mindrake", "goblin", "goblinmog", "goblingulg", "leonard", "lostsoul", "wolfman", "hellhound", "werevillager", "villageguard",
            "vampire", "lilith", "wingedmonkey", "reflection");

    private static final net.minecraft.world.item.ToolMaterial ARTHANA = new net.minecraft.world.item.ToolMaterial(
            net.minecraft.tags.BlockTags.INCORRECT_FOR_GOLD_TOOL, 250, 12.0F, 0.0F, 22, net.minecraft.tags.ItemTags.GOLD_TOOL_MATERIALS);
    private static final net.minecraft.world.item.ToolMaterial SILVER = new net.minecraft.world.item.ToolMaterial(
            net.minecraft.tags.BlockTags.INCORRECT_FOR_GOLD_TOOL, 250, 12.0F, 0.0F, 14, net.minecraft.tags.ItemTags.GOLD_TOOL_MATERIALS);

    private static DeferredItem<? extends Item> registerPlain(String name) {
        String crop = SEEDS.get(name);
        if (crop != null && crop.equals("artichoke")) {
            // the artichoke is a water plant: its seeds go on the water surface like a lily pad
            return ITEMS.registerItem(name, p -> new net.minecraft.world.item.PlaceOnWaterBlockItem(WitcheryBlocks.ALL.get(crop).get(), p.useItemDescriptionPrefix()));
        }
        if (crop != null) {
            return ITEMS.registerItem(name, p -> new BlockItem(WitcheryBlocks.ALL.get(crop).get(), p.useItemDescriptionPrefix()));
        }
        FoodProperties food = FOODS.get(name);
        return food == null ? ITEMS.registerSimpleItem(name) : ITEMS.registerSimpleItem(name, p -> p.food(food));
    }

    /** The item of a block; the leaping lily also goes onto water like a lily pad (legacy ItemLeapingLily). */
    private static DeferredItem<? extends Item> registerBlockItem(String name, DeferredBlock<? extends Block> block) {
        if (name.equals("statueofworship")) {
            return ITEMS.registerItem(name, p -> new BlockItem(block.get(), p.useBlockDescriptionPrefix()) {
                @Override
                public net.minecraft.network.chat.Component getName(net.minecraft.world.item.ItemStack stack) {
                    var owner = stack.get(WitcheryComponents.BOUND_ENTITY.get());
                    var name = super.getName(stack);
                    return owner == null ? name : name.copy().append(" (" + owner.name() + ")");
                }
            });
        }
        if (name.endsWith("doubleslab")) {
            // legacy double slabs were separate blocks; the port uses the slab's type=double state instead. The old item
            // places that state, and stays out of the block -> item map so picking a slab still gives the slab item.
            // The old block id stays registered for old worlds and drops two slabs (loot table).
            DeferredBlock<? extends Block> slab = WitcheryBlocks.ALL.get(name.replace("doubleslab", "slab"));
            return ITEMS.registerItem(name, p -> new BlockItem(slab.get(), p.useItemDescriptionPrefix().component(DataComponents.BLOCK_STATE,
                    BlockItemStateProperties.EMPTY.with(net.minecraft.world.level.block.SlabBlock.TYPE,
                            net.minecraft.world.level.block.state.properties.SlabType.DOUBLE))) {
                @Override
                public void registerBlocks(java.util.Map<Block, Item> map, Item item) {
                }
            });
        }
        if (name.equals("leapinglily")) {
            return ITEMS.registerItem(name, p -> new net.minecraft.world.item.PlaceOnWaterBlockItem(block.get(), p.useBlockDescriptionPrefix()) {
                @Override
                public net.minecraft.world.InteractionResult useOn(net.minecraft.world.item.context.UseOnContext context) {
                    return place(new net.minecraft.world.item.context.BlockPlaceContext(context));
                }
            });
        }
        if (name.equals("scarecrow") || name.equals("trent") || name.equals("witchsladder")) {
            return ITEMS.registerItem(name, p -> new com.witcheryport.item.FetishItem(block.get(), p.useBlockDescriptionPrefix()));
        }
        return ITEMS.registerSimpleBlockItem(name, block);
    }

    /** One of the twelve poppets (legacy ItemPoppet metadata types). */
    private static DeferredItem<? extends Item> registerPoppet(String name) {
        com.witcheryport.item.PoppetItem.Type type = com.witcheryport.item.PoppetItem.Type.byId(name);
        return ITEMS.registerItem(name, p -> new com.witcheryport.item.PoppetItem(type, p));
    }

    /** Ingredients that are set down as their block (legacy ItemGeneral.placeBlock); the demon heart only when sneaking. */
    private static DeferredItem<? extends Item> registerSetDown(String name, String block, boolean filled, boolean sneaking) {
        return ITEMS.registerItem(name, p -> new com.witcheryport.item.SetDownItem(WitcheryBlocks.ALL.get(block).get(), filled, sneaking,
                p.useItemDescriptionPrefix()));
    }

    static {
        Map<String, WitcheryFluids.Def> buckets = WitcheryFluids.DEFS.values().stream()
                .filter(d -> d.bucket() != null).collect(Collectors.toMap(WitcheryFluids.Def::bucket, d -> d));
        Set<String> fluidBlocks = WitcheryFluids.DEFS.values().stream().map(WitcheryFluids.Def::block).collect(Collectors.toSet());

        for (String name : LegacyContent.ITEMS) {
            if (buckets.containsKey(name)) {
                String fluid = buckets.get(name).fluid();
                ALL.put(name, ITEMS.registerItem(name,
                        p -> new BucketItem(WitcheryFluids.SOURCES.get(fluid).get(), p.craftRemainder(Items.BUCKET).stacksTo(1))));
            } else if (WitcheryBlocks.ALL.containsKey(name)) {
                ALL.put(name, registerBlockItem(name, WitcheryBlocks.ALL.get(name)));
            } else if (name.equals("coffin")) {
                ALL.put(name, ITEMS.registerItem(name,
                        p -> new BlockItem(WitcheryBlocks.ALL.get("coffinblock").get(), p.useItemDescriptionPrefix())));
            } else if (CHALKS.containsKey(name)) {
                ALL.put(name, ITEMS.registerItem(name, p -> new ChalkItem(() -> WitcheryBlocks.ALL.get(CHALKS.get(name)).get(), p)));
            } else if (com.witcheryport.item.PoppetItem.Type.byId(name) != null) {
                ALL.put(name, registerPoppet(name));
            } else if (name.equals("taglockkit")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.TaglockKitItem::new));
            } else if (name.equals("circletalisman")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.CircleTalismanItem::new));
            } else if (name.equals("arthana")) {
                // a golden sword with the durability of an iron one; it also beheads zombies and skeletons (ArthanaEvents)
                ALL.put(name, ITEMS.registerItem(name, PlaceOnAltarItem::new,
                        p -> p.sword(ARTHANA, 3.0F, -2.4F).rarity(net.minecraft.world.item.Rarity.UNCOMMON)));
            } else if (name.equals("boline")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.BolineItem::new));
            } else if (name.equals("silversword")) {
                ALL.put(name, ITEMS.registerItem(name, p -> new com.witcheryport.item.SilverSwordItem(p),
                        p -> p.sword(SILVER, 3.0F, -2.4F)));
            } else if (name.equals("canesword")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.CaneSwordItem::new));
            } else if (name.equals("huntsmanspear")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.HuntsmansSpearItem::new));
            } else if (name.equals("handbow")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.HandBowItem::new));
            } else if (name.equals("hornofthehunt")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.HornOfTheHuntItem::new));
            } else if (name.equals("wolftoken")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.WolfTokenItem::new));
            } else if (name.equals("mooncharm")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.MoonCharmItem::new));
            } else if (name.equals("polynesiacharm") || name.equals("devilstonguecharm")) {
                ALL.put(name, ITEMS.registerItem(name, p -> new com.witcheryport.item.PolynesiaCharmItem(p, name.equals("devilstonguecharm"))));
            } else if (name.equals("kobolditepickaxe")) {
                ALL.put(name, ITEMS.registerItem(name, Item::new, p -> p.pickaxe(net.minecraft.world.item.ToolMaterial.DIAMOND, 1.0F, -2.8F)));
            } else if (name.equals("deathshand")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.DeathsHandItem::new));
            } else if (name.equals("brewbottle")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.BrewBottleItem::new));
            } else if (name.equals("brewbag")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.BrewBagItem::new));
            } else if (name.equals("brew.water")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.BrewEndlessWaterItem::new, p -> p.durability(100)));
            } else if (name.equals("brew.fuel")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.BrewFuelItem::new));
            } else if (name.equals("vampirebook")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.VampireBookItem::new));
            } else if (name.equals("cauldronbook")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.CauldronGuideItem::new));
            } else if (name.equals("sungrenade")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.BrewItem::new));
            } else if (name.equals("mutator")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.MutatorItem::new));
            } else if (name.equals("dupstaff")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.DuplicationStaffItem::new));
            } else if (name.equals("dupgrenade")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.DuplicationGrenadeItem::new));
            } else if (name.equals("glassgoblet")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.GlassGobletItem::new));
            } else if (name.equals("witchhand")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.WitchHandItem::new));
            } else if (name.equals("divinerwater")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.DivinerItem::water));
            } else if (name.equals("divinerlava")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.DivinerItem::lava));
            } else if (name.equals("playercompass")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.PlayerCompassItem::new));
            } else if (name.equals("bookbiomes2")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.BiomeBookItem::new));
            } else if (name.equals("biomenote")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.BiomeNoteItem::new));
            } else if (name.equals("mysticbranch")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.MysticBranchItem::new));
            } else if (name.equals("leonardsurn")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.LeonardsUrnItem::new));
            } else if (name.equals("spectralstone")) {
                ALL.put(name, ITEMS.registerItem(name, p -> new com.witcheryport.item.SpectralStoneItem(p, null)));
            } else if (name.equals("mirror")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.MirrorItem::new));
            } else if (WEARABLES.containsKey(name)) {
                net.minecraft.world.entity.EquipmentSlot slot = WEARABLES.get(name);
                ALL.put(name, ITEMS.registerSimpleItem(name, p -> ClothesEquipment.properties(p, name, slot)));
            } else {
                ALL.put(name, registerPlain(name));
            }
        }
        for (String ingredient : LegacyContent.INGREDIENTS) {
            String name = "ingredient_" + ingredient;
            if (ingredient.equals("doorrowan") || ingredient.equals("dooralder") || ingredient.equals("doorice")) {
                // legacy door placers: the door block items (rowanwooddoor, alderwooddoor, icedoor) take their place
                continue;
            }
            if (ingredient.equals("pentacle")) {
                ALL.put(name, ITEMS.registerItem(name, PlaceOnAltarItem::new));
            } else if (ingredient.equals("bookoven")) {
                ALL.put(name, ITEMS.registerItem(name, p -> new com.witcheryport.book.GuideBookItem(p, com.witcheryport.book.GuideBook.OVEN)));
            } else if (ingredient.equals("bookdistilling")) {
                ALL.put(name, ITEMS.registerItem(name, p -> new com.witcheryport.book.GuideBookItem(p, com.witcheryport.book.GuideBook.DISTILLING)));
            } else if (ingredient.equals("bookinfusions")) {
                ALL.put(name, ITEMS.registerItem(name, p -> new com.witcheryport.book.GuideBookItem(p, com.witcheryport.book.GuideBook.KETTLE)));
            } else if (ingredient.equals("bookbiomes")) {
                ALL.put(name, ITEMS.registerItem(name, p -> new com.witcheryport.book.GuideBookItem(p, com.witcheryport.book.GuideBook.BIOMES)));
            } else if (ingredient.equals("bookwands")) {
                ALL.put(name, ITEMS.registerItem(name, p -> new com.witcheryport.book.GuideBookItem(p, com.witcheryport.book.GuideBook.SYMBOLS)));
            } else if (ingredient.equals("bookcirclemagic")) {
                ALL.put(name, ITEMS.registerItem(name, p -> new com.witcheryport.book.GuideBookItem(p, com.witcheryport.book.GuideBook.RITES)));
            } else if (ingredient.equals("bookburning")) {
                ALL.put(name, ITEMS.registerItem(name, p -> new com.witcheryport.book.GuideBookItem(p, com.witcheryport.book.GuideBook.BURNING)));
            } else if (ingredient.equals("bookherbology")) {
                ALL.put(name, ITEMS.registerItem(name, p -> new com.witcheryport.book.GuideBookItem(p, com.witcheryport.book.GuideBook.HERBS)));
            } else if (ingredient.equals("waystonebound")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.ScryingItem::new));
            } else if (ingredient.equals("waystonecreaturebound")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.CreatureWaystoneItem::new));
            } else if (ingredient.equals("broomenchanted")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.EnchantedBroomItem::new));
            } else if (ingredient.equals("chalice") || ingredient.equals("chalicefull")) {
                ALL.put(name, registerSetDown(name, "chalice", ingredient.equals("chalicefull"), false));
            } else if (ingredient.equals("candelabra")) {
                ALL.put(name, registerSetDown(name, "candelabra", false, false));
            } else if (ingredient.equals("demonheart")) {
                ALL.put(name, registerSetDown(name, "demonheart", false, true));
            } else if (ingredient.equals("warmblood")) {
                ALL.put(name, ITEMS.registerItem(name, p -> new com.witcheryport.item.VampireDrinkItem(p, com.witcheryport.item.VampireDrinkItem::warmBlood)));
            } else if (ingredient.equals("lilithsblood")) {
                ALL.put(name, ITEMS.registerItem(name, p -> new com.witcheryport.item.VampireDrinkItem(p, com.witcheryport.item.VampireDrinkItem::lilithsBlood)));
            } else if (ingredient.equals("brewsleep") || ingredient.equals("sleepingapple")) {
                ALL.put(name, ITEMS.registerItem(name, p -> new com.witcheryport.item.DreamItem(p, ingredient.equals("sleepingapple"))));
            } else if (ingredient.equals("icyneedle")) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.DreamItem.Needle::new));
            } else if (ingredient.equals("mutandis") || ingredient.equals("mutandisextremis")) {
                boolean extremis = ingredient.equals("mutandisextremis");
                ALL.put(name, ITEMS.registerItem(name, p -> new com.witcheryport.item.MutandisItem(extremis, p)));
            } else if (com.witcheryport.item.DreamWeaveItem.Weave.byItem(name) != null) {
                com.witcheryport.item.DreamWeaveItem.Weave weave = com.witcheryport.item.DreamWeaveItem.Weave.byItem(name);
                ALL.put(name, ITEMS.registerItem(name, p -> new com.witcheryport.item.DreamWeaveItem(weave, p)));
            } else if (THROWN_BREWS.contains(name)) {
                ALL.put(name, ITEMS.registerItem(name, com.witcheryport.item.BrewItem::new));
            } else if (ingredient.startsWith("brewsoul")) {
                String spell = switch (ingredient) {
                    case "brewsoulhunger" -> "carnosadiem";
                    case "brewsoulanguish" -> "ignianima";
                    case "brewsoulfear" -> "morsmordre";
                    case "brewsoultorment" -> "tormentum";
                    default -> throw new IllegalArgumentException(ingredient);
                };
                ALL.put(name, ITEMS.registerItem(name, p -> new com.witcheryport.item.SoulBrewItem(p, spell)));
            } else if (DRINKS.containsKey(name)) {
                var effects = DRINKS.get(name);
                ALL.put(name, ITEMS.registerSimpleItem(name, p -> p.stacksTo(16).component(DataComponents.CONSUMABLE,
                        net.minecraft.world.item.component.Consumables.defaultDrink()
                                .onConsume(new net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect(effects)).build())));
            } else {
                ALL.put(name, registerPlain(name));
            }
        }
        for (String variant : LegacyContent.VARIANT_ITEMS) {
            ALL.put(variant, switch (variant) {
                case "spectralstone_spectre" -> ITEMS.registerItem(variant, p -> new com.witcheryport.item.SpectralStoneItem(p, WitcheryEntities.SPECTRE));
                case "spectralstone_banshee" -> ITEMS.registerItem(variant, p -> new com.witcheryport.item.SpectralStoneItem(p, WitcheryEntities.BANSHEE));
                case "spectralstone_poltergeist" -> ITEMS.registerItem(variant, p -> new com.witcheryport.item.SpectralStoneItem(p, WitcheryEntities.POLTERGEIST));
                default -> com.witcheryport.item.PoppetItem.Type.byId(variant) != null ? registerPoppet(variant) : ITEMS.registerSimpleItem(variant);
            });
        }
        // wood variants that used to be metadata of the planks, log, leaves and sapling items (rowan is the base item)
        for (String base : new String[] {"witchwood", "witchlog", "witchleaves", "witchsapling"}) {
            for (WitchWood wood : new WitchWood[] {WitchWood.ALDER, WitchWood.HAWTHORN}) {
                String name = base + "_" + wood.getSerializedName();
                DeferredBlock<? extends Block> block = WitcheryBlocks.ALL.get(base);
                ALL.put(name, ITEMS.registerItem(name, p -> new BlockItem(block.get(),
                        p.component(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(WoodTypedBlock.WOOD_TYPE, wood)))));
            }
        }
        // spawn eggs of the mobs that had one in legacy (WitcheryEntities.setEgg); items/*_spawn_egg.json tint one egg
        // texture with the legacy colours (tools/gen_spawn_eggs.pl)
        for (String mob : SPAWN_EGGS) {
            net.neoforged.neoforge.registries.DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<?>> type =
                    net.neoforged.neoforge.registries.DeferredHolder.create(net.minecraft.core.registries.Registries.ENTITY_TYPE,
                            net.minecraft.resources.Identifier.fromNamespaceAndPath(com.witcheryport.Witchery.MODID, mob));
            ALL.put(mob + "_spawn_egg", ITEMS.registerItem(mob + "_spawn_egg", p -> new net.minecraft.world.item.SpawnEggItem(p.spawnEgg(type.get()))));
        }
        // Keep old placeholder stacks readable, without granting a placeable portal.
        ALL.put("spiritportal", ITEMS.registerSimpleItem("spiritportal", Item.Properties::useBlockDescriptionPrefix));
        for (var entry : WitcheryBlocks.ALL.entrySet()) {
            if (!ALL.containsKey(entry.getKey()) && !fluidBlocks.contains(entry.getKey())) {
                ALL.put(entry.getKey(), registerBlockItem(entry.getKey(), entry.getValue()));
            }
        }
    }

    private WitcheryItems() {
    }
}
