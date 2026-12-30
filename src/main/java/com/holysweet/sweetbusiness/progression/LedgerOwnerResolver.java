package com.holysweet.sweetbusiness.progression;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Objects;
import java.util.UUID;

/** Centralizes resolution of the ledger owner for a player (personal, Scoreboard Team, or optional FTB Teams party). */
public final class LedgerOwnerResolver {

    public enum Transition {
        CREATED_TEAM,
        JOINED_TEAM,
        LEFT_TEAM
    }

    @FunctionalInterface
    public interface MembershipListener {
        void onMembershipChanged(MinecraftServer server, UUID playerId, UUID previousOwnerId,
                                 UUID currentOwnerId, Transition transition);
    }

    private static volatile TeamLedgerProvider provider = new ScoreboardTeamLedgerProvider();
    private static volatile MembershipListener membershipListener = (server, playerId, previous, current, transition) -> {};

    private LedgerOwnerResolver() {}

    public static void setProvider(TeamLedgerProvider customProvider) {
        provider = Objects.requireNonNull(customProvider);
    }

    public static void setMembershipListener(MembershipListener listener) {
        membershipListener = Objects.requireNonNull(listener);
    }

    public static TeamLedgerProvider.LedgerOwner resolveOwner(ServerPlayer player) {
        TeamLedgerProvider.LedgerOwner owner = provider.resolve(player)
                .orElseGet(() -> new TeamLedgerProvider.LedgerOwner(player.getUUID(), "Personal", true));
        LedgerSavedData.get(player.server).syncOwner(player.getUUID(), owner.id())
                .ifPresent(previousOwnerId -> {
                    Transition transition = owner.id().equals(player.getUUID())
                            ? Transition.LEFT_TEAM
                            : owner.soleMember() ? Transition.CREATED_TEAM : Transition.JOINED_TEAM;
                    membershipListener.onMembershipChanged(
                            player.server, player.getUUID(), previousOwnerId, owner.id(), transition);
                });
        return owner;
    }

    public static void recordMembershipChange(MinecraftServer server, UUID playerId,
                                              UUID previousOwnerId, UUID currentOwnerId, Transition transition) {
        LedgerSavedData.get(server).recordMembershipChange(playerId, previousOwnerId, currentOwnerId);
        membershipListener.onMembershipChanged(server, playerId, previousOwnerId, currentOwnerId, transition);
    }

    public static UUID resolve(ServerPlayer player) {
        return resolveOwner(player).id();
    }
}
