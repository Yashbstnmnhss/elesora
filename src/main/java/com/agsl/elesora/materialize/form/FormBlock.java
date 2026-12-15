package com.agsl.elesora.materialize.form;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public interface FormBlock extends EntityBlock {
    ResourceLocation formId();

    @Override
    default BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FormBlockEntity(pos, state);
    }

    @Override
    default <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                   BlockEntityType<T> type) {
        if (level == null || level.isClientSide) {
            return null;
        }
        return (tickLevel, tickPos, tickState, blockEntity) -> {
            if (blockEntity instanceof FormBlockEntity form && tickLevel instanceof ServerLevel server) {
                FormThermal.tick(server, tickPos, tickState, form);
            }
        };
    }
}
