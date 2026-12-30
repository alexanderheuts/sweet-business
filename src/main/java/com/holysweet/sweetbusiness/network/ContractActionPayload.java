package com.holysweet.sweetbusiness.network;

import com.holysweet.sweetbusiness.SweetBusiness;
import com.holysweet.sweetbusiness.item.ContractItem;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

import java.util.UUID;

public record ContractActionPayload(boolean offhand, UUID contractId) implements CustomPacketPayload {

    public static final Type<ContractActionPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(
            SweetBusiness.MODID, "contract_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ContractActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, ContractActionPayload::offhand,
            UUIDUtil.STREAM_CODEC, ContractActionPayload::contractId,
            ContractActionPayload::new);

    static void handle(ContractActionPayload request, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;
        InteractionHand hand = request.offhand() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack stack = player.getItemInHand(hand);
        boolean matches = ContractItem.getContract(stack)
                .filter(contract -> contract.id().equals(request.contractId()))
                .isPresent();
        if (matches) {
            ContractItem.performAction(player, hand, stack);
        }
    }

    @Override
    public @NotNull Type<ContractActionPayload> type() {
        return TYPE;
    }
}
