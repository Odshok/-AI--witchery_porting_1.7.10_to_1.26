package com.witcheryport.item;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.block.entity.PlacedItemBlockEntity;
import com.witcheryport.brew.BrewData;
import com.witcheryport.brew.Brewing;
import com.witcheryport.entity.ThrownBrew;
import com.witcheryport.infusion.Infusions;
import com.witcheryport.menu.LeonardsUrnMenu;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryEffects;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;

/** Exercises registered crafting, menu transfers, persistence and the branch's casting path. */
public final class LeonardsUrnSelfTest {
    private LeonardsUrnSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos pos = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 20);
        if (!level.hasChunksAt(pos.offset(-4, 0, -4), pos.offset(4, 0, 4))) {
            source.sendFailure(Component.literal("Urn selftest needs a loaded test area"));
            return 0;
        }
        List<String> failures = new ArrayList<>();
        TestPlayer player = new TestPlayer(level);
        player.connection.markClientLoaded();
        player.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        AABB area = new AABB(pos).inflate(4);
        Consumer<PlayLevelSoundEvent.AtPosition> sounds = player::recordSound;
        NeoForge.EVENT_BUS.addListener(sounds);
        try {
            ItemStack oldStack = urn().copyWithCount(3);
            player.setItemInHand(InteractionHand.MAIN_HAND, oldStack);
            oldStack.getItem().use(level, player, InteractionHand.MAIN_HAND);
            check(failures, player.getMainHandItem().getCount() == 1 && player.getInventory().countItem(oldStack.getItem()) == 3,
                    "opening a stack from an older save keeps all its urns and isolates the open one");
            player.closeContainer();
            player.getInventory().clearContent();
            ItemStack weak = brew("minecraft:blaze_powder", true);
            ItemStack strong = new ItemStack(WitcheryItems.ALL.get("brewbottle").get());
            strong.set(WitcheryComponents.BREW.get(), new BrewData(List.of("minecraft:gunpowder",
                    "witchery:ingredient_mandrakeroot", "minecraft:nether_wart", "witchery:ingredient_tearofthegoddess",
                    "witchery:ingredient_diamondvapour", "minecraft:blaze_powder", "minecraft:spider_eye",
                    "minecraft:sugar"), 0x123456));
            ItemStack urn = crafting(level, player, weak, strong, failures);
            if (!urn.isEmpty()) {
                casting(level, player, urn, weak, strong, area, failures);
            }
            altar(level, player, pos.east(2), failures);
        } catch (RuntimeException exception) {
            Witchery.LOGGER.error("Urn self-test exception", exception);
            failures.add(exception.toString());
        } finally {
            NeoForge.EVENT_BUS.unregister(sounds);
            for (ThrownBrew spell : level.getEntitiesOfClass(ThrownBrew.class, area, entity -> entity.getOwner() == player)) {
                spell.discard();
            }
            player.discard();
        }
        String summary = failures.isEmpty() ? "Urn self-test: all checks passed" : "Urn self-test FAILED: " + String.join("; ", failures);
        if (failures.isEmpty()) {
            Witchery.LOGGER.info(summary);
            source.sendSuccess(() -> Component.literal(summary), false);
            return 1;
        }
        Witchery.LOGGER.error(summary);
        source.sendFailure(Component.literal(summary));
        return 0;
    }

    private static ItemStack crafting(ServerLevel level, FakePlayer player, ItemStack weak, ItemStack strong, List<String> failures) {
        ItemStack base = urn();
        check(failures, LeonardsUrnItem.capacity(base) == 1 && base.getMaxStackSize() == 1, "a fresh urn has one slot and does not stack");
        player.setItemInHand(InteractionHand.MAIN_HAND, base);
        Inventory inventory = player.getInventory();
        LeonardsUrnMenu menu = new LeonardsUrnMenu(1, inventory, InteractionHand.MAIN_HAND, base);
        check(failures, menu.stillValid(player) && menu.slots.size() == 37, "one urn slot plus the player's inventory");
        for (ItemStack rejected : List.of(new ItemStack(Items.SPLASH_POTION), brew("minecraft:blaze_powder", false),
                new ItemStack(WitcheryItems.ALL.get("ingredient_brewvines").get()), urn())) {
            inventory.setItem(9, rejected);
            check(failures, !menu.getSlot(0).mayPlace(rejected) && menu.quickMoveStack(player, 1).isEmpty()
                    && ItemStack.matches(inventory.getItem(9), rejected), "urn refuses " + rejected);
        }
        inventory.setItem(9, weak.copyWithCount(3));
        menu.quickMoveStack(player, 1);
        check(failures, ItemStack.matches(LeonardsUrnItem.contents(base).get(0), weak)
                && inventory.getItem(9).getCount() == 2, "shift-click inserts one bottle and leaves two in the inventory");
        menu.quickMoveStack(player, 0);
        int bottles = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack stack = inventory.getItem(i);
            if (ItemStack.isSameItemSameComponents(stack, weak)) bottles += stack.getCount();
        }
        check(failures, LeonardsUrnItem.contents(base).get(0).isEmpty() && bottles == 3, "shift-click returns the bottle");
        menu.getSlot(0).setByPlayer(weak.copy());
        menu.clicked(0, inventory.getSelectedSlot(), ContainerInput.SWAP, player);
        check(failures, player.getMainHandItem() == base && ItemStack.matches(menu.getSlot(0).getItem(), weak), "hotbar swap cannot move the open urn");
        ItemStack donor = urn();
        store(donor, 0, strong);
        player.setItemInHand(InteractionHand.MAIN_HAND, donor);
        menu.removed(player);
        check(failures, !menu.stillValid(player) && ItemStack.matches(LeonardsUrnItem.contents(donor).get(0), strong),
                "closing an invalid menu does not overwrite a replacement urn");
        player.setItemInHand(InteractionHand.OFF_HAND, donor);
        LeonardsUrnMenu offhand = new LeonardsUrnMenu(2, inventory, InteractionHand.OFF_HAND, donor);
        offhand.clicked(0, Inventory.SLOT_OFFHAND, ContainerInput.SWAP, player);
        check(failures, player.getOffhandItem() == donor && ItemStack.matches(offhand.getSlot(0).getItem(), strong),
                "offhand swap cannot move the open urn");
        offhand.removed(player);
        inventory.clearContent();

        base.set(DataComponents.CUSTOM_NAME, Component.literal("Leonard's reserve"));
        ItemStack two = craft(level, base, donor);
        ItemStack three = two.isEmpty() ? ItemStack.EMPTY : craft(level, urn(), two);
        ItemStack four = three.isEmpty() ? ItemStack.EMPTY : craft(level, three, urn());
        check(failures, !four.isEmpty() && LeonardsUrnItem.capacity(two) == 2 && LeonardsUrnItem.capacity(three) == 3
                && LeonardsUrnItem.capacity(four) == 4, "two, three and four slot recipes accept either ingredient order");
        if (four.isEmpty()) return four;
        check(failures, ItemStack.matches(LeonardsUrnItem.contents(four).get(0), weak)
                && ItemStack.matches(LeonardsUrnItem.contents(four).get(1), strong)
                && four.getHoverName().getString().equals("Leonard's reserve"), "upgrades preserve the larger urn and both bottles");
        check(failures, craft(level, four, urn()).isEmpty() && craft(level, two, two).isEmpty()
                && craft(level, base, new ItemStack(Items.STICK)).isEmpty(), "max capacity, two upgrades and unrelated ingredients are rejected");
        store(four, 3, strong);
        var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        ItemStack restored = ItemStack.CODEC.parse(ops, ItemStack.CODEC.encodeStart(ops, four).getOrThrow()).getOrThrow();
        player.setItemInHand(InteractionHand.OFF_HAND, restored);
        LeonardsUrnMenu reopened = new LeonardsUrnMenu(3, inventory, InteractionHand.OFF_HAND, restored);
        check(failures, reopened.slots.size() == 40 && ItemStack.matches(reopened.getSlot(0).getItem(), weak)
                && reopened.getSlot(2).getItem().isEmpty() && ItemStack.matches(reopened.getSlot(3).getItem(), strong),
                "saved urn reopens with its capacity, exact brew data and empty slots");
        reopened.removed(player);
        inventory.clearContent();
        return restored;
    }

    private static void casting(ServerLevel level, TestPlayer player, ItemStack urn, ItemStack weak, ItemStack strong,
            AABB area, List<String> failures) {
        store(urn, 2, weak);
        player.getInventory().setItem(10, urn);
        ItemStack branch = new ItemStack(WitcheryItems.ALL.get("mysticbranch").get());
        player.setItemInHand(InteractionHand.MAIN_HAND, branch);
        player.setGameMode(GameType.SURVIVAL);
        int strongCapacity = Brewing.levels(strong.get(WitcheryComponents.BREW.get()).items()).used();
        int ordinaryCost = strongCapacity * 2;
        check(failures, strongCapacity > 4, "the stronger fixture uses enough capacity to test discounts");
        check(failures, !draw(level, player, branch, "RULLD") && player.saw("witchery.infuse.branch.infusionrequired")
                && player.harp == 1 && player.snare == 1,
                "survival casting requires an infusion and explains the refusal");
        Infusions.infuse(player, Infusions.LIGHT, 2);
        check(failures, !draw(level, player, branch, "RULLD") && Infusions.charges(player) == 2
                && player.saw("witchery.infuse.branch.nocharges") && player.harp == 1 && player.snare == 1,
                "insufficient charges refuse a cast and explain the refusal");
        Infusions.infuse(player, Infusions.LIGHT, 100);
        for (String invalid : List.of("", "RULL", "RRRRR", "RRULLD", "RRRRRRRRRRRRRRRRR")) {
            check(failures, !draw(level, player, branch, invalid) && Infusions.charges(player) == 100
                    && player.saw("witchery.infuse.branch.unknownsymbol") && player.harp == 0 && player.snare == 1,
                    "empty, incomplete or unknown drawing is refused: " + invalid);
        }
        check(failures, level.getEntitiesOfClass(ThrownBrew.class, area, entity -> entity.getOwner() == player).isEmpty(),
                "refused drawings never launch a brew");
        String[] symbols = {"RULLD", "LDRRU", "DRUUL", "ULDDR"};
        for (int i = 0; i < symbols.length; i++) {
            ItemStack expected = i % 2 == 0 ? weak : strong;
            int before = Infusions.charges(player);
            int cost = i % 2 == 0 ? 4 : ordinaryCost;
            boolean cast = draw(level, player, branch, symbols[i]);
            var spells = level.getEntitiesOfClass(ThrownBrew.class, area, entity -> entity.getOwner() == player);
            check(failures, cast && player.harp == 1 && player.snare == 0
                    && spells.size() == 1 && ItemStack.matches(spells.getFirst().getItem(), expected)
                    && spells.getFirst().isNoGravity() && spells.getFirst().getDeltaMovement().length() > 3.9
                    && Infusions.charges(player) == before - cost && ItemStack.matches(LeonardsUrnItem.contents(urn).get(i), expected),
                    "glyph " + (i + 1) + " launches its reusable brew horizontally and charges the infusion");
            spells.forEach(ThrownBrew::discard);
        }
        var worship = WitcheryEffects.ALL.get("worship");
        player.addEffect(new MobEffectInstance(worship, 200, 0));
        checkCost(level, player, branch, symbols[1], strongCapacity + (strongCapacity + 1) / 2, area, failures,
                "Worship I reduces the energy surcharge on release");
        checkCost(level, player, branch, symbols[0], 4, area, failures, "Worship I keeps the four-charge minimum");
        player.removeEffect(worship);
        player.addEffect(new MobEffectInstance(worship, 200, 1));
        checkCost(level, player, branch, symbols[1], strongCapacity, area, failures, "Worship II removes the energy surcharge");
        player.removeEffect(worship);
        store(urn, 3, ItemStack.EMPTY);
        int before = Infusions.charges(player);
        check(failures, !draw(level, player, branch, symbols[3]) && Infusions.charges(player) == before - 5
                && player.harp == 1 && player.snare == 1
                && level.getEntitiesOfClass(ThrownBrew.class, area, entity -> entity.getOwner() == player).isEmpty(),
                "an empty slot has the original five-charge fizz and no projectile");
        player.getInventory().setItem(9, urn());
        before = Infusions.charges(player);
        check(failures, !draw(level, player, branch, symbols[0]) && Infusions.charges(player) == before - 5
                && level.getEntitiesOfClass(ThrownBrew.class, area, entity -> entity.getOwner() == player).isEmpty(),
                "an earlier empty urn takes precedence over a later filled one");
        player.getInventory().setItem(9, ItemStack.EMPTY);
        player.getInventory().setItem(10, ItemStack.EMPTY);
        before = Infusions.charges(player);
        check(failures, !draw(level, player, branch, symbols[0]) && Infusions.charges(player) == before - 5
                && level.getEntitiesOfClass(ThrownBrew.class, area, entity -> entity.getOwner() == player).isEmpty(),
                "no urn also costs five charges without producing a projectile");
        player.getInventory().setItem(10, urn);
        Infusions.infuse(player, Infusions.OTHERWHERE, 4);
        checkCost(level, player, branch, "RULLDL", 4, area, failures,
                "the prepared symbol survives further strokes and casts with exactly enough charge");
        Infusions.clear(player);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, branch);
        player.setGameMode(GameType.CREATIVE);
        checkCost(level, player, branch, "LDRRU", 0, area, failures, "creative casts from the offhand without an infusion");
        player.setGameMode(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
    }

    private static void checkCost(ServerLevel level, TestPlayer player, ItemStack branch, String glyph, int cost,
            AABB area, List<String> failures, String message) {
        int before = Infusions.charges(player);
        boolean cast = draw(level, player, branch, glyph);
        var spells = level.getEntitiesOfClass(ThrownBrew.class, area, entity -> entity.getOwner() == player);
        check(failures, cast && player.harp == 1 && player.snare == 0
                && spells.size() == 1 && Infusions.charges(player) == before - cost, message);
        spells.forEach(ThrownBrew::discard);
    }

    private static void altar(ServerLevel level, TestPlayer player, BlockPos pos, List<String> failures) {
        if (!level.isEmptyBlock(pos) || !level.isEmptyBlock(pos.above())) {
            failures.add("altar placement requires an empty test area");
            return;
        }
        ItemStack branch = new ItemStack(WitcheryItems.ALL.get("mysticbranch").get());
        player.setItemInHand(InteractionHand.MAIN_HAND, branch);
        try {
            level.setBlockAndUpdate(pos, WitcheryBlocks.ALL.get("altar").get().defaultBlockState());
            var side = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
            check(failures, !branch.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, side)).consumesAction()
                    && branch.getCount() == 1 && level.isEmptyBlock(pos.above()), "clicking an altar side leaves the branch in hand");
            var top = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false);
            check(failures, branch.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, top)).consumesAction()
                    && branch.isEmpty() && level.getBlockEntity(pos.above()) instanceof PlacedItemBlockEntity placed
                    && placed.getStack().is(WitcheryItems.ALL.get("mysticbranch").get()),
                    "clicking the altar top transfers exactly one branch to the altar");
        } finally {
            level.removeBlock(pos.above(), false);
            level.removeBlock(pos, false);
        }
    }

    private static boolean draw(ServerLevel level, TestPlayer player, ItemStack branch, String glyph) {
        player.lastMessage = null;
        player.harp = 0;
        player.snare = 0;
        player.setXRot(0);
        player.setYRot(176);
        InteractionHand hand = player.getOffhandItem() == branch ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        branch.getItem().use(level, player, hand);
        for (int i = 0; i < glyph.length(); i++) {
            switch (glyph.charAt(i)) {
                case 'U' -> player.setXRot(player.getXRot() - 9);
                case 'D' -> player.setXRot(player.getXRot() + 9);
                case 'L' -> player.setYRot(player.getYRot() - 9);
                case 'R' -> {
                    player.setYRot(Mth.wrapDegrees(player.getYRot() + 3));
                    branch.getItem().onUseTick(level, player, branch, 36000 - i);
                    player.setYRot(Mth.wrapDegrees(player.getYRot() + 4));
                }
                default -> throw new IllegalArgumentException(glyph);
            }
            branch.getItem().onUseTick(level, player, branch, 36000 - i);
        }
        boolean cast = branch.getItem().releaseUsing(branch, level, player, 36000 - glyph.length());
        player.stopUsingItem();
        return cast;
    }

    private static final class TestPlayer extends FakePlayer {
        private Component lastMessage;
        private int harp;
        private int snare;

        private TestPlayer(ServerLevel level) {
            super(level, new GameProfile(UUID.randomUUID(), "WitcheryUrnTest"));
        }

        @Override
        public void sendSystemMessage(Component message, boolean overlay) {
            if (overlay) {
                lastMessage = message;
            }
        }

        private boolean saw(String key) {
            return lastMessage != null && lastMessage.getContents() instanceof TranslatableContents contents
                    && contents.getKey().equals(key);
        }

        private void recordSound(PlayLevelSoundEvent.AtPosition event) {
            if (event.getLevel() != level() || event.getPosition().distanceToSqr(Vec3.atCenterOf(blockPosition())) > 1) {
                return;
            }
            if (SoundEvents.NOTE_BLOCK_HARP.equals(event.getSound())) {
                harp++;
            } else if (SoundEvents.NOTE_BLOCK_SNARE.equals(event.getSound())) {
                snare++;
            }
        }
    }

    private static ItemStack brew(String effect, boolean splash) {
        ItemStack stack = new ItemStack(WitcheryItems.ALL.get("brewbottle").get());
        stack.set(WitcheryComponents.BREW.get(), new BrewData(splash ? List.of("minecraft:gunpowder", "minecraft:nether_wart", effect)
                : List.of("minecraft:nether_wart", effect), 0xabcdef));
        return stack;
    }

    private static ItemStack urn() {
        return new ItemStack(WitcheryItems.ALL.get("leonardsurn").get());
    }

    private static ItemStack craft(ServerLevel level, ItemStack first, ItemStack second) {
        var input = CraftingInput.of(2, 1, List.of(first, second));
        return level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level)
                .map(recipe -> recipe.value().assemble(input)).orElse(ItemStack.EMPTY);
    }

    private static void store(ItemStack urn, int slot, ItemStack brew) {
        var contents = LeonardsUrnItem.contents(urn);
        contents.set(slot, brew.copy());
        LeonardsUrnItem.store(urn, contents);
    }

    private static void check(List<String> failures, boolean passed, String message) {
        if (!passed) failures.add(message);
    }
}
