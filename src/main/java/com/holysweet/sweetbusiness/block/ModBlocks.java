package com.holysweet.sweetbusiness.block;

import com.holysweet.sweetbusiness.SweetBusiness;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

public final class ModBlocks {

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SweetBusiness.MODID);

    public static final DeferredBlock<TerminalBlock> CONTRACT_TERMINAL_1 = registerTerminal(1, MapColor.WOOD, SoundType.WOOD);
    public static final DeferredBlock<TerminalBlock> CONTRACT_TERMINAL_2 = registerTerminal(2, MapColor.METAL, SoundType.METAL);
    public static final DeferredBlock<TerminalBlock> CONTRACT_TERMINAL_3 = registerTerminal(3, MapColor.DIAMOND, SoundType.METAL);
    public static final DeferredBlock<TerminalBlock> CONTRACT_TERMINAL_4 = registerTerminal(4, MapColor.COLOR_BLACK, SoundType.NETHERITE_BLOCK);
    public static final DeferredBlock<TerminalBlock> CONTRACT_TERMINAL_5 = registerTerminal(5, MapColor.COLOR_BLACK, SoundType.NETHERITE_BLOCK);

    public static final List<DeferredBlock<TerminalBlock>> TERMINALS = List.of(CONTRACT_TERMINAL_1,
            CONTRACT_TERMINAL_2, CONTRACT_TERMINAL_3, CONTRACT_TERMINAL_4, CONTRACT_TERMINAL_5);
    public static final DeferredBlock<ShippingCrateBlock> SHIPPING_CRATE = BLOCKS.registerBlock("shipping_crate",
            ShippingCrateBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.5F, 6.0F).sound(SoundType.WOOD));

    private ModBlocks() {}

    private static DeferredBlock<TerminalBlock> registerTerminal(int tier, MapColor color, SoundType sound) {
        return BLOCKS.registerBlock("contract_terminal_" + tier, properties -> new TerminalBlock(tier, properties),
                BlockBehaviour.Properties.of().mapColor(color).strength(3.5F, 6.0F)
                        .sound(sound).requiresCorrectToolForDrops());
    }
}
