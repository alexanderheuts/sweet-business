package com.holysweet.sweetbusiness.progression;

import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/** Centralizes resolution of the ledger owner for a player (single integration point for future team ledgers). */
public final class LedgerOwnerResolver {

    private LedgerOwnerResolver() {}

    public static UUID resolve(ServerPlayer player) {
        return player.getUUID();
    }
}
