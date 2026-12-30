package com.holysweet.sweetbusiness.integration.ftbteams;

import com.holysweet.sweetbusiness.progression.TeamLedgerProvider;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.Team;
import net.minecraft.server.level.ServerPlayer;

import java.util.Optional;

final class FTBTeamsLedgerProvider implements TeamLedgerProvider {

    @Override
    public Optional<LedgerOwner> resolve(ServerPlayer player) {
        if (!FTBTeamsAPI.api().isManagerLoaded()) return Optional.empty();
        Optional<Team> team = FTBTeamsAPI.api().getManager().getTeamForPlayer(player);
        return team.filter(Team::isPartyTeam)
                .map(party -> new LedgerOwner(party.getId(), "FTB Party: " + party.getShortName(),
                        party.getMembers().size() <= 1));
    }
}
