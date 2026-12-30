package com.holysweet.sweetbusiness.integration.create;

import com.holysweet.sweetbusiness.discovery.recipe.ProcessingRoute.Heat;
import com.holysweet.sweetbusiness.discovery.recipe.ProcessingRoute;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeAdapter;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.kinetics.crafter.MechanicalCraftingRecipe;
import com.simibubi.create.content.kinetics.deployer.ItemApplicationRecipe;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.neoforged.neoforge.common.crafting.SizedIngredient;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.world.item.Item;

public final class CreateRecipeAdapter implements RecipeAdapter {

    private final ServerLevel level;

    public CreateRecipeAdapter(ServerLevel level) {
        this.level = level;
    }

    @Override
    public Set<Item> excludedItems(RecipeHolder<?> holder) {
        if (holder.value() instanceof SequencedAssemblyRecipe recipe && !recipe.getTransitionalItem().isEmpty()) {
            return Set.of(recipe.getTransitionalItem().getItem());
        }
        return Set.of();
    }

    @Override
    public Optional<List<Contents>> read(RecipeHolder<?> holder, HolderLookup.Provider registries) {
        if (holder.value() instanceof SequencedAssemblyRecipe recipe) {
            return Optional.of(List.of(CreateAssemblyDiscovery.read(holder.id(), recipe)));
        }
        if (holder.value() instanceof ProcessingRecipe<?, ?> recipe) {
            var outputs = recipe.getRollableResults().stream()
                    .map(output -> new ItemResult(output.getStack(), Math.min(1, output.getChance()))).toList();
            Set<Item> reusableItems = reusableHeldItems(recipe);
            var direct = new Contents(items(holder), recipe.getFluidIngredients(), outputs, recipe.getFluidResults(),
                    route("direct", Heat.valueOf(recipe.getRequiredHeat().name())), reusableItems);
            List<Contents> routes = new ArrayList<>();
            routes.add(direct);
            if ((recipe.getType() == AllRecipeTypes.SANDPAPER_POLISHING.getType()
                    || recipe.getType() == AllRecipeTypes.ITEM_APPLICATION.getType())
                    && AllRecipeTypes.CAN_BE_AUTOMATED.test(holder)) {
                // Tools and their wear are not additional economic inputs in this model.
                routes.add(new Contents(direct.items(), direct.fluids(), direct.itemOutputs(), direct.fluidOutputs(),
                        route("deployer", Heat.UNSPECIFIED), reusableItems));
            }
            return Optional.of(routes);
        }
        if (holder.value() instanceof MechanicalCraftingRecipe) {
            var output = holder.value().getResultItem(registries);
            return Optional.of(List.of(new Contents(items(holder), List.of(), List.of(new ItemResult(output, 1)),
                    List.of(), route("direct", Heat.UNSPECIFIED))));
        }
        if (holder.value() instanceof AbstractCookingRecipe cooking) {
            return Optional.of(cookingRoutes(holder, cooking, registries));
        }
        return Optional.empty();
    }

    private List<Contents> cookingRoutes(RecipeHolder<?> holder, AbstractCookingRecipe recipe,
                                         HolderLookup.Provider registries) {
        ItemStack output = recipe.getResultItem(registries);
        List<ItemResult> outputs = List.of(new ItemResult(output, 1));
        List<Contents> routes = new ArrayList<>();
        routes.add(RecipeAdapter.direct(items(holder), List.of(), outputs, List.of()));
        if (!AllRecipeTypes.CAN_BE_AUTOMATED.test(holder)) return routes;
        if (recipe.getType() != RecipeType.SMELTING && recipe.getType() != RecipeType.BLASTING
                && recipe.getType() != RecipeType.SMOKING) return routes;
        if (recipe.getIngredients().isEmpty()) return routes;

        List<ItemStack> accepted = new ArrayList<>();
        boolean smoking = recipe.getType() == RecipeType.SMOKING;
        for (ItemStack stack : recipe.getIngredients().getFirst().getItems()) {
            var selected = smoking ? smokingRecipe(stack) : blastingRecipe(stack);
            if (selected.isPresent() && selected.get().id().equals(holder.id())) accepted.add(stack.copy());
        }
        if (!accepted.isEmpty()) {
            var ingredient = new SizedIngredient(Ingredient.of(accepted.toArray(ItemStack[]::new)), 1);
            routes.add(new Contents(List.of(ingredient), List.of(), outputs, List.of(),
                    route(smoking ? "fan_smoking" : "fan_blasting", Heat.UNSPECIFIED)));
        }
        return routes;
    }

    private Optional<? extends RecipeHolder<? extends AbstractCookingRecipe>> smokingRecipe(ItemStack stack) {
        return level.getRecipeManager().getRecipeFor(RecipeType.SMOKING, new SingleRecipeInput(stack), level)
                .filter(AllRecipeTypes.CAN_BE_AUTOMATED);
    }

    private Optional<? extends RecipeHolder<? extends AbstractCookingRecipe>> blastingRecipe(ItemStack stack) {
        Optional<? extends RecipeHolder<? extends AbstractCookingRecipe>> selected = level.getRecipeManager()
                .getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(stack), level).filter(AllRecipeTypes.CAN_BE_AUTOMATED);
        if (selected.isEmpty()) selected = level.getRecipeManager()
                .getRecipeFor(RecipeType.BLASTING, new SingleRecipeInput(stack), level).filter(AllRecipeTypes.CAN_BE_AUTOMATED);
        var smoking = smokingRecipe(stack);
        // Create's blasting fan suppresses a result that is identical to the smoking result.
        if (selected.isPresent() && smoking.isPresent() && ItemStack.isSameItem(
                selected.get().value().getResultItem(level.registryAccess()),
                smoking.get().value().getResultItem(level.registryAccess()))) return Optional.empty();
        return selected;
    }

    private static Set<Item> reusableHeldItems(ProcessingRecipe<?, ?> recipe) {
        if (!(recipe instanceof ItemApplicationRecipe application) || !application.shouldKeepHeldItem()) {
            return Set.of();
        }
        Set<Item> reusable = new HashSet<>();
        for (ItemStack stack : application.getRequiredHeldItem().getItems()) {
            if (!stack.isEmpty()) reusable.add(stack.getItem());
        }
        return Set.copyOf(reusable);
    }

    private static List<SizedIngredient> items(RecipeHolder<?> holder) {
        return holder.value().getIngredients().stream().filter(ingredient -> !ingredient.isEmpty())
                .map(ingredient -> new SizedIngredient(ingredient, 1)).toList();
    }

    private static ProcessingRoute route(String name, Heat heat) {
        return new ProcessingRoute(ResourceLocation.fromNamespaceAndPath("create", name), heat);
    }
}
