package com.holysweet.sweetbusiness.valuation.renewable;

import com.holysweet.sweetbusiness.evaluation.renewable.CropEvaluator.CropEvaluation;
import com.holysweet.sweetbusiness.util.Constants;
import com.holysweet.sweetbusiness.valuation.ItemValuation;
import com.holysweet.sweetbusiness.valuation.ValueMath;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

public final class CropValuator {

    private CropValuator() {}

    public static Map<Item, ItemValuation> valueNaturalCrops(Map<Item, CropEvaluation> crops, double baseline) {
        Map<Item, ItemValuation> values = new HashMap<>();
        crops.entrySet().stream()
                .sorted(Comparator.comparing(entry -> BuiltInRegistries.ITEM.getKey(entry.getKey()).toString()))
                .forEach(entry -> {
                    CropEvaluation crop = entry.getValue();
                    if (!crop.hasWorldgenSource()) return;
                    ItemValuation value = new ItemValuation(baseline, 0, crop.techTier(), crop.bulkFarmable());
                    values.merge(entry.getKey(), value, CropValuator::mergeBest);
                    crop.harvestItems().forEach(item -> values.merge(item, value, CropValuator::mergeBest));
                });
        return Map.copyOf(values);
    }

    public static Map<Item, ItemValuation> valueHarvests(Map<Item, CropEvaluation> crops,
                                                       Map<Item, ItemValuation> knownValues) {
        Map<Item, ItemValuation> values = new HashMap<>();
        crops.forEach((plantingItem, crop) -> {
            if (crop.hasWorldgenSource()) return;
            ItemValuation seed = knownValues.get(plantingItem);
            if (seed == null || !ValueMath.isUsable(seed.value())
                    || seed.techLevel() < Constants.MIN_CONTRACT_TIER
                    || seed.techLevel() > Constants.MAX_CONTRACT_TIER) return;

            ItemValuation harvest = new ItemValuation(seed.value(), seed.depth() + 1,
                    seed.techLevel(), crop.bulkFarmable());
            crop.harvestItems().forEach(item -> {
                if (item != plantingItem) values.merge(item, harvest, CropValuator::mergeBest);
            });
        });
        return Map.copyOf(values);
    }

    private static ItemValuation mergeBest(ItemValuation first, ItemValuation second) {
        ItemValuation best = first;
        if (ValueMath.isCheaper(second.value(), first.value())
                || (ValueMath.isEquivalent(second.value(), first.value()) && second.techLevel() < first.techLevel())) {
            best = second;
        }
        return best.withBulkFarmable(first.isBulkFarmable() || second.isBulkFarmable());
    }
}
