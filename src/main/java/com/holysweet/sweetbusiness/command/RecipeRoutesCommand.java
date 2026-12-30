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
                            var economy = CommandSupport.requireEconomy(context.getSource());
                            if (economy.isEmpty()) return 0;
                            var inputs = economy.get().inputs();
                            var id = ResourceLocationArgument.getId(context, "recipe");
                            var routes = inputs.recipes().stream().filter(recipe -> recipe.id().equals(id)).toList();
                            if (routes.isEmpty()) {
                                context.getSource().sendFailure(Component.literal("No discovered routes for " + id));
                                return 0;
                            }
                            for (var recipe : routes) {
                                var properties = inputs.processing().properties(recipe);
                                CommandSupport.sendFormatted(context.getSource(),
                                        "%s | Route: %s | Heat: %s | Tier: %d | %s | Source: %s | Rule: %s | Valuation: %s",
                                        id, recipe.route().id(), recipe.route().heat().name().toLowerCase(Locale.ROOT),
                                        properties.techTier(), properties.isManual() ? "manual" : "industrial",
                                        properties.source(), properties.matchedRule(),
                                        inputs.recipeBlacklist().contains(recipe.id()) ? "excluded by recipe blacklist" : "included");
                                if (recipe.assembly() != null) {
                                    var assembly = recipe.assembly();
                                    CommandSupport.send(context.getSource(), "Assembly: " + assembly.loops()
                                            + " loops x " + assembly.steps().size() + " steps");
                                    for (var step : assembly.steps()) {
                                        var stepProperties = inputs.processing().properties(step);
                                        CommandSupport.sendFormatted(context.getSource(),
                                                "%s | Type: %s | Heat: %s | Tier: %d | %s | Markup: %.2f%% | Rule: %s",
                                                step.id(), step.type(),
                                                step.route().heat().name().toLowerCase(Locale.ROOT),
                                                stepProperties.techTier(),
                                                stepProperties.isManual() ? "manual" : "industrial",
                                                inputs.processing().tax(step).totalPercentage(),
                                                stepProperties.matchedRule());
                                    }
                                }
                            }
                            return routes.size();
                        }));
    }
}
