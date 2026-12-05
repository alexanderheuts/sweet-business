package com.holysweet.sweetbusiness.contract.offer;

import com.holysweet.sweetbusiness.SweetBusiness;
import com.holysweet.sweetbusiness.contract.Contract;
import com.holysweet.sweetbusiness.contract.ContractCodecs;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

final class ContractOffersSavedData extends SavedData {

    private static final String DATA_NAME = SweetBusiness.MODID + "_contract_offers";
    private static final Factory<ContractOffersSavedData> FACTORY =
            new Factory<>(ContractOffersSavedData::new, ContractOffersSavedData::load);

    private final Map<UUID, DailyContractOffers> offersByLedger = new HashMap<>();

    static ContractOffersSavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, DATA_NAME);
    }

    Optional<DailyContractOffers> find(UUID ledgerId) {
        return Optional.ofNullable(offersByLedger.get(ledgerId));
    }

    void put(UUID ledgerId, DailyContractOffers offers) {
        offersByLedger.put(ledgerId, offers);
        setDirty();
    }

    private static ContractOffersSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        var data = new ContractOffersSavedData();
        var ops = registries.createSerializationContext(NbtOps.INSTANCE);
        ListTag ledgers = tag.getList("ledgers", Tag.TAG_COMPOUND);
        for (int i = 0; i < ledgers.size(); i++) {
            CompoundTag ledger = ledgers.getCompound(i);
            if (!ledger.hasUUID("owner") || !ledger.contains("day", Tag.TAG_LONG)) continue;
            Map<Integer, Contract> offers = new HashMap<>();
            var ids = new HashSet<UUID>();
            ListTag slots = ledger.getList("offers", Tag.TAG_COMPOUND);
            for (int j = 0; j < slots.size(); j++) {
                CompoundTag slot = slots.getCompound(j);
                if (!slot.contains("slot", Tag.TAG_INT) || !slot.contains("contract", Tag.TAG_COMPOUND)) continue;
                int index = slot.getInt("slot");
                ContractCodecs.CONTRACT.parse(ops, slot.getCompound("contract")).result().ifPresent(contract -> {
                    if (DailyContractOffers.isValidOffer(index, contract) && !offers.containsKey(index) && ids.add(contract.id())) {
                        offers.put(index, contract);
                    }
                });
            }
            // Preserve the saved day even if a damaged slot cannot be read; do not reroll it.
            data.offersByLedger.put(ledger.getUUID("owner"), new DailyContractOffers(ledger.getLong("day"), offers));
        }
        return data;
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider registries) {
        var ops = registries.createSerializationContext(NbtOps.INSTANCE);
        ListTag ledgers = new ListTag();
        offersByLedger.forEach((owner, offers) -> {
            CompoundTag ledger = new CompoundTag();
            ledger.putUUID("owner", owner);
            ledger.putLong("day", offers.day());
            ListTag slots = new ListTag();
            offers.availableOffers().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
                CompoundTag slot = new CompoundTag();
                slot.putInt("slot", entry.getKey());
                slot.put("contract", ContractCodecs.CONTRACT.encodeStart(ops, entry.getValue()).getOrThrow());
                slots.add(slot);
            });
            ledger.put("offers", slots);
            ledgers.add(ledger);
        });
        tag.put("ledgers", ledgers);
        return tag;
    }
}
