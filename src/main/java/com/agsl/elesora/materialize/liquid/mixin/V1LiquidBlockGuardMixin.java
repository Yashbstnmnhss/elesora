package com.agsl.elesora.materialize.liquid.mixin;

import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LiquidBlock.class)
public abstract class V1LiquidBlockGuardMixin {
    private static boolean v1Related(Object level, BlockPos pos) {
        if (!(level instanceof ServerLevel server) || !FluidServerRuntime.active(server)
                || pos == null) {
            return false;
        }
        if (!FluidServerRuntime.cell(server, pos).empty()) {
            return true;
        }
        for (Direction direction : Direction.values()) {
            if (!FluidServerRuntime.cell(server, pos.relative(direction)).empty()) {
                return true;
            }
        }
        return false;
    }

    @Inject(method = "onPlace", at = @At("HEAD"), cancellable = true)
    private void elesora$skipOnPlace(BlockState state, Level level, BlockPos pos,
                                     BlockState oldState, boolean isMoving, CallbackInfo callback) {
        if (v1Related(level, pos)) {
            callback.cancel();
        }
    }

    @Inject(method = "neighborChanged", at = @At("HEAD"), cancellable = true)
    private void elesora$skipNeighborChanged(BlockState state, Level level, BlockPos pos,
                                             Block block, BlockPos fromPos, boolean isMoving,
                                             CallbackInfo callback) {
        if (v1Related(level, pos)) {
            callback.cancel();
        }
    }

    @Inject(method = "updateShape", at = @At("HEAD"), cancellable = true)
    private void elesora$keepManagedShape(BlockState state, Direction facing, BlockState facingState,
                                          LevelAccessor level, BlockPos currentPos, BlockPos facingPos,
                                          CallbackInfoReturnable<BlockState> callback) {
        if (v1Related(level, currentPos)) {
            callback.setReturnValue(state);
        }
    }

    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
    private void elesora$skipRandomTick(BlockState state, ServerLevel level, BlockPos pos,
                                        RandomSource random, CallbackInfo callback) {
        if (v1Related(level, pos)) {
            callback.cancel();
        }
    }
}
