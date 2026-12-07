package com.holysweet.sweetbusiness.contract;

import com.holysweet.sweetbusiness.config.ServerConfig;
import com.holysweet.sweetbusiness.contract.generator.ContractGenerator;
import com.holysweet.sweetbusiness.contract.generator.DailyContractOfferGenerator;
import com.holysweet.sweetbusiness.contract.offer.DailyContractOffers;
import com.holysweet.sweetbusiness.progression.CraftableSetManager;
import com.holysweet.sweetbusiness.valuation.ItemValuation;
import com.holysweet.sweetbusiness.valuation.ValuationEngine;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.MinecraftServer;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.concurrent.ThreadLocalRandom;

public final class ContractGenerationService {

    private ContractGenerationService() {}

    public static Optional<Contract> generate(ServerPlayer player, int tier) {
        ContractRules.validateTier(tier);
        return captureValuations(player.server, player.getUUID()).flatMap(valuations ->
                ContractGenerator.generate(UUID.randomUUID(), tier, valuations,
                        ServerConfig.CONTRACT_EXTRA_LINE_CHANCE.get(), ThreadLocalRandom.current().nextLong()));
    }

    public static Optional<DailyContractOffers> generateOffers(MinecraftServer server, UUID ledgerId, long day) {
        return captureValuations(server, ledgerId).map(valuations -> DailyContractOfferGenerator.generate(day, valuations,
                ServerConfig.CONTRACT_EXTRA_LINE_CHANCE.get(), ThreadLocalRandom.current().nextLong()));
    }

    private static Optional<Map<ResourceLocation, ItemValuation>> captureValuations(MinecraftServer server, UUID ledgerId) {
        var economy = ValuationEngine.getInstance().getEconomy();
        if (economy.isEmpty()) return Optional.empty();
        var itemIds = CraftableSetManager.getInstance().getCraftableItems(server, ledgerId);
        Set<ResourceLocation> blacklist = ServerConfig.CONTRACT_ITEM_BLACKLIST.get().stream()
                .map(ResourceLocation::parse).collect(Collectors.toUnmodifiableSet());

        ResourceLocation rewardItem = BuiltInRegistries.ITEM.getKey(economy.get().inputs().rewardCurrency().item());
        Map<ResourceLocation, ItemValuation> valuations = new HashMap<>();
        for (ResourceLocation itemId : itemIds) {
            if (blacklist.contains(itemId) || itemId.equals(rewardItem)) continue;
            BuiltInRegistries.ITEM.getOptional(itemId).ifPresent(item ->
                    valuations.put(itemId, economy.get().baseline().getValuation(item)));
        }
        return Optional.of(Map.copyOf(valuations));
    }
}
