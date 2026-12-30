package com.holysweet.sweetbusiness.progression;

import com.holysweet.sweetbusiness.SweetBusiness;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class LedgerSavedData extends SavedData {

    private static final String DATA_NAME = SweetBusiness.MODID + "_ledgers";
    private static final Factory<LedgerSavedData> FACTORY = new Factory<>(LedgerSavedData::new, LedgerSavedData::load);

    private final Map<UUID, ItemLedger> ledgers = new HashMap<>();
    private final Map<UUID, UUID> lastOwnerByPlayer = new HashMap<>();

    public static LedgerSavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, DATA_NAME);
    }

    public ItemLedger getLedger(UUID ownerId) {
        return ledgers.computeIfAbsent(ownerId, ItemLedger::new);
    }

    public void recordItem(UUID ownerId, ResourceLocation itemId) {
        if (getLedger(ownerId).discover(itemId)) {
            setDirty();
        }
    }

    public void mergeLedgers(UUID targetOwnerId, UUID sourceOwnerId) {
        if (targetOwnerId.equals(sourceOwnerId)) return;
        ItemLedger source = ledgers.get(sourceOwnerId);
        if (source == null || source.getDiscoveredItemCount() == 0) return;
        if (getLedger(targetOwnerId).mergeFrom(source.getDiscoveredItems())) {
            setDirty();
        }
    }

    public Optional<UUID> syncOwner(@NotNull UUID playerId, @NotNull UUID currentOwnerId) {
        Objects.requireNonNull(playerId);
        Objects.requireNonNull(currentOwnerId);
        UUID previousOwnerId = lastOwnerByPlayer.get(playerId);
        if (currentOwnerId.equals(previousOwnerId)) return Optional.empty();

        lastOwnerByPlayer.put(playerId, currentOwnerId);
        setDirty();
        if (previousOwnerId == null) {
            if (!currentOwnerId.equals(playerId)) {
                mergeLedgers(currentOwnerId, playerId);
                return Optional.of(playerId);
            }
            return Optional.empty();
        }
        if (currentOwnerId.equals(playerId)) {
            mergeLedgers(playerId, previousOwnerId);
        } else if (previousOwnerId.equals(playerId)) {
            mergeLedgers(currentOwnerId, playerId);
        } else {
            mergeLedgers(playerId, previousOwnerId);
            mergeLedgers(currentOwnerId, playerId);
        }
        return Optional.of(previousOwnerId);
    }

    public void recordMembershipChange(UUID playerId, UUID previousOwnerId, UUID currentOwnerId) {
        mergeLedgers(currentOwnerId, previousOwnerId);
        lastOwnerByPlayer.put(playerId, currentOwnerId);
        setDirty();
    }

    void markLedgersDirty() {
        ledgers.values().forEach(ItemLedger::markDirty);
    }

    private static LedgerSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        LedgerSavedData data = new LedgerSavedData();
        ListTag savedLedgers = tag.getList("ledgers", Tag.TAG_COMPOUND);
        for (int i = 0; i < savedLedgers.size(); i++) {
            CompoundTag savedLedger = savedLedgers.getCompound(i);
            if (!savedLedger.hasUUID("owner")) continue;

            UUID ownerId = savedLedger.getUUID("owner");
            Set<ResourceLocation> items = new HashSet<>();
            ListTag savedItems = savedLedger.getList("items", Tag.TAG_STRING);
            for (int j = 0; j < savedItems.size(); j++) {
                ResourceLocation itemId = ResourceLocation.tryParse(savedItems.getString(j));
                if (itemId != null) {
                    items.add(itemId);
                }
            }
            data.ledgers.put(ownerId, new ItemLedger(ownerId, items));
        }
        ListTag savedOwners = tag.getList("player_owners", Tag.TAG_COMPOUND);
        for (int i = 0; i < savedOwners.size(); i++) {
            CompoundTag entry = savedOwners.getCompound(i);
            if (entry.hasUUID("player") && entry.hasUUID("owner")) {
                data.lastOwnerByPlayer.put(entry.getUUID("player"), entry.getUUID("owner"));
            }
        }
        return data;
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider registries) {
        ListTag savedLedgers = new ListTag();
        for (ItemLedger ledger : ledgers.values()) {
            CompoundTag savedLedger = new CompoundTag();
            savedLedger.putUUID("owner", ledger.getOwnerId());

            ListTag items = new ListTag();
            for (ResourceLocation itemId : ledger.getDiscoveredItems()) {
                items.add(StringTag.valueOf(itemId.toString()));
            }
            savedLedger.put("items", items);
            savedLedgers.add(savedLedger);
        }
        tag.put("ledgers", savedLedgers);

        ListTag savedOwners = new ListTag();
        lastOwnerByPlayer.forEach((playerId, ownerId) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("player", playerId);
            entry.putUUID("owner", ownerId);
            savedOwners.add(entry);
        });
        tag.put("player_owners", savedOwners);
        return tag;
    }
}
