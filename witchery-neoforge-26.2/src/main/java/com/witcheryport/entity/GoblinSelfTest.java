package com.witcheryport.entity;

import java.util.ArrayList;
import java.util.List;

import com.witcheryport.registry.WitcheryEntities;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.phys.Vec3;

/**
 * {@code /witchery goblin selftest}: checks the trades of every goblin trade, the distance rules of the goblin gods and
 * the stubbornness of the vampire. Every creature it makes is removed again.
 */
public final class GoblinSelfTest {
    private GoblinSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        Vec3 spot = source.getPosition();
        List<String> failures = new ArrayList<>();
        List<Entity> made = new ArrayList<>();

        for (int profession = 0; profession < 5; profession++) {
            Goblin goblin = spawn(level, WitcheryEntities.GOBLIN.get(), spot, made);
            goblin.setProfession(profession);
            int count = goblin.getOffers().size();
            check(failures, "profession " + profession + " has trades (" + count + ")", count > 0);
            boolean sane = true;
            for (MerchantOffer offer : goblin.getOffers()) {
                sane &= !offer.getResult().isEmpty() && !offer.getBaseCostA().isEmpty() && offer.getMaxUses() > 0;
            }
            check(failures, "profession " + profession + ": every trade is complete", sane);
            if (profession == 1) {
                check(failures, "the miner offers the three kobolddite trades", count == 3);
            }
        }

        GoblinMog mog = spawn(level, WitcheryEntities.GOBLINMOG.get(), spot.add(30, 0, 0), made);
        GoblinGulg gulg = spawn(level, WitcheryEntities.GOBLINGULG.get(), spot.add(30, 0, 30), made);
        float full = mog.getMaxHealth();
        check(failures, "mog and gulg have 400 health", full == 400.0F && gulg.getMaxHealth() == 400.0F);
        mog.hurtServer(level, mog.damageSources().generic(), 100.0F);
        check(failures, "alone, a hit is capped at 15 damage (" + (full - mog.getHealth()) + ")", Math.abs(full - mog.getHealth() - 15.0F) < 0.01F);

        gulg.teleportTo(mog.getX() + 8.0, mog.getY(), mog.getZ());
        float before = mog.getHealth();
        mog.invulnerableTime = 0;
        mog.hurtServer(level, mog.damageSources().generic(), 10.0F);
        check(failures, "with the partner 8 blocks away damage is halved (" + (before - mog.getHealth()) + ")", Math.abs(before - mog.getHealth() - 5.0F) < 0.01F);

        gulg.teleportTo(mog.getX() + 2.0, mog.getY(), mog.getZ());
        before = mog.getHealth();
        mog.invulnerableTime = 0;
        boolean hurt = mog.hurtServer(level, mog.damageSources().generic(), 10.0F);
        check(failures, "with the partner 2 blocks away nothing gets through", !hurt && mog.getHealth() == before);
        mog.invulnerableTime = 0;
        check(failures, "kill damage still works while the gods stand together", mog.hurtServer(level, mog.damageSources().genericKill(), 1000.0F) && !mog.isAlive());

        Vampire vampire = spawn(level, WitcheryEntities.VAMPIRE.get(), spot.add(0, 0, 30), made);
        vampire.hurtServer(level, vampire.damageSources().generic(), 1000.0F);
        check(failures, "a vampire survives ordinary lethal damage at one health (" + vampire.getHealth() + ")", vampire.isAlive() && vampire.getHealth() == 1.0F);
        vampire.invulnerableTime = 0;
        vampire.hurtServer(level, vampire.damageSources().onFire(), 1000.0F);
        check(failures, "fire finishes a vampire", !vampire.isAlive());

        HornedHuntsman huntsman = spawn(level, WitcheryEntities.HORNEDHUNTSMAN.get(), spot.add(30, 0, -30), made);
        huntsman.hurtServer(level, huntsman.damageSources().generic(), 100.0F);
        check(failures, "the huntsman takes at most 15 per hit (" + (400.0F - huntsman.getHealth()) + ")", Math.abs(400.0F - huntsman.getHealth() - 15.0F) < 0.01F);
        Ent ent = spawn(level, WitcheryEntities.ENT.get(), spot.add(-30, 0, 30), made);
        ent.hurtServer(level, ent.damageSources().generic(), 100.0F);
        check(failures, "the ent takes at most 15 per hit (" + (200.0F - ent.getHealth()) + ")", Math.abs(200.0F - ent.getHealth() - 15.0F) < 0.01F);
        Treefyd treefyd = spawn(level, WitcheryEntities.TREEFYD.get(), spot.add(-30, 0, -30), made);
        check(failures, "a treefyd has 50 health", treefyd.getMaxHealth() == 50.0F);

        Wolfman wolfman = spawn(level, WitcheryEntities.WOLFMAN.get(), spot.add(0, 0, -30), made);
        check(failures, "a wolfman has 80 health", wolfman.getMaxHealth() == 80.0F);
        wolfman.hurtServer(level, wolfman.damageSources().generic(), 100.0F);
        check(failures, "an ordinary hit does one damage to a wolfman (" + (80.0F - wolfman.getHealth()) + ")", Math.abs(80.0F - wolfman.getHealth() - 1.0F) < 0.01F);
        check(failures, "a wolfman cannot be poisoned", !wolfman.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON, 100)));
        net.minecraft.world.entity.monster.zombie.Zombie knight = spawn(level, net.minecraft.world.entity.EntityTypes.ZOMBIE, spot.add(40, 0, -30), made);
        knight.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(com.witcheryport.registry.WitcheryItems.ALL.get("silversword").get()));
        float before2 = wolfman.getHealth();
        wolfman.invulnerableTime = 0;
        wolfman.hurtServer(level, wolfman.damageSources().mobAttack(knight), 10.0F);
        check(failures, "a silver sword hurts a wolfman much more than one point (" + (before2 - wolfman.getHealth()) + ")", before2 - wolfman.getHealth() > 3.0F);

        net.minecraft.world.entity.npc.villager.Villager villager = spawn(level, net.minecraft.world.entity.EntityTypes.VILLAGER, spot.add(-40, 0, 0), made);
        villager.setVillagerXp(37);
        WerewolfVillager were = Wolfman.curse(level, villager, true);
        check(failures, "the curse turns a villager into a werevillager that keeps what it was", were != null && were.getVillagerXp() == 37 && were.isInfectious());
        if (were != null) {
            made.add(were);
            were.convertToWolfman(level);
            Wolfman beast = level.getEntitiesOfClass(Wolfman.class, were.getBoundingBox().inflate(2.0)).stream().findFirst().orElse(null);
            check(failures, "a werevillager changes into a wolfman that remembers the villager", beast != null && beast.getFormer() != null && beast.isInfectious());
            if (beast != null) {
                made.add(beast);
                beast.turnBackIntoVillager(level, true);
                net.minecraft.world.entity.npc.villager.Villager cured = level.getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, beast.getBoundingBox().inflate(2.0)).stream()
                        .filter(v -> !(v instanceof WerewolfVillager) && v.getVillagerXp() == 37).findFirst().orElse(null);
                check(failures, "the cure gives back the very same villager", cured != null);
                if (cured != null) {
                    made.add(cured);
                }
            }
        }

        Death death = spawn(level, WitcheryEntities.DEATH.get(), spot.add(60, 0, 0), made);
        check(failures, "Death has 1000 health", death.getMaxHealth() == 1000.0F);
        death.hurtServer(level, death.damageSources().generic(), 100.0F);
        check(failures, "Death takes at most 15 per hit (" + (1000.0F - death.getHealth()) + ")", Math.abs(1000.0F - death.getHealth() - 15.0F) < 0.5F);
        net.minecraft.world.entity.npc.villager.Villager victim = spawn(level, net.minecraft.world.entity.EntityTypes.VILLAGER, spot.add(60, 0, 10), made);
        death.doHurtTarget(level, victim);
        check(failures, "the touch of Death takes 15 percent of the victim's health (" + (victim.getMaxHealth() - victim.getHealth()) + ")",
                Math.abs(victim.getMaxHealth() - victim.getHealth() - victim.getMaxHealth() * 0.15F) < 0.6F);
        LordOfTorment lord = spawn(level, WitcheryEntities.LORDOFTORMENT.get(), spot.add(-60, 0, 0), made);
        lord.hurtServer(level, lord.damageSources().generic(), 100.0F);
        check(failures, "the Lord of Torment takes at most 5 per hit (" + (500.0F - lord.getHealth()) + ")", Math.abs(500.0F - lord.getHealth() - 5.0F) < 0.5F);
        float lordBefore = lord.getHealth();
        lord.invulnerableTime = 0;
        check(failures, "the Lord of Torment ignores explosions", !lord.hurtServer(level, lord.damageSources().explosion(null, null), 50.0F) && lord.getHealth() == lordBefore);
        for (int kind = 0; kind < 3; kind++) {
            LostSoul soul = spawn(level, WitcheryEntities.LOSTSOUL.get(), spot.add(0, 0, 60 + kind * 5), made);
            soul.setSoulType(kind);
            soul.invulnerableTime = 0;
            boolean plain = soul.hurtServer(level, soul.damageSources().mobAttack(knight), 1.0F);
            soul.invulnerableTime = 0;
            boolean fire = soul.hurtServer(level, soul.damageSources().inFire(), 1.0F);
            soul.invulnerableTime = 0;
            boolean magic = soul.hurtServer(level, soul.damageSources().magic(), 1.0F);
            boolean[] expected = kind == 0 ? new boolean[] { false, true, false } : kind == 1 ? new boolean[] { true, false, false } : new boolean[] { false, false, true };
            check(failures, "lost soul kind " + kind + " is hurt by (blow, fire, magic) = " + java.util.Arrays.toString(expected) + " but got [" + plain + ", " + fire + ", " + magic + "]",
                    plain == expected[0] && fire == expected[1] && magic == expected[2]);
        }
        Spirit spirit = spawn(level, WitcheryEntities.SPIRIT.get(), spot.add(0, 0, 80), made);
        spirit.beginErrand("Village", 1);
        spirit.expire(level);
        check(failures, "a spirit sent on an errand leaves a village spirit token behind",
                !level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, spirit.getBoundingBox().inflate(3.0)).isEmpty());
        check(failures, "Death's horse is a horse", spawn(level, WitcheryEntities.DEATHHORSE.get(), spot.add(0, 0, 90), made) != null);
        WitchHunter hunter = spawn(level, WitcheryEntities.WITCHHUNTER.get(), spot.add(80, 0, 0), made);
        hunter.hurtServer(level, hunter.damageSources().generic(), 100.0F);
        check(failures, "a witch hunter takes at most 9 per hit (" + (30.0F - hunter.getHealth()) + ")", Math.abs(30.0F - hunter.getHealth() - 9.0F) < 0.5F);
        VillageGuard guard = spawn(level, WitcheryEntities.VILLAGEGUARD.get(), spot.add(80, 0, 10), made);
        guard.invulnerableTime = 0;
        check(failures, "a guard and a hunter never hurt each other", !hunter.hurtServer(level, hunter.damageSources().mobAttack(guard), 5.0F) && !guard.hurtServer(level, guard.damageSources().mobAttack(hunter), 5.0F));
        guard.setGuardType(1);
        check(failures, "the fire guard is fire immune and tall", guard.fireImmune() && guard.getBbHeight() > 2.3F);
        BabaYaga baba = spawn(level, WitcheryEntities.BABAYAGA.get(), spot.add(80, 0, 20), made);
        baba.hurtServer(level, baba.damageSources().generic(), 100.0F);
        check(failures, "Baba Yaga takes at most 15 per hit (" + (500.0F - baba.getHealth()) + ")", 500.0F - baba.getHealth() <= 15.5F && 500.0F - baba.getHealth() > 5.0F);
        Leonard leonard = spawn(level, WitcheryEntities.LEONARD.get(), spot.add(-80, 0, 0), made);
        float leoBefore = leonard.getHealth();
        check(failures, "only players hurt Leonard", !leonard.hurtServer(level, leonard.damageSources().generic(), 50.0F) && leonard.getHealth() == leoBefore);
        Lilith lilith = spawn(level, WitcheryEntities.LILITH.get(), spot.add(-80, 0, 10), made);
        lilith.invulnerableTime = 0;
        lilith.hurtServer(level, lilith.damageSources().generic(), 100.0F);
        float lilithAfter = lilith.getHealth();
        check(failures, "Lilith takes at most 12 per hit (" + (200.0F - lilithAfter) + ")", lilithAfter < 200.0F && 200.0F - lilithAfter <= 12.5F);
        for (int i = 0; i < 40 && !lilith.isFriendly(); i++) {
            lilith.invulnerableTime = 0;
            lilith.hurtServer(level, lilith.damageSources().generic(), 100.0F);
        }
        check(failures, "Lilith turns friendly (and vanishes when no player is near) instead of dying", lilith.isFriendly() && lilith.getHealth() == 200.0F);
        Follower follower = spawn(level, WitcheryEntities.FOLLOWER.get(), spot.add(80, 0, 30), made);
        follower.setFollowerType(0);
        check(failures, "Elle the follower is fire immune", follower.fireImmune());
        WingedMonkey monkey = spawn(level, WitcheryEntities.WINGEDMONKEY.get(), spot.add(100, 0, 0), made);
        check(failures, "a winged monkey has 20 health and 5 armour", monkey.getMaxHealth() == 20.0F && monkey.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR) == 5.0);
        monkey.setTimeToLive(100);
        check(failures, "a monkey with a lifetime is temporary", monkey.isTemp());
        Reflection reflection = spawn(level, WitcheryEntities.REFLECTION.get(), spot.add(100, 0, 10), made);
        reflection.hurtServer(level, reflection.damageSources().generic(), 100.0F);
        check(failures, "a reflection takes at most 6 per hit (" + (100.0F - reflection.getHealth()) + ")", Math.abs(100.0F - reflection.getHealth() - 6.0F) < 0.5F);
        check(failures, "a reflection is fire immune", reflection.fireImmune());
        WitchCat cat = spawn(level, WitcheryEntities.WITCHCAT.get(), spot.add(100, 0, 20), made);
        check(failures, "a witch cat is a cat and not fire immune until it is a familiar", !cat.fireImmune());
        cat.setFamiliar(true);
        check(failures, "a familiar witch cat is fire immune", cat.fireImmune());
        var savedCat = spawn(level, WitcheryEntities.LEGACY_CAT.get(), spot.add(102, 0, 20), made);
        check(failures, "the legacy cat ID creates the black witch cat",
                savedCat.getVariant().is(net.minecraft.world.entity.animal.feline.CatVariants.ALL_BLACK)
                        && savedCat.getType() == WitcheryEntities.LEGACY_CAT.get());
        java.util.Set<Integer> wanted = java.util.Set.of(1, 5, 6, 7, 13, 96, 19, 21, 22, 39, 43, 45, 65, 67, 68, 70, 71, 72, 73, 74, 75, 76, 77, 80, 81, 83, 88, 89, 90, 95);
        long newRites = com.witcheryport.ritual.RiteRegistry.all().stream().filter(r -> wanted.contains(r.id())).count();
        check(failures, "all " + wanted.size() + " ritual ids added in the ritual batch are registered (" + newRites + ")", newRites == wanted.size());
        long wolfRites = com.witcheryport.ritual.RiteRegistry.all().stream().filter(r -> r.id() == 92 || r.id() == 93).count();
        check(failures, "both wolf curse rituals (92, 93) are registered (" + wolfRites + ")", wolfRites == 2);
        net.minecraft.world.item.ItemStack arthanaStack = new net.minecraft.world.item.ItemStack(com.witcheryport.registry.WitcheryItems.ALL.get("arthana").get());
        check(failures, "the arthana is a weapon with 250 durability", arthanaStack.getMaxDamage() == 250
                && arthanaStack.has(net.minecraft.core.component.DataComponents.WEAPON));
        net.minecraft.world.item.ItemStack hatStack = new net.minecraft.world.item.ItemStack(com.witcheryport.registry.WitcheryItems.ALL.get("witchhat").get());
        var equippable = hatStack.get(net.minecraft.core.component.DataComponents.EQUIPPABLE);
        check(failures, "the witch hat goes on the head", equippable != null && equippable.slot() == net.minecraft.world.entity.EquipmentSlot.HEAD);
        var earmuffs = new net.minecraft.world.item.ItemStack(com.witcheryport.registry.WitcheryItems.ALL.get("earmuffs").get()).get(net.minecraft.core.component.DataComponents.EQUIPPABLE);
        check(failures, "the earmuffs go on the head", earmuffs != null && earmuffs.slot() == net.minecraft.world.entity.EquipmentSlot.HEAD);
        Entity headless = spawn(level, net.minecraft.world.entity.EntityTypes.ZOMBIE, spot.add(200, 0, 0), made);
        Entity bones = spawn(level, net.minecraft.world.entity.EntityTypes.SKELETON, spot.add(200, 0, 10), made);
        Entity husk = spawn(level, net.minecraft.world.entity.EntityTypes.HUSK, spot.add(200, 0, 20), made);
        check(failures, "the arthana takes heads of zombies and skeletons, not husks",
                com.witcheryport.item.ArthanaEvents.headOf(headless).is(net.minecraft.world.item.Items.ZOMBIE_HEAD)
                && com.witcheryport.item.ArthanaEvents.headOf(bones).is(net.minecraft.world.item.Items.SKELETON_SKULL)
                && com.witcheryport.item.ArthanaEvents.headOf(husk).isEmpty());
        net.minecraft.core.BlockPos wall = net.minecraft.core.BlockPos.containing(spot.add(300, 0, 0));
        level.getChunk(wall);
        for (int dy = -1; dy <= 4; dy++) {
            for (int dx = -3; dx <= 3; dx++) {
                level.setBlock(wall.offset(dx, dy, 3), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
                level.setBlock(wall.offset(dx, dy, 0), dy == -1 ? net.minecraft.world.level.block.Blocks.STONE.defaultBlockState() : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            }
        }
        ThrownBrew.impact(level, "ingredient_brewvines", wall.offset(0, 1, 1), null, null);
        check(failures, "a brew of vines grows vines on the wall", level.getBlockState(wall.offset(0, 1, 2)).is(net.minecraft.world.level.block.Blocks.VINE));
        ThrownBrew.impact(level, "ingredient_brewweb", wall.offset(0, 1, 0), null, null);
        check(failures, "a brew of webs fills the air with cobwebs", level.getBlockState(wall.offset(0, 1, 0)).is(net.minecraft.world.level.block.Blocks.COBWEB));
        long infusionRites = com.witcheryport.ritual.RiteRegistry.all().stream().filter(r -> r.id() == 4 || (r.id() >= 27 && r.id() <= 30)).count();
        check(failures, "all five infusion rituals (4, 27-30) are registered (" + infusionRites + ")", infusionRites == 5);
        net.minecraft.world.entity.player.Player fake = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(level);
        com.witcheryport.infusion.Infusions.clear(fake);
        check(failures, "a player without an infusion cannot spend charges", !com.witcheryport.infusion.Infusions.acquire(fake, com.witcheryport.infusion.Infusions.LIGHT, 1, false));
        com.witcheryport.infusion.Infusions.infuse(fake, com.witcheryport.infusion.Infusions.LIGHT, 200);
        check(failures, "an infused player has 200 charges", com.witcheryport.infusion.Infusions.charges(fake) == 200);
        check(failures, "the wrong infusion kind cannot be used", !com.witcheryport.infusion.Infusions.acquire(fake, com.witcheryport.infusion.Infusions.INFERNAL, 1, false));
        check(failures, "spending 5 charges works", com.witcheryport.infusion.Infusions.acquire(fake, com.witcheryport.infusion.Infusions.LIGHT, 5, false)
                && com.witcheryport.infusion.Infusions.charges(fake) == 195);
        check(failures, "recharge adds up to the maximum", com.witcheryport.infusion.Infusions.recharge(fake, 10)
                && com.witcheryport.infusion.Infusions.charges(fake) == 200 && !com.witcheryport.infusion.Infusions.recharge(fake, 10));
        com.witcheryport.vampire.Vampirism.setLevel(fake, 0);
        check(failures, "a plain player carries human blood and is no vampire", !com.witcheryport.vampire.Vampirism.isVampire(fake) && com.witcheryport.vampire.Vampirism.humanBlood(fake) == 50);
        check(failures, "human blood can be taken", com.witcheryport.vampire.Vampirism.takeHumanBlood(fake, 10) == 10 && com.witcheryport.vampire.Vampirism.humanBlood(fake) == 40);
        net.minecraft.world.item.ItemStack goblet = new net.minecraft.world.item.ItemStack(com.witcheryport.registry.WitcheryItems.ALL.get("glassgoblet").get());
        goblet.set(com.witcheryport.registry.WitcheryComponents.BLOOD_OWNER.get(), "Lilith");
        ((net.minecraft.server.level.ServerPlayer) fake).setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, goblet);
        goblet.getItem().finishUsingItem(goblet, level, fake);
        check(failures, "drinking a goblet of vampire blood makes a level 1 vampire with 125 blood", com.witcheryport.vampire.Vampirism.level(fake) == 1
                && com.witcheryport.vampire.Vampirism.blood(fake) == 125 && !com.witcheryport.item.GlassGobletItem.hasBlood(goblet));
        com.witcheryport.vampire.Vampirism.addBlood(fake, 1000);
        check(failures, "a level 1 vampire that fills its blood becomes level 2", com.witcheryport.vampire.Vampirism.level(fake) == 2);
        check(failures, "blood is spent only when there is enough", com.witcheryport.vampire.Vampirism.spendBlood(fake, 50, true)
                && !com.witcheryport.vampire.Vampirism.spendBlood(fake, 5000, true));
        com.witcheryport.vampire.Vampirism.setLevel(fake, 9);
        com.witcheryport.vampire.Vampirism.setBlood(fake, 1000);
        net.minecraft.world.item.ItemStack empty = new net.minecraft.world.item.ItemStack(com.witcheryport.registry.WitcheryItems.ALL.get("glassgoblet").get());
        ((net.minecraft.server.level.ServerPlayer) fake).setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, empty);
        empty.getItem().use(level, fake, net.minecraft.world.InteractionHand.MAIN_HAND);
        check(failures, "a level 9 vampire fills the goblet with 125 blood", com.witcheryport.item.GlassGobletItem.hasBlood(empty) && com.witcheryport.vampire.Vampirism.blood(fake) == 875);
        com.witcheryport.vampire.Vampirism.setLevel(fake, 3);
        com.witcheryport.vampire.Vampirism.setBlood(fake, 100);
        fake.getFoodData().setFoodLevel(10);
        com.witcheryport.vampire.VampireEvents.update((net.minecraft.server.level.ServerPlayer) fake);
        check(failures, "a vampire turns blood into food (5 blood each)", fake.getFoodData().getFoodLevel() == 20 && com.witcheryport.vampire.Vampirism.blood(fake) == 50);
        check(failures, "powers are limited by level", !com.witcheryport.vampire.VampireEvents.select((net.minecraft.server.level.ServerPlayer) fake, com.witcheryport.vampire.Vampirism.Power.SPEED)
                || com.witcheryport.vampire.Vampirism.level(fake) >= 4);
        com.witcheryport.vampire.Vampirism.setLevel(fake, 2);
        check(failures, "drink power is available to any vampire", com.witcheryport.vampire.VampireEvents.select((net.minecraft.server.level.ServerPlayer) fake, com.witcheryport.vampire.Vampirism.Power.DRINK)
                && com.witcheryport.vampire.Vampirism.power(fake) == com.witcheryport.vampire.Vampirism.Power.DRINK);
        var bloodVillager = spawn(level, net.minecraft.world.entity.EntityTypes.VILLAGER, new Vec3(0, 100, 0), made);
        check(failures, "a bloodVillager has 300 blood and gives up 10", com.witcheryport.vampire.Vampirism.villagerBlood(bloodVillager) == 300
                && com.witcheryport.vampire.Vampirism.takeVillagerBlood(bloodVillager, 10) == 10 && com.witcheryport.vampire.Vampirism.villagerBlood(bloodVillager) == 290);
        var vampState = com.witcheryport.vampire.Vampirism.get(fake);
        var vampOps = net.minecraft.resources.RegistryOps.create(net.minecraft.nbt.NbtOps.INSTANCE, level.registryAccess());
        var vampEnc = com.witcheryport.vampire.Vampirism.State.CODEC.codec().encodeStart(vampOps, vampState).result();
        check(failures, "the vampirism state survives saving", vampEnc.isPresent() && com.witcheryport.vampire.Vampirism.State.CODEC.codec().parse(vampOps, vampEnc.get()).result().filter(vampState::equals).isPresent());
        com.witcheryport.vampire.Vampirism.setLevel(fake, 5);
        com.witcheryport.vampire.Vampirism.setBlood(fake, 500);
        com.witcheryport.vampire.Vampirism.setPower(fake, com.witcheryport.vampire.Vampirism.Power.NONE);
        com.witcheryport.vampire.VampireEvents.cycle((net.minecraft.server.level.ServerPlayer) fake);
        check(failures, "the power key moves from none to drink", com.witcheryport.vampire.Vampirism.power(fake) == com.witcheryport.vampire.Vampirism.Power.DRINK);
        com.witcheryport.vampire.VampireEvents.cycle((net.minecraft.server.level.ServerPlayer) fake);
        com.witcheryport.vampire.VampireEvents.cycle((net.minecraft.server.level.ServerPlayer) fake);
        check(failures, "the power key reaches speed at level 5 and then wraps to none", com.witcheryport.vampire.Vampirism.power(fake) == com.witcheryport.vampire.Vampirism.Power.SPEED);
        com.witcheryport.vampire.VampireEvents.cycle((net.minecraft.server.level.ServerPlayer) fake);
        check(failures, "after speed the key returns to none", com.witcheryport.vampire.Vampirism.power(fake) == com.witcheryport.vampire.Vampirism.Power.NONE);
        com.witcheryport.vampire.Vampirism.setLevel(fake, 0);
        com.witcheryport.vampire.Vampirism.setLevel(fake, 0);
        var wolfPlayer = (net.minecraft.server.level.ServerPlayer) fake;
        com.witcheryport.werewolf.WerewolfPlayer.setLevel(fake, 0);
        check(failures, "a plain player is no werewolf", !com.witcheryport.werewolf.WerewolfPlayer.isWerewolf(fake) && com.witcheryport.werewolf.WerewolfPlayer.boost(fake) == null);
        check(failures, "infection gives level 1 once", com.witcheryport.werewolf.WerewolfEvents.infect(fake) && com.witcheryport.werewolf.WerewolfPlayer.level(fake) == 1
                && !com.witcheryport.werewolf.WerewolfEvents.infect(fake));
        com.witcheryport.werewolf.WerewolfPlayer.setLevel(fake, 9);
        float healthBefore = fake.getMaxHealth();
        com.witcheryport.werewolf.WerewolfPlayer.setForm(fake, com.witcheryport.werewolf.WerewolfPlayer.FORM_WOLF);
        check(failures, "the wolf form of level 9 adds 12 health", fake.getMaxHealth() == healthBefore + 12.0F);
        com.witcheryport.werewolf.WerewolfPlayer.setForm(fake, com.witcheryport.werewolf.WerewolfPlayer.FORM_NONE);
        check(failures, "turning human removes the boosts", fake.getMaxHealth() == healthBefore);
        net.minecraft.world.item.ItemStack charm = new net.minecraft.world.item.ItemStack(com.witcheryport.registry.WitcheryItems.ALL.get("mooncharm").get());
        fake.getInventory().add(charm);
        com.witcheryport.werewolf.WerewolfPlayer.setForm(fake, com.witcheryport.werewolf.WerewolfPlayer.FORM_WOLFMAN);
        com.witcheryport.werewolf.WerewolfEvents.update(wolfPlayer);
        check(failures, "a charm keeps the beast form outside the full moon", com.witcheryport.werewolf.WerewolfPlayer.form(fake) == com.witcheryport.werewolf.WerewolfPlayer.FORM_WOLFMAN);
        fake.getInventory().clearContent();
        com.witcheryport.werewolf.WerewolfEvents.update(wolfPlayer);
        check(failures, "without a charm the beast turns human when the moon is not full", com.witcheryport.werewolf.WerewolfPlayer.form(fake) == com.witcheryport.werewolf.WerewolfPlayer.FORM_NONE
                || com.witcheryport.entity.Werewolves.isFullMoon(level, fake.position()));
        var wolfOps = net.minecraft.resources.RegistryOps.create(net.minecraft.nbt.NbtOps.INSTANCE, level.registryAccess());
        var wolfState = com.witcheryport.werewolf.WerewolfPlayer.get(fake);
        var wolfEnc = com.witcheryport.werewolf.WerewolfPlayer.State.CODEC.codec().encodeStart(wolfOps, wolfState).result();
        check(failures, "the werewolf state survives saving", wolfEnc.isPresent() && com.witcheryport.werewolf.WerewolfPlayer.State.CODEC.codec().parse(wolfOps, wolfEnc.get()).result().filter(wolfState::equals).isPresent());
        com.witcheryport.werewolf.WerewolfPlayer.setLevel(fake, 0);
        var vp = (net.minecraft.server.level.ServerPlayer) fake;
        com.witcheryport.vampire.Vampirism.setLevel(fake, 0);
        check(failures, "quests cannot raise the level without the book", !com.witcheryport.vampire.Vampirism.canLevelUp(fake));
        com.witcheryport.vampire.Vampirism.setLevel(fake, 2);
        com.witcheryport.vampire.Vampirism.increaseCap(fake, 1);
        check(failures, "reading the first book allows level 3", com.witcheryport.vampire.Vampirism.cap(fake) == 3 && com.witcheryport.vampire.Vampirism.canLevelUp(fake));
        com.witcheryport.vampire.Vampirism.increaseCap(fake, 6);
        com.witcheryport.vampire.Vampirism.increaseCap(fake, 2);
        check(failures, "the cap only goes up", com.witcheryport.vampire.Vampirism.cap(fake) == 6);
        // iron cage for the villager quest
        net.minecraft.core.BlockPos cageCentre = new net.minecraft.core.BlockPos(100, 150, 100);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = 0; dy <= 1; dy++) {
                    if (dx != 0 || dz != 0) {
                        level.setBlock(cageCentre.offset(dx, dy, dz), net.minecraft.world.level.block.Blocks.IRON_BARS.defaultBlockState(), 3);
                    }
                }
                level.setBlock(cageCentre.offset(dx, 2, dz), net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState(), 3);
            }
        }
        var caged = spawn(level, net.minecraft.world.entity.EntityTypes.VILLAGER, new Vec3(100.5, 150, 100.5), made);
        check(failures, "a villager in an iron cage with a wooden roof counts as caged", com.witcheryport.vampire.VampireEvents.villagerIsInCage(caged));
        level.setBlock(cageCentre.offset(1, 0, 1), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(cageCentre.offset(-1, 1, 1), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        check(failures, "a cage with holes in it does not", !com.witcheryport.vampire.VampireEvents.villagerIsInCage(caged));
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = 0; dy <= 2; dy++) {
                    level.setBlock(cageCentre.offset(dx, dy, dz), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
        // the birth ritual place
        net.minecraft.core.BlockPos skull = new net.minecraft.core.BlockPos(-100, 160, -100);
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                level.setBlock(skull.offset(dx, -1, dz), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
                for (int dy = 0; dy <= 2; dy++) {
                    level.setBlock(skull.offset(dx, dy, dz), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
        int[][] ring = {{0, -3}, {1, -3}, {2, -3}, {2, -2}, {3, -2}, {3, -1}, {3, 0}, {3, 1}, {3, 2}, {2, 2}, {2, 3}, {1, 3}, {0, 3}, {-1, 3}, {-2, 3}, {-2, 2}, {-3, 2}, {-3, 1}, {-3, 0}};
        for (int[] o : ring) {
            level.setBlock(skull.offset(o[0], 0, o[1]), net.minecraft.world.level.block.Blocks.TRIPWIRE.defaultBlockState(), 3);
        }
        for (int dx = -3; dx <= 3; dx += 6) {
            for (int dz = -3; dz <= 3; dz += 6) {
                level.setBlock(skull.offset(dx, 0, dz), net.minecraft.world.level.block.Blocks.TORCH.defaultBlockState(), 3);
            }
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) {
                    level.setBlock(skull.offset(dx, 0, dz), net.minecraft.world.level.block.Blocks.REDSTONE_WIRE.defaultBlockState(), 3);
                }
            }
        }
        level.setBlock(skull, net.minecraft.world.level.block.Blocks.SKELETON_SKULL.defaultBlockState(), 3);
        check(failures, "the birth ritual place is recognised", com.witcheryport.item.GlassGobletItem.isRitual(level, skull));
        level.setBlock(skull.offset(0, 0, -3), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        check(failures, "with a piece of string missing it is not", !com.witcheryport.item.GlassGobletItem.isRitual(level, skull));
        level.setBlock(skull.offset(0, 0, -3), net.minecraft.world.level.block.Blocks.TRIPWIRE.defaultBlockState(), 3);
        net.minecraft.world.item.ItemStack chickenGoblet = new net.minecraft.world.item.ItemStack(com.witcheryport.registry.WitcheryItems.ALL.get("glassgoblet").get());
        fake.getInventory().setItem(0, chickenGoblet);
        var chicken = spawn(level, net.minecraft.world.entity.EntityTypes.CHICKEN, new Vec3(-99.5, 160, -99.5), made);
        com.witcheryport.item.GlassGobletItem.collectChickenBlood(vp, chicken);
        check(failures, "a chicken killed in the ritual fills the goblet with chicken blood", com.witcheryport.item.GlassGobletItem.bloodOwner(chickenGoblet).equals("chicken"));
        com.witcheryport.vampire.Vampirism.setLevel(fake, 0);
        chickenGoblet.getItem().finishUsingItem(chickenGoblet, level, fake);
        check(failures, "chicken blood does not make a vampire", !com.witcheryport.vampire.Vampirism.isVampire(fake));
        fake.getInventory().setItem(0, net.minecraft.world.item.ItemStack.EMPTY);
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int dy = -1; dy <= 0; dy++) {
                    level.setBlock(skull.offset(dx, dy, dz), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
        // the final conversion at a coffin
        com.witcheryport.vampire.Vampirism.setLevel(fake, 9);
        com.witcheryport.vampire.Vampirism.increaseCap(fake, 10);
        net.minecraft.world.item.ItemStack ownGoblet = new net.minecraft.world.item.ItemStack(com.witcheryport.registry.WitcheryItems.ALL.get("glassgoblet").get());
        ownGoblet.set(com.witcheryport.registry.WitcheryComponents.BLOOD_OWNER.get(), fake.getGameProfile().name());
        var coffinVictim = spawn(level, net.minecraft.world.entity.EntityTypes.VILLAGER, new Vec3(110.5, 150, 110.5), made);
        check(failures, "an untransfixed villager is not converted", !com.witcheryport.item.GlassGobletItem.tryConvertToVampire(vp, coffinVictim, ownGoblet));
        coffinVictim.addEffect(new net.minecraft.world.effect.MobEffectInstance(com.witcheryport.registry.WitcheryEffects.ALL.get("paralysed"), 400, 5));
        check(failures, "a transfixed villager with blood left is not converted", !com.witcheryport.item.GlassGobletItem.tryConvertToVampire(vp, coffinVictim, ownGoblet));
        com.witcheryport.vampire.Vampirism.takeVillagerBlood(coffinVictim, 300);
        check(failures, "without a coffin nearby it is not converted", !com.witcheryport.item.GlassGobletItem.tryConvertToVampire(vp, coffinVictim, ownGoblet));
        net.minecraft.core.BlockPos coffinPos = new net.minecraft.core.BlockPos(111, 150, 110);
        net.minecraft.world.level.block.Block coffinBlock = com.witcheryport.registry.WitcheryBlocks.ALL.containsKey("coffinblock")
                ? com.witcheryport.registry.WitcheryBlocks.ALL.get("coffinblock").get() : com.witcheryport.registry.WitcheryBlocks.ALL.get("coffin").get();
        level.setBlock(coffinPos, coffinBlock.defaultBlockState(), 3);
        check(failures, "drained, transfixed and by a coffin: the villager becomes a vampire and the player reaches level 10", com.witcheryport.item.GlassGobletItem.tryConvertToVampire(vp, coffinVictim, ownGoblet)
                && com.witcheryport.vampire.Vampirism.level(fake) == 10);
        var converted = level.getEntitiesOfClass(Vampire.class, coffinVictim.getBoundingBox().inflate(1.0));
        made.addAll(converted);
        check(failures, "a converted vampire makes the nearby coffin its home",
                converted.stream().anyMatch(convertedVampire -> convertedVampire.getCoffin().equals(coffinPos)));
        level.setBlock(coffinPos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        // sun grenade
        var burning = spawn(level, net.minecraft.world.entity.EntityTypes.ZOMBIE, new Vec3(120.5, 150, 120.5), made);
        com.witcheryport.vampire.VampireEvents.sunBurst(level, burning.blockPosition());
        check(failures, "a sun grenade sets the undead alight", burning.isOnFire());
        // speed, bat form, ultimates
        com.witcheryport.vampire.Vampirism.setLevel(fake, 7);
        com.witcheryport.vampire.Vampirism.setBlood(fake, 800);
        com.witcheryport.vampire.Vampirism.setPower(fake, com.witcheryport.vampire.Vampirism.Power.SPEED);
        com.witcheryport.vampire.VampireEvents.use(vp);
        check(failures, "the power key gives a speed boost for 10 blood", fake.hasEffect(net.minecraft.world.effect.MobEffects.SPEED) && com.witcheryport.vampire.Vampirism.blood(fake) == 790);
        fake.removeAllEffects();
        com.witcheryport.vampire.Vampirism.setPower(fake, com.witcheryport.vampire.Vampirism.Power.BAT);
        com.witcheryport.vampire.VampireEvents.use(vp);
        check(failures, "the power key turns a level 7 vampire into a bat that can fly", com.witcheryport.vampire.Vampirism.isBat(fake) && fake.getAbilities().mayfly && com.witcheryport.vampire.Vampirism.blood(fake) == 740);
        com.witcheryport.vampire.VampireEvents.use(vp);
        check(failures, "the power key turns the bat back", !com.witcheryport.vampire.Vampirism.isBat(fake) && !fake.getAbilities().mayfly);
        com.witcheryport.vampire.Vampirism.setLevel(fake, 10);
        com.witcheryport.vampire.Vampirism.setUltimate(fake, com.witcheryport.vampire.Vampirism.ULTIMATE_SWARM, 2);
        com.witcheryport.vampire.Vampirism.setPower(fake, com.witcheryport.vampire.Vampirism.Power.ULTIMATE);
        int batsBefore = level.getEntitiesOfClass(AttackBat.class, new net.minecraft.world.phys.AABB(fake.blockPosition()).inflate(30)).size();
        com.witcheryport.vampire.VampireEvents.use(vp);
        int batsAfter = level.getEntitiesOfClass(AttackBat.class, new net.minecraft.world.phys.AABB(fake.blockPosition()).inflate(30)).size();
        check(failures, "the swarm ultimate calls bats and spends a charge", batsAfter > batsBefore && com.witcheryport.vampire.Vampirism.ultimateCharges(fake) == 1);
        // a poppy for Lilith
        com.witcheryport.vampire.Vampirism.setLevel(fake, 6);
        vp.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.POPPY));
        check(failures, "Lilith takes a poppy from a level 6 vampire and raises them to 7", com.witcheryport.vampire.LilithOffers.offer(vp) && com.witcheryport.vampire.Vampirism.level(fake) == 7);
        vp.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
        var vampSaved = com.witcheryport.vampire.Vampirism.get(fake);
        var vampOps2 = net.minecraft.resources.RegistryOps.create(net.minecraft.nbt.NbtOps.INSTANCE, level.registryAccess());
        var vampEnc2 = com.witcheryport.vampire.Vampirism.State.CODEC.codec().encodeStart(vampOps2, vampSaved).result();
        check(failures, "the extended vampirism state survives saving", vampEnc2.isPresent() && com.witcheryport.vampire.Vampirism.State.CODEC.codec().parse(vampOps2, vampEnc2.get()).result().filter(vampSaved::equals).isPresent());
        com.witcheryport.vampire.Vampirism.setLevel(fake, 0);
        var fx = com.witcheryport.registry.WitcheryEffects.ALL;
        var dummy = spawn(level, net.minecraft.world.entity.EntityTypes.ZOMBIE, new Vec3(140.5, 150, 140.5), made);
        double baseSpeed = dummy.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        dummy.addEffect(new net.minecraft.world.effect.MobEffectInstance(fx.get("paralysed"), 600, 0));
        check(failures, "a paralysed creature cannot move", dummy.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) < 0.001 && baseSpeed > 0.01);
        dummy.removeEffect(fx.get("paralysed"));
        check(failures, "paralysis ends and the speed returns", Math.abs(dummy.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) - baseSpeed) < 0.0001);
        dummy.addEffect(new net.minecraft.world.effect.MobEffectInstance(fx.get("resizing"), 600, 2));
        check(failures, "the large resizing effect doubles the size", Math.abs(dummy.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.SCALE) - 2.0) < 0.001);
        dummy.removeEffect(fx.get("resizing"));
        dummy.addEffect(new net.minecraft.world.effect.MobEffectInstance(fx.get("resizing"), 600, 0));
        check(failures, "the small resizing effect makes a quarter of the size", Math.abs(dummy.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.SCALE) - 0.25) < 0.001);
        dummy.removeEffect(fx.get("resizing"));
        dummy.fallDistance = 10.0F;
        dummy.setDeltaMovement(0, -1.0, 0);
        com.witcheryport.effect.WitchEffectEvents.applyTick(level, dummy, "featherfall", 0, 100);
        check(failures, "feather fall slows a fall and caps the damage distance", dummy.getDeltaMovement().y == -0.2 && dummy.fallDistance == 6.0F);
        dummy.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
        dummy.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_CHESTPLATE));
        dummy.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_LEGGINGS));
        dummy.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_BOOTS));
        com.witcheryport.effect.WitchEffectEvents.applyTick(level, dummy, "illfitting", 0, 15);
        int worn = 0;
        for (var slot : new net.minecraft.world.entity.EquipmentSlot[] {net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET}) {
            worn += dummy.getItemBySlot(slot).isEmpty() ? 0 : 1;
        }
        check(failures, "an ill-fitting effect drops one piece of armour", worn == 3);
        dummy.addEffect(new net.minecraft.world.effect.MobEffectInstance(fx.get("wrappedinvine"), 600, 1));
        float healthBeforeFire = dummy.getHealth();
        dummy.hurtServer(level, level.damageSources().inFire(), 2.0F);
        check(failures, "wrapped in vines doubles fire damage", Math.abs((healthBeforeFire - dummy.getHealth()) - 4.0F) < 0.5F);
        dummy.removeEffect(fx.get("wrappedinvine"));
        var doomed = spawn(level, net.minecraft.world.entity.EntityTypes.ZOMBIE, new Vec3(142.5, 150, 140.5), made);
        com.witcheryport.effect.WitchEffectEvents.applyTick(level, doomed, "mortalcoil", 0, 1);
        check(failures, "the mortal coil kills when it ends", !doomed.isAlive());
        fake.setData(com.witcheryport.ritual.RiteState.KEPT_INVENTORY.get(), java.util.List.of(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 2)));
        var keptCodec = com.witcheryport.ritual.RiteState.KEPT_INVENTORY.get();
        check(failures, "kept inventory is stored on the player", fake.getData(keptCodec).size() == 1 && fake.getData(keptCodec).get(0).getCount() == 2);
        fake.setData(keptCodec, java.util.List.of());
        // ---- brewing in the cauldron
        java.util.List<String> badKeys = new java.util.ArrayList<>();
        for (String itemKey : new String[] {"minecraft:gunpowder", "witchery:ingredient_artichoke", "witchery:ingredient_batwool", "witchery:ingredient_wormwood", "minecraft:zombie_head",
                "witchery:ingredient_ashwood", "minecraft:cocoa_beans", "witchery:somniancotton", "witchery:ingredient_belladonna", "minecraft:lapis_lazuli", "minecraft:end_stone", "minecraft:red_wool",
                "minecraft:gold_nugget", "witchery:ingredient_berriesrowan", "witchery:ingredient_exhaleofthehornedone", "witchery:spanishmoss", "witchery:ingredient_mandrakeroot",
                "minecraft:nether_wart", "witchery:ingredient_tearofthegoddess", "witchery:ingredient_diamondvapour", "minecraft:diamond", "minecraft:nether_star",
                "witchery:ingredient_pentacle", "minecraft:glowstone_dust", "minecraft:blaze_rod", "witchery:ingredient_attunedstonecharged", "minecraft:redstone", "minecraft:obsidian",
                "witchery:seedsmindrake", "minecraft:fermented_spider_eye", "minecraft:nether_brick", "minecraft:brick", "minecraft:tropical_fish", "minecraft:cod", "witchery:ingredient_enderdew",
                "minecraft:wheat", "witchery:ingredient_wolfsbane", "witchery:bramble", "minecraft:gravel", "minecraft:spider_eye", "minecraft:sugar", "minecraft:pufferfish", "minecraft:magma_cream",
                "minecraft:golden_carrot", "minecraft:ghast_tear", "minecraft:blaze_powder", "minecraft:glistering_melon_slice", "minecraft:sugar_cane", "minecraft:leather", "minecraft:feather",
                "minecraft:red_mushroom", "minecraft:cobweb", "minecraft:wither_skeleton_skull", "witchery:ingredient_infernalblood", "minecraft:ink_sac", "minecraft:poppy",
                "witchery:ingredient_demonheart", "witchery:ingredient_dropofluck", "minecraft:rotten_flesh", "witchery:ingredient_disturbedcotton", "witchery:embermoss",
                "witchery:ingredient_mellifluoushunger", "witchery:ingredient_toeoffrog", "minecraft:golden_apple", "minecraft:enchanted_golden_apple", "witchery:ingredient_foulfume",
                "minecraft:short_grass", "minecraft:dead_bush", "minecraft:soul_sand", "witchery:ingredient_whiffofmagic", "witchery:ingredient_spectraldust", "minecraft:clay_ball",
                "minecraft:salmon", "witchery:voidbramble", "witchery:ingredient_hintofrebirth", "minecraft:emerald", "witchery:ingredient_focusedwill", "witchery:ingredient_redstonesoup",
                "minecraft:snowball", "minecraft:coal", "minecraft:stone", "minecraft:dandelion", "minecraft:bone_meal", "minecraft:apple", "minecraft:dirt", "minecraft:wheat_seeds",
                "witchery:ingredient_purifiedmilk", "witchery:ingredient_reekofmisfortune", "witchery:ingredient_batball", "witchery:ingredient_breathofthegoddess", "minecraft:slime_ball",
                "minecraft:carved_pumpkin", "minecraft:blue_orchid", "witchery:ingredient_oilofvitriol", "witchery:ingredient_web", "minecraft:vine", "minecraft:cactus",
                "witchery:ingredient_entbranch", "witchery:ingredient_icyneedle", "minecraft:stick", "witchery:ingredient_heartofgold", "witchery:ingredient_silverdust", "witchery:garlic",
                "witchery:glintweed", "witchery:ingredient_subduedspirit", "witchery:ingredient_odourofpurity", "minecraft:gold_ingot", "minecraft:ice", "witchery:ingredient_condensedfear",
                "witchery:ingredient_creeperheart"}) {
            var brewItem = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(itemKey));
            if (brewItem == net.minecraft.world.item.Items.AIR || com.witcheryport.brew.Brewing.actionFor(itemKey) == null) {
                badKeys.add(itemKey);
            }
        }
        check(failures, "every cauldron ingredient is a real item with an action " + badKeys, badKeys.isEmpty());
        var brewA = com.witcheryport.brew.Brewing.actionFor("minecraft:blaze_powder");
        check(failures, "an effect cannot be added to an empty brew (no capacity)", !com.witcheryport.brew.Brewing.canAdd(java.util.List.of(), brewA));
        var wartA = com.witcheryport.brew.Brewing.actionFor("minecraft:nether_wart");
        check(failures, "nether wart gives capacity", com.witcheryport.brew.Brewing.canAdd(java.util.List.of(), wartA));
        var brewData = new com.witcheryport.brew.BrewData(java.util.List.of(), 0);
        for (String ingredient : new String[] {"minecraft:gunpowder", "minecraft:nether_wart", "minecraft:blaze_powder"}) {
            var action = com.witcheryport.brew.Brewing.actionFor(ingredient);
            check(failures, "can add " + ingredient, com.witcheryport.brew.Brewing.canAdd(brewData.items(), action));
            brewData = com.witcheryport.brew.Brewing.add(brewData, action);
        }
        check(failures, "the brew remembers its ingredients in order and is a splash", brewData.items().equals(java.util.List.of("minecraft:gunpowder", "minecraft:nether_wart", "minecraft:blaze_powder"))
                && com.witcheryport.brew.Brewing.isSplash(brewData.items()) && brewData.color() != 0);
        check(failures, "a second dispersal replaces the first", com.witcheryport.brew.Brewing.add(brewData, com.witcheryport.brew.Brewing.actionFor("witchery:ingredient_batwool")).items().get(0)
                .equals("minecraft:nether_wart"));
        check(failures, "the brew needs 250 power (nether wart 50 + blaze powder 200)", com.witcheryport.brew.Brewing.power(brewData.items()) == 250);
        String brewName = com.witcheryport.brew.Brewing.name(brewData.items()).getString();
        check(failures, "the brew has a name " + brewName, !brewName.isEmpty());
        net.minecraft.world.item.ItemStack bottle = com.witcheryport.brew.Brewing.bottle(brewData, new net.minecraft.world.item.ItemStack(com.witcheryport.registry.WitcheryItems.ALL.get("brewbottle").get()));
        check(failures, "a bottle carries the brew, a name and a tint", bottle.has(com.witcheryport.registry.WitcheryComponents.BREW.get()) && bottle.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)
                && bottle.has(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA));
        var drinkBrew = new com.witcheryport.brew.BrewData(java.util.List.of("minecraft:nether_wart", "minecraft:blaze_powder"), 0);
        fake.removeAllEffects();
        com.witcheryport.brew.Brewing.drink(level, fake, drinkBrew.items());
        check(failures, "drinking blaze powder gives strength", fake.hasEffect(net.minecraft.world.effect.MobEffects.STRENGTH));
        fake.removeAllEffects();
        var invertedBrew = new com.witcheryport.brew.BrewData(java.util.List.of("minecraft:nether_wart", "minecraft:fermented_spider_eye", "minecraft:blaze_powder"), 0);
        com.witcheryport.brew.Brewing.drink(level, fake, invertedBrew.items());
        check(failures, "an inverted brew of blaze powder weakens", fake.hasEffect(net.minecraft.world.effect.MobEffects.WEAKNESS) && !fake.hasEffect(net.minecraft.world.effect.MobEffects.STRENGTH));
        fake.removeAllEffects();
        var potentBrew = new com.witcheryport.brew.BrewData(java.util.List.of("minecraft:glowstone_dust", "minecraft:nether_wart", "minecraft:blaze_powder"), 0);
        com.witcheryport.brew.Brewing.drink(level, fake, potentBrew.items());
        var potent = fake.getEffect(net.minecraft.world.effect.MobEffects.STRENGTH);
        check(failures, "glowstone makes the effect stronger", potent != null && potent.getAmplifier() == 1);
        fake.removeAllEffects();
        var splashTarget = spawn(level, net.minecraft.world.entity.EntityTypes.PIG, new Vec3(150.5, 150, 150.5), made);
        com.witcheryport.brew.Brewing.impact(level, new com.witcheryport.brew.BrewData(java.util.List.of("minecraft:gunpowder", "minecraft:nether_wart", "minecraft:spider_eye"), 0).items(),
                splashTarget.position(), splashTarget, null, null, null);
        check(failures, "a thrown splash of spider eye poisons what it hits", splashTarget.hasEffect(net.minecraft.world.effect.MobEffects.POISON));
        net.minecraft.core.BlockPos cauldronPos = new net.minecraft.core.BlockPos(160, 150, 160);
        level.setBlock(cauldronPos, com.witcheryport.registry.WitcheryBlocks.ALL.get("cauldron").get().defaultBlockState(), 3);
        var cauldronEntity = (com.witcheryport.block.entity.CauldronBlockEntity) level.getBlockEntity(cauldronPos);
        check(failures, "the cauldron has a block entity", cauldronEntity != null);
        if (cauldronEntity != null) {
            check(failures, "the cauldron takes water to its limit", cauldronEntity.fill(1000) == 1000 && cauldronEntity.fill(5000) == 2000 && cauldronEntity.getWater() == 3000);
            check(failures, "a cold cauldron does not take ingredients", !cauldronEntity.addItem(com.witcheryport.brew.Brewing.actionFor("minecraft:nether_wart")));
            check(failures, "draining a bucket leaves 2000", cauldronEntity.drain(1000) == 1000 && cauldronEntity.getWater() == 2000);
            cauldronEntity.drain(5000);
            check(failures, "an empty cauldron is empty", !cauldronEntity.isFilled());
        }
        level.setBlock(cauldronPos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        long lastRites = com.witcheryport.ritual.RiteRegistry.all().stream().filter(r -> java.util.Set.of(44, 56, 64, 69, 84, 85, 86, 94).contains(r.id())).count();
        check(failures, "the last eight rituals (44, 56, 64, 69, 84-86, 94) are registered (" + lastRites + ")", lastRites == 8);
        check(failures, "every biome of the climate foci exists " + missingFociBiomes(level), missingFociBiomes(level).isEmpty());
        fake.setData(com.witcheryport.ritual.RiteState.MANIFEST.get(), 300);
        check(failures, "manifest duration is stored", fake.getData(com.witcheryport.ritual.RiteState.MANIFEST.get()) == 300);
        fake.setData(com.witcheryport.ritual.RiteState.PRIOR.get(), new com.witcheryport.ritual.RiteState.Prior(List.of(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 3)), java.util.Optional.of(new Vec3(1, 2, 3))));
        var priorCodec = com.witcheryport.ritual.RiteState.Prior.CODEC.codec();
        var ops = net.minecraft.resources.RegistryOps.create(net.minecraft.nbt.NbtOps.INSTANCE, level.registryAccess());
        var encoded = priorCodec.encodeStart(ops, fake.getData(com.witcheryport.ritual.RiteState.PRIOR.get()));
        var decoded = encoded.result().flatMap(tag -> priorCodec.parse(ops, tag).result());
        check(failures, "the prior incarnation state survives saving", decoded.isPresent() && decoded.get().items().size() == 1 && decoded.get().items().get(0).getCount() == 3 && decoded.get().death().isPresent());
        fake.setData(com.witcheryport.ritual.RiteState.PRIOR.get(), com.witcheryport.ritual.RiteState.Prior.EMPTY);
        fake.setData(com.witcheryport.ritual.RiteState.MANIFEST.get(), 0);
        com.witcheryport.infusion.Infusions.clear(fake);
        made.forEach(Entity::discard);
        if (failures.isEmpty()) {
            source.sendSuccess(() -> Component.literal("goblin selftest: all checks passed"), false);
        } else {
            failures.forEach(failure -> source.sendFailure(Component.literal("goblin selftest FAILED: " + failure)));
        }
        return failures.size();
    }

    private static void check(List<String> failures, String what, boolean ok) {
        if (!ok) {
            failures.add(what);
        }
    }

    /** Biome names of the climate foci that are not in the registry. */
    public static List<String> missingFociBiomes(ServerLevel level) {
        return com.witcheryport.ritual.rite.LateRites.missingBiomes(level);
    }

    private static <T extends Entity> T spawn(ServerLevel level, EntityType<T> type, Vec3 at, List<Entity> made) {
        T entity = type.create(level, EntitySpawnReason.COMMAND);
        entity.setPos(at.x, at.y, at.z);
        level.addFreshEntity(entity);
        made.add(entity);
        return entity;
    }
}
