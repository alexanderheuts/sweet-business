package com.holysweet.sweetbusiness.valuation;

import com.holysweet.sweetbusiness.config.ServerConfig;
import com.holysweet.sweetbusiness.config.TierConfig;
import com.holysweet.sweetbusiness.config.ValuationConfig;
import com.holysweet.sweetbusiness.discovery.DiscoveryWork;
import com.holysweet.sweetbusiness.discovery.block.GrassDropDiscoverer;
import com.holysweet.sweetbusiness.discovery.entity.EntityDiscoverer;
import com.holysweet.sweetbusiness.discovery.entity.EntityLootDiscoverer;
import com.holysweet.sweetbusiness.discovery.fluid.FluidDiscoverer;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeDiscoverer;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeInput.ItemOutput;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeKey;
import com.holysweet.sweetbusiness.discovery.recipe.RecipeTypeDiscoverer;
import com.holysweet.sweetbusiness.discovery.renewable.CropDiscoverer;
import com.holysweet.sweetbusiness.discovery.renewable.TreeDiscoverer;
import com.holysweet.sweetbusiness.discovery.worldgen.BlockPlacementDiscoverer;
import com.holysweet.sweetbusiness.discovery.worldgen.GeneratorTerrainDiscoverer;
import com.holysweet.sweetbusiness.discovery.worldgen.StructureBlockDiscoverer;
import com.holysweet.sweetbusiness.discovery.worldgen.WorldGenDiscoverer;
import com.holysweet.sweetbusiness.evaluation.entity.EntityEvaluator;
import com.holysweet.sweetbusiness.evaluation.entity.EntityTierEvaluator.EntityTier;
import com.holysweet.sweetbusiness.evaluation.recipe.ProcessingRouteEvaluator;
import com.holysweet.sweetbusiness.evaluation.recipe.ProcessingRouteEvaluator.Settings;
import com.holysweet.sweetbusiness.evaluation.recipe.RecipeTypeEvaluator;
import com.holysweet.sweetbusiness.evaluation.recipe.RecipeTypeEvaluator.RecipeTypeProperties;
import com.holysweet.sweetbusiness.evaluation.renewable.CropEvaluator;
import com.holysweet.sweetbusiness.evaluation.renewable.CropEvaluator.CropEvaluation;
import com.holysweet.sweetbusiness.evaluation.renewable.TreeEvaluator;
import com.holysweet.sweetbusiness.evaluation.renewable.TreeEvaluator.TreeEvaluation;
import com.holysweet.sweetbusiness.integration.RecipeIntegrations;
import com.holysweet.sweetbusiness.util.Constants;
import com.holysweet.sweetbusiness.valuation.EconomyInputs.BlockAnchors;
import com.holysweet.sweetbusiness.valuation.EconomyInputs.ConfiguredAnchor;
import com.holysweet.sweetbusiness.valuation.EconomyInputs.ProcessingSettings;
import com.holysweet.sweetbusiness.valuation.EconomyInputs.RewardCurrency;
import com.holysweet.sweetbusiness.valuation.EconomyResult.AnchorSource;
import com.holysweet.sweetbusiness.valuation.entity.EntityDropEvaluator;
import com.holysweet.sweetbusiness.valuation.fluid.FluidInputs;
import com.holysweet.sweetbusiness.valuation.recipe.ProcessingTax;
import com.holysweet.sweetbusiness.valuation.renewable.CropValuator;
import com.holysweet.sweetbusiness.valuation.renewable.TreeValuator;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

public final class EconomyBuilder {

    private static final Logger LOGGER = LoggerFactory.getLogger(EconomyBuilder.class);

    private EconomyBuilder() {}

    public static CompletableFuture<EconomyInputs> prepare(MinecraftServer server,
                                                           Function<String, DiscoveryWork> stages) {
        return new Preparation(server, stages).prepare();
    }

    private static final class Preparation {
        private final MinecraftServer server;
        private final Function<String, DiscoveryWork> stages;
        private final Map<Item, ConfiguredAnchor> configuredAnchors = new HashMap<>();
        private final Set<Block> generatedBlocks = new HashSet<>();
        private EntityDiscoverer.DiscoveryResult entities;
        private Map<EntityType<?>, EntityTier> entityTiers;
        private ProcessingSettings processing;
        private Settings routeSettings;
        private List<ServerLevel> levels;
        private WorldGenDiscoverer.DiscoveryResult worldgen;
        private BlockPlacementDiscoverer.DiscoveryResult placements;
        private GeneratorTerrainDiscoverer.DiscoveryResult terrain;
        private StructureBlockDiscoverer.DiscoveryResult structures;
        private FluidInputs fluids;
        private List<BlockAnchors> blocks;
        private GrassDropDiscoverer.DiscoveryResult grass;
        private Map<Item, CropEvaluation> crops;
        private EntityLootDiscoverer.DiscoveryResult entityLoot;
        private EntityDropEvaluator.DropEvaluation mobDrops;
        private RecipeDiscoverer.DiscoveryResult recipes;
        private Set<ResourceLocation> recipeBlacklist;
        private RewardCurrency rewardCurrency;
        private Map<Item, TreeEvaluation> trees;

        private Preparation(MinecraftServer server, Function<String, DiscoveryWork> stages) {
            this.server = server;
            this.stages = stages;
        }

        private CompletableFuture<EconomyInputs> prepare() {
            return stages.apply("Configuration").submit("capture configuration", () -> {
                recipeBlacklist = EconomyConfigCapture.captureRecipeBlacklist();
                routeSettings = RecipeIntegrations.processingSettings();
                var tierSettings = EconomyConfigCapture.captureTierSettings();
                var discoveredTypes = RecipeTypeDiscoverer.discoverRecipeTypes(server);
                var evaluatedTypes = RecipeTypeEvaluator.evaluate(discoveredTypes, tierSettings);
                processing = EconomyConfigCapture.captureProcessingSettings(
                        evaluatedTypes, routeSettings, tierSettings.globalDefault());
                configuredAnchors.putAll(EconomyConfigCapture.captureConfiguredAnchors());
                rewardCurrency = EconomyConfigCapture.captureRewardCurrency();
                configuredAnchors.put(rewardCurrency.item(), new ConfiguredAnchor(
                        ItemValuation.createOverride(rewardCurrency.value(), Constants.BASE_TECH_LEVEL),
                        new AnchorSource("config", "valuation.rewardItemValue")));
                levels = EconomyConfigCapture.selectWorldgenLevels(server);
                return null;
            }).thenCompose(ignored -> EntityDiscoverer.discoverEntities(server, stages.apply("Entities")))
                    .thenAccept(result -> entities = result)
                    .thenCompose(ignored -> stages.apply("Entity evaluation").submit("tier and XP evaluation", () -> {
                        entityTiers = EntityEvaluator.evaluateEntities(entities, ServerConfig.SPAWN_EGGS_ENABLE_FARMING.get());
                        return null;
                    }))
                    .thenCompose(ignored -> WorldGenDiscoverer.discoverFeatures(server.registryAccess(), levels,
                            stages.apply("Worldgen features"))).thenAccept(result -> worldgen = result)
                    .thenCompose(ignored -> BlockPlacementDiscoverer.discoverBlocks(server.registryAccess(), worldgen,
                            stages.apply("Block placements"))).thenAccept(result -> placements = result)
                    .thenCompose(ignored -> GeneratorTerrainDiscoverer.discoverTerrain(server.registryAccess(), levels,
                            stages.apply("Generator terrain"))).thenAccept(result -> terrain = result)
                    .thenCompose(ignored -> StructureBlockDiscoverer.discoverBlocks(server, levels,
                            stages.apply("Structures"))).thenAccept(result -> structures = result)
                    .thenCompose(ignored -> stages.apply("Fluids").submit("fluid discovery", () -> {
                        var discovery = FluidDiscoverer.discover(levels, terrain, placements, structures);
                        int tier = TierConfig.BUCKET_FILLING_TIER.get();
                        boolean manual = "manual".equals(TierConfig.BUCKET_FILLING_TYPE.get());
                        fluids = new FluidInputs(discovery, EconomyConfigCapture.captureFluidOverrides(),
                                ValuationConfig.RENEWABLE_FLUID_BASELINE.get(),
                                ValuationConfig.NON_RENEWABLE_FLUID_BASELINE.get(), tier, manual,
                                new ProcessingTax(processing.baseBonus(),
                                        processing.tierBonuses().getOrDefault(tier, 0.0),
                                        manual ? processing.manualBonus() : 0));
                        generatedBlocks.addAll(terrain.sources().keySet());
                        generatedBlocks.addAll(placements.sources().keySet());
                        generatedBlocks.addAll(structures.sources().keySet());
                        return null;
                    }))
                    .thenCompose(ignored -> BlockAnchorPreparer.prepareBlocks(server, worldgen, placements, terrain,
                            structures, ValuationConfig.TERRAIN_BASELINE.get(), stages.apply("Block anchors")))
                    .thenAccept(result -> blocks = result)
                    .thenCompose(ignored -> GrassDropDiscoverer.discoverDrops(server.overworld(), generatedBlocks,
                            stages.apply("Grass drops"))).thenAccept(result -> grass = result)
                    .thenCompose(ignored -> CropDiscoverer.discoverCrops(server.overworld(), placements, grass, structures,
                            stages.apply("Crops")))
                    .thenCompose(result -> stages.apply("Crop evaluation").submit("crop evaluation", () -> {
                        crops = CropEvaluator.evaluateCrops(result);
                        return null;
                    }))
                    .thenCompose(ignored -> EntityLootDiscoverer.discoverLoot(server, entities.properties(),
                            stages.apply("Entity loot"))).thenAccept(result -> entityLoot = result)
                    .thenCompose(ignored -> stages.apply("Entity drop valuation").submit("mob anchor distribution", () -> {
                        mobDrops = EntityDropEvaluator.evaluateDropSources(entityTiers, entityLoot, ValuationConfig.MOB_XP_VALUE_MULTIPLIER.get());
                        return null;
                    }))
                    .thenCompose(ignored -> RecipeDiscoverer.discover(server.getRecipeManager(), server.registryAccess(),
                            RecipeIntegrations.adapters(server.overworld()), stages.apply("Recipes")))
                    .thenAccept(result -> recipes = result)
                    .thenCompose(ignored -> evaluateRecipeRoutes())
                    .thenCompose(ignored -> TreeDiscoverer.discoverTrees(server.overworld(), stages.apply("Trees")))
                    .thenCompose(result -> stages.apply("Tree evaluation").submit("tree evaluation", () -> {
                        Set<Item> craftableItems = new HashSet<>();
                        recipes.recipes().forEach(recipe -> recipe.outputs().forEach(output -> {
                            if (output instanceof ItemOutput item) craftableItems.add(item.item());
                        }));
                        Set<ResourceLocation> naturalFeatures = new HashSet<>();
                        placements.sources().values().forEach(sources -> sources.forEach(source ->
                                source.configuredFeatureId().ifPresent(naturalFeatures::add)));
                        trees = TreeEvaluator.evaluateTrees(result, generatedBlocks, naturalFeatures, craftableItems);
                        return null;
                    }))
                    .thenCompose(ignored -> stages.apply("Inputs").submit("capture immutable calculation inputs", this::inputs));
        }

        private CompletableFuture<Void> evaluateRecipeRoutes() {
            var work = stages.apply("Processing routes");
            Map<RecipeKey, RecipeTypeProperties> resolved = new HashMap<>();
            Map<RecipeInput.AssemblyStep, RecipeTypeProperties> steps = new HashMap<>();
            return work.forEach(recipes.recipes(), recipe -> work.submit("route", recipe.key().toString(), () -> {
                if (recipe.assembly() == null) {
                    resolved.put(recipe.key(), ProcessingRouteEvaluator.evaluate(recipe,
                            processing.properties(recipe.type()), routeSettings));
                } else {
                    List<RecipeTypeProperties> stepProperties = new ArrayList<>();
                    for (var step : recipe.assembly().steps()) {
                        var properties = ProcessingRouteEvaluator.evaluate(step.key(), step.route(),
                                processing.properties(step.type()), routeSettings);
                        steps.put(step, properties);
                        stepProperties.add(properties);
                    }
                    resolved.put(recipe.key(), ProcessingRouteEvaluator.assembly(recipe, stepProperties, routeSettings));
                }
                return null;
            })).thenAccept(ignored -> processing = processing.withRoutes(resolved, steps));
        }

        private EconomyInputs inputs() {
            if (!worldgen.failures().isEmpty()) LOGGER.warn("Worldgen discovery incomplete for {} dimensions.", worldgen.failures().size());
            if (!terrain.failures().isEmpty()) LOGGER.warn("Terrain discovery incomplete for {} dimensions.", terrain.failures().size());
            var treeSettings = new TreeValuator.Settings(ValuationConfig.SAPLING_BASELINE.get(), ValuationConfig.TREE_WOOD_BASELINE.get());
            return new EconomyInputs(configuredAnchors, blocks, crops,
                    CropValuator.valueNaturalCrops(crops, ValuationConfig.CROP_BASELINE.get()), trees,
                    TreeValuator.valueNaturalTrees(trees, treeSettings), treeSettings, mobDrops.anchors(), mobDrops.sources(),
                    entityTiers, entities.failures(), entityLoot.expectedDrops(), recipes.recipes(), processing, fluids,
                    recipes.failures(), recipes.excludedItems(), recipeBlacklist, rewardCurrency);
        }
    }

    public static void logResult(EconomyResult result) {
        int industrialItems = (int) result.itemValues().values().stream().filter(ItemValuation::isBulkFarmable).count();
        LOGGER.info("Economy valuation completed in {} iterations.", result.iterations());
        LOGGER.info("Mapped Items: {} (Industrial: {}, Manual: {}) | Unknown Items: {}",
                result.itemValues().size(), industrialItems, result.itemValues().size() - industrialItems,
                BuiltInRegistries.ITEM.size() - result.itemValues().size());
        if (result.unresolvedRecipes() > 0) {
            LOGGER.warn("Unresolved Recipes: {} (Missing base materials or recursive loop)", result.unresolvedRecipes());
        } else {
            LOGGER.info("All loaded recipes were successfully mapped!");
        }
    }
}
