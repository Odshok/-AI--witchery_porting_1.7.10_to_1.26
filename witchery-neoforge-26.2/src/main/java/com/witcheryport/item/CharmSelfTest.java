package com.witcheryport.item;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.block.CritterSnareBlock;
import com.witcheryport.brew.Brewing;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.trade.CreatureMerchant;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Exercises the item and entity interactions and the actual merchant result slots. */
public final class CharmSelfTest {
    private CharmSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition());
        List<String> failures = new ArrayList<>();
        List<Mob> creatures = new ArrayList<>();
        TestPlayer player = new TestPlayer(level);
        TestPlayer other = new TestPlayer(level);
        try {
            recipes(level, failures);
            animalTrades(level, at, player, other, creatures, failures);
            eligibility(level, at.offset(8, 0, 0), player, creatures, failures);
            batSnare(level, at.offset(0, 0, 8), player, creatures, failures);
            demonTrades(level, at.offset(8, 0, 8), player, creatures, failures);
        } finally {
            player.closeContainer();
            other.closeContainer();
            creatures.forEach(Entity::discard);
        }
        if (failures.isEmpty()) {
            Witchery.LOGGER.info("Charm self-test: all checks passed");
            source.sendSuccess(() -> Component.literal("Charm self-test: all checks passed"), false);
            return 1;
        }
        for (String failure : failures) {
            Witchery.LOGGER.error("Charm self-test FAILED: {}", failure);
            source.sendFailure(Component.literal("Charm self-test FAILED: " + failure));
        }
        return 0;
    }

    private static void recipes(ServerLevel level, List<String> failures) {
        ItemStack wart = new ItemStack(Items.NETHER_WART);
        ItemStack purity = stack("ingredient_odourofpurity");
        ItemStack polynesia = craft(level, wart, new ItemStack(Items.IRON_INGOT), wart, purity, new ItemStack(Items.COD), purity,
                wart, stack("ingredient_whiffofmagic"), wart);
        ItemStack blaze = new ItemStack(Items.BLAZE_POWDER);
        ItemStack tongue = craft(level, blaze, polynesia.copy(), blaze, stack("ingredient_demonheart"), new ItemStack(Items.SKELETON_SKULL),
                stack("ingredient_refinedevil"), blaze, stack("ingredient_dogtongue"), blaze);
        check(failures, polynesia.is(stack("polynesiacharm").getItem()), "the Polynesia charm recipe");
        check(failures, tongue.is(stack("devilstonguecharm").getItem()), "the Devil's Tongue recipe");
        check(failures, List.of(polynesia, tongue).stream().allMatch(charm -> charm.getMaxDamage() == 50
                && charm.getMaxStackSize() == 1 && charm.getRarity() == Rarity.UNCOMMON), "both crafts yield an uncommon charm with 50 uses");
    }

    private static ItemStack craft(ServerLevel level, ItemStack... items) {
        CraftingInput grid = CraftingInput.of(3, 3, List.of(items));
        return level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, grid, level)
                .map(recipe -> recipe.value().assemble(grid)).orElse(ItemStack.EMPTY);
    }

    private static void animalTrades(ServerLevel level, BlockPos at, TestPlayer player, TestPlayer other, List<Mob> creatures,
            List<String> failures) {
        var cow = spawn(level, EntityTypes.COW, at.south(4), creatures);
        ItemStack charm = stack("polynesiacharm");
        player.setItemInHand(InteractionHand.MAIN_HAND, charm);
        aim(player, at, cow);
        BlockPos wall = at.south(2);
        var oldWall = level.getBlockState(wall);
        var oldTop = level.getBlockState(wall.above());
        try {
            level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(wall.above(), Blocks.STONE.defaultBlockState());
            charm.use(level, player, InteractionHand.MAIN_HAND);
            check(failures, player.menu() == null && charm.getDamageValue() == 0, "a wall blocks charm use without wear");
        } finally {
            level.setBlockAndUpdate(wall, oldWall);
            level.setBlockAndUpdate(wall.above(), oldTop);
        }
        aim(player, at.north(3), cow);
        charm.use(level, player, InteractionHand.MAIN_HAND);
        check(failures, player.menu() == null && charm.getDamageValue() == 0, "charm use fails beyond five blocks");
        aim(player, at, cow);
        charm.use(level, player, InteractionHand.MAIN_HAND);
        MerchantMenu menu = player.menu();
        if (menu == null || menu.getOffers().isEmpty()) {
            failures.add("a targeted cow near the five-block reach opens the trade menu");
            return;
        }
        check(failures, charm.getDamageValue() == 1 && menu.getOffers().size() <= 2
                && menu.getOffers().stream().allMatch(offer -> offer.getCostA().is(Items.WHEAT)), "the cow trades for wheat and charges one durability per opening");

        aim(other, at.south(2), cow);
        ItemStack otherCharm = stack("devilstonguecharm");
        other.setItemInHand(InteractionHand.MAIN_HAND, otherCharm);
        other.interactOn(cow, InteractionHand.MAIN_HAND, Vec3.ZERO);
        check(failures, other.menu() == null && otherCharm.getDamageValue() == 0, "a second player cannot replace the active customer");

        MerchantOffer offer = menu.getOffers().getFirst();
        menu.getSlot(0).set(new ItemStack(Items.COBBLESTONE, 64));
        check(failures, !menu.getSlot(2).hasItem() && offer.getUses() == 0, "the wrong payment has no result and spends no stock");
        menu.getSlot(0).set(offer.getCostA().copyWithCount(offer.getCostA().getCount() - 1));
        check(failures, !menu.getSlot(2).hasItem(), "insufficient payment has no result");
        menu.getSlot(0).set(offer.getCostA().copy());
        ItemStack result = offer.getResult();
        check(failures, ItemStack.matches(menu.getSlot(2).getItem(), result), "correct payment previews the offered goods");
        for (int slot = 0; slot < 36; slot++) {
            if (slot != player.getInventory().getSelectedSlot()) {
                player.getInventory().setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
            }
        }
        menu.clicked(2, 0, ContainerInput.QUICK_MOVE, player);
        check(failures, offer.getUses() == 0 && ItemStack.matches(menu.getSlot(0).getItem(), offer.getCostA()),
                "a full inventory leaves shift-click payment and stock intact");
        player.getInventory().setItem(35, ItemStack.EMPTY);
        menu.clicked(2, 0, ContainerInput.QUICK_MOVE, player);
        check(failures, offer.getUses() == 1 && menu.getSlot(0).getItem().isEmpty() && charm.getDamageValue() == 1
                && player.getInventory().countItem(result.getItem()) == result.getCount(),
                "a shift-click gives the full result, charges the payment and uses one stock without further charm wear");
        player.getInventory().clearContent();
        if (!offer.isOutOfStock()) {
            menu.getSlot(0).set(offer.getCostA().copy());
            menu.clicked(2, 0, ContainerInput.PICKUP, player);
            check(failures, ItemStack.matches(menu.getCarried(), result), "a normal click gives the full result");
        }
        menu.getSlot(0).set(offer.getCostA().copy());
        check(failures, offer.isOutOfStock() && !menu.getSlot(2).hasItem(), "an exhausted offer cannot sell again");
        int unusedPayment = menu.getSlot(0).getItem().getCount();
        aim(player, at.north(8), cow);
        check(failures, !menu.stillValid(player), "leaving the trading range closes the menu");
        player.closeContainer();
        check(failures, player.getInventory().countItem(offer.getCostA().getItem()) == unusedPayment, "closing returns unused payment");

        other.interactOn(cow, InteractionHand.MAIN_HAND, Vec3.ZERO);
        if (other.menu() == null) {
            failures.add("the Devil's Tongue opens the same cow's shop after the prior customer leaves");
        } else {
            check(failures, otherCharm.getDamageValue() == 1 && other.menu().getOffers().getFirst().isOutOfStock(),
                    "the Devil's Tongue costs one durability and cannot refresh animal stock");
        }
        other.closeContainer();
        TagValueOutput data = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        cow.saveWithoutId(data);
        cow.discard();
        var reloaded = EntityTypes.COW.create(level, EntitySpawnReason.LOAD);
        if (reloaded == null) {
            failures.add("the cow reloads");
            return;
        }
        creatures.add(reloaded);
        reloaded.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), data.buildResult()));
        aim(other, at.south(2), reloaded);
        other.interactOn(reloaded, InteractionHand.MAIN_HAND, Vec3.ZERO);
        if (other.menu() == null) {
            failures.add("the reloaded cow's stock can be viewed");
        } else {
            MerchantOffer saved = other.menu().getOffers().getFirst();
            check(failures, saved.isOutOfStock() && ItemStack.matches(offer.getResult(), saved.getResult())
                    && ItemStack.matches(offer.getBaseCostA(), saved.getBaseCostA()), "the cow's goods, prices and exhausted stock survive save and reload");
        }
        other.closeContainer();
    }

    private static void eligibility(ServerLevel level, BlockPos at, TestPlayer player, List<Mob> creatures, List<String> failures) {
        player.getInventory().clearContent();
        ItemStack charm = stack("polynesiacharm");
        player.setItemInHand(InteractionHand.MAIN_HAND, charm);
        var pig = spawn(level, EntityTypes.PIG, at.south(2), creatures);
        aim(player, at, pig);
        pig.setBaby(true);
        player.interactOn(pig, InteractionHand.MAIN_HAND, Vec3.ZERO);
        check(failures, player.menu() == null && charm.getDamageValue() == 0, "baby animals cannot trade");
        pig.setBaby(false);
        var prey = spawn(level, EntityTypes.CHICKEN, at.east(4), creatures);
        pig.setTarget(prey);
        player.interactOn(pig, InteractionHand.MAIN_HAND, Vec3.ZERO);
        check(failures, player.menu() == null && charm.getDamageValue() == 0, "a creature with an attack target cannot trade");
        player.closeContainer();
        pig.discard();
        prey.discard();

        var creeper = spawn(level, EntityTypes.CREEPER, at.south(2), creatures);
        aim(player, at, creeper);
        charm.use(level, player, InteractionHand.MAIN_HAND);
        check(failures, player.menu() == null && charm.getDamageValue() == 0, "a creeper without witch robes refuses to trade");
        player.setItemSlot(EquipmentSlot.CHEST, stack("witchrobe"));
        player.interactOn(creeper, InteractionHand.MAIN_HAND, Vec3.ZERO);
        check(failures, player.menu() != null && charm.getDamageValue() == 1, "witch robes allow creeper trade");
        player.closeContainer();
        creeper.discard();

        var zombie = spawn(level, EntityTypes.ZOMBIE, at.south(2), creatures);
        aim(player, at, zombie);
        charm.use(level, player, InteractionHand.MAIN_HAND);
        check(failures, player.menu() == null && charm.getDamageValue() == 1, "ordinary witch robes do not allow undead trade");
        player.setItemSlot(EquipmentSlot.CHEST, stack("necromancerrobe"));
        player.interactOn(zombie, InteractionHand.MAIN_HAND, Vec3.ZERO);
        check(failures, player.menu() != null && charm.getDamageValue() == 2, "necromancer robes allow undead trade");
        player.closeContainer();
        zombie.discard();

        var bat = spawn(level, EntityTypes.BAT, at.south(2), creatures);
        bat.addTag(Brewing.NO_DROPS_TAG);
        aim(player, at, bat);
        player.interactOn(bat, InteractionHand.MAIN_HAND, Vec3.ZERO);
        check(failures, player.menu() == null && charm.getDamageValue() == 2, "a conjured bat does not generate stock");
        bat.discard();

        var squid = spawn(level, EntityTypes.SQUID, at.south(2), creatures);
        aim(player, at, squid);
        charm.use(level, player, InteractionHand.MAIN_HAND);
        MerchantMenu squidMenu = player.menu();
        check(failures, squidMenu != null && charm.getDamageValue() == 3
                && squidMenu.getOffers().stream().allMatch(offer -> offer.getCostA().is(Items.COD)),
                "an adult squid opens a shop that accepts cod");
        player.closeContainer();
        squid.discard();
    }

    private static void batSnare(ServerLevel level, BlockPos at, TestPlayer player, List<Mob> creatures, List<String> failures) {
        ItemStack charm = stack("polynesiacharm");
        player.setItemInHand(InteractionHand.MAIN_HAND, charm);
        BlockPos snare = at.south(2);
        Bat original = spawn(level, EntityTypes.BAT, snare, creatures);
        aim(player, at, original);
        player.interactOn(original, InteractionHand.MAIN_HAND, Vec3.ZERO);
        check(failures, player.menu() != null && charm.getDamageValue() == 1, "a wild bat opens a shop");
        player.closeContainer();
        var oldSnare = level.getBlockState(snare);
        var oldSupport = level.getBlockState(snare.below());
        try {
            var state = WitcheryBlocks.ALL.get("crittersnare").get().defaultBlockState();
            level.setBlockAndUpdate(snare.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(snare, state);
            state.entityInside(level, snare, original, InsideBlockEffectApplier.NOOP, true);
            check(failures, level.getBlockState(snare).getValue(CritterSnareBlock.CRITTER) == CritterSnareBlock.Critter.BAT_EMPTY_STOCK,
                    "the snare remembers that the bat's shop was opened");
            player.setShiftKeyDown(true);
            level.getBlockState(snare).useWithoutItem(level, player, new BlockHitResult(Vec3.atCenterOf(snare), Direction.UP, snare, false));
            player.setShiftKeyDown(false);
            List<Bat> released = level.getEntitiesOfClass(Bat.class, new AABB(snare).inflate(3), Entity::isAlive);
            creatures.addAll(released);
            if (released.size() != 1) {
                failures.add("the snare releases exactly one bat");
                return;
            }
            aim(player, at, released.getFirst());
            player.interactOn(released.getFirst(), InteractionHand.MAIN_HAND, Vec3.ZERO);
            check(failures, player.menu() == null && charm.getDamageValue() == 1, "a released bat cannot generate replacement stock");
        } finally {
            player.setShiftKeyDown(false);
            level.setBlockAndUpdate(snare, oldSnare);
            level.setBlockAndUpdate(snare.below(), oldSupport);
        }
    }

    private static void demonTrades(ServerLevel level, BlockPos at, TestPlayer player, List<Mob> creatures, List<String> failures) {
        var demon = spawn(level, WitcheryEntities.DEMON.get(), at.south(2), creatures);
        aim(player, at, demon);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.interactOn(demon, InteractionHand.MAIN_HAND, Vec3.ZERO);
        if (player.menu() == null) {
            failures.add("a demon opens a shop without a charm");
            return;
        }
        var base = player.menu().getOffers().copy();
        check(failures, base.size() >= 6 && base.size() <= 9
                && base.stream().anyMatch(offer -> offer.getResult().is(stack("ingredient_demonheart").getItem()))
                && base.stream().anyMatch(offer -> !offer.getResult().getOrDefault(DataComponents.STORED_ENCHANTMENTS,
                        net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY).isEmpty()), "demon stock contains a heart and enchanted books");
        player.closeContainer();

        ItemStack polynesia = stack("polynesiacharm");
        ItemStack tongue = stack("devilstonguecharm");
        player.setItemInHand(InteractionHand.MAIN_HAND, polynesia);
        player.setItemInHand(InteractionHand.OFF_HAND, tongue);
        player.interactOn(demon, InteractionHand.MAIN_HAND, Vec3.ZERO);
        check(failures, player.menu() != null && player.menu().getOffers().stream().allMatch(offer -> offer.getSpecialPriceDiff() == 0)
                && polynesia.getDamageValue() == 0, "the Polynesia charm and an off-hand Devil's Tongue give no demon discount");
        player.closeContainer();
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.MAIN_HAND, tongue);
        check(failures, !demon.doHurtTarget(level, player), "a demon holds its melee attack against the Devil's Tongue");
        player.interactOn(demon, InteractionHand.MAIN_HAND, Vec3.ZERO);
        MerchantMenu discountMenu = player.menu();
        if (discountMenu == null) {
            failures.add("the Devil's Tongue opens the demon's shop");
            return;
        }
        check(failures, tongue.getDamageValue() == 0 && discountMenu.getOffers().size() == base.size(), "opening a demon's shop does not spend durability or change the stock");
        for (int index = 0; index < base.size(); index++) {
            ItemStack price = base.get(index).getBaseCostA();
            int reduction = price.is(Items.GOLD_INGOT) ? 5 : price.is(Items.EMERALD) ? 2 : price.is(Items.DIAMOND) ? 0 : 1;
            MerchantOffer discounted = discountMenu.getOffers().get(index);
            check(failures, discounted.getCostA().is(price.getItem()) && discounted.getCostA().getCount() == Math.max(1, price.getCount() - reduction),
                    "the Devil's Tongue applies the original price rule to offer " + index);
        }
        MerchantOffer bargain = discountMenu.getOffers().getFirst();
        discountMenu.getSlot(0).set(bargain.getCostA().copy());
        discountMenu.clicked(2, 0, ContainerInput.QUICK_MOVE, player);
        check(failures, bargain.getUses() == 1 && tongue.getDamageValue() == 5, "a discounted trade wears the Devil's Tongue by five");
        tongue.setDamageValue(45);
        discountMenu.getSlot(0).set(bargain.getCostA().copy());
        discountMenu.clicked(2, 0, ContainerInput.QUICK_MOVE, player);
        check(failures, bargain.isOutOfStock() && tongue.isEmpty() && !discountMenu.stillValid(player),
                "the last bargain breaks the charm and invalidates the discounted menu");
        player.closeContainer();
        player.interactOn(demon, InteractionHand.MAIN_HAND, Vec3.ZERO);
        if (player.menu() == null) {
            failures.add("the demon opens a regular shop again after the discount ends");
        } else {
            MerchantOffer regular = player.menu().getOffers().getFirst();
            check(failures, regular.isOutOfStock() && ItemStack.matches(regular.getCostA(), base.getFirst().getCostA()),
                    "the demon retains spent stock and restores the original prices after the discount ends");
        }
        player.closeContainer();
    }

    private static <T extends Mob> T spawn(ServerLevel level, EntityType<T> type, BlockPos at, List<Mob> creatures) {
        T mob = type.create(level, EntitySpawnReason.COMMAND);
        if (mob == null) {
            throw new IllegalStateException("Cannot spawn " + type);
        }
        mob.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0.0F, 0.0F);
        mob.setNoAi(true);
        mob.setNoGravity(true);
        mob.setPersistenceRequired();
        level.addFreshEntity(mob);
        creatures.add(mob);
        return mob;
    }

    private static void aim(TestPlayer player, BlockPos at, Mob target) {
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0.0F, 0.0F);
        Vec3 look = target.getBoundingBox().getCenter().subtract(player.getEyePosition());
        float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(look.y, look.horizontalDistance()));
        player.snapTo(player.getX(), player.getY(), player.getZ(), yaw, pitch);
    }

    private static ItemStack stack(String name) {
        return new ItemStack(WitcheryItems.ALL.get(name).get());
    }

    private static void check(List<String> failures, boolean passed, String condition) {
        if (!passed) {
            failures.add(condition);
        }
    }

    private static final class TestPlayer extends FakePlayer {
        private int containerId;

        TestPlayer(ServerLevel level) {
            super(level, new GameProfile(UUID.randomUUID(), "CharmTester"));
        }

        // FakePlayer declines to open menus. Install the real provider's menu without a client connection.
        @Override
        public OptionalInt openMenu(@Nullable MenuProvider provider, @Nullable Consumer<RegistryFriendlyByteBuf> extraData) {
            if (provider == null) {
                return OptionalInt.empty();
            }
            closeContainer();
            containerMenu = provider.createMenu(++containerId, getInventory(), this);
            return OptionalInt.of(containerId);
        }

        @Override
        public boolean hasDisconnected() {
            return false;
        }

        @Nullable MerchantMenu menu() {
            return containerMenu instanceof MerchantMenu menu ? menu : null;
        }
    }
}
