package com.holysweet.sweetbusiness.integration.create;

import com.holysweet.sweetbusiness.SweetBusiness;
import com.holysweet.sweetbusiness.block.ModBlocks;
import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.api.registry.CreateRegistries;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CreateDisplayIntegration {

    private static final DeferredRegister<DisplaySource> DISPLAY_SOURCES =
            DeferredRegister.create(CreateRegistries.DISPLAY_SOURCE, SweetBusiness.MODID);

    private static final DeferredHolder<DisplaySource, ContractProgressDisplaySource> CONTRACT_PROGRESS =
            DISPLAY_SOURCES.register("contract_progress", ContractProgressDisplaySource::new);
    private static final DeferredHolder<DisplaySource, ContractManifestDisplaySource> CONTRACT_MANIFEST =
            DISPLAY_SOURCES.register("contract_manifest", ContractManifestDisplaySource::new);

    private CreateDisplayIntegration() {}

    public static void register(IEventBus modEventBus) {
        DISPLAY_SOURCES.register(modEventBus);
        modEventBus.addListener(CreateDisplayIntegration::onCommonSetup);
    }

    private static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            DisplaySource.BY_BLOCK.add(ModBlocks.SHIPPING_CRATE.get(), CONTRACT_PROGRESS.get());
            DisplaySource.BY_BLOCK.add(ModBlocks.SHIPPING_CRATE.get(), CONTRACT_MANIFEST.get());
        });
    }

    public static void notifyGatherers(Level level, BlockPos pos) {
        DisplayLinkBlock.notifyGatherers(level, pos);
    }
}
