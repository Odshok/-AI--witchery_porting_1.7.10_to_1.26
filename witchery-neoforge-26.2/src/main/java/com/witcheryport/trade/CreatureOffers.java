package com.witcheryport.trade;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.cow.MushroomCow;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.feline.Ocelot;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.animal.squid.Squid;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.ItemLike;

/** Finite stock generated once per creature, following ItemPolynesiaCharm and EntityDemon. */
final class CreatureOffers {
    private static final List<Item> MEAT = List.of(Items.BEEF, Items.PORKCHOP, Items.CHICKEN);
    private static final List<Item> PRODUCE = List.of(Items.CARROT, Items.APPLE, Items.POTATO);
    private static final List<Item> GENERAL_CURRENCY = List.of(Items.BEEF, Items.PORKCHOP, Items.CHICKEN,
            Items.COD, Items.WHEAT, Items.WHEAT_SEEDS, Items.CARROT, Items.APPLE, Items.POTATO);

    private CreatureOffers() {
    }

    static MerchantOffers animal(Mob animal) {
        RandomSource random = animal.getRandom();
        List<ItemStack> generalGoods = List.of(goods("mandrakeroot", 3), goods("belladonna", 3), goods("artichoke", 3),
                new ItemStack(Items.OAK_SAPLING, 4), new ItemStack(Items.SPRUCE_SAPLING, 4), new ItemStack(Items.BIRCH_SAPLING, 4),
                new ItemStack(Items.JUNGLE_SAPLING, 4), new ItemStack(Items.SUGAR_CANE, 2), new ItemStack(Items.CACTUS, 2),
                new ItemStack(Items.GOLD_NUGGET, 5), new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.BONE, 4),
                new ItemStack(Items.FLINT, 5), goods("dogtongue", 2), new ItemStack(Items.POTATO, 5),
                new ItemStack(Items.POISONOUS_POTATO, 2), new ItemStack(Items.CARROT, 5), new ItemStack(Items.CLAY_BALL, 10));
        List<ItemStack> goods = new ArrayList<>();
        goods.add(randomElement(generalGoods, random));
        addRare(goods, random, 0.03, ingredient("seedstreefyd"), 1);
        List<Item> currency = animalGoods(animal, goods, random);

        List<MerchantOffer> candidates = new ArrayList<>();
        for (ItemStack result : goods) {
            int count = Math.min(result.getMaxStackSize(), random.nextInt(result.getCount()) + (result.getCount() > 4 ? 3 : 1));
            boolean valuable = result.is(Items.DIAMOND) || result.is(Items.EMERALD) || result.is(Items.SADDLE)
                    || result.is(ingredient("seedstreefyd")) || animal.is(EntityTypeTags.UNDEAD);
            Item payment = randomElement(currency, random);
            int price = random.nextInt(2) + count * (valuable ? 2 : 1) * (random.nextInt(2) + (count > 4 ? 1 : 2));
            candidates.add(offer(payment, price, result.copyWithCount(count), 1 + random.nextInt(2)));
        }
        return sample(candidates, 1 + random.nextInt(2), random);
    }

    private static List<Item> animalGoods(Mob animal, List<ItemStack> goods, RandomSource random) {
        return switch (animal) {
            case Pig ignored -> {
                goods.add(new ItemStack(Items.RED_MUSHROOM, 5));
                goods.add(new ItemStack(Items.BROWN_MUSHROOM, 5));
                addGems(goods, random);
                yield PRODUCE;
            }
            case AbstractHorse ignored -> {
                addRare(goods, random, 0.01, Items.SADDLE, 1);
                yield List.of(Items.CARROT, Items.APPLE, Items.WHEAT);
            }
            case Wolf ignored -> {
                goods.add(new ItemStack(Items.BONE, 5));
                addGems(goods, random);
                yield MEAT;
            }
            case Ocelot ignored -> List.of(Items.MILK_BUCKET, Items.COD);
            case Cat ignored -> List.of(Items.MILK_BUCKET, Items.COD);
            case MushroomCow ignored -> List.of(Items.RED_MUSHROOM, Items.BROWN_MUSHROOM);
            case Cow ignored -> List.of(Items.WHEAT);
            case Sheep ignored -> List.of(Items.WHEAT);
            case Chicken ignored -> {
                goods.add(new ItemStack(Items.FEATHER, 10));
                goods.add(new ItemStack(Items.EGG, 5));
                yield List.of(Items.WHEAT_SEEDS);
            }
            case Squid ignored -> {
                goods.add(new ItemStack(Items.INK_SAC, 10));
                yield List.of(Items.COD);
            }
            case Bat ignored -> {
                goods.add(goods("batwool", 5));
                yield List.of(Items.WHEAT_SEEDS, Items.WHEAT, Items.BEEF, Items.PORKCHOP);
            }
            case Spider ignored -> {
                goods.add(new ItemStack(Items.STRING, 8));
                goods.add(goods("web", 4));
                yield List.of(Items.BEEF, Items.PORKCHOP, Items.CHICKEN, Items.COD);
            }
            case Creeper ignored -> {
                addRare(goods, random, 0.05, ingredient("spectraldust"), 2);
                addRare(goods, random, 0.10, ingredient("seedstreefyd"), 1);
                addRare(goods, random, 0.02, ingredient("creeperheart"), 1);
                yield List.of(Items.GUNPOWDER, Items.COD);
            }
            default -> {
                if (animal.is(EntityTypeTags.UNDEAD)) {
                    goods.add(goods("spectraldust", 1));
                    yield List.of(Items.BONE);
                }
                yield GENERAL_CURRENCY;
            }
        };
    }

    private static void addGems(List<ItemStack> goods, RandomSource random) {
        addRare(goods, random, 0.02, Items.EMERALD, 1);
        addRare(goods, random, 0.01, Items.DIAMOND, 1);
    }

    private static void addRare(List<ItemStack> goods, RandomSource random, double chance, ItemLike item, int count) {
        if (random.nextDouble() < chance) {
            goods.add(new ItemStack(item, count));
        }
    }

    static MerchantOffers demon(Mob demon) {
        RandomSource random = demon.getRandom();
        List<Holder.Reference<Enchantment>> enchantments = demon.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElements().toList();
        int size = 6 + random.nextInt(4);
        List<MerchantOffer> candidates = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            Holder<Enchantment> enchantment = randomElement(enchantments, random);
            int minLevel = enchantment.value().getMinLevel();
            int level = minLevel + random.nextInt(enchantment.value().getMaxLevel() - minLevel + 1);
            ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
            book.enchant(enchantment, level);
            candidates.add(demonOffer(2 + random.nextInt(5 + level * 10) + 3 * level, book, random));
        }
        if (random.nextDouble() < 0.25) {
            candidates.add(demonOffer(8 + random.nextInt(3), goods("spectraldust", 3 + random.nextInt(4)), random));
        }
        if (random.nextDouble() < 0.25) {
            candidates.add(demonOffer(8 + random.nextInt(3), goods("dogtongue", 4 + random.nextInt(4)), random));
        }
        if (random.nextDouble() < 0.15) {
            candidates.add(demonOffer(20 + random.nextInt(10), goods("redstonesoup", 1), random));
        }
        if (random.nextDouble() < 0.15) {
            candidates.add(offer(Items.DIAMOND, 1, new ItemStack(Items.GHAST_TEAR, 2), 2));
        }
        if (random.nextDouble() < 0.15) {
            candidates.add(offer(Items.DIAMOND, 1, new ItemStack(Items.ENDER_PEARL, 2), 2));
        }
        MerchantOffers offers = sample(candidates, size, random);
        Item currency = demonCurrency(random);
        offers.set(random.nextInt(3), offer(currency, currency == Items.GOLD_INGOT ? 30 : 3, goods("demonheart", 1), 2));
        return offers;
    }

    private static MerchantOffer demonOffer(int price, ItemStack goods, RandomSource random) {
        Item currency = demonCurrency(random);
        int rate = currency == Items.GOLD_INGOT ? 1 : currency == Items.EMERALD ? 3 : currency == Items.DIAMOND ? 5 : 4;
        return offer(currency, price / rate, goods, 2);
    }

    private static Item demonCurrency(RandomSource random) {
        int roll = random.nextInt(20);
        if (roll < 4) return Items.BLAZE_ROD;
        if (roll < 8) return Items.MAGMA_CREAM;
        if (roll < 10) return Items.DIAMOND;
        return roll < 15 ? Items.EMERALD : Items.GOLD_INGOT;
    }

    private static MerchantOffer offer(Item payment, int price, ItemStack result, int uses) {
        int count = Math.clamp(price, 1, new ItemStack(payment).getMaxStackSize());
        return new MerchantOffer(new ItemCost(payment, count), result, uses, 0, 0.0F);
    }

    private static MerchantOffers sample(List<MerchantOffer> candidates, int count, RandomSource random) {
        Collections.shuffle(candidates, new java.util.Random(random.nextLong()));
        MerchantOffers offers = new MerchantOffers();
        offers.addAll(candidates.subList(0, Math.min(candidates.size(), count)));
        return offers;
    }

    private static <T> T randomElement(List<T> items, RandomSource random) {
        return items.get(random.nextInt(items.size()));
    }

    private static Item ingredient(String name) {
        return WitcheryItems.ALL.get("ingredient_" + name).get();
    }

    private static ItemStack goods(String name, int count) {
        return new ItemStack(ingredient(name), count);
    }
}
