package com.holysweet.sweetbusiness.integration;

import com.holysweet.sweetbusiness.integration.ftbteams.FTBTeamsIntegration;
import net.neoforged.fml.ModList;

public final class TeamIntegrations {

    private TeamIntegrations() {}

    public static void register() {
        if (ModList.get().isLoaded("ftbteams")) {
            FTBTeamsIntegration.register();
        }
    }
}
