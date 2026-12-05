package com.holysweet.sweetbusiness.block;

import com.holysweet.sweetbusiness.contract.ContractRules;
import com.holysweet.sweetbusiness.util.Constants;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import org.jetbrains.annotations.NotNull;

public final class TerminalBlock extends HorizontalDirectionalBlock {

    public static final MapCodec<TerminalBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.intRange(Constants.MIN_CONTRACT_TIER, Constants.MAX_CONTRACT_TIER)
                    .fieldOf("tier").forGetter(TerminalBlock::getTier), propertiesCodec()
    ).apply(instance, TerminalBlock::new));

    private final int tier;

    public TerminalBlock(int tier, BlockBehaviour.Properties properties) {
        super(properties);
        ContractRules.validateTier(tier);
        this.tier = tier;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    public int getTier() {
        return tier;
    }

    @Override
    protected @NotNull MapCodec<TerminalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.@NotNull Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public @NotNull BlockState getStateForPlacement(@NotNull BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }
}
