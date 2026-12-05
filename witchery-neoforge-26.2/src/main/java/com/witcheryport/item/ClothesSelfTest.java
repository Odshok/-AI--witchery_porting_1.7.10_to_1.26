package com.witcheryport.item;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Config;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.neoforged.neoforge.common.util.FakePlayer;

/** {@code /witchery clothes selftest}: equipping, clothing recipes and passive effects. */
public final class ClothesSelfTest {
    private static final GameProfile PROFILE = new GameProfile(UUID.fromString("5f0b1c2e-7a43-4c1d-9e1a-77c0a3e5f006"), "[WitcheryClothesTest]");
    private static final GameProfile PLAYER_PROFILE = new GameProfile(UUID.fromString("a801a357-82f2-438a-ae1b-4a7e1e39fcd8"), "[WitcheryClothesVictimTest]");

    private ClothesSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 20);
        if (!level.hasChunkAt(at)) {
            source.sendFailure(Component.literal("Clothes selftest needs the chunk at " + at.getX() + " " + at.getZ() + " loaded"));
            return 1;
        }
        FakePlayer wearer = new ClothesTestPlayer(level, PROFILE);
        FakePlayer playerTarget = new ClothesTestPlayer(level, PLAYER_PROFILE);
        Mob target = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
        Mob arrowTarget = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
        if (target == null || arrowTarget == null) {
            if (target != null) target.discard();
            if (arrowTarget != null) arrowTarget.discard();
            wearer.discard();
            playerTarget.discard();
            source.sendFailure(Component.literal("Clothes selftest could not create its test pig"));
            return 1;
        }
        wearer.setInvulnerable(false);
        wearer.connection.markClientLoaded();
        wearer.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0.0F, 0.0F);
        wearer.setItemSlot(EquipmentSlot.HEAD, new ItemStack(WitcheryItems.ALL.get("deathscowl").get()));
        playerTarget.connection.markClientLoaded();
        playerTarget.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 5.0, 180.0F, 11.0F);
        target.setNoAi(true);
        target.setNoGravity(true);
        target.setPersistenceRequired();
        target.setPos(at.getX() + 0.5, at.getY() + 1.0, at.getZ() + 5.0);
        arrowTarget.setNoAi(true);
        arrowTarget.setNoGravity(true);
        arrowTarget.setPersistenceRequired();
        arrowTarget.setPos(at.getX() + 4.5, at.getY() + 1.0, at.getZ() + 5.0);
        if (!level.addFreshEntity(target) || !level.addFreshEntity(arrowTarget)) {
            if (!target.isRemoved()) target.discard();
            if (!arrowTarget.isRemoved()) arrowTarget.discard();
            wearer.discard();
            playerTarget.discard();
            source.sendFailure(Component.literal("Clothes selftest could not add its test pig"));
            return 1;
        }
        source.sendSuccess(() -> Component.literal("Clothes self-test scheduled"), false);
        source.getServer().schedule(source.getServer().wrapRunnable(() -> runDeferred(source, level, wearer, playerTarget, target, arrowTarget)));
        return 0;
    }

    private static void runDeferred(CommandSourceStack source, ServerLevel level, FakePlayer wearer, FakePlayer playerTarget, Mob target, Mob arrowTarget) {
        List<String> failures = new ArrayList<>();
        try {
            testEquipment(level, failures);
            check(failures, !DeathsClothesEvents.refreshNightVision(wearer, 8) && !wearer.hasEffect(MobEffects.NIGHT_VISION),
                    "Death hood grants night vision at brightness 8+");
            check(failures, DeathsClothesEvents.refreshNightVision(wearer, 7)
                    && wearer.getEffect(MobEffects.NIGHT_VISION) != null
                    && wearer.getEffect(MobEffects.NIGHT_VISION).getDuration() == 400,
                    "Death hood fails to grant 20-second night vision in darkness");
            check(failures, !DeathsClothesEvents.refreshNightVision(wearer, 7), "Death hood refreshes night vision with over 15 seconds remaining");

            target.setYRot(180.0F);
            target.setYHeadRot(180.0F);
            target.setXRot(11.0F);
            wearer.setItemSlot(EquipmentSlot.HEAD, new ItemStack(WitcheryItems.ALL.get("kobolditehelm").get()));
            GoblinClothesEvents.tick(wearer, 1L);
            Vec3 targetToWearer = wearer.getBoundingBox().getCenter().subtract(target.getEyePosition()).normalize();
            check(failures, target.hasEffect(MobEffects.BLINDNESS), "Koboldite helm does not blind a creature staring at its wearer (look="
                    + target.getViewVector(1.0F) + ", toWearer=" + targetToWearer + ", los=" + target.hasLineOfSight(wearer)
                    + ", near=" + level.getEntitiesOfClass(Mob.class, wearer.getBoundingBox().inflate(16), entity -> true).size()
                    + ", helmet=" + wearer.getItemBySlot(EquipmentSlot.HEAD) + ")");
            target.removeEffect(MobEffects.BLINDNESS);
            target.setYRot(0.0F);
            target.setYHeadRot(0.0F);
            target.setXRot(0.0F);
            check(failures, GoblinClothesEvents.hypnoticStare(wearer) == 0 && !target.hasEffect(MobEffects.BLINDNESS),
                    "Koboldite helm affects a creature looking away");
            target.setYRot(180.0F);
            target.setYHeadRot(180.0F);
            target.setXRot(11.0F);
            target.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN));
            check(failures, GoblinClothesEvents.hypnoticStare(wearer) == 0 && !target.hasEffect(MobEffects.BLINDNESS),
                    "Koboldite helm blinds a creature protected by a pumpkin");
            target.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            playerTarget.setYRot(180.0F);
            playerTarget.setYHeadRot(180.0F);
            check(failures, GoblinClothesEvents.looksAt(playerTarget, wearer), "test player is not looking at the koboldite helm wearer");
            GoblinClothesEvents.affectPlayer(wearer, playerTarget);
            check(failures, Math.abs(playerTarget.getYRot()) < 0.01F && playerTarget.getYHeadRot() == playerTarget.getYRot()
                    && playerTarget.hasEffect(MobEffects.NAUSEA), "Koboldite helm does not turn a staring player away and nauseate them");

            wearer.setItemSlot(EquipmentSlot.CHEST, new ItemStack(WitcheryItems.ALL.get("quiverofmog").get()));
            playerTarget.setItemSlot(EquipmentSlot.LEGS, new ItemStack(WitcheryItems.ALL.get("gurdleofgulg").get()));
            check(failures, GoblinClothesEvents.grantStrengthIfPaired(wearer, List.of(playerTarget))
                    && wearer.getEffect(MobEffects.STRENGTH) != null && wearer.getEffect(MobEffects.STRENGTH).getAmplifier() == 1,
                    "Mog's quiver and Gulg's girdle do not grant Strength II to the quiver wearer");
            wearer.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            wearer.setItemSlot(EquipmentSlot.LEGS, new ItemStack(WitcheryItems.ALL.get("gurdleofgulg").get()));
            playerTarget.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
            playerTarget.setItemSlot(EquipmentSlot.CHEST, new ItemStack(WitcheryItems.ALL.get("quiverofmog").get()));
            check(failures, GoblinClothesEvents.grantStrengthIfPaired(wearer, List.of(playerTarget)),
                    "Mog's quiver and Gulg's girdle do not grant Strength II to the girdle wearer");
            wearer.removeEffect(MobEffects.STRENGTH);
            playerTarget.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            check(failures, !GoblinClothesEvents.grantStrengthIfPaired(wearer, List.of(playerTarget)) && !wearer.hasEffect(MobEffects.STRENGTH),
                    "Gulg's girdle grants Strength II without a nearby Mog's quiver");

            wearer.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            target.setHealth(target.getMaxHealth());
            float healthBeforeGurdlePunch = target.getHealth();
            target.hurt(level.damageSources().playerAttack(wearer), 1.0F);
            check(failures, Math.abs((healthBeforeGurdlePunch - target.getHealth()) - 5.0F) < 0.01F
                    && target.getDeltaMovement().y > 0.9,
                    "Gulg's girdle does not set an unarmed hit to 5 damage and launch the target");
            wearer.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STICK));
            check(failures, GoblinClothesEvents.unarmedGurdleDamage(wearer, 1.0F) == 1.0F,
                    "Gulg's girdle boosts a hit made while holding an item");
            wearer.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);

            wearer.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
            wearer.setItemSlot(EquipmentSlot.CHEST, new ItemStack(WitcheryItems.ALL.get("quiverofmog").get()));
            Arrow moggedArrow = new Arrow(level, wearer, new ItemStack(Items.ARROW), null);
            check(failures, GoblinClothesEvents.markMoggedArrow(moggedArrow, wearer) && moggedArrow.getData(GoblinClothesEvents.MOGGED_ARROW),
                    "Mog's quiver does not mark arrows fired by its wearer");
            arrowTarget.setOnGround(true);
            arrowTarget.removeEffect(MobEffects.BLINDNESS);
            arrowTarget.setHealth(arrowTarget.getMaxHealth());
            float healthBeforeArrow = arrowTarget.getHealth();
            arrowTarget.hurt(level.damageSources().arrow(moggedArrow, wearer), 1.0F);
            var arrowBlindness = arrowTarget.getEffect(MobEffects.BLINDNESS);
            check(failures, Math.abs((healthBeforeArrow - arrowTarget.getHealth()) - 1.0F) < 0.01F
                    && arrowBlindness != null && arrowBlindness.getDuration() > 0 && arrowBlindness.getDuration() <= 200,
                    "Mogged arrow does not blind its grounded target for 10 seconds");
            arrowTarget.setOnGround(false);
            check(failures, GoblinClothesEvents.moggedArrowDamage(moggedArrow, arrowTarget, 1.0F) == 3.0F,
                    "Mogged arrow does not triple its damage to an airborne target");
            Arrow regularArrow = new Arrow(level, wearer, new ItemStack(Items.ARROW), null);
            check(failures, GoblinClothesEvents.moggedArrowDamage(regularArrow, arrowTarget, 1.0F) == 1.0F,
                    "An ordinary arrow receives Mog's airborne damage bonus");

            wearer.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);

            wearer.setItemSlot(EquipmentSlot.HEAD, new ItemStack(WitcheryItems.ALL.get("deathscowl").get()));
            check(failures, wearer.getLookAngle().z > 0.99, "test wearer is not facing the target: " + wearer.getLookAngle());
            boolean froze = DeathsClothesEvents.freezeLookTarget(wearer);
            if (Config.ALLOW_DEATHS_HOOD_TO_FREEZE_VICTIMS.getAsBoolean()) {
                var slow = target.getEffect(MobEffects.SLOWNESS);
                check(failures, froze && slow != null && slow.getDuration() > 0 && slow.getDuration() <= 60 && slow.getAmplifier() == 2,
                        "Death hood does not freeze the visible target for 3 seconds (direct="
                                + level.getEntitiesOfClass(Mob.class, target.getBoundingBox().inflate(1), entity -> true).size()
                                + ", wearerSearch=" + wearer.getBoundingBox().expandTowards(wearer.getLookAngle().scale(16)).inflate(1)
                                + ", target=" + target.position() + ", removed=" + target.isRemoved() + ")");
            } else {
                check(failures, !target.hasEffect(MobEffects.SLOWNESS), "disabled Death hood config still freezes the target");
            }
            target.removeEffect(MobEffects.SLOWNESS);
            DeathsClothesEvents.tick(wearer, 11L, 15);
            check(failures, target.hasEffect(MobEffects.SLOWNESS) == Config.ALLOW_DEATHS_HOOD_TO_FREEZE_VICTIMS.getAsBoolean(),
                    "Death hood tick/config integration");
            target.removeEffect(MobEffects.SLOWNESS);
            wearer.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            DeathsClothesEvents.tick(wearer, 21L, 15);
            check(failures, !target.hasEffect(MobEffects.SLOWNESS), "Death hood works after it is removed");
            ClothesPassivesSelfTest.run(level, wearer, playerTarget, target, failures);
        } catch (RuntimeException e) {
            failures.add("exception " + e);
            com.witcheryport.Witchery.LOGGER.error("Clothes selftest crashed", e);
        } finally {
            if (!target.isRemoved()) {
                target.discard();
            }
            if (!arrowTarget.isRemoved()) arrowTarget.discard();
            wearer.discard();
            playerTarget.discard();
        }
        String summary = failures.isEmpty() ? "Clothes self-test: all checks passed" : "Clothes self-test FAILED: " + String.join("; ", failures);
        source.sendSuccess(() -> Component.literal(summary), true);
        com.witcheryport.Witchery.LOGGER.info(summary);
    }

    private static void testEquipment(ServerLevel level, List<String> failures) {
        FakePlayer player = new FakePlayer(level, PROFILE);
        FakePlayer reloaded = new FakePlayer(level, PROFILE);
        try {
            ItemStack quiver = equip(player, "quiverofmog");
            ItemStack girdle = equip(player, "gurdleofgulg");
            check(failures, quiver.isEmpty() && girdle.isEmpty()
                            && wears(player, EquipmentSlot.CHEST, "quiverofmog") && wears(player, EquipmentSlot.LEGS, "gurdleofgulg"),
                    "using the girdle should equip it alongside the quiver");
            for (String id : List.of("bitingbelt", "barkbelt")) {
                ItemStack belt = stack(id);
                player.setItemInHand(InteractionHand.MAIN_HAND, belt);
                var result = belt.use(level, player, InteractionHand.MAIN_HAND);
                check(failures, wears(player, EquipmentSlot.CHEST, "quiverofmog") && wears(player, EquipmentSlot.LEGS, id)
                                && result instanceof net.minecraft.world.InteractionResult.Success success
                                && success.heldItemTransformedTo() != null && !success.heldItemTransformedTo().isEmpty(),
                        id + " should swap only the leg slot and return the previous belt");
            }

            ItemStack silverHat = stack("hunterhatsilvered");
            silverHat.setDamageValue(7);
            ItemStack redDye = new ItemStack(Items.DYE.pick(DyeColor.RED));
            ItemStack witchHat = stack("witchhat");
            witchHat.setDamageValue(3);
            CraftingInput witchHatDye = CraftingInput.of(2, 1, List.of(witchHat, redDye));
            ItemStack dyedWitchHat = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, witchHatDye, level)
                    .map(recipe -> recipe.value().assemble(witchHatDye)).orElse(ItemStack.EMPTY);
            check(failures, dyedWitchHat.is(witchHat.getItem()) && dyedWitchHat.has(DataComponents.DYED_COLOR)
                            && dyedWitchHat.getDamageValue() == 3,
                    "The witch hat can be dyed while keeping its wear");
            CraftingInput dyeGrid = CraftingInput.of(2, 1, List.of(silverHat, redDye));
            ItemStack dyed = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, dyeGrid, level)
                    .map(recipe -> recipe.value().assemble(dyeGrid)).orElse(ItemStack.EMPTY);
            check(failures, dyed.is(silverHat.getItem()) && dyed.has(DataComponents.DYED_COLOR) && dyed.getDamageValue() == 7,
                    "dyeing should preserve the silvered item and its wear");
            check(failures, silverHat.getMaxDamage() == new ItemStack(Items.IRON_HELMET).getMaxDamage(),
                    "silvered hat should have the durability of an iron helmet");
            ItemStack garlic = stack("garlic");
            CraftingInput upgradeGrid = CraftingInput.of(3, 3, List.of(
                    ItemStack.EMPTY, garlic, ItemStack.EMPTY,
                    garlic, dyed, garlic,
                    ItemStack.EMPTY, new ItemStack(Items.STRING), ItemStack.EMPTY));
            ItemStack upgraded = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, upgradeGrid, level)
                    .map(recipe -> recipe.value().assemble(upgradeGrid)).orElse(ItemStack.EMPTY);
            check(failures, upgraded.is(WitcheryItems.ALL.get("hunterhatgarlicked").get()) && upgraded.getDamageValue() == 7
                            && java.util.Objects.equals(dyed.get(DataComponents.DYED_COLOR), upgraded.get(DataComponents.DYED_COLOR)),
                    "adding garlic should preserve the dye and wear of the silvered hat");
            CraftingInput muffDye = CraftingInput.of(2, 1, List.of(stack("earmuffs"), redDye));
            check(failures, level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, muffDye, level).isEmpty(),
                    "earmuffs should not accept dye");

            player.setItemSlot(EquipmentSlot.HEAD, dyed);
            TagValueOutput saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
            player.saveWithoutId(saved);
            reloaded.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved.buildResult()));
            check(failures, wears(reloaded, EquipmentSlot.HEAD, "hunterhatsilvered")
                            && ItemStack.matches(dyed, reloaded.getItemBySlot(EquipmentSlot.HEAD))
                            && wears(reloaded, EquipmentSlot.CHEST, "quiverofmog") && wears(reloaded, EquipmentSlot.LEGS, "barkbelt"),
                    "saving and reloading should preserve equipped slots, dye and wear");

            reloaded.setItemSlot(EquipmentSlot.CHEST, stack("gurdleofgulg"));
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(reloaded));
            check(failures, reloaded.getItemBySlot(EquipmentSlot.CHEST).isEmpty() && wears(reloaded, EquipmentSlot.LEGS, "barkbelt")
                            && reloaded.getInventory().contains(stack("gurdleofgulg")),
                    "a legacy chest-slot belt should go to the inventory when the legs are occupied");
            reloaded.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
            reloaded.setItemSlot(EquipmentSlot.CHEST, stack("bitingbelt"));
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(reloaded));
            check(failures, reloaded.getItemBySlot(EquipmentSlot.CHEST).isEmpty() && wears(reloaded, EquipmentSlot.LEGS, "bitingbelt"),
                    "a legacy chest-slot belt should move to the free leg slot");
        } finally {
            player.discard();
            reloaded.discard();
        }
    }

    private static ItemStack equip(FakePlayer player, String id) {
        ItemStack stack = stack(id);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        stack.use(player.level(), player, InteractionHand.MAIN_HAND);
        return stack;
    }

    private static boolean wears(FakePlayer player, EquipmentSlot slot, String id) {
        return player.getItemBySlot(slot).is(WitcheryItems.ALL.get(id).get());
    }

    private static ItemStack stack(String id) {
        return new ItemStack(WitcheryItems.ALL.get(id).get());
    }

    private static void check(List<String> failures, boolean passed, String message) {
        if (!passed) {
            failures.add(message);
        }
    }

    private static final class ClothesTestPlayer extends FakePlayer {
        private ClothesTestPlayer(ServerLevel level, GameProfile profile) {
            super(level, profile);
        }

        @Override
        public boolean canHarmPlayer(Player other) {
            return true;
        }

        // NeoForge's fake connection discards position packets, so record same-level moves locally too.
        @Override
        public ServerPlayer teleport(TeleportTransition transition) {
            ServerPlayer result = super.teleport(transition);
            if (result == this && transition.newLevel() == level()) {
                snapTo(transition.position().x, transition.position().y, transition.position().z, transition.yRot(), transition.xRot());
            }
            return result;
        }

        @Override
        public void teleportTo(double x, double y, double z) {
            super.teleportTo(x, y, z);
            snapTo(x, y, z, getYRot(), getXRot());
        }
    }
}
