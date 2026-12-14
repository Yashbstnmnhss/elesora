package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.content.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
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
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T>
    getTicker(Level level, BlockState state,
              net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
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
            if (tickLevel instanceof net.minecraft.server.level.ServerLevel server) {
                holder.diffuse(server);
            }
        };
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState,
                           boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (level.isClientSide) {
            return;
        }
        if (!(level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder)
                || !holder.composition().empty()) {
            return;
        }
        for (Direction direction : Direction.values()) {
            if (level.getBlockEntity(pos.relative(direction))
                    instanceof SubstanceLiquidBlockEntity neighbour
                    && !neighbour.composition().empty()) {
                holder.setContent(neighbour.composition(), neighbour.properties());
                return;
            }
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState,
                            boolean movedByPiston) {
        if (level instanceof net.minecraft.server.level.ServerLevel server
                && !state.is(newState.getBlock())) {
            LiquidCellArchive.remove(server, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public ItemStack pickupBlock(Player player, LevelAccessor level, BlockPos pos, BlockState state) {
        if (state.getValue(LEVEL) != 0 || fluid.getBucket() == Items.AIR) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = new ItemStack(fluid.getBucket());
        if (level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder
                && !holder.composition().empty()) {
            stack.set(ElesoraComponents.COMPOSITION.get(), holder.composition());
            stack.set(ElesoraComponents.CONTENT_CELL.get(), holder.cell());
        }
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 11);
        return stack;
    }
}
