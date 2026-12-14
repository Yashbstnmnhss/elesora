package com.agsl.elesora.presentation.client.mixin;

import com.agsl.elesora.materialize.liquid.SubstanceLiquidBlock;
import com.agsl.elesora.presentation.client.LiquidFieldState;
import com.agsl.elesora.presentation.client.NaturalWaterlogged;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.block.LiquidBlockRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LiquidBlockRenderer.class)
public class LiquidBlockRendererMixin {
    @Inject(method = "tesselate", at = @At("HEAD"), cancellable = true)
    private void elesora$skipLedgerWater(BlockAndTintGetter level, BlockPos pos,
                                         VertexConsumer consumer, BlockState state,
                                         FluidState fluid, CallbackInfo callback) {
        if (LiquidFieldState.skipVanillaWater(LiquidFieldState.has(pos),
                NaturalWaterlogged.has(pos),
                state.getBlock() instanceof SubstanceLiquidBlock)) {
            callback.cancel();
        }
    }
}
