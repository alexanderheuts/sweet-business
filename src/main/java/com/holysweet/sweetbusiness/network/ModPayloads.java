package com.holysweet.sweetbusiness.network;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class ModPayloads {

    private ModPayloads() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(PrintTerminalPayload.TYPE, PrintTerminalPayload.STREAM_CODEC, PrintTerminalPayload::handle);
        registrar.playToServer(ContractActionPayload.TYPE, ContractActionPayload.STREAM_CODEC, ContractActionPayload::handle);
    }
}
