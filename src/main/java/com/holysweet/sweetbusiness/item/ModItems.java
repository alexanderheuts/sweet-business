package com.holysweet.sweetbusiness.item;

import com.holysweet.sweetbusiness.SweetBusiness;
import com.holysweet.sweetbusiness.block.ModBlocks;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

public final class ModItems {

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SweetBusiness.MODID);
    public static final DeferredItem<ContractItem> CONTRACT = ITEMS.registerItem("contract",
            ContractItem::new, new Item.Properties().stacksTo(1));
    public static final List<DeferredItem<BlockItem>> TERMINALS = ModBlocks.TERMINALS.stream()
            .map(ITEMS::registerSimpleBlockItem).toList();
    public static final DeferredItem<BlockItem> SHIPPING_CRATE = ITEMS.registerSimpleBlockItem(ModBlocks.SHIPPING_CRATE);

    private ModItems() {}

    public static void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(CreativeModeTabs.FUNCTIONAL_BLOCKS)) {
            TERMINALS.forEach(terminal -> event.accept(terminal.get()));
            event.accept(SHIPPING_CRATE.get());
        }
    }
}
