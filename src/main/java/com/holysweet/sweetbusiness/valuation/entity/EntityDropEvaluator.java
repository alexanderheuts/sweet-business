package com.holysweet.sweetbusiness.valuation.entity;

import com.holysweet.sweetbusiness.valuation.ItemValuation;
import com.holysweet.sweetbusiness.valuation.ValueMath;
import com.holysweet.sweetbusiness.util.Constants;

import com.holysweet.sweetbusiness.evaluation.entity.EntityTierEvaluator.EntityTier;
import com.holysweet.sweetbusiness.discovery.entity.EntityLootDiscoverer.DiscoveryResult;
import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

import java.util.HashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class EntityDropEvaluator {

    private static final Logger LOGGER = LogUtils.getLogger();

    private EntityDropEvaluator() {}

    public record DropAnchor(ItemValuation valuation, ResourceLocation lootTableId) {}

    public record DropEvaluation(Map<Item, DropAnchor> anchors, Map<Item, List<DropAnchor>> sources) {
        public DropEvaluation {
            anchors = Map.copyOf(anchors);
            Map<Item, List<DropAnchor>> snapshot = new HashMap<>();
            sources.forEach((item, candidates) -> snapshot.put(item, List.copyOf(candidates)));
            sources = Map.copyOf(snapshot);
        }
    }

    public static DropEvaluation evaluateDropSources(Map<EntityType<?>, EntityTier> tiers,
            DiscoveryResult discovery, double xpValueMultiplier) {
        Map<Item, DropAnchor> anchors = new HashMap<>();
        Map<Item, List<DropAnchor>> sources = new HashMap<>();
        discovery.failures().forEach((type, reason) -> LOGGER.error("Could not simulate loot for {}: {}",
                BuiltInRegistries.ENTITY_TYPE.getKey(type), reason));

        discovery.expectedDrops().forEach((type, drops) -> {
            EntityTier tier = tiers.get(type);
            if (tier == null || tier.effectiveXp().isEmpty()) return;

            double budget = tier.effectiveXp().getAsDouble() * tier.tier() * xpValueMultiplier;
            if (!Double.isFinite(budget) || budget <= 0) {
                LOGGER.error("Invalid mob loot value budget {} for {}", budget, BuiltInRegistries.ENTITY_TYPE.getKey(type));
                return;
            }
            Map<Item, Double> values = calculateDropValues(budget, drops);
            if (values.isEmpty()) {
                LOGGER.warn("Defined loot table {} for {} produced no item drops in the baseline simulation",
                        tier.lootTableId().location(), BuiltInRegistries.ENTITY_TYPE.getKey(type));
                return;
            }
            values.forEach((item, value) -> {
                double unitValue = value;
                if (!ValueMath.isUsable(unitValue)) {
                    LOGGER.error("Invalid loot value {} for {} from {}", value,
                            BuiltInRegistries.ITEM.getKey(item), BuiltInRegistries.ENTITY_TYPE.getKey(type));
                    return;
                }
                ItemValuation candidate = new ItemValuation(unitValue, 0, tier.tier(), tier.farmable());
                DropAnchor source = new DropAnchor(candidate, tier.lootTableId().location());
                anchors.merge(item, source, EntityDropEvaluator::cheapestSource);
                sources.computeIfAbsent(item, ignored -> new ArrayList<>()).add(source);
                LOGGER.debug("Mob: {} | Item: {} | Expected yield: {} | Budget: {} | Unit value: {}",
                        BuiltInRegistries.ENTITY_TYPE.getKey(type), BuiltInRegistries.ITEM.getKey(item),
                        drops.get(item), budget, value);
            });
        });
        LOGGER.info("Mapped mob-drop anchors: {}", anchors.size());
        return new DropEvaluation(anchors, sources);
    }

    public static Map<Item, DropAnchor> anchorsAtTier(Map<Item, List<DropAnchor>> sources, int maximumTier) {
        Map<Item, DropAnchor> anchors = new HashMap<>();
        sources.forEach((item, candidates) -> candidates.stream()
                .filter(candidate -> candidate.valuation().techLevel() >= Constants.MIN_CONTRACT_TIER
                        && candidate.valuation().techLevel() <= maximumTier)
                .sorted(Comparator.comparing(candidate -> candidate.lootTableId().toString()))
                .forEach(candidate -> anchors.merge(item, candidate, EntityDropEvaluator::cheapestSource)));
        return Map.copyOf(anchors);
    }

    public static Map<Item, Double> calculateDropValues(double mobValue, Map<Item, Double> expectedDrops) {
        Map<Item, Double> drops = positiveDrops(expectedDrops);
        if (drops.isEmpty()) return Map.of();

        double valuePerDropType = mobValue / drops.size();
        Map<Item, Double> values = new HashMap<>();
        drops.forEach((item, yield) -> values.put(item, valuePerDropType / yield));
        return Map.copyOf(values);
    }

    private static Map<Item, Double> positiveDrops(Map<Item, Double> drops) {
        Map<Item, Double> valid = new HashMap<>();
        drops.forEach((item, yield) -> {
            if (item != Items.AIR && Double.isFinite(yield) && yield > 0) {
                valid.put(item, yield);
            }
        });
        return valid;
    }

    private static DropAnchor cheapestSource(DropAnchor first, DropAnchor second) {
        DropAnchor cheapest = first;
        if (ValueMath.isCheaper(second.valuation().value(), first.valuation().value())
                || (ValueMath.isEquivalent(second.valuation().value(), first.valuation().value())
                && second.valuation().techLevel() < first.valuation().techLevel())) {
            cheapest = second;
        }
        ItemValuation value = cheapest.valuation().withBulkFarmable(
                first.valuation().isBulkFarmable() || second.valuation().isBulkFarmable());
        return new DropAnchor(value, cheapest.lootTableId());
    }
}
