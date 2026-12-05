package com.witcheryport.command;

import com.mojang.brigadier.CommandDispatcher;
import com.witcheryport.Witchery;
import com.witcheryport.block.entity.CircleBlockEntity;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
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
        dispatcher.register(Commands.literal("witchery").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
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
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.entity.GoblinSelfTest.run(context.getSource()))))
                .then(Commands.literal("hunt")
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.item.HuntSelfTest.run(context.getSource()))))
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
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.block.FetishSelfTest.run(context.getSource())))
                        .then(Commands.literal("effects").executes(context -> com.witcheryport.block.FetishEffectsSelfTest.run(context.getSource()))))
                .then(Commands.literal("protection")
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.item.ProtectionSelfTest.run(context.getSource()))))
                .then(Commands.literal("plants")
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.item.PlantSelfTest.run(context.getSource()))))
                .then(Commands.literal("blocks")
                        .then(Commands.literal("silvervat").executes(context -> com.witcheryport.block.SilverVatSelfTest.run(context.getSource())))
                        .then(Commands.literal("traps").executes(context -> com.witcheryport.block.TrapSelfTest.run(context.getSource())))
                        .then(Commands.literal("selftest").executes(context -> com.witcheryport.block.SpecialBlockSelfTest.run(context.getSource()))))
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
