package com.holysweet.sweetbusiness.discovery.renewable;

import com.holysweet.sweetbusiness.discovery.DiscoveryWork;
import com.holysweet.sweetbusiness.discovery.block.GrassDropDiscoverer;
import com.holysweet.sweetbusiness.discovery.simulation.BlockLootSimulator;
import com.holysweet.sweetbusiness.discovery.worldgen.BlockPlacementDiscoverer;
import com.holysweet.sweetbusiness.discovery.worldgen.BlockPlacementDiscoverer.PlacementSource;
import com.holysweet.sweetbusiness.discovery.worldgen.StructureBlockDiscoverer;
import com.holysweet.sweetbusiness.discovery.worldgen.StructureBlockDiscoverer.StructureSource;
import com.holysweet.sweetbusiness.util.Constants;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public final class CropDiscoverer {

    private CropDiscoverer() {}

    public record CropProperties(CropBlock crop, BlockState matureState, Map<Item, Double> expectedDrops,
                                 Set<ResourceLocation> seedRecipes, Set<PlacementSource> worldgenSources,
                                 Map<Block, Double> grassSources, Set<StructureSource> structureSources) {
        public CropProperties {
            expectedDrops = Map.copyOf(expectedDrops);
            seedRecipes = Set.copyOf(seedRecipes);
            worldgenSources = Set.copyOf(worldgenSources);
            grassSources = Map.copyOf(grassSources);
            structureSources = Set.copyOf(structureSources);
        }

        public boolean hasWorldgenSource() {
            return !grassSources.isEmpty() || !worldgenSources.isEmpty() || !structureSources.isEmpty();
        }
    }

    public record DiscoveryResult(Map<Item, CropProperties> crops, Map<Item, String> failures,
                                  Map<PlacedFeature, Set<String>> worldgenFailures, Map<Block, String> grassFailures,
                                  Map<ResourceLocation, Set<String>> structureFailures) {
        public DiscoveryResult {
            crops = Map.copyOf(crops);
            failures = Map.copyOf(failures);
            Map<PlacedFeature, Set<String>> snapshot = new HashMap<>();
            worldgenFailures.forEach((feature, reasons) -> snapshot.put(feature, Set.copyOf(reasons)));
            worldgenFailures = Map.copyOf(snapshot);
            grassFailures = Map.copyOf(grassFailures);
            Map<ResourceLocation, Set<String>> structureSnapshot = new HashMap<>();
            structureFailures.forEach((id, reasons) -> structureSnapshot.put(id, Set.copyOf(reasons)));
            structureFailures = Map.copyOf(structureSnapshot);
        }
    }

    public static CompletableFuture<DiscoveryResult> discoverCrops(ServerLevel level,
            BlockPlacementDiscoverer.DiscoveryResult placements, GrassDropDiscoverer.DiscoveryResult grass,
            StructureBlockDiscoverer.DiscoveryResult structures, DiscoveryWork work) {
        Map<Item, CropProperties> crops = new HashMap<>();
        Map<Item, String> failures = new HashMap<>();
        Map<CropBlock, CropProperties> discoveredBlocks = new HashMap<>();
        Map<Item, List<RecipeHolder<?>>> recipesByOutput = new HashMap<>();
        return work.forEach(level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING), holder ->
                work.submit("seed_recipe", holder.id() + " | seed recipe index", () -> {
                    try {
                        Item output = holder.value().getResultItem(level.registryAccess()).getItem();
                        recipesByOutput.computeIfAbsent(output, ignored -> new ArrayList<>()).add(holder);
                    } catch (RuntimeException | LinkageError ignored) {
                        // Ignore broken modded recipes so crop discovery can finish cleanly.
                    }
                    return null;
                })).thenCompose(ignored -> work.forEach(BuiltInRegistries.ITEM, item -> {
            if (!(item instanceof BlockItem blockItem) || !(blockItem.getBlock() instanceof CropBlock crop)) {
                return CompletableFuture.completedFuture(null);
            }
            String id = BuiltInRegistries.ITEM.getKey(item).toString();
            CompletableFuture<CropProperties> discovered = discoveredBlocks.containsKey(crop)
                    ? CompletableFuture.completedFuture(discoveredBlocks.get(crop))
                    : discoverCrop(level, crop, placements.sources().getOrDefault(crop, Set.of()), work, id)
                            .thenApply(properties -> {
                                discoveredBlocks.put(crop, properties);
                                return properties;
                            });
            return discovered.thenCompose(properties -> work.submit("crop", id + " | crop sources", () -> {
                Set<ResourceLocation> seedRecipes = findSeedRecipes(item, properties.expectedDrops(),
                        recipesByOutput.getOrDefault(item, List.of()));
                crops.put(item, new CropProperties(crop, properties.matureState(), properties.expectedDrops(),
                        seedRecipes, properties.worldgenSources(), findGrassSources(item, grass),
                        structures.sources().getOrDefault(crop, Set.of())));
                return null;
            })).exceptionally(exception -> {
                failures.put(item, DiscoveryWork.describeFailure(exception));
                return null;
            });
        })).thenApply(ignored -> new DiscoveryResult(crops, failures, placements.failures(), grass.failures(), structures.failures()));
    }

    private static CompletableFuture<CropProperties> discoverCrop(ServerLevel level, CropBlock crop,
            Set<PlacementSource> sources, DiscoveryWork work, String id) {
        return work.submit(id + " | mature crop", () -> crop.getStateForAge(crop.getMaxAge()))
                .thenCompose(state -> work.submit(id + " | crop loot table", () ->
                        level.getServer().reloadableRegistries().getLootTable(crop.getLootTable()))
                        .thenCompose(table -> BlockLootSimulator.simulate(level, table, state, ItemStack.EMPTY,
                                Constants.CROP_LOOT_SIMULATION_ITERATIONS, work, id))
                        .thenApply(drops -> new CropProperties(crop, state, drops, Set.of(), sources, Map.of(), Set.of())));
    }

    private static Map<Block, Double> findGrassSources(Item plantingItem, GrassDropDiscoverer.DiscoveryResult grass) {
        Map<Block, Double> sources = new HashMap<>();
        grass.expectedDrops().forEach((block, drops) -> {
            double yield = drops.getOrDefault(plantingItem, 0.0);
            if (Double.isFinite(yield) && yield > 0.0) sources.put(block, yield);
        });
        return Map.copyOf(sources);
    }

    private static Set<ResourceLocation> findSeedRecipes(Item plantingItem, Map<Item, Double> expectedDrops,
                                                        List<RecipeHolder<?>> recipes) {
        Set<ResourceLocation> seedRecipes = new HashSet<>();
        for (var holder : recipes) {
            Recipe<?> recipe = holder.value();

            if (usesOnlyHarvest(recipe, plantingItem, expectedDrops)) {
                seedRecipes.add(holder.id());
            }
        }
        return Set.copyOf(seedRecipes);
    }

    private static boolean usesOnlyHarvest(Recipe<?> recipe, Item plantingItem, Map<Item, Double> expectedDrops) {
        boolean hasIngredient = false;
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (ingredient.isEmpty()) continue;
            hasIngredient = true;
            boolean matchesHarvest = expectedDrops.entrySet().stream()
                    .anyMatch(drop -> drop.getKey() != plantingItem && drop.getValue() > 0.0
                            && ingredient.test(new ItemStack(drop.getKey())));
            if (!matchesHarvest) return false;
        }
        return hasIngredient;
    }
}
