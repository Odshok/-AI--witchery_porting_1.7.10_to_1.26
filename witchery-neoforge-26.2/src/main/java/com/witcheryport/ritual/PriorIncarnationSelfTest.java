package com.witcheryport.ritual;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

public final class PriorIncarnationSelfTest {
    private static final BlockPos BASE = new BlockPos(104, 285, 8);
    private static final Vec3 ORIGIN = Vec3.atLowerCornerOf(BASE);
    private static final AABB AREA = new AABB(BASE).inflate(20);

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getServer().overworld();
        if (!level.hasChunksAt(BASE.offset(-20, 0, -20), BASE.offset(20, 0, 20))
                || !level.getEntitiesOfClass(Player.class, AREA).isEmpty() || !outputs(level).isEmpty()) {
            source.sendFailure(Component.literal("Load and clear the area around 104 285 8 first"));
            return 0;
        }
        var rules = level.getGameRules();
        boolean keep = rules.get(GameRules.KEEP_INVENTORY);
        FakePlayer user = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "PriorTester"));
        List<ItemEntity> drops = new ArrayList<>();
        try {
            rules.set(GameRules.KEEP_INVENTORY, false, level.getServer());
            FakePlayer dead = new FakePlayer(level, user.getGameProfile());
            dead.setPos(ORIGIN.add(-16, 0, 0));
            var rite = RiteRegistry.all().stream().filter(r -> r.id() == 44).findFirst().orElseThrow();
            var steps = rite.createSteps(new AABB(BASE).inflate(5));
            var ritual = new ActiveRitual(rite, steps, user.getUUID(), 0);
            var recover = steps.getLast();
            ItemStack named = new ItemStack(Items.DIAMOND, 3);
            named.set(DataComponents.CUSTOM_NAME, Component.literal("Lost"));
            for (var stack : List.of(named, new ItemStack(Items.EMERALD), new ItemStack(Items.GOLD_INGOT))) {
                drops.add(new ItemEntity(level, dead.getX(), dead.getY(), dead.getZ(), stack));
            }
            NeoForge.EVENT_BUS.post(new LivingDropsEvent(dead, dead.damageSources().generic(), drops, false));
            user.restoreFrom(dead, false);
            user.setPos(dead.position());
            level.addNewPlayer(user);
            drops.forEach(level::addFreshEntity);
            var loose = new ItemEntity(level, user.getX(), user.getY(), user.getZ(), named.copy());
            level.addFreshEntity(loose);
            loose.tick();
            check(!loose.isRemoved() && loose.getItem().getCount() == 3 && !drops.getFirst().isRemoved(),
                    "unrelated items merged into death drops");
            loose.discard();
            drops.get(1).playerTouch(user);
            check(user.getInventory().contains(new ItemStack(Items.EMERALD)), "pickup");
            user.snapTo(ORIGIN);
            check(recover.run(level, BASE, 20, ritual) == RitualStep.Result.COMPLETED
                    && outputs(level).size() == 2, "live drops cannot be recovered");
            drops.get(0).lifespan = 1;
            drops.get(0).tick();
            check(drops.get(0).isRemoved(), "natural expiry");
            drops.get(2).discard();
            rules.set(GameRules.KEEP_INVENTORY, true, level.getServer());
            NeoForge.EVENT_BUS.post(new LivingDropsEvent(user, user.damageSources().generic(),
                    List.of(new ItemEntity(level, 104, 285, 8, new ItemStack(Items.COAL))), false));
            check(recover.run(level, BASE, 40, ritual) == RitualStep.Result.ABORTED_REFUND
                    && outputs(level).isEmpty(), "keepInventory refund");
            rules.set(GameRules.KEEP_INVENTORY, false, level.getServer());
            user.snapTo(ORIGIN.add(1, 0, 0));
            check(recover.run(level, BASE.east(), 60, ritual) == RitualStep.Result.COMPLETED
                    && outputs(level).isEmpty(), "death 17 blocks away");
            user.snapTo(ORIGIN.add(4, 0, 4));
            recover.run(level, BASE, 80, ritual);
            check(outputs(level).isEmpty(), "outside player radius");
            user.snapTo(ORIGIN.add(3, 0, 4));
            check(recover.run(level, BASE, 81, ritual) == RitualStep.Result.STARTING
                    && outputs(level).isEmpty(), "wait for pulse");
            List<ItemEntity> offerings = new ArrayList<>();
            for (var item : List.of(Items.BONE, WitcheryItems.ALL.get("ingredient_necrostone").get(),
                    WitcheryItems.ALL.get("ingredient_dogtongue").get(), WitcheryItems.ALL.get("ingredient_spectraldust").get(),
                    WitcheryItems.ALL.get("ingredient_attunedstonecharged").get())) {
                var drop = new ItemEntity(level, BASE.getX() + 0.5, BASE.getY(), BASE.getZ() + 0.5, new ItemStack(item));
                offerings.add(drop);
                check(level.addFreshEntity(drop), "offering");
            }
            check(!rite.isMatch(level, BASE, List.of(new Circle(16, 0, 0)), new ArrayList<>(offerings), true, false, false)
                    && rite.isMatch(level, BASE, List.of(new Circle(0, 0, 16)), new ArrayList<>(offerings), true, false, false),
                    "infernal ring and offerings");
            int time = 100;
            for (var step : steps) {
                check(step.run(level, BASE, time, ritual) == RitualStep.Result.COMPLETED, "rite step " + time);
                time += 20;
            }
            var result = outputs(level);
            check(result.size() == 2 && result.stream().allMatch(e -> e.position().equals(ORIGIN))
                    && result.stream().anyMatch(e -> e instanceof ItemEntity item && ItemStack.matches(named, item.getItem()))
                    && result.stream().anyMatch(e -> e.getType() == EntityTypes.SKELETON
                            && user.getName().equals(e.getCustomName())), "16/5 boundary, named stack and skeleton");
            result.forEach(Entity::discard);
            recover.run(level, BASE, time, ritual);
            check(outputs(level).isEmpty(), "repeat recovery");
            Witchery.LOGGER.info("Prior incarnation selftest passed");
            source.sendSuccess(() -> Component.literal("Prior incarnation selftest passed"), false);
            return 1;
        } finally {
            rules.set(GameRules.KEEP_INVENTORY, keep, level.getServer());
            outputs(level).forEach(Entity::discard);
            level.removePlayerImmediately(user, Entity.RemovalReason.DISCARDED);
        }
    }

    private static List<Entity> outputs(ServerLevel level) {
        return level.getEntities((Entity)null, AREA, e -> e instanceof ItemEntity || e.getType() == EntityTypes.SKELETON);
    }

    private static void check(boolean passed, String label) {
        if (!passed) throw new IllegalStateException("Rite 44 failed: " + label);
    }
}
