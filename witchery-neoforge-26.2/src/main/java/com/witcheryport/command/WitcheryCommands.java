package com.witcheryport.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.witcheryport.Witchery;
import com.witcheryport.block.entity.CircleBlockEntity;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Developer and admin commands: {@code /witchery ritual <pos>} starts the ritual at a circle block, as a right-click would. */
@EventBusSubscriber(modid = Witchery.MODID)
public final class WitcheryCommands {
    private WitcheryCommands() {
    }

    @SubscribeEvent
    static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("chant").then(Commands.argument("phrase", StringArgumentType.greedyString()).executes(context -> {
            var source = context.getSource();
            var player = source.getPlayerOrException();
            String phrase = StringArgumentType.getString(context, "phrase").toLowerCase(java.util.Locale.ROOT)
                    .replace("'", "").replace(",", "").trim().replaceAll("\\s+", " ");
            if (player.level().dimension() == com.witcheryport.registry.WitcheryDimensions.MIRROR) {
                if (phrase.equals("mirror mirror send me home")) return com.witcheryport.dimension.MirrorWorld.chant(player, false) ? 1 : 0;
                if (phrase.equals("mirror mirror i give up")) return com.witcheryport.dimension.MirrorWorld.chant(player, true) ? 1 : 0;
            }
            source.sendFailure(Component.translatable("message.witchery.mirror.unknown_chant"));
            return 0;
        })));
        dispatcher.register(Commands.literal("witchery").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("ui")
                        .then(Commands.literal("sounds").executes(context -> com.witcheryport.SoundSelfTest.run(context.getSource())))
                        .then(Commands.literal("config").executes(context -> com.witcheryport.ConfigSelfTest.run(context.getSource()))
                                .then(Commands.literal("rules").executes(context -> com.witcheryport.ConfigRulesSelfTest.run(context.getSource()))))
                        .then(Commands.literal("eggs").executes(context -> com.witcheryport.item.SpawnEggSelfTest.run(context.getSource())))
                        .then(Commands.literal("creative").executes(context -> com.witcheryport.registry.CreativeTabSelfTest.run(context.getSource()))))
                .then(Commands.literal("books")
                        .then(Commands.literal("open").executes(context -> com.witcheryport.book.BookOpenSelfTest.run(context.getSource())))
                        .then(Commands.literal("craft").executes(context -> com.witcheryport.book.BookCraftSelfTest.run(context.getSource())))
                        .then(Commands.literal("kettle").executes(context -> com.witcheryport.book.BookKettleSelfTest.run(context.getSource())))
                        .then(Commands.literal("cauldron").executes(context -> com.witcheryport.book.BookCauldronSelfTest.run(context.getSource())))
                        .then(Commands.literal("recipes").executes(context -> com.witcheryport.book.BookRecipesSelfTest.run(context.getSource())))
                        .then(Commands.literal("vampire").executes(context -> com.witcheryport.book.BookVampireSelfTest.run(context.getSource())))
                        .then(Commands.literal("biomes").executes(context -> com.witcheryport.book.BookBiomesSelfTest.run(context.getSource())))
                        .then(Commands.literal("symbols").executes(context -> com.witcheryport.book.BookSymbolsSelfTest.run(context.getSource())))
                        .then(Commands.literal("rites").executes(context -> com.witcheryport.book.BookRitesSelfTest.run(context.getSource())))
                        .then(Commands.literal("burning").executes(context -> com.witcheryport.book.BookBurningSelfTest.run(context.getSource())))
                        .then(Commands.literal("herbs").executes(context -> com.witcheryport.book.BookHerbSelfTest.run(context.getSource())))
                        .then(Commands.literal("machines").executes(context -> com.witcheryport.block.entity.BookMachineSelfTest.run(context.getSource()))))
                .then(Commands.literal("ritual").then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .then(Commands.literal("coven").then(Commands.argument("size", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 6)).executes(context -> {
                            ServerLevel level = context.getSource().getLevel();
                            BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, "pos");
                            if (level.getBlockEntity(pos) instanceof CircleBlockEntity circle) {
                                int started = circle.activate(level, context.getSource().getPlayer(), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "size"));
                                context.getSource().sendSuccess(() -> Component.literal("Rituals started at the circle: " + started), true);
                                return started;
                            }
                            return 0;
                        })))
                        .executes(context -> {
                    CommandSourceStack source = context.getSource();
                    ServerLevel level = source.getLevel();
                    BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, "pos");
                    if (level.getBlockEntity(pos) instanceof CircleBlockEntity circle) {
                        int started = circle.activate(level, source.getPlayer());
                        source.sendSuccess(() -> Component.literal("Rituals started at the circle: " + started), true);
                        return started;
                    }
                    source.sendFailure(Component.literal("There is no ritual circle at that position"));
                    return 0;
                })))
                .then(Commands.literal("coven")
                        .then(Commands.literal("fill").then(Commands.argument("members", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 6)).executes(context -> {
                            net.minecraft.server.level.ServerPlayer player = context.getSource().getPlayerOrException();
                            int wanted = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "members");
                            while (com.witcheryport.coven.Coven.size(player) < wanted) {
                                com.witcheryport.coven.Coven.add(player, new com.witcheryport.coven.Coven.Member(
                                        com.witcheryport.entity.CovenWitch.generateName(player.getRandom()), player.getRandom().nextInt(5)));
                            }
                            context.getSource().sendSuccess(() -> Component.literal("Your coven now has " + com.witcheryport.coven.Coven.size(player) + " witches"), true);
                            return wanted;
                        })))
                        .then(Commands.literal("clear").executes(context -> {
                            net.minecraft.server.level.ServerPlayer player = context.getSource().getPlayerOrException();
                            player.setData(com.witcheryport.coven.Coven.MEMBERS.get(), new java.util.ArrayList<>());
                            context.getSource().sendSuccess(() -> Component.literal("Your coven is gone"), true);
                            return 1;
                        })))
                .then(Commands.literal("familiar")
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.familiar.FamiliarSelfTest.run(context.getSource())))
                        .then(Commands.literal("status").executes(context -> {
                            net.minecraft.server.level.ServerPlayer player = context.getSource().getPlayerOrException();
                            com.witcheryport.familiar.Familiar.Bond bond = com.witcheryport.familiar.Familiar.bond(player);
                            if (bond.type() == com.witcheryport.familiar.Familiar.NONE) {
                                context.getSource().sendSuccess(() -> Component.translatable("witchery.familiar.none"), false);
                            } else {
                                context.getSource().sendSuccess(() -> Component.translatable("witchery.familiar.status", bond.name(), bond.type(),
                                        bond.summoned() ? "out" : "waiting"), false);
                            }
                            return bond.type();
                        })))
                .then(Commands.literal("werewolf")
                        .then(Commands.literal("altar").executes(context -> com.witcheryport.werewolf.WolfAltarSelfTest.run(context.getSource())))
                        .then(Commands.literal("forms").executes(context -> com.witcheryport.werewolf.WolfFormSelfTest.run(context.getSource())))
                        .then(Commands.literal("digging").executes(context -> com.witcheryport.werewolf.WolfDiggingSelfTest.run(context.getSource())))
                        .then(Commands.literal("level").then(Commands.argument("level", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 10)).executes(context -> {
                            net.minecraft.server.level.ServerPlayer player = context.getSource().getPlayerOrException();
                            int level = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "level");
                            com.witcheryport.werewolf.WerewolfPlayer.setLevel(player, level);
                            context.getSource().sendSuccess(() -> Component.literal("Werewolf level " + level), true);
                            return level;
                        })))
                        .then(Commands.literal("form").then(Commands.argument("form", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 2)).executes(context -> {
                            net.minecraft.server.level.ServerPlayer player = context.getSource().getPlayerOrException();
                            int form = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "form");
                            com.witcheryport.werewolf.WerewolfPlayer.setForm(player, form);
                            context.getSource().sendSuccess(() -> Component.literal("Form " + form + " (0 human, 1 wolf, 2 wolfman)"), true);
                            return form;
                        })))
                        .then(Commands.literal("status").executes(context -> {
                            net.minecraft.server.level.ServerPlayer player = context.getSource().getPlayerOrException();
                            var s = com.witcheryport.werewolf.WerewolfPlayer.get(player);
                            context.getSource().sendSuccess(() -> Component.translatable("witchery.werewolf.status", s.level(), Component.translatable("witchery.werewolf.form." + s.form())), false);
                            return s.level();
                        })))
                .then(Commands.literal("vampire")
                        .then(Commands.literal("coffin").executes(context -> com.witcheryport.vampire.CoffinSelfTest.run(context.getSource())))
                        .then(Commands.literal("garland").executes(context -> com.witcheryport.vampire.GarlicGarlandSelfTest.run(context.getSource())))
                        .then(Commands.literal("crucible").executes(context -> com.witcheryport.vampire.BloodCrucibleSelfTest.run(context.getSource())))
                        .then(Commands.literal("level").then(Commands.argument("level", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 10)).executes(context -> {
                            net.minecraft.server.level.ServerPlayer player = context.getSource().getPlayerOrException();
                            int level = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "level");
                            com.witcheryport.vampire.Vampirism.setLevel(player, level);
                            context.getSource().sendSuccess(() -> Component.literal("Vampire level " + level), true);
                            return level;
                        })))
                        .then(Commands.literal("cap").then(Commands.argument("cap", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 10)).executes(context -> {
                            net.minecraft.server.level.ServerPlayer player = context.getSource().getPlayerOrException();
                            int cap = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "cap");
                            com.witcheryport.vampire.Vampirism.increaseCap(player, cap);
                            context.getSource().sendSuccess(() -> Component.literal("Quest level cap " + com.witcheryport.vampire.Vampirism.cap(player)), true);
                            return cap;
                        })))
                        .then(Commands.literal("ultimate").then(Commands.argument("kind", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 3)).executes(context -> {
                            net.minecraft.server.level.ServerPlayer player = context.getSource().getPlayerOrException();
                            int kind = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "kind");
                            com.witcheryport.vampire.Vampirism.setUltimate(player, kind, 5);
                            context.getSource().sendSuccess(() -> Component.literal("Ultimate " + kind + " (1 storm, 2 swarm, 3 farm) with 5 charges"), true);
                            return kind;
                        })))
                        .then(Commands.literal("blood").then(Commands.argument("amount", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 3000)).executes(context -> {
                            net.minecraft.server.level.ServerPlayer player = context.getSource().getPlayerOrException();
                            int amount = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "amount");
                            com.witcheryport.vampire.Vampirism.setBlood(player, amount);
                            return amount;
                        })))
                        .then(Commands.literal("power").then(Commands.argument("name", com.mojang.brigadier.arguments.StringArgumentType.word()).executes(context -> {
                            net.minecraft.server.level.ServerPlayer player = context.getSource().getPlayerOrException();
                            String name = com.mojang.brigadier.arguments.StringArgumentType.getString(context, "name").toUpperCase(java.util.Locale.ROOT);
                            try {
                                return com.witcheryport.vampire.VampireEvents.select(player, com.witcheryport.vampire.Vampirism.Power.valueOf(name)) ? 1 : 0;
                            } catch (IllegalArgumentException e) {
                                context.getSource().sendFailure(Component.literal("Powers: none, drink, mesmerize, speed"));
                                return 0;
                            }
                        })))
                        .then(Commands.literal("status").executes(context -> {
                            net.minecraft.server.level.ServerPlayer player = context.getSource().getPlayerOrException();
                            var s = com.witcheryport.vampire.Vampirism.get(player);
                            context.getSource().sendSuccess(() -> Component.translatable("witchery.vampire.status", s.level(), s.blood(),
                                    com.witcheryport.vampire.Vampirism.maxBlood(s.level()), s.humanBlood(), com.witcheryport.vampire.Vampirism.power(player).name().toLowerCase(java.util.Locale.ROOT)), false);
                            return s.level();
                        })))
                .then(Commands.literal("goblin")
                        .then(Commands.literal("gods").executes(context -> com.witcheryport.entity.GoblinGodsSelfTest.run(context.getSource(), "run"))
                                .then(Commands.literal("save").executes(context -> com.witcheryport.entity.GoblinGodsSelfTest.run(context.getSource(), "save")))
                                .then(Commands.literal("resume").executes(context -> com.witcheryport.entity.GoblinGodsSelfTest.run(context.getSource(), "resume"))))
                        .then(Commands.literal("worship").executes(context -> com.witcheryport.entity.GoblinWorshipSelfTest.run(context.getSource()))
                                .then(Commands.literal("live").executes(context -> com.witcheryport.entity.GoblinWorshipSelfTest.live(context.getSource()))))
                        .then(Commands.literal("statue")
                                .executes(context -> com.witcheryport.entity.GoblinStatueSelfTest.run(context.getSource(), "run"))
                                .then(Commands.literal("save").executes(context -> com.witcheryport.entity.GoblinStatueSelfTest.run(context.getSource(), "save")))
                                .then(Commands.literal("resume").executes(context -> com.witcheryport.entity.GoblinStatueSelfTest.run(context.getSource(), "resume"))))
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.entity.GoblinSelfTest.run(context.getSource())))
                        .then(Commands.literal("village")
                                .executes(context -> com.witcheryport.entity.GoblinVillageSelfTest.run(context.getSource(), "run"))
                                .then(Commands.literal("save").executes(context -> com.witcheryport.entity.GoblinVillageSelfTest.run(context.getSource(), "save")))
                                .then(Commands.literal("resume").executes(context -> com.witcheryport.entity.GoblinVillageSelfTest.run(context.getSource(), "resume"))))
                        .then(Commands.literal("dig").executes(context -> com.witcheryport.entity.GoblinDigSelfTest.run(context.getSource())))
                        .then(Commands.literal("carry")
                                .executes(context -> com.witcheryport.entity.GoblinCarrySelfTest.run(context.getSource(), "run"))
                                .then(Commands.literal("save").executes(context -> com.witcheryport.entity.GoblinCarrySelfTest.run(context.getSource(), "save")))
                                .then(Commands.literal("resume").executes(context -> com.witcheryport.entity.GoblinCarrySelfTest.run(context.getSource(), "resume")))))
                .then(Commands.literal("hunt")
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.item.HuntSelfTest.run(context.getSource()))))
                .then(Commands.literal("hunter")
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.entity.WitchHunterSelfTest.run(context.getSource()))))
                .then(Commands.literal("handbow")
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.item.HandBowSelfTest.run(context.getSource()))))
                .then(Commands.literal("weapon")
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.item.WeaponSelfTest.run(context.getSource()))))
                .then(Commands.literal("poppet")
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.item.PoppetSelfTest.run(context.getSource()))))
                .then(Commands.literal("overworld")
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.infusion.OverworldSmeltingSelfTest.run(context.getSource()))))
                .then(Commands.literal("infernal")
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.infusion.InfernalMovementSelfTest.run(context.getSource()))))
                .then(Commands.literal("broom")
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.entity.BroomSelfTest.run(context.getSource()))))
                .then(Commands.literal("block8")
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.entity.BlockEightSelfTest.run(context.getSource()))))
                .then(Commands.literal("owl")
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.entity.OwlDeliverySelfTest.run(context.getSource()))))
                .then(Commands.literal("monkey")
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.entity.MonkeyTransportSelfTest.run(context.getSource()))))
                .then(Commands.literal("bosses")
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.entity.BossAttackSelfTest.run(context.getSource()))))
                .then(Commands.literal("eye")
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.prediction.RemoteViewingSelfTest.run(context.getSource()))))
                .then(Commands.literal("clothes")
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.item.ClothesSelfTest.run(context.getSource()))))
                .then(Commands.literal("charm")
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.item.CharmSelfTest.run(context.getSource()))))
                .then(Commands.literal("mutation")
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.item.MutationSelfTest.run(context.getSource()))))
                .then(Commands.literal("urn")
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.item.LeonardsUrnSelfTest.run(context.getSource()))))
                .then(Commands.literal("symbols")
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.infusion.SpellProjectileSelfTest.run(context.getSource())))
                        .then(Commands.literal("effects").executes(context -> com.witcheryport.infusion.BranchSpellsSelfTest.run(context.getSource())))
                        .then(Commands.literal("preview").executes(context -> com.witcheryport.infusion.SpellProjectileSelfTest.preview(context.getSource().getPlayerOrException()))))
                .then(Commands.literal("spirititems")
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.item.SpiritItemsSelfTest.run(context.getSource()))))
                .then(Commands.literal("fetish")
                        .then(Commands.literal("spectral").executes(context -> com.witcheryport.block.FetishEffectsSelfTest.spectral(context.getSource())))
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.block.FetishSelfTest.run(context.getSource())))
                        .then(Commands.literal("effects").executes(context -> com.witcheryport.block.FetishEffectsSelfTest.run(context.getSource()))))
                .then(Commands.literal("protection")
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.item.ProtectionSelfTest.run(context.getSource()))))
                .then(Commands.literal("plants")
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.item.PlantSelfTest.run(context.getSource()))))
                .then(Commands.literal("blocks")
                        .then(Commands.literal("markers")
                                .executes(context -> com.witcheryport.block.AreaMarkerSelfTest.run(context.getSource(), "run"))
                                .then(Commands.literal("curse").executes(context -> com.witcheryport.ritual.CurseMarkerSelfTest.run(context.getSource())))
                                .then(Commands.literal("pull").executes(context -> com.witcheryport.block.TargetMarkerSelfTest.run(context.getSource(), true)))
                                .then(Commands.literal("brew").executes(context -> com.witcheryport.block.TargetMarkerSelfTest.run(context.getSource(), false)))
                                .then(Commands.literal("check").then(Commands.argument("target", EntityArgument.entity())
                                        .executes(context -> com.witcheryport.block.AreaMarkerSelfTest.checkTarget(
                                                context.getSource(), EntityArgument.getEntity(context, "target")))))
                                .then(Commands.literal("save").executes(context -> com.witcheryport.block.AreaMarkerSelfTest.run(context.getSource(), "save")))
                                .then(Commands.literal("unloaded").executes(context -> com.witcheryport.block.AreaMarkerSelfTest.run(context.getSource(), "unloaded")))
                                .then(Commands.literal("reload").executes(context -> com.witcheryport.block.AreaMarkerSelfTest.run(context.getSource(), "reload")))
                                .then(Commands.literal("resume").executes(context -> com.witcheryport.block.AreaMarkerSelfTest.run(context.getSource(), "resume"))))
                        .then(Commands.literal("goddess")
                                .executes(context -> com.witcheryport.block.GoddessSelfTest.run(context.getSource(), "run"))
                                .then(Commands.literal("disabled").executes(context -> com.witcheryport.block.GoddessSelfTest.run(context.getSource(), "disabled")))
                                .then(Commands.literal("enabled").executes(context -> com.witcheryport.block.GoddessSelfTest.run(context.getSource(), "enabled")))
                                .then(Commands.literal("save").executes(context -> com.witcheryport.block.GoddessSelfTest.run(context.getSource(), "save")))
                                .then(Commands.literal("resume").executes(context -> com.witcheryport.block.GoddessSelfTest.run(context.getSource(), "resume"))))
                        .then(Commands.literal("statues")
                                .executes(context -> com.witcheryport.block.StatueSelfTest.run(context.getSource(), "run"))
                                .then(Commands.literal("save").executes(context -> com.witcheryport.block.StatueSelfTest.run(context.getSource(), "save")))
                                .then(Commands.literal("resume").executes(context -> com.witcheryport.block.StatueSelfTest.run(context.getSource(), "resume"))))
                        .then(Commands.literal("leech").then(Commands.literal("inventory").executes(context -> com.witcheryport.block.LeechChestSelfTest.run(context.getSource())))
                                .then(Commands.literal("taglock").executes(context -> com.witcheryport.block.LeechTaglockSelfTest.run(context.getSource(), "taglock")))
                                .then(Commands.literal("signal").executes(context -> com.witcheryport.block.LeechSignalSelfTest.run(context.getSource())))
                                .then(Commands.literal("save").executes(context -> com.witcheryport.block.LeechTaglockSelfTest.run(context.getSource(), "save")))
                                .then(Commands.literal("resume").executes(context -> com.witcheryport.block.LeechTaglockSelfTest.run(context.getSource(), "resume"))))
                        .then(Commands.literal("daylight").executes(context -> com.witcheryport.block.DaylightCollectorSelfTest.run(context.getSource())))
                        .then(Commands.literal("silvervat").executes(context -> com.witcheryport.block.SilverVatSelfTest.run(context.getSource())))
                        .then(Commands.literal("traps").executes(context -> com.witcheryport.block.TrapSelfTest.run(context.getSource())))
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.block.SpecialBlockSelfTest.run(context.getSource()))))
                .then(Commands.literal("structures")
                        .then(Commands.literal("village").then(Commands.literal("wall").then(Commands.literal("select")
                                .executes(context -> com.witcheryport.worldgen.VillageWallSelectionSelfTest.run(context.getSource()))
                                .then(Commands.literal("save").executes(context -> com.witcheryport.worldgen.VillageWallSelectionSelfTest.persistence(context.getSource(), false)))
                                .then(Commands.literal("resume").executes(context -> com.witcheryport.worldgen.VillageWallSelectionSelfTest.persistence(context.getSource(), true))))))
                        .then(Commands.literal("village").then(Commands.literal("wall").then(Commands.literal("plan")
                                .executes(context -> com.witcheryport.worldgen.VillageWallSelfTest.run(context.getSource())))))
                        .then(Commands.literal("village").then(Commands.literal("wall").then(Commands.literal("build")
                                .executes(context -> com.witcheryport.worldgen.VillageWallBuildSelfTest.run(context.getSource())))))
                        .then(Commands.literal("village").then(Commands.literal("wall")
                                .then(Commands.literal("inspect").executes(context -> com.witcheryport.worldgen.VillageWallInspection.run(context.getSource(), "inspect")))
                                .then(Commands.literal("verify").executes(context -> com.witcheryport.worldgen.VillageWallInspection.run(context.getSource(), "verify")))
                                .then(Commands.literal("save").executes(context -> com.witcheryport.worldgen.VillageWallInspection.run(context.getSource(), "save")))
                                .then(Commands.literal("resume").executes(context -> com.witcheryport.worldgen.VillageWallInspection.run(context.getSource(), "resume")))))
                        .then(Commands.literal("village").then(Commands.literal("keep")
                                .executes(context -> com.witcheryport.worldgen.VillageFortificationSelfTest.plan(context.getSource(), true))
                                .then(Commands.literal("inspect").executes(context -> com.witcheryport.worldgen.VillageFortificationSelfTest.inspect(context.getSource(), true, false)))
                                .then(Commands.literal("verify").executes(context -> com.witcheryport.worldgen.VillageFortificationSelfTest.inspect(context.getSource(), true, true)))))
                        .then(Commands.literal("village").then(Commands.literal("tower")
                                .executes(context -> com.witcheryport.worldgen.VillageFortificationSelfTest.plan(context.getSource(), false))
                                .then(Commands.literal("inspect").executes(context -> com.witcheryport.worldgen.VillageFortificationSelfTest.inspect(context.getSource(), false, false)))
                                .then(Commands.literal("verify").executes(context -> com.witcheryport.worldgen.VillageFortificationSelfTest.inspect(context.getSource(), false, true)))))
                        .then(Commands.literal("village").then(Commands.literal("bookshop")
                                .executes(context -> com.witcheryport.worldgen.VillageBookshopSelfTest.plan(context.getSource(), true))
                                .then(Commands.literal("disabled").executes(context -> com.witcheryport.worldgen.VillageBookshopSelfTest.plan(context.getSource(), false)))
                                .then(Commands.literal("loot").executes(context -> com.witcheryport.worldgen.VillageBookshopSelfTest.loot(context.getSource(), false)))
                                .then(Commands.literal("empty_loot").executes(context -> com.witcheryport.worldgen.VillageBookshopSelfTest.loot(context.getSource(), true)))
                                .then(Commands.literal("custom_loot").executes(context -> com.witcheryport.worldgen.VillageBookshopSelfTest.customLoot(context.getSource())))
                                .then(Commands.literal("fixture_place").executes(context -> com.witcheryport.worldgen.VillageBookshopSelfTest.fixture(context.getSource(), "place")))
                                .then(Commands.literal("fixture_verify").executes(context -> com.witcheryport.worldgen.VillageBookshopSelfTest.fixture(context.getSource(), "verify")))
                                .then(Commands.literal("fixture_save").executes(context -> com.witcheryport.worldgen.VillageBookshopSelfTest.fixture(context.getSource(), "save")))
                                .then(Commands.literal("fixture_resume").executes(context -> com.witcheryport.worldgen.VillageBookshopSelfTest.fixture(context.getSource(), "resume")))
                                .then(Commands.literal("fixture_empty_verify").executes(context -> com.witcheryport.worldgen.VillageBookshopSelfTest.fixture(context.getSource(), "empty_verify")))
                                .then(Commands.literal("fixture_empty_save").executes(context -> com.witcheryport.worldgen.VillageBookshopSelfTest.fixture(context.getSource(), "empty_save")))
                                .then(Commands.literal("inspect").executes(context -> com.witcheryport.worldgen.VillageBookshopSelfTest.inspect(context.getSource(), "inspect")))
                                .then(Commands.literal("verify").executes(context -> com.witcheryport.worldgen.VillageBookshopSelfTest.inspect(context.getSource(), "verify")))
                                .then(Commands.literal("save").executes(context -> com.witcheryport.worldgen.VillageBookshopSelfTest.inspect(context.getSource(), "save")))
                                .then(Commands.literal("resume").executes(context -> com.witcheryport.worldgen.VillageBookshopSelfTest.inspect(context.getSource(), "resume")))
                                .then(Commands.literal("absent").executes(context -> com.witcheryport.worldgen.VillageBookshopSelfTest.inspect(context.getSource(), "absent")))
                                .then(Commands.literal("empty_verify").executes(context -> com.witcheryport.worldgen.VillageBookshopSelfTest.inspect(context.getSource(), "empty_verify")))
                                .then(Commands.literal("empty_save").executes(context -> com.witcheryport.worldgen.VillageBookshopSelfTest.inspect(context.getSource(), "empty_save")))))
                        .then(Commands.literal("village").then(Commands.literal("apothecary")
                                .executes(context -> com.witcheryport.worldgen.VillageApothecarySelfTest.plan(context.getSource(), true))
                                .then(Commands.literal("disabled").executes(context -> com.witcheryport.worldgen.VillageApothecarySelfTest.plan(context.getSource(), false)))
                                .then(Commands.literal("trades").executes(context -> com.witcheryport.worldgen.VillageApothecarySelfTest.trades(context.getSource())))
                                .then(Commands.literal("place").executes(context -> com.witcheryport.worldgen.VillageApothecarySelfTest.place(context.getSource())))
                                .then(Commands.literal("fixture_verify").executes(context -> com.witcheryport.worldgen.VillageApothecarySelfTest.verifyFixture(context.getSource())))
                                .then(Commands.literal("inspect").executes(context -> com.witcheryport.worldgen.VillageApothecarySelfTest.inspect(context.getSource(), "inspect")))
                                .then(Commands.literal("verify").executes(context -> com.witcheryport.worldgen.VillageApothecarySelfTest.inspect(context.getSource(), "verify")))
                                .then(Commands.literal("save").executes(context -> com.witcheryport.worldgen.VillageApothecarySelfTest.inspect(context.getSource(), "save")))
                                .then(Commands.literal("resume").executes(context -> com.witcheryport.worldgen.VillageApothecarySelfTest.inspect(context.getSource(), "resume")))
                                .then(Commands.literal("work").executes(context -> com.witcheryport.worldgen.VillageApothecarySelfTest.inspect(context.getSource(), "work")))
                                .then(Commands.literal("exhaust").executes(context -> com.witcheryport.worldgen.VillageApothecarySelfTest.inspect(context.getSource(), "exhaust")))
                                .then(Commands.literal("restocked").executes(context -> com.witcheryport.worldgen.VillageApothecarySelfTest.inspect(context.getSource(), "restocked")))
                                .then(Commands.literal("absent").executes(context -> com.witcheryport.worldgen.VillageApothecarySelfTest.inspect(context.getSource(), "absent")))))
                        .then(Commands.literal("village").then(Commands.literal("hut")
                                .executes(context -> com.witcheryport.worldgen.VillageHutSelfTest.plan(context.getSource(), true, false))
                                .then(Commands.literal("disabled").executes(context -> com.witcheryport.worldgen.VillageHutSelfTest.plan(context.getSource(), false, false)))
                                .then(Commands.literal("foreign").executes(context -> com.witcheryport.worldgen.VillageHutSelfTest.plan(context.getSource(), true, true)))
                                .then(Commands.literal("place").executes(context -> com.witcheryport.worldgen.VillageHutSelfTest.place(context.getSource())))
                                .then(Commands.literal("inspect").executes(context -> com.witcheryport.worldgen.VillageHutSelfTest.inspect(context.getSource(), "inspect")))
                                .then(Commands.literal("verify").executes(context -> com.witcheryport.worldgen.VillageHutSelfTest.inspect(context.getSource(), "verify")))
                                .then(Commands.literal("absent").executes(context -> com.witcheryport.worldgen.VillageHutSelfTest.inspect(context.getSource(), "absent")))))
                        .then(Commands.literal("worldgen")
                                .executes(context -> com.witcheryport.worldgen.WorldgenSelfTest.inspect(context.getSource(), false))
                                .then(Commands.literal("save").executes(context -> com.witcheryport.worldgen.WorldgenSelfTest.inspect(context.getSource(), false, "save")))
                                .then(Commands.literal("resume").executes(context -> com.witcheryport.worldgen.WorldgenSelfTest.inspect(context.getSource(), false, "resume")))
                                .then(Commands.literal("absent").executes(context -> com.witcheryport.worldgen.WorldgenSelfTest.inspect(context.getSource(), true)))
                                .then(Commands.literal("eligibility").executes(context -> com.witcheryport.worldgen.WorldgenSelfTest.eligibility(context.getSource())))
                                .then(Commands.literal("grid").then(Commands.argument("frequency", IntegerArgumentType.integer(1, 64))
                                        .executes(context -> com.witcheryport.worldgen.WorldgenSelfTest.grid(context.getSource(), IntegerArgumentType.getInteger(context, "frequency"))))))
                        .then(Commands.literal("selftest")
                                .then(Commands.literal("wicker").executes(context -> com.witcheryport.worldgen.WickerSelfTest.run(context.getSource())))
                                .then(Commands.literal("shack")
                                        .executes(context -> com.witcheryport.worldgen.WitchBuildingSelfTest.run(context.getSource(), com.witcheryport.worldgen.WitchBuilding.SHACK, "run"))
                                        .then(Commands.literal("save").executes(context -> com.witcheryport.worldgen.WitchBuildingSelfTest.run(context.getSource(), com.witcheryport.worldgen.WitchBuilding.SHACK, "save")))
                                        .then(Commands.literal("resume").executes(context -> com.witcheryport.worldgen.WitchBuildingSelfTest.run(context.getSource(), com.witcheryport.worldgen.WitchBuilding.SHACK, "resume"))))
                                .then(Commands.literal("goblin_hut")
                                        .executes(context -> com.witcheryport.worldgen.GoblinHutSelfTest.run(context.getSource(), "run"))
                                        .then(Commands.literal("save").executes(context -> com.witcheryport.worldgen.GoblinHutSelfTest.run(context.getSource(), "save")))
                                        .then(Commands.literal("resume").executes(context -> com.witcheryport.worldgen.GoblinHutSelfTest.run(context.getSource(), "resume"))))
                                .then(Commands.literal("coven")
                                        .executes(context -> com.witcheryport.worldgen.WitchBuildingSelfTest.run(context.getSource(), com.witcheryport.worldgen.WitchBuilding.COVEN, "run"))
                                        .then(Commands.literal("save").executes(context -> com.witcheryport.worldgen.WitchBuildingSelfTest.run(context.getSource(), com.witcheryport.worldgen.WitchBuilding.COVEN, "save")))
                                        .then(Commands.literal("resume").executes(context -> com.witcheryport.worldgen.WitchBuildingSelfTest.run(context.getSource(), com.witcheryport.worldgen.WitchBuilding.COVEN, "resume")))))
                        .then(Commands.literal("preview").then(Commands.literal("wicker")
                                .executes(context -> com.witcheryport.worldgen.WickerSelfTest.preview(context.getSource(), false))
                                .then(Commands.literal("sand").executes(context -> com.witcheryport.worldgen.WickerSelfTest.preview(context.getSource(), true))))))
                .then(Commands.literal("mirror").then(Commands.literal("selftest")
                        .executes(context -> com.witcheryport.dimension.MirrorSelfTest.run(context.getSource(), "run"))
                        .then(Commands.literal("save").executes(context -> com.witcheryport.dimension.MirrorSelfTest.run(context.getSource(), "save")))
                        .then(Commands.literal("resume").executes(context -> com.witcheryport.dimension.MirrorSelfTest.run(context.getSource(), "resume")))))
                .then(Commands.literal("torment")
                        .then(Commands.literal("bosstest")
                                .executes(context -> com.witcheryport.dimension.TormentBossSelfTest.run(context.getSource()))
                                .then(Commands.literal("cold").executes(context -> com.witcheryport.dimension.TormentBossSelfTest.cold(context.getSource()))))
                        .then(Commands.literal("selftest")
                        .executes(context -> com.witcheryport.dimension.TormentSelfTest.run(context.getSource(), "run"))
                        .then(Commands.literal("save").executes(context -> com.witcheryport.dimension.TormentSelfTest.run(context.getSource(), "save")))
                        .then(Commands.literal("resume").executes(context -> com.witcheryport.dimension.TormentSelfTest.run(context.getSource(), "resume")))))
                .then(Commands.literal("spiritworld")
                        .then(Commands.literal("cottonworldgen").then(Commands.argument("radius", IntegerArgumentType.integer(0, 7))
                                .then(Commands.argument("expected", com.mojang.brigadier.arguments.BoolArgumentType.bool())
                                        .executes(context -> com.witcheryport.worldgen.CottonWorldgenSelfTest.run(context.getSource(),
                                                IntegerArgumentType.getInteger(context, "radius"),
                                                com.mojang.brigadier.arguments.BoolArgumentType.getBool(context, "expected"))))))
                        .then(Commands.literal("linktest").executes(context -> com.witcheryport.dimension.SpiritLinksSelfTest.run(context.getSource())))
                        .then(Commands.literal("nightmaretest").executes(context -> com.witcheryport.dimension.NightmareSelfTest.run(context.getSource())))
                        .then(Commands.literal("dreamtest")
                                .executes(context -> com.witcheryport.dimension.DreamSelfTest.run(context.getSource(), "run"))
                                .then(Commands.literal("save").executes(context -> com.witcheryport.dimension.DreamSelfTest.run(context.getSource(), "save")))
                                .then(Commands.literal("resume").executes(context -> com.witcheryport.dimension.DreamSelfTest.run(context.getSource(), "resume"))))
                        .then(Commands.literal("priortest").executes(context -> com.witcheryport.ritual.PriorIncarnationSelfTest.run(context.getSource())))
                        .then(Commands.literal("portaltest").executes(context -> com.witcheryport.dimension.SpiritPortalSelfTest.run(context.getSource())))
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.dimension.SpiritWorldSelfTest.run(context.getSource()))))
                .then(Commands.literal("divination")
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.prediction.DivinationSelfTest.run(context.getSource()))))
                .then(com.witcheryport.prediction.PredictionCommands.node())
                .then(Commands.literal("brew")
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.brew.BrewSelfTest.run(context.getSource())))
                        .then(Commands.literal("inferno").executes(context -> com.witcheryport.brew.InfernoSelfTest.run(context.getSource())))
                        .then(Commands.literal("ritualrain").executes(context -> com.witcheryport.brew.RitualRainSelfTest.run(context.getSource())))
                        .then(Commands.literal("skill").then(Commands.argument("level", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 100)).executes(context -> {
                            net.minecraft.server.level.ServerPlayer player = context.getSource().getPlayerOrException();
                            com.witcheryport.brew.BrewSkill.set(player, com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "level"));
                            return com.witcheryport.brew.BrewSkill.get(player);
                        })))));
    }
}
