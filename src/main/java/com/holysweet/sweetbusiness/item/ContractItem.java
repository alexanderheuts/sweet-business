package com.holysweet.sweetbusiness.item;

import com.holysweet.sweetbusiness.contract.Contract;
import com.holysweet.sweetbusiness.contract.ContractRedemption;
import com.holysweet.sweetbusiness.contract.InventoryContractDelivery;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiConsumer;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class ContractItem extends Item {

    @Nullable
    private static BiConsumer<InteractionHand, ItemStack> manifestOpener;

    public ContractItem(Properties properties) {
        super(properties);
    }

    public static void setManifestOpener(BiConsumer<InteractionHand, ItemStack> opener) {
        manifestOpener = opener;
    }

    public static ItemStack create(Contract contract) {
        ItemStack stack = new ItemStack(ModItems.CONTRACT.get());
        stack.set(ModDataComponents.CONTRACT.get(), Objects.requireNonNull(contract));
        return stack;
    }

    public static Optional<Contract> getContract(ItemStack stack) {
        return stack.is(ModItems.CONTRACT.get())
                ? Optional.ofNullable(stack.get(ModDataComponents.CONTRACT.get())) : Optional.empty();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand usedHand) {
        ItemStack stack = player.getItemInHand(usedHand);
        Contract contract = getContract(stack).orElse(null);
        if (contract == null) {
            return InteractionResultHolder.pass(stack);
        }
        if (!player.isShiftKeyDown()) {
            if (level.isClientSide && manifestOpener != null) {
                manifestOpener.accept(usedHand, stack);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        if (player instanceof ServerPlayer serverPlayer) {
            ItemStack result = performAction(serverPlayer, usedHand, stack);
            return InteractionResultHolder.sidedSuccess(result, false);
        }
        return InteractionResultHolder.sidedSuccess(stack, true);
    }

    public static ItemStack performAction(ServerPlayer player, InteractionHand hand, ItemStack stack) {
        Contract contract = getContract(stack).orElse(null);
        if (contract == null) return stack;
        if (contract.isComplete()) {
            boolean redeemed = ContractRedemption.redeem(player, stack);
            player.displayClientMessage(Component.translatable(redeemed
                    ? "message.sweetbusiness.contract.redeemed"
                    : "message.sweetbusiness.contract.unsupported_reward"), true);
            // Return EMPTY when consumed so creative mode cannot restore the shrunken stack reference.
            if (redeemed && player.getItemInHand(hand).isEmpty()) {
                player.setItemInHand(hand, ItemStack.EMPTY);
                return ItemStack.EMPTY;
            }
            return player.getItemInHand(hand);
        }
        var result = InventoryContractDelivery.deliver(contract, player.getInventory(), stack);
        int delivered = result.acceptedItems().values().stream().mapToInt(Integer::intValue).sum();
        if (delivered > 0) {
            stack.set(ModDataComponents.CONTRACT.get(), result.contract());
            player.containerMenu.broadcastChanges();
        }
        Component message = result.contract().isComplete()
                ? Component.translatable("message.sweetbusiness.contract.complete")
                : delivered > 0 ? Component.translatable("message.sweetbusiness.contract.delivered",
                        ContractTooltip.formatQuantity(delivered))
                : Component.translatable("message.sweetbusiness.contract.no_matching_items");
        player.displayClientMessage(message, true);
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Contract contract = getContract(stack).orElse(null);
        if (contract == null) {
            tooltip.add(Component.translatable("tooltip.sweetbusiness.contract.missing").withStyle(ChatFormatting.RED));
            return;
        }

        tooltip.addAll(ContractTooltip.details(contract));
        tooltip.add(Component.translatable(contract.isComplete()
                        ? "tooltip.sweetbusiness.contract.complete" : "tooltip.sweetbusiness.contract.incomplete")
                .withStyle(contract.isComplete() ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        if (flag.isAdvanced()) {
            tooltip.add(Component.literal(contract.id().toString()).withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
