package com.agsl.elesora.materialize.device;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.NotNull;

/**
 * Shared behaviour for wall/floor/ceiling mounted measuring instruments.
 *
 * <p>{@code FACING} is the outward normal of the dial: {@code up}/{@code down} mount on the
 * floor/ceiling, the four horizontal values mount on a wall and occupy that side of the block.</p>
 *
 * <p>{@code TIER} is the 8-step reading bucket. It selects which frame of the dial texture strip
 * is drawn through the multipart blockstate, so the art only ever needs one strip per dial face.</p>
 */
public abstract class GaugeBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final IntegerProperty TIER = IntegerProperty.create("tier", 0, GaugeBlockEntity.TIERS - 1);
    /**
     * Horizontal orientation for floor/ceiling mounts (0..3). Ignored on walls.
     */
    public static final IntegerProperty ROTATION = IntegerProperty.create("rotation", 0, 3);

    private static final VoxelShape SHAPE_UP = Shapes.box(3.0 / 16.0, 0.0, 3.0 / 16.0,
            13.0 / 16.0, 3.0 / 16.0, 13.0 / 16.0);
    private static final VoxelShape SHAPE_DOWN = Shapes.box(3.0 / 16.0, 13.0 / 16.0, 3.0 / 16.0,
            13.0 / 16.0, 1.0, 13.0 / 16.0);
    private static final VoxelShape SHAPE_NORTH = Shapes.box(3.0 / 16.0, 3.0 / 16.0, 13.0 / 16.0,
            13.0 / 16.0, 13.0 / 16.0, 1.0);
    private static final VoxelShape SHAPE_SOUTH = Shapes.box(3.0 / 16.0, 3.0 / 16.0, 0.0,
            13.0 / 16.0, 13.0 / 16.0, 3.0 / 16.0);
    private static final VoxelShape SHAPE_EAST = Shapes.box(0.0, 3.0 / 16.0, 3.0 / 16.0,
            3.0 / 16.0, 13.0 / 16.0, 13.0 / 16.0);
    private static final VoxelShape SHAPE_WEST = Shapes.box(13.0 / 16.0, 3.0 / 16.0, 3.0 / 16.0,
            1.0, 13.0 / 16.0, 13.0 / 16.0);

    protected GaugeBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
                .setValue(FACING, Direction.UP)
                .setValue(TIER, 0)
                .setValue(ROTATION, 0));
    }

    public static VoxelShape shapeFor(Direction facing) {
        return switch (facing) {
            case UP -> SHAPE_UP;
            case DOWN -> SHAPE_DOWN;
            case NORTH -> SHAPE_NORTH;
            case SOUTH -> SHAPE_SOUTH;
            case EAST -> SHAPE_EAST;
            case WEST -> SHAPE_WEST;
        };
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, TIER, ROTATION);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        BlockPos supportPos = context.getClickedPos().relative(face.getOpposite());
        if (!context.getLevel().getBlockState(supportPos)
                .isFaceSturdy(context.getLevel(), supportPos, face)) {
            return null;
        }
        return defaultBlockState().setValue(FACING, face).setValue(TIER, 0)
                .setValue(ROTATION, context.getHorizontalDirection().get2DDataValue());
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        BlockPos supportPos = pos.relative(facing.getOpposite());
        return level.getBlockState(supportPos).isFaceSturdy(level, supportPos, facing);
    }

    @Override
    protected @NotNull BlockState updateShape(@NotNull BlockState state, @NotNull Direction direction, @NotNull BlockState neighborState,
                                              @NotNull LevelAccessor level, @NotNull BlockPos pos, @NotNull BlockPos neighborPos) {
        if (!canSurvive(state, level, pos)) {
            return Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }

    @Override
    protected void neighborChanged(@NotNull BlockState state, Level level, @NotNull BlockPos pos, @NotNull Block neighborBlock,
                                   @NotNull BlockPos neighborPos, boolean movedByPiston) {
        if (!level.isClientSide && !state.canSurvive(level, pos)) {
            level.destroyBlock(pos, true);
        }
    }

    @Override
    protected @NotNull VoxelShape getShape(BlockState state, @NotNull BlockGetter level, @NotNull BlockPos pos,
                                           @NotNull CollisionContext context) {
        return shapeFor(state.getValue(FACING));
    }

    @Override
    protected @NotNull RenderShape getRenderShape(@NotNull BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected @NotNull InteractionResult useWithoutItem(@NotNull BlockState state, Level level, @NotNull BlockPos pos,
                                                        @NotNull Player player, @NotNull BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof GaugeBlockEntity gauge) {
            player.displayClientMessage(gauge.describe(), false);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, @NotNull BlockState state,
                                                                  @NotNull BlockEntityType<T> type) {
        if (level.isClientSide) {
            return null;
        }
        return (tickLevel, pos, tickState, blockEntity) -> {
            if (blockEntity instanceof GaugeBlockEntity gauge) {
                GaugeBlockEntity.tick(tickLevel, pos, tickState, gauge);
            }
        };
    }
}
