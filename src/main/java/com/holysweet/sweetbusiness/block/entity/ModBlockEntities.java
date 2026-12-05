package com.holysweet.sweetbusiness.block.entity;

import com.holysweet.sweetbusiness.SweetBusiness;
import com.holysweet.sweetbusiness.block.ModBlocks;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

public final class ModBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SweetBusiness.MODID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TerminalBlockEntity>> CONTRACT_TERMINAL =
            BLOCK_ENTITIES.register("contract_terminal", ModBlockEntities::createTerminalType);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ShippingCrateBlockEntity>> SHIPPING_CRATE =
            BLOCK_ENTITIES.register("shipping_crate", ModBlockEntities::createShippingCrateType);

    private ModBlockEntities() {}

    @SuppressWarnings("DataFlowIssue") // Mod block entities have no vanilla data-fixer schema; null is supported here.
    private static BlockEntityType<TerminalBlockEntity> createTerminalType() {
        return BlockEntityType.Builder.of(TerminalBlockEntity::new,
                ModBlocks.TERMINALS.stream().map(DeferredBlock::get).toArray(Block[]::new)).build(null);
    }

    @SuppressWarnings("DataFlowIssue") // Mod block entities have no vanilla data-fixer schema; null is supported here.
    private static BlockEntityType<ShippingCrateBlockEntity> createShippingCrateType() {
        return BlockEntityType.Builder.of(ShippingCrateBlockEntity::new, ModBlocks.SHIPPING_CRATE.get()).build(null);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, SHIPPING_CRATE.get(), (crate, side) -> crate.getDeliveryHandler());
    }
}
