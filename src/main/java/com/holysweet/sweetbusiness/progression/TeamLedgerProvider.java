package com.holysweet.sweetbusiness.progression;

import net.minecraft.server.level.ServerPlayer;

import java.util.Optional;
import java.util.UUID;

public interface TeamLedgerProvider {

    record LedgerOwner(UUID id, String label, boolean soleMember) {}

    Optional<LedgerOwner> resolve(ServerPlayer player);
}
