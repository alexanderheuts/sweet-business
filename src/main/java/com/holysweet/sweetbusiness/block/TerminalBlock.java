package com.holysweet.sweetbusiness.block;

import com.holysweet.sweetbusiness.contract.ContractRules;
import com.holysweet.sweetbusiness.block.entity.TerminalBlockEntity;
import com.holysweet.sweetbusiness.block.entity.ModBlockEntities;
import com.holysweet.sweetbusiness.menu.TerminalMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import com.holysweet.sweetbusiness.util.Constants;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import org.jetbrains.annotations.Nullable;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import org.jetbrains.annotations.NotNull;

public final class TerminalBlock extends HorizontalDirectionalBlock implements EntityBlock {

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
    protected @NotNull InteractionResult useWithoutItem(@NotNull BlockState state, @NotNull Level level,
                                                        @NotNull BlockPos pos, @NotNull Player player,
                                                        @NotNull BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer && level.getBlockEntity(pos) instanceof TerminalBlockEntity terminal) {
            serverPlayer.openMenu(new SimpleMenuProvider((id, inventory, owner) -> new TerminalMenu(id, inventory, terminal),
                    Component.translatable(getDescriptionId())), buffer -> buffer.writeVarInt(tier));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public @NotNull BlockEntity newBlockEntity(@NotNull BlockPos pos, @NotNull BlockState state) {
        return new TerminalBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(@NotNull Level level, @NotNull BlockState state,
                                                                          @NotNull BlockEntityType<T> type) {
        if (level.isClientSide || type != ModBlockEntities.CONTRACT_TERMINAL.get()) return null;
        return (tickLevel, pos, tickState, entity) -> {
            if (entity instanceof TerminalBlockEntity terminal) terminal.tickPrinting();
        };
    }

    @Override
    protected void onRemove(@NotNull BlockState state, @NotNull Level level, @NotNull BlockPos pos,
                            @NotNull BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof TerminalBlockEntity terminal) {
            terminal.dropContents();
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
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
