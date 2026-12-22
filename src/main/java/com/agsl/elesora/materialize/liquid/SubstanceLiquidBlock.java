package com.agsl.elesora.materialize.liquid;

import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.content.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;

public class SubstanceLiquidBlock extends LiquidBlock implements EntityBlock {
    public SubstanceLiquidBlock(FlowingFluid fluid, Properties properties) {
        super(fluid, properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SubstanceLiquidBlockEntity(pos, state);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block,
                                   BlockPos fromPos, boolean isMoving) {
        if (level instanceof ServerLevel server && fromPos.equals(pos.below())
                && server.hasChunkAt(fromPos)
                && !server.getBlockState(fromPos).isCollisionShapeFullBlock(server, fromPos)
                && server.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder
                && !holder.cell().empty()) {
            LiquidCellIndex.supportChanged(server, pos);
        }
        super.neighborChanged(state, level, pos, block, fromPos, isMoving);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T>
    getTicker(Level level, BlockState state,
              BlockEntityType<T> type) {
        if (level.isClientSide || type != ModBlockEntities.SUBSTANCE.get()) {
            return null;
        }
        return (tickLevel, pos, tickState, blockEntity) -> {
            if (!(blockEntity instanceof SubstanceLiquidBlockEntity holder)) {
                return;
            }
            if (tickLevel.getGameTime() % 20L != Math.floorMod(pos.asLong(), 20L)) {
                return;
            }
            if (tickLevel instanceof ServerLevel server) {
                holder.diffuse(server);
            }
        };
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState,
                            boolean movedByPiston) {
        ContentCell displaced = ContentCell.EMPTY;
        if (level instanceof ServerLevel server && !state.is(newState.getBlock())) {
            if (server.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder) {
                boolean deferred = !movedByPiston && LiquidPlacement.defer(server, pos, holder);
                if (!deferred && !server.restoringBlockSnapshots) {
                    if (!movedByPiston && !holder.recovering()) {
                        LiquidRemovalReceipts.record(server, pos, holder.recoveryState());
                    }
                    if (!newState.isAir() && newState.getFluidState().isEmpty()) {
                        displaced = holder.cell();
                    }
                }
            }
            LiquidCellArchive.remove(server, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
        if (level instanceof ServerLevel server && !displaced.empty()) {
            LiquidFieldManager.displaceDetached(server, pos, displaced);
        }
    }

    @Override
    public ItemStack pickupBlock(Player player, LevelAccessor level, BlockPos pos, BlockState state) {
        if (state.getValue(LEVEL) != 0 || fluid.getBucket() == Items.AIR
                || !(level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder)
                || holder.recovering() || holder.cell().empty() || holder.cell().volume() != LiquidVolume.FULL) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = new ItemStack(fluid.getBucket());
        if (!holder.composition().empty()) {
            stack.set(ElesoraComponents.COMPOSITION.get(), holder.composition());
        }
        stack.set(ElesoraComponents.CONTENT_CELL.get(), holder.cell());
        return holder.removeForPickup() ? stack : ItemStack.EMPTY;
    }
}
