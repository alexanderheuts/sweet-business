package com.holysweet.sweetbusiness.contract.generator;

import com.holysweet.sweetbusiness.contract.Contract;
import com.holysweet.sweetbusiness.contract.offer.DailyContractOffers;
import com.holysweet.sweetbusiness.contract.generator.DeliveryGenerator.Candidate;
import com.holysweet.sweetbusiness.util.Constants;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

public final class DailyContractOfferGenerator {

    private DailyContractOfferGenerator() {}

    public static DailyContractOffers generate(long day, Map<ResourceLocation, Candidate> craftableItems,
                                               ContractGenerationSettings settings, ResourceLocation rewardItem,
                                               double rewardUnitValue, long seed) {
        var random = new Random(seed);
        Map<Integer, Contract> offers = new HashMap<>();
        for (int tier = Constants.MIN_CONTRACT_TIER; tier <= Constants.MAX_CONTRACT_TIER; tier++) {
            for (int slot = 0; slot < Constants.CONTRACT_OFFERS_PER_TIER; slot++) {
                int index = DailyContractOffers.slotIndex(tier, slot);
                ContractGenerator.generate(new UUID(random.nextLong(), random.nextLong()), tier,
                        craftableItems, settings, rewardItem, rewardUnitValue, random.nextLong())
                        .ifPresent(contract -> offers.put(index, contract));
            }
        }
        return new DailyContractOffers(day, offers);
    }
}
