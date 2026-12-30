package com.holysweet.sweetbusiness.integration.create;

import com.holysweet.sweetbusiness.block.entity.ShippingCrateBlockEntity;
import com.holysweet.sweetbusiness.contract.Contract;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.source.PercentOrProgressBarDisplaySource;
import com.simibubi.create.foundation.gui.ModularGuiLineBuilder;
import com.simibubi.create.foundation.utility.CreateLang;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

final class ContractProgressDisplaySource extends PercentOrProgressBarDisplaySource {

    @Override
    protected Float getProgress(DisplayLinkContext context) {
        if (!(context.getSourceBlockEntity() instanceof ShippingCrateBlockEntity crate)) return null;
        Contract contract = crate.getContract().orElse(null);
        if (contract == null) return null;
        if (contract.isComplete()) return 1.0F;
        return Math.min(0.99F, (float) contract.completionProgress());
    }

    @Override
    protected boolean progressBarActive(DisplayLinkContext context) {
        return context.sourceConfig().getInt("Mode") == 1;
    }

    @Override
    protected boolean allowsLabeling(DisplayLinkContext context) {
        return true;
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void initConfigurationWidgets(DisplayLinkContext context, ModularGuiLineBuilder builder, boolean isFirstLine) {
        super.initConfigurationWidgets(context, builder, isFirstLine);
        if (isFirstLine) return;
        builder.addSelectionScrollInput(0, 120, (si, l) -> si
                .forOptions(CreateLang.translatedOptions("display_source.fill_level", "percent", "progress_bar"))
                .titled(CreateLang.translateDirect("display_source.fill_level.display")), "Mode");
    }

    @Override
    protected String getTranslationKey() {
        return "contract_progress";
    }
}
