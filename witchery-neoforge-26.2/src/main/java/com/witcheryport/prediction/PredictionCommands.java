package com.witcheryport.prediction;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Dev command {@code /witchery prediction <player> show|clear|teller <on>|set <id>|gaze} for testing the predictions
 * without a crystal ball; {@code set} gives the prediction as if it had just been made.
 */
public final class PredictionCommands {
    private PredictionCommands() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("prediction")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.literal("show").executes(context -> show(context, player(context))))
                        .then(Commands.literal("clear").executes(context -> {
                            ServerPlayer player = player(context);
                            Predictions.clear(player);
                            return show(context, player);
                        }))
                        .then(Commands.literal("teller").then(Commands.argument("on", BoolArgumentType.bool()).executes(context -> {
                            ServerPlayer player = player(context);
                            Predictions.setFortuneTeller(player, BoolArgumentType.getBool(context, "on"));
                            return show(context, player);
                        })))
                        .then(Commands.literal("set").then(Commands.argument("id", IntegerArgumentType.integer(1))
                                .executes(context -> set(context, 0))
                                .then(Commands.argument("age", IntegerArgumentType.integer(0))
                                        .executes(context -> set(context, IntegerArgumentType.getInteger(context, "age"))))))
                        .then(Commands.literal("force").executes(context -> {
                            // what the periodic check does once a prediction is past due, without the waiting and the 5% roll
                            ServerPlayer player = player(context);
                            java.util.List<Predictions.Held> kept = new java.util.ArrayList<>();
                            for (Predictions.Held held : Predictions.held(player)) {
                                Prediction prediction = Predictions.byId(held.id());
                                if (prediction == null || !(prediction.selfFulfil(player) || prediction.onTick(player, true, false))) {
                                    kept.add(held);
                                }
                            }
                            Predictions.setHeld(player, kept);
                            return show(context, player);
                        }))
                        .then(Commands.literal("gaze").executes(context -> {
                            ServerPlayer player = player(context);
                            Prediction told = Predictions.make(player, player, true);
                            return told == null ? 0 : told.id;
                        })));
    }

    /** Gives the player prediction {@code id} as if it was told {@code age} ticks ago. */
    private static int set(CommandContext<CommandSourceStack> context, int age) throws CommandSyntaxException {
        ServerPlayer player = player(context);
        int id = IntegerArgumentType.getInteger(context, "id");
        if (Predictions.byId(id) == null) {
            context.getSource().sendFailure(Component.literal("No prediction " + id));
            return 0;
        }
        Predictions.setHeld(player, java.util.List.of(new Predictions.Held(id, Predictions.now(context.getSource().getServer()) - age)));
        return show(context, player);
    }

    private static ServerPlayer player(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        return EntityArgument.getPlayer(context, "player");
    }

    private static int show(CommandContext<CommandSourceStack> context, ServerPlayer player) {
        Predictions.State state = Predictions.state(player);
        long now = Predictions.now(context.getSource().getServer());
        StringBuilder text = new StringBuilder(player.getScoreboardName()).append(": fortune teller ").append(state.fortuneTeller())
                .append(", visited nether ").append(state.visitedNether()).append(", predictions");
        if (state.held().isEmpty()) {
            text.append(" none");
        }
        for (Predictions.Held held : state.held()) {
            Prediction prediction = Predictions.byId(held.id());
            text.append(' ').append(held.id()).append(" (").append(prediction == null ? "unknown" : prediction.translationKey)
                    .append(", ").append(now - held.madeAt()).append(" ticks old)");
        }
        context.getSource().sendSuccess(() -> Component.literal(text.toString()), false);
        return state.held().size();
    }
}
