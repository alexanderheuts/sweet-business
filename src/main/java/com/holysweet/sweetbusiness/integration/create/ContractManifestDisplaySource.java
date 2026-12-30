package com.holysweet.sweetbusiness.integration.create;

import com.holysweet.sweetbusiness.block.entity.ShippingCrateBlockEntity;
import com.holysweet.sweetbusiness.contract.Contract;
import com.holysweet.sweetbusiness.contract.DeliveryLine;
import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.target.DisplayTargetStats;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.List;

final class ContractManifestDisplaySource extends DisplaySource {

    @Override
    public List<MutableComponent> provideText(DisplayLinkContext context, DisplayTargetStats stats) {
        if (!(context.getSourceBlockEntity() instanceof ShippingCrateBlockEntity crate)) return EMPTY;
        Contract contract = crate.getContract().orElse(null);
        if (contract == null) return List.of(Component.translatable("display_source.sweetbusiness.no_contract"));
        if (contract.isComplete() && stats.maxRows() <= 1) {
            return List.of(Component.translatable("display_source.sweetbusiness.complete"));
        }

        List<MutableComponent> lines = new ArrayList<>();
        int limit = Math.min(stats.maxRows(), contract.lines().size());
        for (int i = 0; i < limit; i++) {
            DeliveryLine line = contract.lines().get(i);
            Component itemName = BuiltInRegistries.ITEM.getOptional(line.itemId())
                    .map(Item::getDescription)
                    .orElseGet(() -> Component.literal(line.itemId().toString()));
            lines.add(Component.literal(line.deliveredQuantity() + "/" + line.requiredQuantity() + " ")
                    .append(itemName));
        }
        return lines;
    }

    @Override
    protected String getTranslationKey() {
        return "contract_manifest";
    }
}
