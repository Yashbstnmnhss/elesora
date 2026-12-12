package com.agsl.elesora.materialize.device;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;

public class PressureGaugeBlock extends GaugeBlock {
    public static final MapCodec<PressureGaugeBlock> CODEC = simpleCodec(PressureGaugeBlock::new);

    public PressureGaugeBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected @NotNull MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockEntity newBlockEntity(@NotNull BlockPos pos, @NotNull BlockState state) {
        return new PressureGaugeBlockEntity(pos, state);
    }
}
