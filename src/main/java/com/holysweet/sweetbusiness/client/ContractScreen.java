package com.holysweet.sweetbusiness.client;

import com.holysweet.sweetbusiness.contract.Contract;
import com.holysweet.sweetbusiness.item.ContractItem;
import com.holysweet.sweetbusiness.network.ContractActionPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public final class ContractScreen extends Screen {

    private final InteractionHand hand;
    private final UUID contractId;
    private final ContractManifestView view = new ContractManifestView();

    public ContractScreen(InteractionHand hand, UUID contractId) {
        super(Component.translatable("screen.sweetbusiness.manifest.title"));
        this.hand = hand;
        this.contractId = contractId;
    }

    @Nullable
    private Contract resolveContract() {
        if (minecraft == null || minecraft.player == null) return null;
        return ContractItem.getContract(minecraft.player.getItemInHand(hand))
                .filter(contract -> contract.id().equals(contractId))
                .orElse(null);
    }

    @Override
    public void tick() {
        if (resolveContract() == null) {
            onClose();
        }
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        Contract contract = resolveContract();
        if (contract == null) {
            onClose();
            return;
        }
        view.render(graphics, font, width, height, contract, true, true, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        Contract contract = resolveContract();
        if (contract == null) {
            onClose();
            return true;
        }
        ContractManifestView.Action action = view.mouseClicked(mouseX, mouseY, button, width, height, contract, true);
        if (action == ContractManifestView.Action.CLOSE) {
            onClose();
        } else if (action == ContractManifestView.Action.ACTION_BUTTON) {
            PacketDistributor.sendToServer(new ContractActionPayload(hand == InteractionHand.OFF_HAND, contractId));
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        Contract contract = resolveContract();
        if (contract != null && view.mouseScrolled(scrollY, contract.lines().size())) return true;
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        Contract contract = resolveContract();
        if (contract != null && view.mouseDragged(mouseY, height, contract.lines().size())) return true;
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        view.mouseReleased();
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
