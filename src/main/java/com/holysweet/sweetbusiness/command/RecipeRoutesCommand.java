package com.holysweet.sweetbusiness.command;

import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput;
import com.holysweet.sweetbusiness.valuation.ValuationEngine;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;

import java.util.Locale;

public final class RecipeRoutesCommand {

    private RecipeRoutesCommand() {}

    public static LiteralArgumentBuilder<CommandSourceStack> register() {
        return Commands.literal("recipeRoutes").requires(source -> source.hasPermission(2))
                .then(Commands.argument("recipe", ResourceLocationArgument.id())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggestResource(
                                ValuationEngine.getInstance().getCalculationInputs().stream()
                                        .flatMap(inputs -> inputs.recipes().stream()).map(RecipeInput::id).distinct(), builder))
                        .executes(context -> {
                            var inputs = ValuationEngine.getInstance().getCalculationInputs();
                            if (inputs.isEmpty()) {
                                context.getSource().sendFailure(Component.literal("Economy is not ready."));
                                return 0;
                            }
                            var id = ResourceLocationArgument.getId(context, "recipe");
                            var routes = inputs.get().recipes().stream().filter(recipe -> recipe.id().equals(id)).toList();
                            if (routes.isEmpty()) {
                                context.getSource().sendFailure(Component.literal("No discovered routes for " + id));
                                return 0;
                            }
                            for (var recipe : routes) {
                                var properties = inputs.get().processing().properties(recipe);
                                String message = String.format(Locale.ROOT,
                                        "%s | Route: %s | Heat: %s | Tier: %d | %s | Source: %s | Rule: %s | Valuation: %s",
                                        id, recipe.route().id(), recipe.route().heat().name().toLowerCase(Locale.ROOT),
                                        properties.techTier(), properties.isManual() ? "manual" : "industrial",
                                        properties.source(), properties.matchedRule(),
                                        inputs.get().recipeBlacklist().contains(recipe.id()) ? "excluded by recipe blacklist" : "included");
                                context.getSource().sendSuccess(() -> Component.literal(message), false);
                                if (recipe.assembly() != null) {
                                    var assembly = recipe.assembly();
                                    context.getSource().sendSuccess(() -> Component.literal("Assembly: " + assembly.loops()
                                            + " loops x " + assembly.steps().size() + " steps"), false);
                                    for (var step : assembly.steps()) {
                                        var stepProperties = inputs.get().processing().properties(step);
                                        String detail = String.format(Locale.ROOT,
                                                "%s | Type: %s | Heat: %s | Tier: %d | %s | Markup: %.2f%% | Rule: %s",
                                                step.id(), step.type(), step.route().heat(), stepProperties.techTier(),
                                                stepProperties.isManual() ? "manual" : "industrial",
                                                inputs.get().processing().tax(step).totalPercentage(), stepProperties.matchedRule());
                                        context.getSource().sendSuccess(() -> Component.literal(detail), false);
                                    }
                                }
                            }
                            return routes.size();
                        }));
    }
}
