package com.holysweet.sweetbusiness.integration.ftbteams;

import com.holysweet.sweetbusiness.progression.LedgerOwnerResolver;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.Team;
import dev.ftb.mods.ftbteams.api.event.PlayerJoinedPartyTeamEvent;
import dev.ftb.mods.ftbteams.api.event.PlayerLeftPartyTeamEvent;
import dev.ftb.mods.ftbteams.api.event.TeamEvent;

import java.util.UUID;

public final class FTBTeamsIntegration {

    private FTBTeamsIntegration() {}

    public static void register() {
        LedgerOwnerResolver.setProvider(new FTBTeamsLedgerProvider());
        TeamEvent.PLAYER_JOINED_PARTY.register(FTBTeamsIntegration::onPlayerJoinedParty);
        TeamEvent.PLAYER_LEFT_PARTY.register(FTBTeamsIntegration::onPlayerLeftParty);
    }

    private static void onPlayerJoinedParty(PlayerJoinedPartyTeamEvent event) {
        Team previous = event.getPreviousTeam();
        Team current = event.getTeam();
        if (!previous.isPlayerTeam() || !current.isPartyTeam() || !FTBTeamsAPI.api().isManagerLoaded()) return;

        UUID playerId = event.getPlayer().getUUID();
        LedgerOwnerResolver.Transition transition = current.getMembers().size() <= 1
                ? LedgerOwnerResolver.Transition.CREATED_TEAM
                : LedgerOwnerResolver.Transition.JOINED_TEAM;
        LedgerOwnerResolver.recordMembershipChange(
                FTBTeamsAPI.api().getManager().getServer(), playerId, previous.getId(), current.getId(), transition);
    }

    private static void onPlayerLeftParty(PlayerLeftPartyTeamEvent event) {
        Team previous = event.getTeam();
        Team current = event.getPlayerTeam();
        if (!previous.isPartyTeam() || !current.isPlayerTeam() || !FTBTeamsAPI.api().isManagerLoaded()) return;

        LedgerOwnerResolver.recordMembershipChange(
                FTBTeamsAPI.api().getManager().getServer(), event.getPlayerId(), previous.getId(), current.getId(),
                LedgerOwnerResolver.Transition.LEFT_TEAM);
    }
}
