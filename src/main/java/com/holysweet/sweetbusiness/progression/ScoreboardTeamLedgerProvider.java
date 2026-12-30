package com.holysweet.sweetbusiness.progression;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;

final class ScoreboardTeamLedgerProvider implements TeamLedgerProvider {

    @Override
    public Optional<LedgerOwner> resolve(ServerPlayer player) {
        PlayerTeam team = player.getTeam();
        if (team == null) return Optional.empty();
        UUID id = UUID.nameUUIDFromBytes(("sweetbusiness:scoreboard_team:" + team.getName())
                .getBytes(StandardCharsets.UTF_8));
        return Optional.of(new LedgerOwner(id, "Team: " + team.getName(), team.getPlayers().size() <= 1));
    }
}
