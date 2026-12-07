package com.holysweet.sweetbusiness;

import com.holysweet.sweetbusiness.block.ModBlocks;
import com.holysweet.sweetbusiness.block.entity.ModBlockEntities;
import com.holysweet.sweetbusiness.config.CreateConfig;
import com.holysweet.sweetbusiness.config.ContractConfig;
import com.holysweet.sweetbusiness.config.ServerConfig;
import com.holysweet.sweetbusiness.config.TierConfig;
import com.holysweet.sweetbusiness.config.ValuationConfig;
import com.holysweet.sweetbusiness.event.ContractLootEventHandler;
import com.holysweet.sweetbusiness.event.LedgerEventHandler;
import com.holysweet.sweetbusiness.event.ServerEventHandler;
import com.holysweet.sweetbusiness.item.ModDataComponents;
import com.holysweet.sweetbusiness.item.ModItems;
import com.holysweet.sweetbusiness.menu.ModMenus;
import com.holysweet.sweetbusiness.network.PrintTerminalPayload;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;

@Mod(SweetBusiness.MODID)
public class SweetBusiness {

    public static final String MODID = "sweetbusiness";

    public SweetBusiness(IEventBus modEventBus, ModContainer modContainer) {

        ModDataComponents.COMPONENTS.register(modEventBus);
        ModBlocks.BLOCKS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        ModMenus.MENUS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        modEventBus.addListener(ModItems::addToCreativeTab);
        modEventBus.addListener(PrintTerminalPayload::register);
        modEventBus.addListener(ModBlockEntities::registerCapabilities);

        NeoForge.EVENT_BUS.register(new ServerEventHandler());
        NeoForge.EVENT_BUS.register(new LedgerEventHandler());
        NeoForge.EVENT_BUS.register(new ContractLootEventHandler());

        modContainer.registerConfig(ModConfig.Type.SERVER, ServerConfig.SPEC, MODID + "/" + MODID + "-server.toml");
        modContainer.registerConfig(ModConfig.Type.SERVER, ContractConfig.SPEC, MODID + "/" + MODID + "-contracts.toml");
        modContainer.registerConfig(ModConfig.Type.SERVER, TierConfig.SPEC, MODID + "/" + MODID + "-tiers.toml");
        modContainer.registerConfig(ModConfig.Type.SERVER, ValuationConfig.SPEC, MODID + "/" + MODID + "-valuation.toml");
        if (ModList.get().isLoaded("create")) {
            modContainer.registerConfig(ModConfig.Type.SERVER, CreateConfig.SPEC, MODID + "/" + MODID + "-create.toml");
        }

    }
}
