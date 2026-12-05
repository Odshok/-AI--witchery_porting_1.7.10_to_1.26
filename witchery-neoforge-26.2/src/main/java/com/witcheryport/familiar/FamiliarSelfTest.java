package com.witcheryport.familiar;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;

import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.Rite;
import com.witcheryport.ritual.RitualStep;
import com.witcheryport.ritual.rite.BindFamiliarRite;
import com.witcheryport.ritual.rite.CallFamiliarRite;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

/**
 * {@code /witchery familiar selftest}: runs the bond logic with a fake player (a server has no real one to test with)
 * and reports every check. Nothing here touches real players; the creatures it makes are removed afterwards.
 */
public final class FamiliarSelfTest {
    private static final GameProfile TEST_PROFILE = new GameProfile(UUID.fromString("5f0b1c2e-7a43-4c1d-9e1a-77c0a3e5f001"), "[WitcheryFamiliarTest]");

    private FamiliarSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        Vec3 spot = source.getPosition();
        // 26.2 keeps no spawn chunks loaded: creatures added in an unloaded chunk cannot be found by uuid or by area
        if (!level.isPositionEntityTicking(BlockPos.containing(spot))) {
            source.sendFailure(Component.literal("Familiar self-test: the chunk here is not loaded; forceload it, wait a few seconds and run again"));
            return 1;
        }
        // a player of its own each run: the rites add it to the level and remove it again, and a removed player stays
        // removed, which would spoil the shared FakePlayerFactory players for every later user
        ServerPlayer master = new FakePlayer(level, TEST_PROFILE);
        master.setPos(spot.x, spot.y, spot.z);
        List<String> failures = new ArrayList<>();
        List<TamableAnimal> made = new ArrayList<>();
        master.setData(Familiar.BOND.get(), Familiar.Bond.EMPTY);

        check(failures, "no familiar to start with", !Familiar.hasActive(master) && Familiar.entityOf(master) == null);
        check(failures, "an untamed toad cannot be bound", !Familiar.canBecomeFamiliar(spawn(level, WitcheryEntities.TOAD.get(), spot, null, made)));

        for (EntityType<? extends TamableAnimal> type : List.of(WitcheryEntities.TOAD.get(), WitcheryEntities.OWL.get(), EntityTypes.CAT)) {
            String name = EntityType.getKey(type).getPath();
            TamableAnimal animal = spawn(level, type, spot, master, made);
            check(failures, name + ": a tamed one can become a familiar", Familiar.canBecomeFamiliar(animal));
            check(failures, name + ": it binds", Familiar.bind(master, animal));
            Familiar.Bond bond = Familiar.bond(master);
            check(failures, name + ": bond kind", bond.type() == Familiar.typeOf(animal) && bond.summoned() && bond.name().length() > 0);
            check(failures, name + ": fifty health, flagged", animal.getMaxHealth() == 50.0F && animal.getHealth() == 50.0F && Familiar.isFamiliar(animal));
            check(failures, name + ": five more armour", animal.getAttributeValue(Attributes.ARMOR) >= 5.0);

            float before = animal.getHealth();
            float passed = Familiar.redirect(master, 100.0F, master.damageSources().generic());
            check(failures, name + ": a tenth of the damage goes to the familiar", Math.abs(passed - 90.0F) < 0.01F && Math.abs(before - animal.getHealth()) > 0.5F);

            check(failures, name + ": the recipe gate matches", Familiar.isBrewableBy(bond.type(), master) && !Familiar.isBrewableBy(bond.type() % 3 + 1, master)
                    && Familiar.isBrewableBy(0, master));
            check(failures, name + ": mastery flags", Familiar.hasCurseMastery(master) == (bond.type() == Familiar.CAT) && Familiar.hasBrewMastery(master) == (bond.type() == Familiar.TOAD)
                    && Familiar.hasBroomMastery(master) == (bond.type() == Familiar.OWL));

            Familiar.dismiss(master, animal);
            check(failures, name + ": dismissed", !animal.isAlive() && !Familiar.bond(master).summoned() && Familiar.activeType(master) == Familiar.NONE);

            TamableAnimal again = Familiar.summon(master, spot);
            if (again != null) {
                made.add(again);
            }
            check(failures, name + ": called back", again != null && Familiar.bond(master).summoned() && again.getMaxHealth() == 50.0F && Familiar.isFamiliar(again)
                    && Familiar.isBoundTo(master, again) && again.isOwnedBy(master) && again.getCustomName().getString().equals(bond.name()));
            check(failures, name + ": cannot be called twice", Familiar.summon(master, spot) == null);

            if (again != null) {
                Familiar.release(again);
                check(failures, name + ": released", !Familiar.isFamiliar(again) && again.getMaxHealth() < 50.0F && again.getAttributeValue(Attributes.ARMOR) < 5.0);
            }
            master.setData(Familiar.BOND.get(), Familiar.Bond.EMPTY);
        }

        // the animals of the first part would be bound by the rites too: clear them away first
        made.forEach(animal -> animal.discard());
        made.clear();
        master.setData(Familiar.BOND.get(), Familiar.Bond.EMPTY);
        rites(level, master, spot, failures, made);

        made.forEach(animal -> animal.discard());
        master.setData(Familiar.BOND.get(), Familiar.Bond.EMPTY);
        String summary = failures.isEmpty() ? "Familiar self-test: all checks passed" : "Familiar self-test FAILED: " + String.join("; ", failures);
        source.sendSuccess(() -> Component.literal(summary), true);
        com.witcheryport.Witchery.LOGGER.info(summary);
        return failures.size();
    }

    /** Runs the bind and call steps of the rituals as they would run at a circle, with the fake player standing in the world for a moment. */
    private static void rites(ServerLevel level, ServerPlayer master, Vec3 spot, List<String> failures, List<TamableAnimal> made) {
        BlockPos circle = BlockPos.containing(spot);
        level.addNewPlayer(master);
        try {
            master.setData(Familiar.BOND.get(), Familiar.Bond.EMPTY);
            ActiveRitual ritual = new ActiveRitual(null, new ArrayList<>(), master.getUUID(), 0);

            check(failures, "bind rite: nothing to bind refuses", run(new BindFamiliarRite(7), level, circle, ritual) == RitualStep.Result.ABORTED_REFUND);
            TamableAnimal toad = spawn(level, WitcheryEntities.TOAD.get(), spot, master, made);
            check(failures, "bind rite: binds a tamed toad", run(new BindFamiliarRite(7), level, circle, ritual) == RitualStep.Result.COMPLETED
                    && Familiar.isBoundTo(master, toad) && Familiar.activeType(master) == Familiar.TOAD);

            toad.setPos(spot.x + 20, spot.y, spot.z);
            TamableAnimal owl = spawn(level, WitcheryEntities.OWL.get(), spot, master, made);
            check(failures, "bind rite: a second animal replaces the first", run(new BindFamiliarRite(7), level, circle, ritual) == RitualStep.Result.COMPLETED
                    && Familiar.isBoundTo(master, owl) && Familiar.isFamiliar(owl) && !Familiar.isFamiliar(toad) && toad.getMaxHealth() < 50.0F);

            owl.setPos(spot.x + 12, spot.y, spot.z);
            check(failures, "call rite: a familiar out in the world is brought to its master", run(new CallFamiliarRite(7), level, circle, ritual) == RitualStep.Result.COMPLETED
                    && owl.distanceToSqr(master) < 4.0);

            Familiar.dismiss(master, owl);
            check(failures, "call rite: a waiting familiar is conjured", run(new CallFamiliarRite(7), level, circle, ritual) == RitualStep.Result.COMPLETED
                    && Familiar.activeType(master) == Familiar.OWL && Familiar.entityOf(master) != null);
            if (Familiar.entityOf(master) != null) {
                made.add(Familiar.entityOf(master));
            }
            master.setData(Familiar.BOND.get(), Familiar.Bond.EMPTY);
            check(failures, "call rite: nobody bound refuses", run(new CallFamiliarRite(7), level, circle, ritual) == RitualStep.Result.ABORTED_REFUND);
        } finally {
            level.removePlayerImmediately(master, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        }
    }

    private static RitualStep.Result run(Rite rite, ServerLevel level, BlockPos circle, ActiveRitual ritual) {
        List<RitualStep> steps = new ArrayList<>();
        rite.addSteps(steps);
        return steps.get(0).run(level, circle, 20, ritual);
    }

    private static TamableAnimal spawn(ServerLevel level, EntityType<? extends TamableAnimal> type, Vec3 spot, ServerPlayer owner, List<TamableAnimal> made) {
        TamableAnimal animal = type.create(level, EntitySpawnReason.COMMAND);
        animal.setPos(spot.x, spot.y, spot.z);
        if (owner != null) {
            animal.setTame(true, false);
            animal.setOwner(owner);
        }
        level.addFreshEntity(animal);
        made.add(animal);
        return animal;
    }

    private static void check(List<String> failures, String what, boolean ok) {
        if (!ok) {
            failures.add(what);
        }
    }
}
