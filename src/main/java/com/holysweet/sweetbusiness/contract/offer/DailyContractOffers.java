package com.holysweet.sweetbusiness.contract.offer;

import com.holysweet.sweetbusiness.contract.Contract;
import com.holysweet.sweetbusiness.contract.ContractRules;
import com.holysweet.sweetbusiness.util.Constants;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Missing entries are empty slots, including offers already accepted that day. */
public record DailyContractOffers(long day, Map<Integer, Contract> availableOffers) {

    public DailyContractOffers {
        availableOffers = Map.copyOf(availableOffers);
        var ids = new HashSet<UUID>();
        for (var entry : availableOffers.entrySet()) {
            if (!isValidOffer(entry.getKey(), entry.getValue())) {
                throw new IllegalArgumentException("Offer must be an unstarted contract matching its slot's tier");
            }
            if (!ids.add(entry.getValue().id())) throw new IllegalArgumentException("Offer IDs must be unique");
        }
    }

    public Optional<Contract> getOffer(int tier, int slot) {
        return Optional.ofNullable(availableOffers.get(slotIndex(tier, slot)));
    }

    DailyContractOffers withoutOffer(int tier, int slot) {
        Map<Integer, Contract> remaining = new HashMap<>(availableOffers);
        remaining.remove(slotIndex(tier, slot));
        return new DailyContractOffers(day, remaining);
    }

    DailyContractOffers withOffer(int tier, int slot, Contract contract) {
        Map<Integer, Contract> updated = new HashMap<>(availableOffers);
        updated.put(slotIndex(tier, slot), contract);
        return new DailyContractOffers(day, updated);
    }

    public static int slotIndex(int tier, int slot) {
        ContractRules.validateTier(tier);
        if (slot < 0 || slot >= Constants.CONTRACT_OFFERS_PER_TIER) {
            throw new IllegalArgumentException("Offer slot must be between 0 and " + (Constants.CONTRACT_OFFERS_PER_TIER - 1));
        }
        return (tier - Constants.MIN_CONTRACT_TIER) * Constants.CONTRACT_OFFERS_PER_TIER + slot;
    }

    public static int tierOf(int index) {
        return Constants.MIN_CONTRACT_TIER + index / Constants.CONTRACT_OFFERS_PER_TIER;
    }

    public static int slotOf(int index) {
        return index % Constants.CONTRACT_OFFERS_PER_TIER;
    }

    static boolean isValidOffer(int index, Contract contract) {
        return index >= 0 && index < Constants.DAILY_CONTRACT_OFFER_COUNT
                && contract.tier() == tierOf(index)
                && contract.lines().stream().allMatch(line -> line.deliveredQuantity() == 0);
    }
}
