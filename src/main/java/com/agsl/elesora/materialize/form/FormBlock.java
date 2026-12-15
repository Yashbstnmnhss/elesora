package com.agsl.elesora.materialize.form;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public interface FormBlock extends EntityBlock {
    ResourceLocation formId();

    @Override
    default BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FormBlockEntity(pos, state);
    }
}
