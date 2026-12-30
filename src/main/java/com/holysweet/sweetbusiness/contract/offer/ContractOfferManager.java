package com.holysweet.sweetbusiness.contract.offer;

import com.holysweet.sweetbusiness.contract.Contract;
import com.holysweet.sweetbusiness.contract.ContractGenerationService;
import com.holysweet.sweetbusiness.contract.ContractRules;
import com.holysweet.sweetbusiness.progression.LedgerOwnerResolver;
import com.holysweet.sweetbusiness.util.Constants;
import com.holysweet.sweetbusiness.valuation.ValuationEngine;
import net.minecraft.server.MinecraftServer;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class ContractOfferManager {

    private ContractOfferManager() {}

    public static Optional<DailyContractOffers> getOffers(MinecraftServer server, UUID ledgerId) {
        requireServerThread(server);
        if (ValuationEngine.getInstance().getEconomy().isEmpty()) return Optional.empty();
        long day = currentDay(server);
        var data = ContractOffersSavedData.get(server);
        var existing = data.find(ledgerId);
        if (existing.isPresent() && existing.get().day() == day) return existing;

        var generated = ContractGenerationService.generateOffers(server, ledgerId, day);
        generated.ifPresent(offers -> data.put(ledgerId, offers));
        return generated;
    }

    public static Optional<Contract> accept(MinecraftServer server, UUID ledgerId, long expectedDay,
                                            int tier, int slot, UUID expectedContractId) {
        var contract = findOffer(server, ledgerId, expectedDay, tier, slot, expectedContractId);
        if (contract.isEmpty()) return Optional.empty();
        var data = ContractOffersSavedData.get(server);
        var daily = data.find(ledgerId).orElseThrow();
        data.put(ledgerId, daily.withoutOffer(tier, slot));
        return contract;
    }

    /** Restores an interrupted print offer if it is still the same day and the slot is empty. */
    public static void restoreOffer(MinecraftServer server, UUID ledgerId, long expectedDay,
                                    int tier, int slot, Contract contract) {
        requireServerThread(server);
        if (expectedDay != currentDay(server) || !ContractRules.isValidTier(tier)
                || slot < 0 || slot >= Constants.CONTRACT_OFFERS_PER_TIER
                || contract.tier() != tier) return;
        var data = ContractOffersSavedData.get(server);
        var daily = data.find(ledgerId);
        if (daily.isEmpty() || daily.get().day() != expectedDay) return;
        if (daily.get().getOffer(tier, slot).isPresent()) return;
        boolean duplicateId = daily.get().availableOffers().values().stream()
                .anyMatch(existing -> existing.id().equals(contract.id()));
        if (duplicateId) return;
        data.put(ledgerId, daily.get().withOffer(tier, slot, contract));
    }

    /** Reads an existing offer without generating or refreshing the day's selection. */
    public static Optional<Contract> findOffer(MinecraftServer server, UUID ledgerId, long expectedDay,
                                               int tier, int slot, UUID expectedContractId) {
        requireServerThread(server);
        if (ValuationEngine.getInstance().getEconomy().isEmpty()) return Optional.empty();
        if (expectedDay != currentDay(server) || !ContractRules.isValidTier(tier)
                || slot < 0 || slot >= Constants.CONTRACT_OFFERS_PER_TIER) return Optional.empty();
        var data = ContractOffersSavedData.get(server);
        var daily = data.find(ledgerId);
        if (daily.isEmpty() || daily.get().day() != expectedDay) return Optional.empty();
        var contract = daily.get().getOffer(tier, slot);
        if (contract.isEmpty() || !contract.get().id().equals(expectedContractId)) return Optional.empty();

        return contract;
    }

    public static int ticksUntilNextDay(MinecraftServer server) {
        long timeOfDay = Math.floorMod(server.overworld().getDayTime(), Constants.TICKS_PER_MINECRAFT_DAY);
        return (int) (Constants.TICKS_PER_MINECRAFT_DAY - timeOfDay);
    }

    public static void onMembershipChanged(MinecraftServer server, UUID playerId, UUID previousOwnerId,
                                           UUID currentOwnerId, LedgerOwnerResolver.Transition transition) {
        requireServerThread(server);
        if (previousOwnerId.equals(currentOwnerId)) return;
        long today = currentDay(server);
        var data = ContractOffersSavedData.get(server);
        var emptyToday = new DailyContractOffers(today, Map.of());

        switch (transition) {
            case CREATED_TEAM -> {
                data.find(previousOwnerId).filter(offers -> offers.day() == today)
                        .ifPresent(offers -> data.put(currentOwnerId, offers));
                data.put(playerId, emptyToday);
            }
            case JOINED_TEAM, LEFT_TEAM -> data.put(playerId, emptyToday);
        }
    }

    private static long currentDay(MinecraftServer server) {
        return Math.floorDiv(server.overworld().getDayTime(), Constants.TICKS_PER_MINECRAFT_DAY);
    }

    private static void requireServerThread(MinecraftServer server) {
        if (!server.isSameThread()) throw new IllegalStateException("Contract offers must be accessed on the server thread");
    }
}
