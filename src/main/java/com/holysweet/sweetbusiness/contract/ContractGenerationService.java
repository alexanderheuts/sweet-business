package com.holysweet.sweetbusiness.contract;

import com.holysweet.sweetbusiness.config.ContractConfig;
import com.holysweet.sweetbusiness.config.ServerConfig;
import com.holysweet.sweetbusiness.contract.generator.ContractGenerationSettings;
import com.holysweet.sweetbusiness.contract.generator.ContractGenerator;
import com.holysweet.sweetbusiness.contract.generator.DailyContractOfferGenerator;
import com.holysweet.sweetbusiness.contract.generator.DeliveryGenerator.Candidate;
import com.holysweet.sweetbusiness.contract.offer.DailyContractOffers;
import com.holysweet.sweetbusiness.progression.CraftableSetManager;
import com.holysweet.sweetbusiness.progression.LedgerOwnerResolver;
import com.holysweet.sweetbusiness.util.Constants;
import com.holysweet.sweetbusiness.valuation.ItemValuation;
import com.holysweet.sweetbusiness.valuation.ManufacturingCosts;
import com.holysweet.sweetbusiness.valuation.ValuationEngine;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.concurrent.ThreadLocalRandom;

public final class ContractGenerationService {

    private static final Logger LOGGER = LoggerFactory.getLogger(ContractGenerationService.class);

    private ContractGenerationService() {}

    public static Optional<Contract> generate(ServerPlayer player, int tier) {
        ContractRules.validateTier(tier);
        return captureInputs(player.server, LedgerOwnerResolver.resolve(player), false).flatMap(inputs ->
                ContractGenerator.generate(UUID.randomUUID(), tier, inputs.items(), inputs.settings(),
                        inputs.rewardItem(), inputs.rewardUnitValue(), ThreadLocalRandom.current().nextLong()));
    }

    public static Optional<DailyContractOffers> generateOffers(MinecraftServer server, UUID ledgerId, long day) {
        return captureInputs(server, ledgerId, true).map(inputs -> DailyContractOfferGenerator.generate(day,
                inputs.items(), inputs.settings(), inputs.rewardItem(), inputs.rewardUnitValue(),
                ThreadLocalRandom.current().nextLong()));
    }

    private static Optional<GenerationInputs> captureInputs(MinecraftServer server, UUID ledgerId,
                                                            boolean catchInvalidSettings) {
        var economy = ValuationEngine.getInstance().getEconomy();
        if (economy.isEmpty()) return Optional.empty();
        ContractGenerationSettings settings;
        try {
            settings = ContractConfig.capture();
        } catch (IllegalArgumentException exception) {
            if (!catchInvalidSettings) throw exception;
            LOGGER.error("Cannot generate contracts: invalid sweetbusiness-contracts.toml settings: {}", exception.getMessage());
            return Optional.empty();
        }
        var itemIds = CraftableSetManager.getInstance().getCraftableItems(server, ledgerId);
        Set<ResourceLocation> blacklist = ServerConfig.CONTRACT_ITEM_BLACKLIST.get().stream()
                .map(ResourceLocation::parse).collect(Collectors.toUnmodifiableSet());
        var currency = economy.get().inputs().rewardCurrency();
        ResourceLocation rewardItem = BuiltInRegistries.ITEM.getKey(currency.item());
        var baseline = economy.get().baseline();
        var manufacturing = economy.get().manufacturing();
        Map<ResourceLocation, Candidate> items = new HashMap<>();
        for (ResourceLocation itemId : itemIds) {
            if (blacklist.contains(itemId) || itemId.equals(rewardItem)) continue;
            BuiltInRegistries.ITEM.getOptional(itemId).ifPresent(item -> {
                ItemValuation valuation = baseline.getValuation(item);
                int industrialFromTier = findIndustrialTier(item, valuation, manufacturing);
                items.put(itemId, new Candidate(valuation, item.getDefaultMaxStackSize() > 1, industrialFromTier));
            });
        }
        return Optional.of(new GenerationInputs(Map.copyOf(items), settings, rewardItem, currency.value()));
    }

    private static int findIndustrialTier(Item item, ItemValuation baseline, ManufacturingCosts manufacturing) {
        if (baseline.isBulkFarmable()) return baseline.techLevel();
        for (int tier = Constants.MIN_CONTRACT_TIER; tier <= Constants.MAX_CONTRACT_TIER; tier++) {
            ItemValuation cost = manufacturing.atTier(tier).getValuation(item);
            if (cost.isKnown() && cost.isBulkFarmable()) return tier;
        }
        return Constants.UNKNOWN_TECH_LEVEL;
    }

    private record GenerationInputs(Map<ResourceLocation, Candidate> items, ContractGenerationSettings settings,
                                    ResourceLocation rewardItem, double rewardUnitValue) {}
}
