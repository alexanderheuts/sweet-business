package com.holysweet.sweetbusiness.valuation;

import com.holysweet.sweetbusiness.util.CalculationCancellation;
import com.holysweet.sweetbusiness.valuation.EconomyResult.AnchorSource;
import com.holysweet.sweetbusiness.valuation.entity.EntityDropEvaluator;
import com.holysweet.sweetbusiness.valuation.fluid.FluidValuator;
import com.holysweet.sweetbusiness.valuation.fluid.FluidValuator.FluidValue;
import com.holysweet.sweetbusiness.valuation.renewable.TreeValuator.TreeValue;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Seeds initial anchors and inherits lower-tier results into a ValuationWorkspace. */
final class AnchorSeeder {

    private AnchorSeeder() {}

    static void seedFluids(ValuationWorkspace ws) {
        ws.fluidValues.putAll(FluidValuator.calculate(ws.inputs.fluids(), ws.includeConfiguredAnchors, ws.maximumTier));
        if (ws.shortestPath) {
            ws.fixedFluidAnchors = Set.copyOf(ws.fluidValues.keySet());
            ws.fluidValues.forEach((fluid, value) -> {
                if (value.valuation().isConfigOverride() && ValueMath.isUsable(value.valuation().calculatedCost())) {
                    ws.fluidDiagnosticCosts.put(fluid, new ItemValuation(value.valuation().calculatedCost(), 0,
                            value.valuation().techLevel(), value.valuation().isBulkFarmable()));
                }
            });
        }
    }

    static void seedConfiguredItemAnchors(ValuationWorkspace ws) {
        if (!ws.includeConfiguredAnchors) return;
        ws.inputs.configuredAnchors().forEach((item, anchor) -> {
            if (!ws.withinTier(anchor.value().techLevel())) return;
            ws.itemValues.put(item, anchor.value());
            ws.anchorSources.put(item, anchor.source());
        });
    }

    static void enforceConfiguredTierCeiling(ValuationWorkspace ws) {
        if (ws.shortestPath || !ws.includeConfiguredAnchors) return;
        ws.inputs.configuredAnchors().forEach((item, anchor) -> {
            if (!ws.withinTier(anchor.value().techLevel())) {
                ws.itemValues.remove(item);
                ws.anchorSources.remove(item);
            }
        });
    }

    static Set<Item> seedBlockAnchors(ValuationWorkspace ws) {
        Set<Item> worldgenAnchors = new HashSet<>();
        for (var block : ws.inputs.blocks()) {
            CalculationCancellation.check();
            if (!ws.withinTier(block.techLevel())) continue;
            if (block.item() != Items.AIR) {
                worldgenAnchors.add(block.item());
                applyBlockAnchor(ws, block.item(), block.value(), block.techLevel(), block.source());
            }
            AnchorSource dropSource = new AnchorSource("block_drop", block.lootTableId().toString());
            for (var drop : block.drops().entrySet()) {
                CalculationCancellation.check();
                worldgenAnchors.add(drop.getKey());
                applyBlockAnchor(ws, drop.getKey(), drop.getValue(), block.techLevel(), dropSource);
            }
        }
        return worldgenAnchors;
    }

    private static void applyBlockAnchor(ValuationWorkspace ws, Item item, double value, int techLevel, AnchorSource source) {
        if (!ValueMath.isUsable(value)) return;
        ItemValuation existing = ws.itemValues.get(item);
        if (existing == null) {
            ws.itemValues.put(item, new ItemValuation(value, 0, techLevel, false));
            ws.anchorSources.put(item, source);
        } else if (existing.isConfigOverride()) {
            ws.updateOverrideDiagnostic(item, value);
        } else {
            ItemValuation candidate = new ItemValuation(value, 0, techLevel, false);
            if (ValuationWorkspace.prefersCheaperOrLowerTier(candidate, existing)) {
                ws.itemValues.put(item, candidate.withBulkFarmable(existing.isBulkFarmable()));
                ws.anchorSources.put(item, source);
            }
        }
    }

    static void seedMobAnchors(ValuationWorkspace ws, Set<Item> worldgenAnchors) {
        var anchors = EntityDropEvaluator.anchorsAtTier(ws.inputs.mobAnchorSources(), ws.maximumTier);
        anchors.forEach((item, anchor) -> {
            ItemValuation candidate = anchor.valuation();
            if (!ws.withinTier(candidate.techLevel())) return;
            ItemValuation existing = ws.itemValues.get(item);
            if (existing == null) {
                ws.itemValues.put(item, candidate);
                ws.anchorSources.put(item, new AnchorSource("mob_loot", anchor.lootTableId().toString()));
                return;
            }
            boolean bulkFarmable = existing.isBulkFarmable() || candidate.isBulkFarmable();
            ItemValuation merged = existing;
            if (!worldgenAnchors.contains(item)) {
                if (existing.isConfigOverride()) {
                    if (ValueMath.isUsable(candidate.value())
                            && (!ValueMath.isUsable(existing.calculatedCost())
                            || ValueMath.isCheaper(candidate.value(), existing.calculatedCost()))) {
                        merged = existing.withCalculatedCost(candidate.value());
                    }
                } else if (ValuationWorkspace.prefersCheaperOrLowerTier(candidate, existing)) {
                    merged = candidate;
                    ws.anchorSources.put(item, new AnchorSource("mob_loot", anchor.lootTableId().toString()));
                }
            }
            ws.itemValues.put(item, merged.withBulkFarmable(bulkFarmable));
        });
    }

    static void mergeRenewableValues(ValuationWorkspace ws, Map<Item, ItemValuation> candidates, Set<Item> anchors) {
        for (var entry : candidates.entrySet()) {
            CalculationCancellation.check();
            Item item = entry.getKey();
            ItemValuation candidate = entry.getValue();
            if (!ws.withinTier(candidate.techLevel())) continue;
            ItemValuation existing = ws.itemValues.get(item);
            ItemValuation merged = existing;
            if (existing == null) {
                merged = candidate;
                ws.anchorSources.remove(item);
            } else if (existing.isConfigOverride()) {
                if (!candidate.isConfigOverride() && (existing.calculatedCost() <= 0
                        || ValueMath.isCheaper(candidate.value(), existing.calculatedCost()))) {
                    merged = existing.withCalculatedCost(candidate.value());
                }
            } else if (!anchors.contains(item) && ValuationWorkspace.prefersCheaperOrLowerTier(candidate, existing)) {
                merged = candidate;
                ws.anchorSources.remove(item);
            }
            if (merged != existing) ws.sourceSteps.remove(item);
            boolean bulk = (existing != null && existing.isBulkFarmable()) || candidate.isBulkFarmable();
            merged = merged.withBulkFarmable(bulk);
            if (!merged.equals(existing)) {
                ws.itemValues.put(item, merged);
            }
        }
    }

    static void mergeTreeValues(ValuationWorkspace ws, Map<Item, TreeValue> candidates, Set<Item> anchors) {
        Map<Item, ItemValuation> values = new HashMap<>();
        candidates.forEach((item, candidate) -> values.put(item, candidate.valuation()));
        mergeRenewableValues(ws, values, anchors);
    }

    static void recordNaturalCropSources(ValuationWorkspace ws) {
        ws.inputs.crops().entrySet().stream()
                .sorted(Comparator.comparing(entry -> BuiltInRegistries.ITEM.getKey(entry.getKey()).toString()))
                .forEach(entry -> {
                    if (!entry.getValue().hasWorldgenSource() || !ws.withinTier(entry.getValue().techTier())) return;
                    AnchorSource source = new AnchorSource("crop", BuiltInRegistries.ITEM.getKey(entry.getKey()).toString());
                    ws.anchorSources.putIfAbsent(entry.getKey(), source);
                    entry.getValue().harvestItems().forEach(item -> ws.anchorSources.putIfAbsent(item, source));
                });
    }

    static void inheritLowerTier(ValuationWorkspace ws, @Nullable EconomyResult inherited) {
        if (inherited == null) return;
        inherited.fluidValues().forEach((fluid, lower) -> {
            var configured = ws.inputs.fluids().overrides().get(fluid);
            if (ws.includeConfiguredAnchors && configured != null && !ws.withinTier(configured.value().techLevel())) return;
            FluidValue current = ws.fluidValues.get(fluid);
            if (current != null && current.valuation().isConfigOverride() && !lower.valuation().isConfigOverride()) return;
            if (current != null && !lower.valuation().isConfigOverride()
                    && ValueMath.isCheaper(current.valuation().value(), lower.valuation().value())) {
                if (lower.valuation().isBulkFarmable() && !current.valuation().isBulkFarmable()) {
                    ws.fluidValues.put(fluid, new FluidValue(current.valuation().withBulkFarmable(true),
                            current.source(), current.step()));
                }
                return;
            }
            if (current != null && lower.valuation().isConfigOverride()
                    && ValueMath.isUsable(current.valuation().calculatedCost())
                    && (!ValueMath.isUsable(lower.valuation().calculatedCost())
                    || ValueMath.isCheaper(current.valuation().calculatedCost(), lower.valuation().calculatedCost()))) {
                lower = new FluidValue(lower.valuation().withCalculatedCost(current.valuation().calculatedCost()),
                        lower.source(), lower.step());
            }
            if (current != null && current.valuation().isBulkFarmable() && !lower.valuation().isBulkFarmable()) {
                lower = new FluidValue(lower.valuation().withBulkFarmable(true), lower.source(), lower.step());
            }
            ws.fluidValues.put(fluid, lower);
        });
        inherited.itemValues().forEach((item, lower) -> {
            ItemValuation current = ws.itemValues.get(item);
            if (current != null && current.isConfigOverride() && !lower.isConfigOverride()) return;
            boolean bulk = (current != null && current.isBulkFarmable()) || lower.isBulkFarmable();
            if (current != null && !lower.isConfigOverride() && ValueMath.isCheaper(current.value(), lower.value())) {
                if (bulk != current.isBulkFarmable()) {
                    ws.itemValues.put(item, current.withBulkFarmable(bulk));
                }
                return;
            }
            ItemValuation carried = lower.withBulkFarmable(bulk);
            if (current != null && current.isConfigOverride()
                    && current.calculatedCost() > 0
                    && (lower.calculatedCost() <= 0 || ValueMath.isCheaper(current.calculatedCost(), lower.calculatedCost()))) {
                carried = carried.withCalculatedCost(current.calculatedCost());
            }
            ws.itemValues.put(item, carried);
            ws.anchorSources.remove(item);
            ws.sourceSteps.remove(item);
            var source = inherited.anchorSources().get(item);
            if (source != null) ws.anchorSources.put(item, source);
            var step = inherited.sourceSteps().get(item);
            if (step != null) ws.sourceSteps.put(item, step);
        });
    }
}
