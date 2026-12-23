package com.witcheryport.item;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.block.entity.PoppetShelfBlockEntity;
import com.witcheryport.poppet.Poppets;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryComponents.BoundEntity;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.RiteRegistry;
import com.witcheryport.ritual.RitualStep;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RepairItemRecipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

/**
 * {@code /witchery poppet selftest}: block 4 of the port, the poppets. Checks the poppet items and their data (types,
 * rarity, durability, the bound creatures in the name and tooltip, spending a poppet) and the taglock lookup.
 */
public final class PoppetSelfTest {
    private PoppetSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos base = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 20);
        if (!level.hasChunkAt(base)) {
            source.sendFailure(Component.literal("Poppet self-test needs the chunk at " + base.getX() + " " + base.getZ() + " loaded"));
            return 1;
        }
        net.minecraft.world.entity.Mob taglockPig = spawnPig(level, base);
        net.minecraft.world.entity.Mob magicPig = spawnPig(level, base.offset(4, 0, 0));
        net.minecraft.world.entity.Mob ritePig = spawnPig(level, base.offset(8, 0, 0));
        if (taglockPig == null || magicPig == null || ritePig == null) {
            if (taglockPig != null) taglockPig.discard();
            if (magicPig != null) magicPig.discard();
            if (ritePig != null) ritePig.discard();
            source.sendFailure(Component.literal("Poppet self-test could not add its test pigs"));
            return 1;
        }
        source.sendSuccess(() -> Component.literal("Poppet self-test scheduled"), false);
        source.getServer().schedule(source.getServer().wrapRunnable(() -> runDeferred(source, level, taglockPig, magicPig, ritePig)));
        return 0;
    }

    private static void runDeferred(CommandSourceStack source, ServerLevel level, net.minecraft.world.entity.Mob taglockPig,
            net.minecraft.world.entity.Mob magicPig, net.minecraft.world.entity.Mob ritePig) {
        List<String> failures = new ArrayList<>();
        try {
            items(failures);
            names(failures);
            spending(failures);
            repair(level, failures);
            taglocks(source, level, failures, taglockPig);
            search(source, level, failures);
            protection(level, failures);
            binding(level, failures);
            blackMagic(source, level, failures, magicPig);
            rites(source, level, failures, ritePig);
            enhancement(source, level, failures);
            shelf(source, level, failures);
            compass(source, level, failures);
            farShelf(source, level, failures);
        } catch (Exception e) {
            failures.add("exception " + e);
            com.witcheryport.Witchery.LOGGER.error("Poppet self-test crashed", e);
        } finally {
            if (!taglockPig.isRemoved()) taglockPig.discard();
            if (!magicPig.isRemoved()) magicPig.discard();
            if (!ritePig.isRemoved()) ritePig.discard();
        }
        String summary = failures.isEmpty() ? "Poppet self-test: all checks passed" : "Poppet self-test FAILED: " + String.join("; ", failures);
        com.witcheryport.Witchery.LOGGER.info(summary);
        source.sendSuccess(() -> Component.literal(summary), true);
    }

    private static ItemStack stack(PoppetItem.Type type) {
        return new ItemStack(WitcheryItems.ALL.get(type.id).get());
    }

    private static void items(List<String> failures) {
        for (PoppetItem.Type type : PoppetItem.Type.values()) {
            var holder = WitcheryItems.ALL.get(type.id);
            if (holder == null || !(holder.get() instanceof PoppetItem poppet) || poppet.getType() != type) {
                failures.add(type.id + " is not a PoppetItem of its type");
                continue;
            }
            ItemStack stack = stack(type);
            check(failures, stack.getMaxStackSize() == 1, type.id + " stacks to " + stack.getMaxStackSize());
            check(failures, stack.getRarity() == type.rarity, type.id + " rarity " + stack.getRarity());
            check(failures, stack.isDamageableItem() == type.hasDurability(), type.id + " durability " + stack.isDamageableItem());
            if (type.hasDurability()) {
                check(failures, stack.getMaxDamage() == PoppetItem.MAX_DAMAGE, type.id + " max damage " + stack.getMaxDamage());
            }
        }
        check(failures, PoppetItem.Type.DEATH.destroyOnUse && !PoppetItem.Type.VOODOO.destroyOnUse, "destroy-on-use flags");
        check(failures, PoppetItem.typeOf(new ItemStack(net.minecraft.world.item.Items.STICK)) == null, "a stick has a poppet type");
    }

    private static void names(List<String> failures) {
        ItemStack voodoo = stack(PoppetItem.Type.VOODOO);
        String plain = voodoo.getHoverName().getString();
        check(failures, tooltipKey(voodoo, false).equals("witchery.taglock.unbound"), "unbound tooltip " + tooltipKey(voodoo, false));
        Taglocks.set(voodoo, 1, new BoundEntity(UUID.randomUUID(), "Steve"));
        check(failures, voodoo.getHoverName().getString().equals(plain + " (Steve)"), "bound name '" + voodoo.getHoverName().getString() + "'");
        check(failures, tooltipKey(voodoo, false).equals("witchery.taglock.boundto"), "bound tooltip " + tooltipKey(voodoo, false));

        ItemStack vampiric = stack(PoppetItem.Type.VAMPIRIC);
        String vampPlain = vampiric.getHoverName().getString();
        Taglocks.set(vampiric, 2, new BoundEntity(UUID.randomUUID(), "Pig"));
        check(failures, vampiric.getHoverName().getString().equals(vampPlain + " (?? -> Pig)"), "vampiric name '" + vampiric.getHoverName().getString() + "'");
        Taglocks.set(vampiric, 1, new BoundEntity(UUID.randomUUID(), "Alex"));
        check(failures, vampiric.getHoverName().getString().equals(vampPlain + " (Alex -> Pig)"), "vampiric name '" + vampiric.getHoverName().getString() + "'");
        Object[] args = ((TranslatableContents) PoppetItem.bindingLine(vampiric, true).getContents()).getArgs();
        check(failures, args.length == 1 && "Alex -> Pig".equals(String.valueOf(args[0])), "vampiric tooltip args");
        Taglocks.set(vampiric, 2, null);
        check(failures, !Taglocks.has(vampiric, 2) && Taglocks.has(vampiric, 1), "clearing the second taglock");
    }

    private static String tooltipKey(ItemStack stack, boolean two) {
        return ((TranslatableContents) PoppetItem.bindingLine(stack, two).getContents()).getKey();
    }

    private static void spending(List<String> failures) {
        ItemStack death = stack(PoppetItem.Type.DEATH);
        check(failures, PoppetItem.spend(death, 1000) && death.isEmpty(), "a death poppet is not used up whole");
        ItemStack anti = stack(PoppetItem.Type.ANTI_VOODOO);
        check(failures, !PoppetItem.spend(anti, 350) && anti.getDamageValue() == 350 && anti.getCount() == 1, "anti-voodoo after 350: " + anti.getDamageValue());
        PoppetItem.spend(anti, 350);
        check(failures, anti.getDamageValue() == 700, "anti-voodoo after 700: " + anti.getDamageValue());
        check(failures, PoppetItem.spend(anti, 350) && anti.isEmpty(), "anti-voodoo does not break at 1000");
        ItemStack plain = stack(PoppetItem.Type.UNBOUND);
        check(failures, PoppetItem.spend(plain, 10) && plain.isEmpty(), "spending a plain poppet");
        check(failures, !PoppetItem.spend(new ItemStack(net.minecraft.world.item.Items.STICK), 10), "spending a stick");
    }

    /** Two worn poppets must not be combined in the crafting grid: the vanilla repair would drop their taglocks. */
    private static void repair(ServerLevel level, List<String> failures) {
        ItemStack a = stack(PoppetItem.Type.VOODOO);
        ItemStack b = stack(PoppetItem.Type.VOODOO);
        a.setDamageValue(500);
        b.setDamageValue(500);
        check(failures, !RepairItemRecipe.INSTANCE.matches(CraftingInput.of(2, 1, List.of(a, b)), level), "two voodoo poppets combine in the grid");
    }

    private static void taglocks(CommandSourceStack source, ServerLevel level, List<String> failures, net.minecraft.world.entity.Mob pig) {
        BlockPos pos = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 10);
        check(failures, Taglocks.find(level.getServer(), UUID.randomUUID()) == null, "a random UUID is found");
        check(failures, Taglocks.find(level.getServer(), (UUID) null) == null, "a null UUID is found");
        if (!level.hasChunkAt(pos)) {
            failures.add("taglock check needs the chunk at " + pos.getX() + " " + pos.getZ() + " loaded");
            return;
        }
        pig.setNoAi(true);
        ItemStack poppet = stack(PoppetItem.Type.VOODOO);
        Taglocks.set(poppet, 1, new BoundEntity(pig.getUUID(), pig.getName().getString()));
        check(failures, Taglocks.find(level.getServer(), poppet, 1) == pig, "the bound pig is not found");
        check(failures, Taglocks.isBoundTo(poppet, pig, 1) && !Taglocks.isBoundTo(poppet, pig, 2), "isBoundTo");
        check(failures, Taglocks.find(level.getServer(), poppet, 2) == null, "an empty second taglock finds something");
    }

    private static final com.mojang.authlib.GameProfile OWNER = new com.mojang.authlib.GameProfile(
            UUID.fromString("5f0b1c2e-7a43-4c1d-9e1a-77c0a3e5f004"), "[WitcheryPoppetTest]");

    private static ItemStack bound(PoppetItem.Type type, net.minecraft.world.entity.Entity owner) {
        ItemStack stack = stack(type);
        Taglocks.set(stack, 1, new BoundEntity(owner.getUUID(), owner.getName().getString()));
        return stack;
    }

    /** Step 3: the search in the inventory and on shelves in two dimensions, binding, hunter clothes, boosted poppets. */
    private static void search(CommandSourceStack source, ServerLevel level, List<String> failures) {
        net.neoforged.neoforge.common.util.FakePlayer player = new net.neoforged.neoforge.common.util.FakePlayer(level, OWNER);
        var inv = player.getInventory();
        PoppetItem.Type death = PoppetItem.Type.DEATH;

        check(failures, com.witcheryport.poppet.Poppets.find(death, player, 1000) == null, "found a poppet with nothing anywhere");
        inv.setItem(3, stack(death));
        check(failures, com.witcheryport.poppet.Poppets.find(death, player, 1000) == null, "an unbound poppet counts");
        inv.setItem(3, bound(death, player));
        ItemStack found = com.witcheryport.poppet.Poppets.find(death, player, 1000);
        check(failures, found != null && is(found, death) && inv.getItem(3).isEmpty(), "the bound death poppet in the inventory is not found and spent");

        inv.setItem(5, bound(PoppetItem.Type.ANTI_VOODOO, player));
        found = com.witcheryport.poppet.Poppets.find(PoppetItem.Type.ANTI_VOODOO, player, 350);
        check(failures, found == inv.getItem(5) && inv.getItem(5).getDamageValue() == 350, "anti-voodoo in the inventory does not wear by 350");
        check(failures, com.witcheryport.poppet.Poppets.find(PoppetItem.Type.ANTI_VOODOO, player, 350, false, true) == null,
                "a boosted-only search finds a poppet without a fetish");
        inv.setItem(5, ItemStack.EMPTY);

        inv.setItem(6, bound(PoppetItem.Type.VAMPIRIC, player));
        check(failures, com.witcheryport.poppet.Poppets.find(PoppetItem.Type.VAMPIRIC, player, 66, true, false) == null, "a vampiric poppet without a second taglock counts");
        Taglocks.set(inv.getItem(6), 2, new BoundEntity(UUID.randomUUID(), "Pig"));
        check(failures, com.witcheryport.poppet.Poppets.find(PoppetItem.Type.VAMPIRIC, player, 66, true, false) != null
                && inv.getItem(6).getDamageValue() == 66, "the vampiric poppet with two taglocks is not found or not worn by 66");
        inv.setItem(6, ItemStack.EMPTY);

        // hunter clothes stop every poppet of the wearer
        inv.setItem(7, bound(death, player));
        String[] clothes = {"hunterhat", "huntercoat", "hunterlegs", "hunterboots"};
        net.minecraft.world.entity.EquipmentSlot[] slots = {net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET};
        for (int i = 0; i < 4; i++) {
            player.setItemSlot(slots[i], new ItemStack(WitcheryItems.ALL.get(clothes[i]).get()));
        }
        check(failures, com.witcheryport.poppet.Poppets.isFullHunterSetWorn(player, false) && !com.witcheryport.poppet.Poppets.isFullHunterSetWorn(player, true),
                "hunter set detection");
        player.setItemSlot(slots[1], new ItemStack(WitcheryItems.ALL.get("huntercoatsilvered").get()));
        player.setItemSlot(slots[3], new ItemStack(WitcheryItems.ALL.get("hunterbootsgarlicked").get()));
        player.getRandom().setSeed(781215L);
        int attempts = 8192;
        int protectedCurses = 0;
        int protectedMagic = 0;
        for (int attempt = 0; attempt < attempts; attempt++) {
            if (com.witcheryport.poppet.Poppets.hunterCurseProtection(player)) {
                protectedCurses++;
            }
            if (com.witcheryport.poppet.Poppets.hunterMagicProtection(player)) {
                protectedMagic++;
            }
        }
        check(failures, Math.abs((double) protectedCurses / attempts - 0.90) < 0.02,
                "mixed hunter clothes do not stop about 90% of curses (protected " + protectedCurses + "/" + attempts + ")");
        check(failures, Math.abs((double) protectedMagic / attempts - 0.25) < 0.02,
                "mixed hunter clothes do not stop about 25% of magic (protected " + protectedMagic + "/" + attempts + ")");
        check(failures, com.witcheryport.poppet.Poppets.find(death, player, 1000) == null && !inv.getItem(7).isEmpty(), "a poppet works through hunter clothes");
        ItemStack antiVoodoo = bound(PoppetItem.Type.ANTI_VOODOO, player);
        inv.setItem(5, antiVoodoo);
        check(failures, !com.witcheryport.poppet.Poppets.voodooProtection(null, null, player, 1)
                && antiVoodoo.getDamageValue() == 0, "a full mixed set leaves the anti-voodoo poppet untouched");
        player.setItemSlot(slots[3], ItemStack.EMPTY);
        check(failures, !com.witcheryport.poppet.Poppets.hunterCurseProtection(player)
                && !com.witcheryport.poppet.Poppets.hunterMagicProtection(player), "three hunter pieces protect without a full set");
        check(failures, com.witcheryport.poppet.Poppets.find(death, player, 1000) != null, "three hunter pieces do not stop the poppet");
        check(failures, com.witcheryport.poppet.Poppets.voodooProtection(null, null, player, 1)
                && antiVoodoo.getDamageValue() == 350, "removing one hunter piece re-enables the anti-voodoo poppet");
        inv.setItem(5, ItemStack.EMPTY);
        for (var slot : slots) {
            player.setItemSlot(slot, ItemStack.EMPTY);
        }

        // shelves: one in this level, one in the Nether
        BlockPos here = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 12);
        ServerLevel nether = level.getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        BlockPos there = new BlockPos(here.getX(), 120, here.getZ());
        if (!level.hasChunkAt(here)) {
            failures.add("shelf check needs the chunk at " + here.getX() + " " + here.getZ() + " loaded");
            return;
        }
        boolean netherForced = nether != null && nether.setChunkForced(there.getX() >> 4, there.getZ() >> 4, true);
        var shelfBlock = com.witcheryport.registry.WitcheryBlocks.ALL.get("poppetshelf").get().defaultBlockState();
        try {
            level.setBlockAndUpdate(here, shelfBlock);
            if (!(level.getBlockEntity(here) instanceof com.witcheryport.block.entity.PoppetShelfBlockEntity shelf)) {
                failures.add("the poppet shelf has no block entity");
                return;
            }
            check(failures, com.witcheryport.poppet.PoppetShelves.get(level).list().contains(here), "the shelf is not listed");
            check(failures, !shelf.canPlaceItem(0, new ItemStack(net.minecraft.world.item.Items.STICK)) && shelf.canPlaceItem(0, stack(death)), "shelf accepts the wrong items");
            shelf.setItem(4, bound(death, player));
            found = com.witcheryport.poppet.Poppets.find(death, player, 1000);
            check(failures, found != null && shelf.getItem(4).isEmpty(), "the death poppet on the shelf is not found and spent");
            shelf.setItem(4, bound(death, player));
            check(failures, com.witcheryport.poppet.Poppets.find(death, player, 1000, false, true) == null && !shelf.getItem(4).isEmpty(),
                    "a boosted-only search looks on shelves");
            shelf.setItem(4, ItemStack.EMPTY);

            if (nether != null) {
                nether.setBlockAndUpdate(there, shelfBlock);
                if (nether.getBlockEntity(there) instanceof com.witcheryport.block.entity.PoppetShelfBlockEntity netherShelf) {
                    netherShelf.setItem(0, bound(PoppetItem.Type.WATER, player));
                    found = com.witcheryport.poppet.Poppets.find(PoppetItem.Type.WATER, player, 1000);
                    check(failures, found != null && netherShelf.getItem(0).isEmpty(), "the poppet on a Nether shelf is not found");
                    check(failures, com.witcheryport.poppet.Poppets.shelvesCount(nether), "Nether shelves do not count");
                } else {
                    failures.add("the Nether shelf has no block entity");
                }
                nether.setBlockAndUpdate(there, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                check(failures, !com.witcheryport.poppet.PoppetShelves.get(nether).list().contains(there), "a removed Nether shelf stays listed");
            }
        } finally {
            level.setBlockAndUpdate(here, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            if (netherForced) {
                nether.setChunkForced(there.getX() >> 4, there.getZ() >> 4, false);
            }
        }
        check(failures, !com.witcheryport.poppet.PoppetShelves.get(level).list().contains(here), "a removed shelf stays listed");
    }

    /** Step 4: real blows through the damage pipeline (LivingDamageEvent.Pre/Post) against a fake player. */
    private static void protection(ServerLevel level, List<String> failures) {
        net.neoforged.neoforge.common.util.FakePlayer player = new net.neoforged.neoforge.common.util.FakePlayer(level, OWNER);
        // a fake player is made invulnerable, and a server player is until its client reports the world loaded
        player.setInvulnerable(false);
        player.connection.markClientLoaded();
        var inv = player.getInventory();
        var sources = level.damageSources();

        // earth: stops a lethal fall, no healing
        blow(player, 20.0F, PoppetItem.Type.EARTH, sources.fall(), 100.0F);
        check(failures, player.getHealth() == 20.0F && inv.getItem(0).isEmpty(), "earth poppet vs fall: health " + player.getHealth());
        // suffocating in a wall also counts as earth
        blow(player, 6.0F, PoppetItem.Type.EARTH, sources.inWall(), 100.0F);
        check(failures, player.getHealth() == 6.0F && inv.getItem(0).isEmpty(), "earth poppet vs suffocation: health " + player.getHealth());
        // water: heals to 10 and gives water breathing
        blow(player, 4.0F, PoppetItem.Type.WATER, sources.drown(), 100.0F);
        check(failures, player.getHealth() == 10.0F && player.hasEffect(net.minecraft.world.effect.MobEffects.WATER_BREATHING) && inv.getItem(0).isEmpty(),
                "water poppet vs drowning: health " + player.getHealth());
        // fire: also explosions
        blow(player, 4.0F, PoppetItem.Type.FIRE, sources.explosion(null, null), 100.0F);
        check(failures, player.getHealth() == 10.0F && player.hasEffect(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE) && inv.getItem(0).isEmpty(),
                "fire poppet vs explosion: health " + player.getHealth());
        blow(player, 4.0F, PoppetItem.Type.FIRE, sources.inFire(), 100.0F);
        check(failures, player.getHealth() == 10.0F && inv.getItem(0).isEmpty(), "fire poppet vs fire: health " + player.getHealth());
        // hunger: at two health points already, not only at death
        blow(player, 3.0F, PoppetItem.Type.STARVATION, sources.starve(), 1.0F);
        check(failures, player.getHealth() == 10.0F && player.hasEffect(net.minecraft.world.effect.MobEffects.SATURATION) && inv.getItem(0).isEmpty(),
                "hunger poppet at 2 health: health " + player.getHealth());
        blow(player, 6.0F, PoppetItem.Type.STARVATION, sources.starve(), 1.0F);
        check(failures, player.getHealth() == 5.0F && !inv.getItem(0).isEmpty(), "hunger poppet used above 2 health");
        // the wrong element does not help: a water poppet against fire lets the blow through
        blow(player, 4.0F, PoppetItem.Type.WATER, sources.inFire(), 100.0F);
        check(failures, player.getHealth() <= 0.0F && !inv.getItem(0).isEmpty(), "water poppet stopped fire");
        // death: any lethal blow, when no element poppet is there; the element poppet goes first
        blow(player, 4.0F, PoppetItem.Type.DEATH, sources.generic(), 100.0F);
        check(failures, player.getHealth() == 10.0F && inv.getItem(0).isEmpty(), "death poppet vs generic: health " + player.getHealth());
        blow(player, 4.0F, PoppetItem.Type.DEATH, sources.drown(), 100.0F);
        check(failures, player.getHealth() == 10.0F && player.hasEffect(net.minecraft.world.effect.MobEffects.WATER_BREATHING), "death poppet vs drowning effect");
        blow(player, 4.0F, PoppetItem.Type.DEATH, sources.fall(), 100.0F, PoppetItem.Type.EARTH);
        check(failures, !inv.getItem(0).isEmpty() && inv.getItem(1).isEmpty() && player.getHealth() == 4.0F, "earth poppet not used before the death poppet");
        // a blow that does not kill leaves the death poppet alone
        blow(player, 20.0F, PoppetItem.Type.DEATH, sources.generic(), 5.0F);
        check(failures, player.getHealth() == 15.0F && !inv.getItem(0).isEmpty(), "death poppet used on a light blow");
        // /kill is never stopped (deviation)
        blow(player, 20.0F, PoppetItem.Type.DEATH, sources.genericKill(), Float.MAX_VALUE);
        check(failures, player.getHealth() <= 0.0F && !inv.getItem(0).isEmpty(), "death poppet stopped /kill");
        // not in wolf form
        com.witcheryport.werewolf.WerewolfPlayer.setLevel(player, 1);
        com.witcheryport.werewolf.WerewolfPlayer.setForm(player, com.witcheryport.werewolf.WerewolfPlayer.FORM_WOLF);
        blow(player, 4.0F, PoppetItem.Type.DEATH, sources.generic(), 100.0F);
        check(failures, !inv.getItem(0).isEmpty(), "death poppet works in wolf form");
        com.witcheryport.werewolf.WerewolfPlayer.setForm(player, com.witcheryport.werewolf.WerewolfPlayer.FORM_NONE);
        com.witcheryport.werewolf.WerewolfPlayer.setLevel(player, 0);
        inv.clearContent();

        // armour at 90 % wear is mended by an armour poppet after a blow
        // (Inventory.clearContent also takes the armour off, so the chestplate goes on after blow() cleared the inventory)
        ItemStack chest = new ItemStack(net.minecraft.world.item.Items.IRON_CHESTPLATE);
        chest.setDamageValue((int) (chest.getMaxDamage() * 0.9F));
        blowWearing(player, chest, PoppetItem.Type.ARMOR, sources.generic(), 1.0F);
        ItemStack worn = player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
        check(failures, worn.is(net.minecraft.world.item.Items.IRON_CHESTPLATE) && worn.getDamageValue() == 0 && inv.getItem(0).isEmpty(),
                "armour poppet: chestplate damage " + worn.getDamageValue());
        ItemStack light = new ItemStack(net.minecraft.world.item.Items.IRON_CHESTPLATE);
        light.setDamageValue(10);
        blowWearing(player, light, PoppetItem.Type.ARMOR, sources.generic(), 1.0F);
        check(failures, !inv.getItem(0).isEmpty(), "armour poppet used on lightly worn armour");
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, ItemStack.EMPTY);
        inv.clearContent();

        // the held tool at 90 % wear is mended by a tool poppet
        ItemStack pick = new ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE);
        pick.setDamageValue(pick.getMaxDamage() - 5);
        inv.setItem(inv.getSelectedSlot(), pick);
        inv.setItem(20, bound(PoppetItem.Type.TOOL, player));
        com.witcheryport.poppet.PoppetEvents.mendTool(player);
        check(failures, inv.getSelectedItem().getDamageValue() == 0 && inv.getItem(20).isEmpty(), "tool poppet: pickaxe damage " + inv.getSelectedItem().getDamageValue());
        inv.clearContent();
        player.removeAllEffects();
    }

    private static final com.mojang.authlib.GameProfile VICTIM = new com.mojang.authlib.GameProfile(
            UUID.fromString("5f0b1c2e-7a43-4c1d-9e1a-77c0a3e5f005"), "[WitcheryPoppetVictim]");

    private static net.neoforged.neoforge.common.util.FakePlayer vulnerable(ServerLevel level, com.mojang.authlib.GameProfile profile) {
        net.neoforged.neoforge.common.util.FakePlayer player = new net.neoforged.neoforge.common.util.FakePlayer(level, profile);
        player.setInvulnerable(false);
        player.connection.markClientLoaded();
        return player;
    }

    /** Step 5: the voodoo poppet (push, needle, lava, drowning), anti-voodoo protection, the vampiric poppet, black magic. */
    private static void blackMagic(CommandSourceStack source, ServerLevel level, List<String> failures, net.minecraft.world.entity.Mob pig) {
        BlockPos pos = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 20);
        if (!level.hasChunkAt(pos)) {
            failures.add("black magic check needs the chunk at " + pos.getX() + " " + pos.getZ() + " loaded");
            return;
        }
        BlockPos lava = pos.offset(0, 0, -6);
        try {
            pig.setNoAi(true);
            net.neoforged.neoforge.common.util.FakePlayer witch = vulnerable(level, OWNER);
            witch.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() - 3.5, 0.0F, 0.0F);
            ItemStack voodoo = bound(PoppetItem.Type.VOODOO, pig);
            PoppetItem item = (PoppetItem) voodoo.getItem();
            check(failures, item.getUseDuration(voodoo, witch) == 80 && item.getUseAnimation(voodoo) == net.minecraft.world.item.ItemUseAnimation.BOW, "voodoo draws like a bow");
            check(failures, com.witcheryport.entity.WitchHunter.isWitchPlayer(witch) == false, "a plain player is a witch");
            witch.getInventory().setItem(0, voodoo);
            check(failures, com.witcheryport.entity.WitchHunter.isWitchPlayer(witch), "a player with a voodoo poppet is no witch");

            // push: drawn two seconds, looking south (+z)
            item.releaseUsing(voodoo, level, witch, 40);
            check(failures, Math.abs(pig.getDeltaMovement().z - 1.8) < 0.01 && voodoo.getDamageValue() == PoppetItem.VOODOO_USE_DAMAGE,
                    "voodoo push: motion " + pig.getDeltaMovement() + ", wear " + voodoo.getDamageValue());
            pig.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);

            // needle: sneaking with a bone needle, half a heart through armour
            witch.setShiftKeyDown(true);
            pig.setHealth(10.0F);
            pig.invulnerableTime = 0;
            item.releaseUsing(voodoo, level, witch, 40);
            check(failures, pig.getHealth() == 10.0F, "a prick without a needle hurts");
            witch.getInventory().setItem(5, new ItemStack(WitcheryItems.ALL.get("ingredient_boneneedle").get(), 2));
            item.releaseUsing(voodoo, level, witch, 40);
            check(failures, pig.getHealth() == 9.5F && witch.getInventory().getItem(5).getCount() == 1 && voodoo.getDamageValue() == 2 * PoppetItem.VOODOO_USE_DAMAGE,
                    "voodoo needle: pig health " + pig.getHealth() + ", needles " + witch.getInventory().getItem(5).getCount() + ", wear " + voodoo.getDamageValue());
            check(failures, pig.getLastDamageSource() != null && pig.getLastDamageSource().is(PoppetItem.POPPET_DAMAGE)
                    && pig.getLastDamageSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_ARMOR), "the prick is not poppet magic through armour");
            witch.setShiftKeyDown(false);

            // drowning: the holder drowns, the creature too
            pig.setHealth(10.0F);
            pig.invulnerableTime = 0;
            pig.igniteForSeconds(5.0F);
            PoppetItem.drown(level, voodoo, witch);
            check(failures, pig.getHealth() == 9.0F && pig.getRemainingFireTicks() <= 0, "voodoo drowning: pig health " + pig.getHealth());

            // lava: looking down at lava sets the creature on fire and burns the poppet
            level.setBlockAndUpdate(lava, net.minecraft.world.level.block.Blocks.LAVA.defaultBlockState());
            witch.snapTo(lava.getX() + 0.5, lava.getY() + 2, lava.getZ() + 0.5, 0.0F, 90.0F);
            item.releaseUsing(voodoo, level, witch, 40);
            check(failures, pig.getRemainingFireTicks() > 0 && voodoo.isEmpty(), "voodoo lava: fire " + pig.getRemainingFireTicks() + ", poppet left " + voodoo.getCount());
            level.setBlockAndUpdate(lava, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            pig.clearFire();

            // the vampiric poppet passes the player's blows to the pig
            net.neoforged.neoforge.common.util.FakePlayer owner = vulnerable(level, VICTIM);
            ItemStack vampiric = bound(PoppetItem.Type.VAMPIRIC, owner);
            Taglocks.set(vampiric, 2, new BoundEntity(pig.getUUID(), "Pig"));
            owner.getInventory().setItem(0, vampiric);
            pig.setHealth(10.0F);
            pig.invulnerableTime = 0;
            owner.hurtServer(level, level.damageSources().generic(), 4.0F);
            check(failures, owner.getHealth() == 20.0F && pig.getHealth() == 6.0F && vampiric.getDamageValue() == com.witcheryport.poppet.PoppetEvents.VAMPIRIC_DAMAGE,
                    "vampiric: owner " + owner.getHealth() + ", pig " + pig.getHealth() + ", wear " + vampiric.getDamageValue());
            check(failures, com.witcheryport.entity.WitchHunter.isWitchPlayer(owner), "a player with a vampiric poppet is no witch");
            pig.setHealth(10.0F);
            pig.invulnerableTime = 0;
            owner.invulnerableTime = 0;
            owner.hurtServer(level, level.damageSources().generic(), 30.0F);
            check(failures, owner.getHealth() == 20.0F && !pig.isAlive() && !Taglocks.has(vampiric, 2), "vampiric: a creature takes 15 at most and dies off the poppet");
            owner.invulnerableTime = 0;
            owner.hurtServer(level, level.damageSources().generic(), 4.0F);
            check(failures, owner.getHealth() == 16.0F, "vampiric poppet without a victim passes blows on");

            // anti-voodoo: lightning strikes the witch in the command's ticking chunk
            witch.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0F, 0.0F);
            ItemStack attack = bound(PoppetItem.Type.VOODOO, owner);
            owner.getInventory().clearContent();
            check(failures, !com.witcheryport.poppet.Poppets.voodooProtection(witch, attack, owner, 1) && attack.getDamageValue() == 0, "protection without an anti-voodoo poppet");
            owner.getInventory().setItem(3, bound(PoppetItem.Type.ANTI_VOODOO, owner));
            check(failures, com.witcheryport.poppet.Poppets.voodooProtection(witch, attack, owner, 1) && attack.getDamageValue() == 350
                    && owner.getInventory().getItem(3).getDamageValue() == 350, "anti-voodoo protection strength 1");
            check(failures, !level.getEntitiesOfClass(net.minecraft.world.entity.LightningBolt.class, witch.getBoundingBox().inflate(4)).isEmpty(), "no lightning at the witch");
            owner.getInventory().setItem(3, bound(PoppetItem.Type.ANTI_VOODOO, owner));
            check(failures, com.witcheryport.poppet.Poppets.voodooProtection(witch, null, owner, 3) && owner.getInventory().getItem(3).isEmpty(), "strength 3 with a fresh anti-voodoo poppet");
            ItemStack worn = bound(PoppetItem.Type.ANTI_VOODOO, owner);
            worn.setDamageValue(700);
            owner.getInventory().setItem(3, worn);
            check(failures, !com.witcheryport.poppet.Poppets.voodooProtection(witch, null, owner, 3), "strength 3 passed with one use left");
            owner.getInventory().setItem(3, bound(PoppetItem.Type.ANTI_VOODOO, owner));
            check(failures, !com.witcheryport.poppet.Poppets.voodooProtection(witch, null, pig, 1), "a creature has anti-voodoo protection");

            // black magic marks the player for the witch hunters one time in ten
            net.neoforged.neoforge.common.util.FakePlayer marked = vulnerable(level, VICTIM);
            for (int i = 0; i < 200 && !marked.getData(com.witcheryport.entity.WitchHunter.HUNTER_TRIGGER).isPending(); i++) {
                com.witcheryport.entity.WitchHunter.blackMagicPerformed(marked);
            }
            check(failures, marked.getData(com.witcheryport.entity.WitchHunter.HUNTER_TRIGGER).isPending(), "black magic never marks the player");
        } finally {
            level.setBlockAndUpdate(lava, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            for (var stray : level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, new net.minecraft.world.phys.AABB(pos).inflate(48),
                    e -> e instanceof net.minecraft.world.entity.item.ItemEntity || e instanceof net.minecraft.world.entity.ExperienceOrb
                            || e instanceof net.minecraft.world.entity.LightningBolt)) {
                stray.discard();
            }
        }
    }

    /** Add test mobs directly to the level so they are immediately discoverable by UUID in the same command tick. */
    private static net.minecraft.world.entity.Mob spawnPig(ServerLevel level, BlockPos pos) {
        net.minecraft.world.entity.Mob pig = net.minecraft.world.entity.EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
        if (pig == null) {
            return null;
        }
        // The test runs without a nearby real player. Keep fixtures alive and stationary between command scheduling
        // and the deferred checks, so ordinary mob despawn/physics cannot invalidate UUID-bound poppet tests.
        pig.setNoAi(true);
        pig.setNoGravity(true);
        pig.setPersistenceRequired();
        pig.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        return level.addFreshEntity(pig) ? pig : null;
    }

    /** Step 6: anti-voodoo protection strengths of the rites and the curse of the corrupt poppet (rite 56). */
    private static void rites(CommandSourceStack source, ServerLevel level, List<String> failures, net.minecraft.world.entity.Mob pig) {
        BlockPos pos = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 20);
        if (!level.hasChunkAt(pos)) {
            failures.add("rite check needs the chunk at " + pos.getX() + " " + pos.getZ() + " loaded");
            return;
        }
        try {
            net.neoforged.neoforge.common.util.FakePlayer witch = vulnerable(level, OWNER);
            witch.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0F, 0.0F);
            net.neoforged.neoforge.common.util.FakePlayer victim = vulnerable(level, VICTIM);
            net.minecraft.world.entity.player.Inventory inv = victim.getInventory();
            check(failures, com.witcheryport.ritual.rite.CurseCreatureRite.voodooStrength(0) == 1
                    && com.witcheryport.ritual.rite.CurseCreatureRite.voodooStrength(1) == 3
                    && com.witcheryport.ritual.rite.WolfCurseRite.VOODOO_STRENGTH == 3
                    && com.witcheryport.ritual.rite.BlightRite.VOODOO_STRENGTH == 6, "rite protection strengths");

            // blight and blindness need six protections: one fresh poppet gives three, two give six
            inv.clearContent();
            inv.setItem(0, bound(PoppetItem.Type.ANTI_VOODOO, victim));
            check(failures, !com.witcheryport.poppet.Poppets.voodooProtection(null, null, victim, 6) && inv.getItem(0).isEmpty(),
                    "one anti-voodoo poppet stops a strength 6 rite");
            inv.setItem(0, bound(PoppetItem.Type.ANTI_VOODOO, victim));
            inv.setItem(1, bound(PoppetItem.Type.ANTI_VOODOO, victim));
            check(failures, com.witcheryport.poppet.Poppets.voodooProtection(null, null, victim, 6) && inv.getItem(0).isEmpty() && inv.getItem(1).isEmpty(),
                    "two anti-voodoo poppets do not stop a strength 6 rite");

            // The teleport rite only accepts a carried poppet with an enhancing fetish nearby.
            inv.setItem(0, bound(PoppetItem.Type.ANTI_VOODOO, victim));
            check(failures, !com.witcheryport.poppet.Poppets.voodooProtection(witch, null, victim, true, true) && inv.getItem(0).getDamageValue() == 0,
                    "an unboosted anti-voodoo poppet stops the teleport rite");

            // rite 56: up to ten anti-voodoo poppets of the victim are destroyed
            inv.clearContent();
            for (int slot = 0; slot < 12; slot++) {
                inv.setItem(slot, bound(PoppetItem.Type.ANTI_VOODOO, victim));
            }
            inv.setItem(12, bound(PoppetItem.Type.ANTI_VOODOO, witch));
            int destroyed = com.witcheryport.ritual.rite.LateRites.CursePoppets.corrupt(witch, victim);
            int left = 0;
            for (int slot = 0; slot < inv.getContainerSize(); slot++) {
                left += PoppetItem.is(inv.getItem(slot), PoppetItem.Type.ANTI_VOODOO) ? 1 : 0;
            }
            check(failures, destroyed == 10 && left == 3 && Taglocks.isBoundTo(inv.getItem(12), witch, 1),
                    "rite 56 destroyed " + destroyed + ", left " + left);
            check(failures, com.witcheryport.ritual.rite.LateRites.CursePoppets.corrupt(witch, pig) == 0, "rite 56 on a creature");

            // a poppet protection poppet stops rite 56 and lightning strikes the caster
            inv.clearContent();
            inv.setItem(0, bound(PoppetItem.Type.ANTI_VOODOO, victim));
            inv.setItem(1, bound(PoppetItem.Type.POPPET_PROTECTION, victim));
            check(failures, com.witcheryport.ritual.rite.LateRites.CursePoppets.corrupt(witch, victim) == -1
                    && inv.getItem(1).getDamageValue() == com.witcheryport.poppet.Poppets.VOODOO_PROTECTION_DAMAGE && inv.getItem(0).getDamageValue() == 0,
                    "a poppet protection poppet does not stop rite 56");
            check(failures, !level.getEntitiesOfClass(net.minecraft.world.entity.LightningBolt.class, witch.getBoundingBox().inflate(4)).isEmpty(),
                    "no lightning at the rite 56 caster");
            inv.clearContent();
            check(failures, com.witcheryport.ritual.rite.LateRites.CursePoppets.corrupt(witch, victim) == 0, "rite 56 on a victim without poppets");
        } finally {
            for (var bolt : level.getEntitiesOfClass(net.minecraft.world.entity.LightningBolt.class, new net.minecraft.world.phys.AABB(pos).inflate(16))) {
                bolt.discard();
            }
        }
    }

    private static void enhancement(CommandSourceStack source, ServerLevel level, List<String> failures) {
        ServerLevel other = level.getServer().getLevel(level.dimension() == Level.NETHER ? Level.OVERWORLD : Level.NETHER);
        int top = other == null ? level.getMaxY() : Math.min(level.getMaxY(), other.getMaxY());
        BlockPos fetishPos = BlockPos.containing(source.getPosition()).atY(top - 24).east(12);
        BlockPos shelfPos = fetishPos.south(2);
        BlockPos circle = fetishPos.west(8);
        if (!level.hasChunkAt(fetishPos) || !level.hasChunkAt(circle) || !level.isEmptyBlock(fetishPos) || !level.isEmptyBlock(shelfPos)) {
            failures.add("enhancement needs loaded, empty test space");
            return;
        }
        FakePlayer victim = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "WitcheryBoosted")) {
            @Override
            public ServerPlayer teleport(TeleportTransition transition) {
                var result = super.teleport(transition);
                // The fake connection skips the position update sent to a real client.
                if (result != null && transition.newLevel() == level()) snapTo(transition.position());
                return result;
            }
        };
        victim.connection.markClientLoaded();
        Vec3 center = Vec3.atCenterOf(fetishPos);
        Vec3 boundary = center.add(16, 0, 0);
        Vec3 outside = center.add(16.125, 0, 0);
        victim.snapTo(boundary);
        level.addNewPlayer(victim);
        try {
            var fetishBlock = WitcheryBlocks.ALL.get("scarecrow").get();
            level.setBlockAndUpdate(fetishPos, fetishBlock.defaultBlockState());
            ItemStack fetish = new ItemStack(fetishBlock);
            fetish.set(WitcheryComponents.SPIRIT_EFFECT.get(), 3);
            var tile = level.getBlockEntity(fetishPos);
            tile.applyComponentsFromItemStack(fetish);
            check(failures, !Poppets.isEnhanced(victim), "a screamer does not enhance poppets");
            fetish.set(WitcheryComponents.SPIRIT_EFFECT.get(), 1);
            tile.applyComponentsFromItemStack(fetish);
            check(failures, Poppets.isEnhanced(victim), "the enhancement includes exactly 16 blocks across a chunk boundary");
            victim.snapTo(center.add(12, 0, 12));
            check(failures, !Poppets.isEnhanced(victim), "the corner of the 16-block box is outside the sphere");
            victim.snapTo(center.add(0, 16.125, 0));
            check(failures, !Poppets.isEnhanced(victim), "vertical distance counts toward the limit");

            var inv = victim.getInventory();
            ItemStack held = bound(PoppetItem.Type.ANTI_VOODOO, victim);
            inv.setItem(0, held);
            victim.snapTo(boundary);
            check(failures, Poppets.voodooProtection(null, null, victim, 6) && held.getDamageValue() == 350,
                    "an enhanced poppet turns away strength six with one use");
            check(failures, teleportRite(level, circle, victim) == RitualStep.Result.ABORTED_REFUND
                    && victim.position().equals(boundary) && held.getDamageValue() == 700,
                    "rite 6 refunds its offerings, keeps the protected target in place and wears one carried poppet");
            victim.snapTo(outside);
            check(failures, teleportRite(level, circle, victim) == RitualStep.Result.COMPLETED
                    && victim.position().equals(Vec3.atBottomCenterOf(circle.above())) && held.getDamageValue() == 700,
                    "rite 6 teleports from just outside the zone without spending a poppet");
            victim.snapTo(outside);
            check(failures, !Poppets.voodooProtection(null, null, victim, 6) && inv.getItem(0).isEmpty(),
                    "outside the zone one remaining use cannot stop strength six");

            victim.snapTo(boundary);
            level.setBlockAndUpdate(shelfPos, WitcheryBlocks.ALL.get("poppetshelf").get().defaultBlockState());
            var shelf = (PoppetShelfBlockEntity) level.getBlockEntity(shelfPos);
            ItemStack shelved = bound(PoppetItem.Type.ANTI_VOODOO, victim);
            shelf.setItem(0, shelved);
            check(failures, teleportRite(level, circle, victim) == RitualStep.Result.COMPLETED && shelved.getDamageValue() == 0,
                    "boosted-only teleport protection still disregards shelves");
            victim.snapTo(boundary);
            check(failures, Poppets.voodooProtection(null, null, victim, 6) && shelved.getDamageValue() == 350,
                    "ordinary strength-six protection can take one use from a shelf when the target is enhanced");
            shelf.setItem(0, ItemStack.EMPTY);

            if (other != null) {
                FakePlayer elsewhere = new FakePlayer(other, new GameProfile(UUID.randomUUID(), "WitcheryElsewhere"));
                elsewhere.snapTo(boundary);
                ItemStack otherPoppet = bound(PoppetItem.Type.ANTI_VOODOO, elsewhere);
                elsewhere.getInventory().setItem(0, otherPoppet);
                check(failures, !Poppets.voodooProtection(null, null, elsewhere, false, true) && otherPoppet.getDamageValue() == 0,
                        "matching coordinates in another dimension provide no boost");
                elsewhere.discard();
            }
            level.setBlockAndUpdate(fetishPos, Blocks.AIR.defaultBlockState());
            ItemStack afterRemoval = bound(PoppetItem.Type.ANTI_VOODOO, victim);
            inv.setItem(0, afterRemoval);
            check(failures, teleportRite(level, circle, victim) == RitualStep.Result.COMPLETED && afterRemoval.getDamageValue() == 0,
                    "removing the fetish immediately restores unboosted teleport behaviour");
        } finally {
            level.setBlock(fetishPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
            level.setBlock(shelfPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
            level.removePlayerImmediately(victim, Entity.RemovalReason.DISCARDED);
        }
    }

    private static RitualStep.Result teleportRite(ServerLevel level, BlockPos circle, FakePlayer victim) {
        var rite = RiteRegistry.all().stream().filter(ritual -> ritual.id() == 6).findFirst().orElseThrow();
        var steps = rite.createSteps(new AABB(circle).inflate(3));
        var active = new ActiveRitual(rite, steps, null, 0);
        ItemStack taglock = kit(new BoundEntity(victim.getUUID(), victim.getGameProfile().name()));
        active.sacrificedItems().add(new RitualStep.SacrificedItem(taglock, circle));
        return steps.getLast().run(level, circle, 20, active);
    }

    /** Whether the shelf ticket of {@code pos} holds its chunk: adding it again fails only when it is already there. */
    private static boolean shelfTicket(ServerLevel level, BlockPos pos) {
        boolean added = com.witcheryport.poppet.PoppetShelfChunks.TICKETS.forceChunk(level, pos, pos.getX() >> 4, pos.getZ() >> 4, true, false);
        if (added) {
            com.witcheryport.poppet.PoppetShelfChunks.release(level, pos);
        }
        return !added;
    }

    /** Step 7: the shelf window takes only poppets, the shelf holds its chunk and sends its poppets to clients. */
    private static void shelf(CommandSourceStack source, ServerLevel level, List<String> failures) {
        BlockPos here = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 12);
        if (!level.hasChunkAt(here)) {
            failures.add("shelf window check needs the chunk at " + here.getX() + " " + here.getZ() + " loaded");
            return;
        }
        var shelfBlock = com.witcheryport.registry.WitcheryBlocks.ALL.get("poppetshelf").get().defaultBlockState();
        try {
            check(failures, !shelfTicket(level, here), "a ticket before the shelf is placed");
            level.setBlockAndUpdate(here, shelfBlock);
            if (!(level.getBlockEntity(here) instanceof com.witcheryport.block.entity.PoppetShelfBlockEntity shelf)) {
                failures.add("the poppet shelf has no block entity");
                return;
            }
            check(failures, shelfTicket(level, here), "the placed shelf does not hold its chunk");

            net.neoforged.neoforge.common.util.FakePlayer player = new net.neoforged.neoforge.common.util.FakePlayer(level, OWNER);
            player.snapTo(here.getX() + 0.5, here.getY() + 1, here.getZ() + 0.5, 0.0F, 0.0F);
            var inv = player.getInventory();
            inv.clearContent();
            com.witcheryport.menu.PoppetShelfMenu menu = (com.witcheryport.menu.PoppetShelfMenu) shelf.createMenu(1, inv, player);
            check(failures, menu != null && menu.stillValid(player), "the shelf window is not valid next to the shelf");
            if (menu != null) {
                ItemStack poppet = stack(PoppetItem.Type.DEATH);
                net.minecraft.world.inventory.Slot slot = menu.getSlot(0);
                check(failures, slot.mayPlace(poppet) && !slot.mayPlace(new ItemStack(net.minecraft.world.item.Items.STICK)) && slot.getMaxStackSize(poppet) == 1,
                        "shelf slot accepts the wrong items or stacks");
                int hotbar = com.witcheryport.block.entity.PoppetShelfBlockEntity.SIZE + 27;
                inv.setItem(0, new ItemStack(net.minecraft.world.item.Items.STICK, 5));
                menu.quickMoveStack(player, hotbar);
                check(failures, inv.getItem(0).getCount() == 5 && shelf.isEmpty(), "shift-click puts a stick on the shelf");
                inv.setItem(1, poppet);
                menu.quickMoveStack(player, hotbar + 1);
                check(failures, inv.getItem(1).isEmpty() && PoppetItem.is(shelf.getItem(0), PoppetItem.Type.DEATH), "shift-click does not put a poppet on the shelf");
                menu.quickMoveStack(player, 0);
                int back = 0;
                for (int i = 0; i < inv.getContainerSize(); i++) {
                    back += PoppetItem.is(inv.getItem(i), PoppetItem.Type.DEATH) ? 1 : 0;
                }
                check(failures, shelf.getItem(0).isEmpty() && back == 1, "shift-click does not take the poppet back: shelf " + shelf.getItem(0) + ", carried " + back);
                menu.removed(player);
            }

            shelf.setItem(2, stack(PoppetItem.Type.WATER));
            var tag = shelf.getUpdateTag(level.registryAccess());
            check(failures, tag.contains("Items") && tag.toString().contains("poppet_protectwater"), "the update tag does not carry the poppets: " + tag);

            level.setBlockAndUpdate(here, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            check(failures, !shelfTicket(level, here), "the removed shelf still holds its chunk");
        } finally {
            level.setBlockAndUpdate(here, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            com.witcheryport.poppet.PoppetShelfChunks.release(level, here);
            for (var stray : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(here).inflate(4))) {
                stray.discard();
            }
        }
    }

    /** Step 8: the shelf compass stages and the list of loaded shelves it reads. */
    private static void compass(CommandSourceStack source, ServerLevel level, List<String> failures) {
        int[] expected = {5, 5, 4, 4, 3, 3, 2, 2, 1, 1, 0};
        double[] distances = {0.0, 7.9, 8.0, 15.9, 16.0, 31.9, 32.0, 63.9, 64.0, 127.9, 128.0};
        for (int i = 0; i < distances.length; i++) {
            int stage = com.witcheryport.poppet.ShelfCompass.stage(distances[i] * distances[i]);
            check(failures, stage == expected[i], "compass stage at " + distances[i] + " blocks is " + stage);
        }
        BlockPos here = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 12);
        if (!level.hasChunkAt(here)) {
            failures.add("compass check needs the chunk at " + here.getX() + " " + here.getZ() + " loaded");
            return;
        }
        var shelfBlock = com.witcheryport.registry.WitcheryBlocks.ALL.get("poppetshelf").get().defaultBlockState();
        try {
            level.setBlockAndUpdate(here, shelfBlock);
            if (!(level.getBlockEntity(here) instanceof com.witcheryport.block.entity.PoppetShelfBlockEntity shelf)) {
                failures.add("the compass shelf has no block entity");
                return;
            }
            shelf.onLoad(); // NeoForge runs it only on the next tick
            check(failures, com.witcheryport.poppet.ShelfCompass.shelves(level).contains(here), "a loaded shelf is not seen by the compass");
            int[] stages = new int[6];
            double[] offsets = {5.0, 10.0, 20.0, 50.0, 100.0, 200.0};
            for (int i = 0; i < offsets.length; i++) {
                stages[i] = com.witcheryport.poppet.ShelfCompass.stage(level, new net.minecraft.world.phys.Vec3(here.getX() + offsets[i], here.getY() - 80, here.getZ()));
            }
            check(failures, java.util.Arrays.equals(stages, new int[] {5, 4, 3, 2, 1, 0}), "compass stages by distance " + java.util.Arrays.toString(stages));
            level.setBlockAndUpdate(here, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            check(failures, !com.witcheryport.poppet.ShelfCompass.shelves(level).contains(here)
                    && com.witcheryport.poppet.ShelfCompass.stage(level, net.minecraft.world.phys.Vec3.atCenterOf(here)) == 0, "a removed shelf is still seen by the compass");
        } finally {
            level.setBlockAndUpdate(here, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            for (var stray : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(here).inflate(4))) {
                stray.discard();
            }
        }
    }

    /**
     * Step 9, end to end: a death poppet on a shelf far away, whose chunk only the shelf's own ticket keeps loaded,
     * saves its owner from a real lethal blow.
     */
    private static void farShelf(CommandSourceStack source, ServerLevel level, List<String> failures) {
        BlockPos far = BlockPos.containing(source.getPosition()).offset(2048, 0, 0).atY(level.getMaxY() - 12);
        int cx = far.getX() >> 4;
        int cz = far.getZ() >> 4;
        var shelfBlock = com.witcheryport.registry.WitcheryBlocks.ALL.get("poppetshelf").get().defaultBlockState();
        boolean placed = false;
        try {
            level.setChunkForced(cx, cz, true);
            level.setBlockAndUpdate(far, shelfBlock);
            placed = true;
            level.setChunkForced(cx, cz, false);
            check(failures, !level.getForceLoadedChunks().contains(net.minecraft.world.level.ChunkPos.pack(cx, cz)) && shelfTicket(level, far),
                    "the far shelf is not held by its own ticket alone");
            if (!(level.getBlockEntity(far) instanceof com.witcheryport.block.entity.PoppetShelfBlockEntity shelf)) {
                failures.add("the far shelf has no block entity");
                return;
            }
            net.neoforged.neoforge.common.util.FakePlayer player = vulnerable(level, OWNER);
            player.getInventory().clearContent();
            player.removeAllEffects();
            shelf.setItem(8, bound(PoppetItem.Type.DEATH, player));
            player.setHealth(4.0F);
            player.setAbsorptionAmount(0.0F);
            player.invulnerableTime = 0;
            player.hurtServer(level, level.damageSources().generic(), 100.0F);
            check(failures, player.getHealth() == 10.0F && shelf.getItem(8).isEmpty(),
                    "the far shelf's death poppet did not save: health " + player.getHealth() + ", poppet left " + !shelf.getItem(8).isEmpty());
        } finally {
            if (placed) {
                level.setChunkForced(cx, cz, true);
                level.setBlockAndUpdate(far, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                for (var stray : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(far).inflate(4))) {
                    stray.discard();
                }
                level.setChunkForced(cx, cz, false);
            }
            com.witcheryport.poppet.PoppetShelfChunks.release(level, far);
        }
        check(failures, !shelfTicket(level, far), "the removed far shelf still holds its chunk");
    }

    /** Step 2: binding poppets in the crafting grid (witchery:attach_taglock). */
    private static void binding(ServerLevel level, List<String> failures) {
        BoundEntity pig = new BoundEntity(UUID.randomUUID(), "Pig");
        BoundEntity cow = new BoundEntity(UUID.randomUUID(), "Cow");
        ItemStack voodoo = stack(PoppetItem.Type.VOODOO);
        voodoo.setDamageValue(200);
        ItemStack result = craft(level, failures, "bind_poppet_voodoo", voodoo, kit(pig));
        check(failures, PoppetItem.is(result, PoppetItem.Type.VOODOO) && result.getCount() == 1 && result.getDamageValue() == 200
                && pig.equals(Taglocks.get(result, 1)) && !Taglocks.has(result, 2), "bound voodoo poppet " + result);

        ItemStack death = stack(PoppetItem.Type.DEATH);
        Taglocks.set(death, 1, cow);
        result = craft(level, failures, "bind_poppet_protectdeath", kit(pig), death);
        check(failures, pig.equals(Taglocks.get(result, 1)), "rebinding a bound poppet");

        result = craft(level, failures, "bind_poppet_vampiric", kit(cow), stack(PoppetItem.Type.VAMPIRIC), kit(pig));
        check(failures, cow.equals(Taglocks.get(result, 1)) && pig.equals(Taglocks.get(result, 2)), "vampiric poppet takes both kits in grid order");

        check(failures, noRecipe(level, stack(PoppetItem.Type.VOODOO), new ItemStack(WitcheryItems.ALL.get("taglockkit").get())), "an empty kit binds");
        check(failures, noRecipe(level, stack(PoppetItem.Type.VAMPIRIC), kit(pig)), "vampiric binds with one kit");
        check(failures, noRecipe(level, stack(PoppetItem.Type.VOODOO), kit(pig), kit(cow)), "voodoo binds with two kits");
        check(failures, noRecipe(level, stack(PoppetItem.Type.UNBOUND), kit(pig)), "the plain poppet binds");
        check(failures, noRecipe(level, stack(PoppetItem.Type.VOODOO), stack(PoppetItem.Type.DEATH), kit(pig)), "two poppets bind");
        check(failures, noRecipe(level, stack(PoppetItem.Type.VOODOO), kit(pig), new ItemStack(net.minecraft.world.item.Items.STICK)), "binding with a stick");
    }

    private static ItemStack kit(BoundEntity who) {
        ItemStack kit = new ItemStack(WitcheryItems.ALL.get("taglockkit").get());
        Taglocks.set(kit, 1, who);
        return kit;
    }

    private static CraftingInput grid(ItemStack... items) {
        List<ItemStack> slots = new ArrayList<>(List.of(items));
        while (slots.size() < 9) {
            slots.add(ItemStack.EMPTY);
        }
        return CraftingInput.of(3, 3, slots);
    }

    private static ItemStack craft(ServerLevel level, List<String> failures, String expected, ItemStack... items) {
        CraftingInput input = grid(items);
        var found = level.getServer().getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, input, level);
        if (found.isEmpty()) {
            failures.add("no recipe for " + expected);
            return ItemStack.EMPTY;
        }
        String id = found.get().id().identifier().getPath();
        check(failures, id.equals(expected), "recipe " + id + " instead of " + expected);
        boolean consumed = found.get().value().getRemainingItems(input).stream().allMatch(ItemStack::isEmpty);
        check(failures, consumed, expected + " leaves items in the grid");
        return found.get().value().assemble(input);
    }

    private static boolean noRecipe(ServerLevel level, ItemStack... items) {
        return level.getServer().getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, grid(items), level).isEmpty();
    }

    private static void blowWearing(net.neoforged.neoforge.common.util.FakePlayer player, ItemStack chest, PoppetItem.Type poppet,
            net.minecraft.world.damagesource.DamageSource source, float damage) {
        player.getInventory().clearContent();
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, chest);
        player.getInventory().setItem(0, bound(poppet, player));
        player.setHealth(20.0F);
        player.invulnerableTime = 0;
        player.hurtServer((ServerLevel) player.level(), source, damage);
    }

    /** Puts the poppets (bound to the player) in the first slots, sets the health and hits the player once. */
    private static void blow(net.neoforged.neoforge.common.util.FakePlayer player, float health, PoppetItem.Type poppet,
            net.minecraft.world.damagesource.DamageSource source, float damage, PoppetItem.Type... more) {
        player.getInventory().clearContent();
        player.removeAllEffects();
        player.getInventory().setItem(0, bound(poppet, player));
        for (int i = 0; i < more.length; i++) {
            player.getInventory().setItem(1 + i, bound(more[i], player));
        }
        player.setHealth(health);
        player.setAbsorptionAmount(0.0F);
        player.clearFire();
        player.invulnerableTime = 0;
        player.hurtServer((ServerLevel) player.level(), source, damage);
    }

    private static boolean is(ItemStack stack, PoppetItem.Type type) {
        return PoppetItem.is(stack, type);
    }

    private static void check(List<String> failures, boolean ok, String what) {
        if (!ok) {
            failures.add(what);
        }
    }
}
