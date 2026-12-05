package com.holysweet.sweetbusiness.network;

import com.holysweet.sweetbusiness.SweetBusiness;
import com.holysweet.sweetbusiness.menu.TerminalMenu;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

import java.util.UUID;

public record PrintTerminalPayload(int containerId, long day, int offerIndex, UUID contractId) implements CustomPacketPayload {

    public static final Type<PrintTerminalPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(
            SweetBusiness.MODID, "print_terminal"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PrintTerminalPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, PrintTerminalPayload::containerId,
            ByteBufCodecs.VAR_LONG, PrintTerminalPayload::day,
            ByteBufCodecs.VAR_INT, PrintTerminalPayload::offerIndex,
            UUIDUtil.STREAM_CODEC, PrintTerminalPayload::contractId,
            PrintTerminalPayload::new);

    public static void register(RegisterPayloadHandlersEvent event) {
        // Payload handlers run on the main thread by default.
        event.registrar("1").playToServer(TYPE, STREAM_CODEC, PrintTerminalPayload::handle);
    }

    private static void handle(PrintTerminalPayload request, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player && player.containerMenu instanceof TerminalMenu menu
                && menu.containerId == request.containerId()) {
            menu.startPrinting(player, request.day(), request.offerIndex(), request.contractId());
        }
    }

    @Override
    public @NotNull Type<PrintTerminalPayload> type() {
        return TYPE;
    }
}
