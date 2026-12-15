package com.agsl.elesora.materialize.form;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.WallSide;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class FormBlocks {
    private FormBlocks() {
    }

    public static class Cube extends Block implements FormBlock {
        private final ResourceLocation formId;

        public Cube(ResourceLocation formId, Properties properties) {
            super(properties);
            this.formId = formId;
        }

        @Override
        public ResourceLocation formId() {
            return formId;
        }

        @Override
        public MutableComponent getName() {
            return FormBlockBehavior.name(formId);
        }

        @Override
        protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
            return FormBlockBehavior.destroyProgress(state, player, level, pos);
        }

        @Override
        public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
            return FormBlockBehavior.explosionResistance(state, level, pos, super.getExplosionResistance());
        }

        @Override
        public float getFriction(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
            return FormBlockBehavior.friction(state, level, pos, super.getFriction());
        }

        @Override
        public SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
            return FormBlockBehavior.sound(state, level, pos, super.getSoundType(state));
        }

        @Override
        public boolean hasDynamicLightEmission(BlockState state) {
            return true;
        }

        @Override
        public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
            return FormBlockBehavior.light(state, state.getLightEmission(), level, pos);
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState,
                                boolean movedByPiston) {
            FormDrops.onRemove(level, pos, state, newState);
            super.onRemove(state, level, pos, newState, movedByPiston);
        }

        @Override
        public boolean isSignalSource(BlockState state) {
            return FormBlockBehavior.isSignalSource(state);
        }

        @Override
        public int getSignal(BlockState state, BlockGetter level, BlockPos pos,
                             Direction direction) {
            return FormBlockBehavior.signal(state, level, pos, direction);
        }

        @Override
        protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block,
                                       BlockPos neighborPos, boolean movedByPiston) {
            super.neighborChanged(state, level, pos, block, neighborPos, movedByPiston);
            FormBlockBehavior.neighborChanged(state, level, pos);
        }

        @Override
        public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state,
                                  BlockEntity blockEntity, ItemStack tool) {
            FormDrops.playerDestroy(this, level, player, pos, state, blockEntity, tool);
        }
    }

    public static class Slab extends SlabBlock implements FormBlock {
        private final ResourceLocation formId;

        public Slab(ResourceLocation formId, Properties properties) {
            super(properties);
            this.formId = formId;
        }

        @Override
        public ResourceLocation formId() {
            return formId;
        }

        @Override
        public MutableComponent getName() {
            return FormBlockBehavior.name(formId);
        }

        @Override
        protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
            return FormBlockBehavior.destroyProgress(state, player, level, pos);
        }

        @Override
        public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
            return FormBlockBehavior.explosionResistance(state, level, pos, super.getExplosionResistance());
        }

        @Override
        public float getFriction(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
            return FormBlockBehavior.friction(state, level, pos, super.getFriction());
        }

        @Override
        public SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
            return FormBlockBehavior.sound(state, level, pos, super.getSoundType(state));
        }

        @Override
        public boolean hasDynamicLightEmission(BlockState state) {
            return true;
        }

        @Override
        public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
            return FormBlockBehavior.light(state, state.getLightEmission(), level, pos);
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState,
                                boolean movedByPiston) {
            FormDrops.onRemove(level, pos, state, newState);
            super.onRemove(state, level, pos, newState, movedByPiston);
        }

        @Override
        public boolean isSignalSource(BlockState state) {
            return FormBlockBehavior.isSignalSource(state);
        }

        @Override
        public int getSignal(BlockState state, BlockGetter level, BlockPos pos,
                             Direction direction) {
            return FormBlockBehavior.signal(state, level, pos, direction);
        }

        @Override
        protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block,
                                       BlockPos neighborPos, boolean movedByPiston) {
            super.neighborChanged(state, level, pos, block, neighborPos, movedByPiston);
            FormBlockBehavior.neighborChanged(state, level, pos);
        }

        @Override
        public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state,
                                  BlockEntity blockEntity, ItemStack tool) {
            FormDrops.playerDestroy(this, level, player, pos, state, blockEntity, tool);
        }
    }

    public static class Stairs extends StairBlock implements FormBlock {
        private final ResourceLocation formId;

        public Stairs(ResourceLocation formId, Properties properties) {
            super(Blocks.STONE.defaultBlockState(), properties);
            this.formId = formId;
        }

        @Override
        public ResourceLocation formId() {
            return formId;
        }

        @Override
        public MutableComponent getName() {
            return FormBlockBehavior.name(formId);
        }

        @Override
        protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
            return FormBlockBehavior.destroyProgress(state, player, level, pos);
        }

        @Override
        public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
            return FormBlockBehavior.explosionResistance(state, level, pos, super.getExplosionResistance());
        }

        @Override
        public float getFriction(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
            return FormBlockBehavior.friction(state, level, pos, super.getFriction());
        }

        @Override
        public SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
            return FormBlockBehavior.sound(state, level, pos, super.getSoundType(state));
        }

        @Override
        public boolean hasDynamicLightEmission(BlockState state) {
            return true;
        }

        @Override
        public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
            return FormBlockBehavior.light(state, state.getLightEmission(), level, pos);
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState,
                                boolean movedByPiston) {
            FormDrops.onRemove(level, pos, state, newState);
            super.onRemove(state, level, pos, newState, movedByPiston);
        }

        @Override
        public boolean isSignalSource(BlockState state) {
            return FormBlockBehavior.isSignalSource(state);
        }

        @Override
        public int getSignal(BlockState state, BlockGetter level, BlockPos pos,
                             Direction direction) {
            return FormBlockBehavior.signal(state, level, pos, direction);
        }

        @Override
        protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block,
                                       BlockPos neighborPos, boolean movedByPiston) {
            super.neighborChanged(state, level, pos, block, neighborPos, movedByPiston);
            FormBlockBehavior.neighborChanged(state, level, pos);
        }

        @Override
        public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state,
                                  BlockEntity blockEntity, ItemStack tool) {
            FormDrops.playerDestroy(this, level, player, pos, state, blockEntity, tool);
        }
    }

    public static class Wall extends WallBlock implements FormBlock {
        private static final VoxelShape POST_TEST = Block.box(7.0, 0.0, 7.0, 9.0, 16.0, 9.0);
        private static final VoxelShape NORTH_TEST = Block.box(7.0, 0.0, 0.0, 9.0, 16.0, 9.0);
        private static final VoxelShape SOUTH_TEST = Block.box(7.0, 0.0, 7.0, 9.0, 16.0, 16.0);
        private static final VoxelShape WEST_TEST = Block.box(0.0, 0.0, 7.0, 9.0, 16.0, 9.0);
        private static final VoxelShape EAST_TEST = Block.box(7.0, 0.0, 7.0, 16.0, 16.0, 9.0);
        private final ResourceLocation formId;

        public Wall(ResourceLocation formId, Properties properties) {
            super(properties);
            this.formId = formId;
        }

        @Override
        public ResourceLocation formId() {
            return formId;
        }

        private static boolean covered(VoxelShape first, VoxelShape second) {
            return !Shapes.joinIsNotEmpty(second, first, BooleanOp.ONLY_FIRST);
        }

        private static boolean connected(BlockState state, Property<WallSide> property) {
            return state.getValue(property) != WallSide.NONE;
        }

        private static boolean connects(BlockState state, boolean sideSolid, Direction direction) {
            Block block = state.getBlock();
            boolean gate = block instanceof FenceGateBlock && FenceGateBlock.connectsToDirection(state, direction);
            return state.getBlock() instanceof Wall || state.is(BlockTags.WALLS)
                    || !Block.isExceptionForConnection(state) && sideSolid
                    || block instanceof IronBarsBlock || gate;
        }

        private static WallSide wallState(boolean allow, VoxelShape shape, VoxelShape neighbor) {
            if (!allow) {
                return WallSide.NONE;
            }
            return covered(shape, neighbor) ? WallSide.TALL : WallSide.LOW;
        }

        private static BlockState updateWall(LevelReader level, BlockState state, BlockPos pos, BlockState neighbour,
                                             boolean north, boolean east, boolean south, boolean west) {
            VoxelShape shape = neighbour.getCollisionShape(level, pos).getFaceShape(Direction.DOWN);
            state = state.setValue(NORTH_WALL, wallState(north, shape, NORTH_TEST))
                    .setValue(EAST_WALL, wallState(east, shape, EAST_TEST))
                    .setValue(SOUTH_WALL, wallState(south, shape, SOUTH_TEST))
                    .setValue(WEST_WALL, wallState(west, shape, WEST_TEST));
            return state.setValue(UP, shouldRaisePost(state, neighbour, shape));
        }

        private static boolean shouldRaisePost(BlockState state, BlockState neighbour, VoxelShape shape) {
            if (neighbour.getBlock() instanceof WallBlock && neighbour.getValue(UP)) {
                return true;
            }
            WallSide north = state.getValue(NORTH_WALL);
            WallSide south = state.getValue(SOUTH_WALL);
            WallSide east = state.getValue(EAST_WALL);
            WallSide west = state.getValue(WEST_WALL);
            boolean noneSouth = south == WallSide.NONE;
            boolean noneWest = west == WallSide.NONE;
            boolean noneEast = east == WallSide.NONE;
            boolean noneNorth = north == WallSide.NONE;
            boolean mixed = noneNorth && noneSouth && noneWest && noneEast
                    || noneNorth != noneSouth || noneWest != noneEast;
            if (mixed) {
                return true;
            }
            boolean tallPair = north == WallSide.TALL && south == WallSide.TALL
                    || east == WallSide.TALL && west == WallSide.TALL;
            return !tallPair && (neighbour.is(BlockTags.WALL_POST_OVERRIDE) || covered(shape, POST_TEST));
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            LevelReader level = context.getLevel();
            BlockPos pos = context.getClickedPos();
            FluidState fluid = level.getFluidState(pos);
            BlockPos north = pos.north();
            BlockPos east = pos.east();
            BlockPos south = pos.south();
            BlockPos west = pos.west();
            BlockPos above = pos.above();
            BlockState northState = level.getBlockState(north);
            BlockState eastState = level.getBlockState(east);
            BlockState southState = level.getBlockState(south);
            BlockState westState = level.getBlockState(west);
            BlockState aboveState = level.getBlockState(above);
            boolean n = connects(northState, northState.isFaceSturdy(level, north, Direction.SOUTH), Direction.SOUTH);
            boolean e = connects(eastState, eastState.isFaceSturdy(level, east, Direction.WEST), Direction.WEST);
            boolean s = connects(southState, southState.isFaceSturdy(level, south, Direction.NORTH), Direction.NORTH);
            boolean w = connects(westState, westState.isFaceSturdy(level, west, Direction.EAST), Direction.EAST);
            BlockState base = defaultBlockState().setValue(WATERLOGGED, fluid.getType() == Fluids.WATER);
            return updateWall(level, base, above, aboveState, n, e, s, w);
        }

        @Override
        protected BlockState updateShape(BlockState state, Direction facing, BlockState facingState,
                                         LevelAccessor level, BlockPos currentPos, BlockPos facingPos) {
            if (state.getValue(WATERLOGGED)) {
                level.scheduleTick(currentPos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
            }
            if (facing == Direction.DOWN) {
                return super.updateShape(state, facing, facingState, level, currentPos, facingPos);
            }
            if (facing == Direction.UP) {
                BlockPos above = currentPos.above();
                return updateWall(level, state, above, level.getBlockState(above),
                        connected(state, NORTH_WALL), connected(state, EAST_WALL),
                        connected(state, SOUTH_WALL), connected(state, WEST_WALL));
            }
            Direction opposite = facing.getOpposite();
            boolean n = facing == Direction.NORTH
                    ? connects(facingState, facingState.isFaceSturdy(level, facingPos, opposite), opposite)
                    : connected(state, NORTH_WALL);
            boolean e = facing == Direction.EAST
                    ? connects(facingState, facingState.isFaceSturdy(level, facingPos, opposite), opposite)
                    : connected(state, EAST_WALL);
            boolean s = facing == Direction.SOUTH
                    ? connects(facingState, facingState.isFaceSturdy(level, facingPos, opposite), opposite)
                    : connected(state, SOUTH_WALL);
            boolean w = facing == Direction.WEST
                    ? connects(facingState, facingState.isFaceSturdy(level, facingPos, opposite), opposite)
                    : connected(state, WEST_WALL);
            BlockPos above = currentPos.above();
            return updateWall(level, state, above, level.getBlockState(above), n, e, s, w);
        }

        @Override
        public MutableComponent getName() {
            return FormBlockBehavior.name(formId);
        }

        @Override
        protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
            return FormBlockBehavior.destroyProgress(state, player, level, pos);
        }

        @Override
        public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
            return FormBlockBehavior.explosionResistance(state, level, pos, super.getExplosionResistance());
        }

        @Override
        public float getFriction(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
            return FormBlockBehavior.friction(state, level, pos, super.getFriction());
        }

        @Override
        public SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
            return FormBlockBehavior.sound(state, level, pos, super.getSoundType(state));
        }

        @Override
        public boolean hasDynamicLightEmission(BlockState state) {
            return true;
        }

        @Override
        public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
            return FormBlockBehavior.light(state, state.getLightEmission(), level, pos);
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState,
                                boolean movedByPiston) {
            FormDrops.onRemove(level, pos, state, newState);
            super.onRemove(state, level, pos, newState, movedByPiston);
        }

        @Override
        public boolean isSignalSource(BlockState state) {
            return FormBlockBehavior.isSignalSource(state);
        }

        @Override
        public int getSignal(BlockState state, BlockGetter level, BlockPos pos,
                             Direction direction) {
            return FormBlockBehavior.signal(state, level, pos, direction);
        }

        @Override
        protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block,
                                       BlockPos neighborPos, boolean movedByPiston) {
            super.neighborChanged(state, level, pos, block, neighborPos, movedByPiston);
            FormBlockBehavior.neighborChanged(state, level, pos);
        }

        @Override
        public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state,
                                  BlockEntity blockEntity, ItemStack tool) {
            FormDrops.playerDestroy(this, level, player, pos, state, blockEntity, tool);
        }
    }

    public static class Fence extends FenceBlock implements FormBlock {
        private final ResourceLocation formId;

        public Fence(ResourceLocation formId, Properties properties) {
            super(properties);
            this.formId = formId;
        }

        @Override
        public ResourceLocation formId() {
            return formId;
        }

        @Override
        public boolean connectsTo(BlockState state, boolean sideSolid, Direction direction) {
            Block block = state.getBlock();
            if (block instanceof Fence) {
                return true;
            }
            if (block instanceof FenceGate && FenceGateBlock.connectsToDirection(state, direction)) {
                return true;
            }
            return super.connectsTo(state, sideSolid, direction);
        }

        @Override
        public MutableComponent getName() {
            return FormBlockBehavior.name(formId);
        }

        @Override
        protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
            return FormBlockBehavior.destroyProgress(state, player, level, pos);
        }

        @Override
        public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
            return FormBlockBehavior.explosionResistance(state, level, pos, super.getExplosionResistance());
        }

        @Override
        public float getFriction(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
            return FormBlockBehavior.friction(state, level, pos, super.getFriction());
        }

        @Override
        public SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
            return FormBlockBehavior.sound(state, level, pos, super.getSoundType(state));
        }

        @Override
        public boolean hasDynamicLightEmission(BlockState state) {
            return true;
        }

        @Override
        public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
            return FormBlockBehavior.light(state, state.getLightEmission(), level, pos);
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState,
                                boolean movedByPiston) {
            FormDrops.onRemove(level, pos, state, newState);
            super.onRemove(state, level, pos, newState, movedByPiston);
        }

        @Override
        public boolean isSignalSource(BlockState state) {
            return FormBlockBehavior.isSignalSource(state);
        }

        @Override
        public int getSignal(BlockState state, BlockGetter level, BlockPos pos,
                             Direction direction) {
            return FormBlockBehavior.signal(state, level, pos, direction);
        }

        @Override
        protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block,
                                       BlockPos neighborPos, boolean movedByPiston) {
            super.neighborChanged(state, level, pos, block, neighborPos, movedByPiston);
            FormBlockBehavior.neighborChanged(state, level, pos);
        }

        @Override
        public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state,
                                  BlockEntity blockEntity, ItemStack tool) {
            FormDrops.playerDestroy(this, level, player, pos, state, blockEntity, tool);
        }
    }

    public static class FenceGate extends FenceGateBlock implements FormBlock {
        private final ResourceLocation formId;

        public FenceGate(ResourceLocation formId, Properties properties) {
            super(WoodType.OAK, properties);
            this.formId = formId;
        }

        @Override
        public ResourceLocation formId() {
            return formId;
        }

        private static boolean wall(BlockState state) {
            return state.getBlock() instanceof Wall || state.is(BlockTags.WALLS);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            Level level = context.getLevel();
            BlockPos pos = context.getClickedPos();
            boolean powered = level.hasNeighborSignal(pos);
            Direction facing = context.getHorizontalDirection();
            Direction.Axis axis = facing.getAxis();
            boolean inWall = axis == Direction.Axis.Z
                    && (wall(level.getBlockState(pos.west())) || wall(level.getBlockState(pos.east())))
                    || axis == Direction.Axis.X
                    && (wall(level.getBlockState(pos.north())) || wall(level.getBlockState(pos.south())));
            return defaultBlockState()
                    .setValue(FACING, facing)
                    .setValue(OPEN, powered)
                    .setValue(POWERED, powered)
                    .setValue(IN_WALL, inWall);
        }

        @Override
        protected BlockState updateShape(BlockState state, Direction facing, BlockState facingState,
                                         LevelAccessor level, BlockPos currentPos, BlockPos facingPos) {
            if (state.getValue(FACING).getClockWise().getAxis() != facing.getAxis()) {
                return super.updateShape(state, facing, facingState, level, currentPos, facingPos);
            }
            boolean inWall = wall(facingState)
                    || wall(level.getBlockState(currentPos.relative(facing.getOpposite())));
            return state.setValue(IN_WALL, inWall);
        }

        @Override
        public MutableComponent getName() {
            return FormBlockBehavior.name(formId);
        }

        @Override
        protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
            return FormBlockBehavior.destroyProgress(state, player, level, pos);
        }

        @Override
        public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
            return FormBlockBehavior.explosionResistance(state, level, pos, super.getExplosionResistance());
        }

        @Override
        public float getFriction(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
            return FormBlockBehavior.friction(state, level, pos, super.getFriction());
        }

        @Override
        public SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
            return FormBlockBehavior.sound(state, level, pos, super.getSoundType(state));
        }

        @Override
        public boolean hasDynamicLightEmission(BlockState state) {
            return true;
        }

        @Override
        public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
            return FormBlockBehavior.light(state, state.getLightEmission(), level, pos);
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState,
                                boolean movedByPiston) {
            FormDrops.onRemove(level, pos, state, newState);
            super.onRemove(state, level, pos, newState, movedByPiston);
        }

        @Override
        public boolean isSignalSource(BlockState state) {
            return FormBlockBehavior.isSignalSource(state);
        }

        @Override
        public int getSignal(BlockState state, BlockGetter level, BlockPos pos,
                             Direction direction) {
            return FormBlockBehavior.signal(state, level, pos, direction);
        }

        @Override
        protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block,
                                       BlockPos neighborPos, boolean movedByPiston) {
            super.neighborChanged(state, level, pos, block, neighborPos, movedByPiston);
            FormBlockBehavior.neighborChanged(state, level, pos);
        }

        @Override
        public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state,
                                  BlockEntity blockEntity, ItemStack tool) {
            FormDrops.playerDestroy(this, level, player, pos, state, blockEntity, tool);
        }
    }

    public static class Door extends DoorBlock implements FormBlock {
        private final ResourceLocation formId;

        public Door(ResourceLocation formId, Properties properties) {
            super(BlockSetType.IRON, properties);
            this.formId = formId;
        }

        @Override
        public ResourceLocation formId() {
            return formId;
        }

        @Override
        public MutableComponent getName() {
            return FormBlockBehavior.name(formId);
        }

        @Override
        protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
            return FormBlockBehavior.destroyProgress(state, player, level, pos);
        }

        @Override
        public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
            return FormBlockBehavior.explosionResistance(state, level, pos, super.getExplosionResistance());
        }

        @Override
        public float getFriction(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
            return FormBlockBehavior.friction(state, level, pos, super.getFriction());
        }

        @Override
        public SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
            return FormBlockBehavior.sound(state, level, pos, super.getSoundType(state));
        }

        @Override
        public boolean hasDynamicLightEmission(BlockState state) {
            return true;
        }

        @Override
        public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
            return FormBlockBehavior.light(state, state.getLightEmission(), level, pos);
        }

        @Override
        public void setPlacedBy(Level level, BlockPos pos, BlockState state,
                                LivingEntity placer, ItemStack stack) {
            super.setPlacedBy(level, pos, state, placer, stack);
            FormDrops.applyDoor(level, pos, state, stack);
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState,
                                boolean movedByPiston) {
            FormDrops.onRemove(level, pos, state, newState);
            super.onRemove(state, level, pos, newState, movedByPiston);
        }

        @Override
        public boolean isSignalSource(BlockState state) {
            return FormBlockBehavior.isSignalSource(state);
        }

        @Override
        public int getSignal(BlockState state, BlockGetter level, BlockPos pos,
                             Direction direction) {
            return FormBlockBehavior.signal(state, level, pos, direction);
        }

        @Override
        protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block,
                                       BlockPos neighborPos, boolean movedByPiston) {
            super.neighborChanged(state, level, pos, block, neighborPos, movedByPiston);
            FormBlockBehavior.neighborChanged(state, level, pos);
        }

        @Override
        public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state,
                                  BlockEntity blockEntity, ItemStack tool) {
            FormDrops.playerDestroy(this, level, player, pos, state, blockEntity, tool);
        }
    }

    public static class Trapdoor extends TrapDoorBlock implements FormBlock {
        private final ResourceLocation formId;

        public Trapdoor(ResourceLocation formId, Properties properties) {
            super(BlockSetType.IRON, properties);
            this.formId = formId;
        }

        @Override
        public ResourceLocation formId() {
            return formId;
        }

        @Override
        public MutableComponent getName() {
            return FormBlockBehavior.name(formId);
        }

        @Override
        protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
            return FormBlockBehavior.destroyProgress(state, player, level, pos);
        }

        @Override
        public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
            return FormBlockBehavior.explosionResistance(state, level, pos, super.getExplosionResistance());
        }

        @Override
        public float getFriction(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
            return FormBlockBehavior.friction(state, level, pos, super.getFriction());
        }

        @Override
        public SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
            return FormBlockBehavior.sound(state, level, pos, super.getSoundType(state));
        }

        @Override
        public boolean hasDynamicLightEmission(BlockState state) {
            return true;
        }

        @Override
        public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
            return FormBlockBehavior.light(state, state.getLightEmission(), level, pos);
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState,
                                boolean movedByPiston) {
            FormDrops.onRemove(level, pos, state, newState);
            super.onRemove(state, level, pos, newState, movedByPiston);
        }

        @Override
        public boolean isSignalSource(BlockState state) {
            return FormBlockBehavior.isSignalSource(state);
        }

        @Override
        public int getSignal(BlockState state, BlockGetter level, BlockPos pos,
                             Direction direction) {
            return FormBlockBehavior.signal(state, level, pos, direction);
        }

        @Override
        protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block,
                                       BlockPos neighborPos, boolean movedByPiston) {
            super.neighborChanged(state, level, pos, block, neighborPos, movedByPiston);
            FormBlockBehavior.neighborChanged(state, level, pos);
        }

        @Override
        public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state,
                                  BlockEntity blockEntity, ItemStack tool) {
            FormDrops.playerDestroy(this, level, player, pos, state, blockEntity, tool);
        }
    }

    public static class Pane extends IronBarsBlock implements FormBlock {
        private final ResourceLocation formId;

        public Pane(ResourceLocation formId, Properties properties) {
            super(properties);
            this.formId = formId;
        }

        @Override
        public ResourceLocation formId() {
            return formId;
        }

        private static boolean attaches(BlockState state, boolean solidSide) {
            return !Block.isExceptionForConnection(state) && solidSide
                    || state.getBlock() instanceof IronBarsBlock
                    || state.getBlock() instanceof Wall
                    || state.is(BlockTags.WALLS);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            BlockGetter level = context.getLevel();
            BlockPos pos = context.getClickedPos();
            FluidState fluid = context.getLevel().getFluidState(pos);
            BlockPos north = pos.north();
            BlockPos south = pos.south();
            BlockPos west = pos.west();
            BlockPos east = pos.east();
            BlockState northState = level.getBlockState(north);
            BlockState southState = level.getBlockState(south);
            BlockState westState = level.getBlockState(west);
            BlockState eastState = level.getBlockState(east);
            return defaultBlockState()
                    .setValue(NORTH, attaches(northState, northState.isFaceSturdy(level, north, Direction.SOUTH)))
                    .setValue(SOUTH, attaches(southState, southState.isFaceSturdy(level, south, Direction.NORTH)))
                    .setValue(WEST, attaches(westState, westState.isFaceSturdy(level, west, Direction.EAST)))
                    .setValue(EAST, attaches(eastState, eastState.isFaceSturdy(level, east, Direction.WEST)))
                    .setValue(WATERLOGGED, fluid.getType() == Fluids.WATER);
        }

        @Override
        protected BlockState updateShape(BlockState state, Direction facing, BlockState facingState,
                                         LevelAccessor level, BlockPos currentPos, BlockPos facingPos) {
            if (state.getValue(WATERLOGGED)) {
                level.scheduleTick(currentPos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
            }
            return facing.getAxis().isHorizontal()
                    ? state.setValue(PROPERTY_BY_DIRECTION.get(facing), attaches(facingState,
                    facingState.isFaceSturdy(level, facingPos, facing.getOpposite())))
                    : super.updateShape(state, facing, facingState, level, currentPos, facingPos);
        }

        @Override
        public MutableComponent getName() {
            return FormBlockBehavior.name(formId);
        }

        @Override
        protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
            return FormBlockBehavior.destroyProgress(state, player, level, pos);
        }

        @Override
        public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
            return FormBlockBehavior.explosionResistance(state, level, pos, super.getExplosionResistance());
        }

        @Override
        public float getFriction(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
            return FormBlockBehavior.friction(state, level, pos, super.getFriction());
        }

        @Override
        public SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
            return FormBlockBehavior.sound(state, level, pos, super.getSoundType(state));
        }

        @Override
        public boolean hasDynamicLightEmission(BlockState state) {
            return true;
        }

        @Override
        public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
            return FormBlockBehavior.light(state, state.getLightEmission(), level, pos);
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState,
                                boolean movedByPiston) {
            FormDrops.onRemove(level, pos, state, newState);
            super.onRemove(state, level, pos, newState, movedByPiston);
        }

        @Override
        public boolean isSignalSource(BlockState state) {
            return FormBlockBehavior.isSignalSource(state);
        }

        @Override
        public int getSignal(BlockState state, BlockGetter level, BlockPos pos,
                             Direction direction) {
            return FormBlockBehavior.signal(state, level, pos, direction);
        }

        @Override
        protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block,
                                       BlockPos neighborPos, boolean movedByPiston) {
            super.neighborChanged(state, level, pos, block, neighborPos, movedByPiston);
            FormBlockBehavior.neighborChanged(state, level, pos);
        }

        @Override
        public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state,
                                  BlockEntity blockEntity, ItemStack tool) {
            FormDrops.playerDestroy(this, level, player, pos, state, blockEntity, tool);
        }
    }

    public static class Pillar extends RotatedPillarBlock implements FormBlock {
        private final ResourceLocation formId;

        public Pillar(ResourceLocation formId, Properties properties) {
            super(properties);
            this.formId = formId;
        }

        @Override
        public ResourceLocation formId() {
            return formId;
        }

        @Override
        public MutableComponent getName() {
            return FormBlockBehavior.name(formId);
        }

        @Override
        protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
            return FormBlockBehavior.destroyProgress(state, player, level, pos);
        }

        @Override
        public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
            return FormBlockBehavior.explosionResistance(state, level, pos, super.getExplosionResistance());
        }

        @Override
        public float getFriction(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
            return FormBlockBehavior.friction(state, level, pos, super.getFriction());
        }

        @Override
        public SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
            return FormBlockBehavior.sound(state, level, pos, super.getSoundType(state));
        }

        @Override
        public boolean hasDynamicLightEmission(BlockState state) {
            return true;
        }

        @Override
        public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
            return FormBlockBehavior.light(state, state.getLightEmission(), level, pos);
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState,
                                boolean movedByPiston) {
            FormDrops.onRemove(level, pos, state, newState);
            super.onRemove(state, level, pos, newState, movedByPiston);
        }

        @Override
        public boolean isSignalSource(BlockState state) {
            return FormBlockBehavior.isSignalSource(state);
        }

        @Override
        public int getSignal(BlockState state, BlockGetter level, BlockPos pos,
                             Direction direction) {
            return FormBlockBehavior.signal(state, level, pos, direction);
        }

        @Override
        protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block,
                                       BlockPos neighborPos, boolean movedByPiston) {
            super.neighborChanged(state, level, pos, block, neighborPos, movedByPiston);
            FormBlockBehavior.neighborChanged(state, level, pos);
        }

        @Override
        public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state,
                                  BlockEntity blockEntity, ItemStack tool) {
            FormDrops.playerDestroy(this, level, player, pos, state, blockEntity, tool);
        }
    }

    public static class Carpet extends CarpetBlock implements FormBlock {
        private final ResourceLocation formId;

        public Carpet(ResourceLocation formId, Properties properties) {
            super(properties);
            this.formId = formId;
        }

        @Override
        public ResourceLocation formId() {
            return formId;
        }

        @Override
        public MutableComponent getName() {
            return FormBlockBehavior.name(formId);
        }

        @Override
        protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
            return FormBlockBehavior.destroyProgress(state, player, level, pos);
        }

        @Override
        public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
            return FormBlockBehavior.explosionResistance(state, level, pos, super.getExplosionResistance());
        }

        @Override
        public float getFriction(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
            return FormBlockBehavior.friction(state, level, pos, super.getFriction());
        }

        @Override
        public SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
            return FormBlockBehavior.sound(state, level, pos, super.getSoundType(state));
        }

        @Override
        public boolean hasDynamicLightEmission(BlockState state) {
            return true;
        }

        @Override
        public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
            return FormBlockBehavior.light(state, state.getLightEmission(), level, pos);
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState,
                                boolean movedByPiston) {
            FormDrops.onRemove(level, pos, state, newState);
            super.onRemove(state, level, pos, newState, movedByPiston);
        }

        @Override
        public boolean isSignalSource(BlockState state) {
            return FormBlockBehavior.isSignalSource(state);
        }

        @Override
        public int getSignal(BlockState state, BlockGetter level, BlockPos pos,
                             Direction direction) {
            return FormBlockBehavior.signal(state, level, pos, direction);
        }

        @Override
        protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block,
                                       BlockPos neighborPos, boolean movedByPiston) {
            super.neighborChanged(state, level, pos, block, neighborPos, movedByPiston);
            FormBlockBehavior.neighborChanged(state, level, pos);
        }

        @Override
        public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state,
                                  BlockEntity blockEntity, ItemStack tool) {
            FormDrops.playerDestroy(this, level, player, pos, state, blockEntity, tool);
        }
    }

    public static class Cluster extends AmethystClusterBlock implements FormBlock {
        private final ResourceLocation formId;

        public Cluster(ResourceLocation formId, Properties properties) {
            super(7.0F, 3.0F, properties);
            this.formId = formId;
        }

        @Override
        public ResourceLocation formId() {
            return formId;
        }

        @Override
        public MutableComponent getName() {
            return FormBlockBehavior.name(formId);
        }

        @Override
        protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
            return FormBlockBehavior.destroyProgress(state, player, level, pos);
        }

        @Override
        public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
            return FormBlockBehavior.explosionResistance(state, level, pos, super.getExplosionResistance());
        }

        @Override
        public float getFriction(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
            return FormBlockBehavior.friction(state, level, pos, super.getFriction());
        }

        @Override
        public SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
            return FormBlockBehavior.sound(state, level, pos, super.getSoundType(state));
        }

        @Override
        public boolean hasDynamicLightEmission(BlockState state) {
            return true;
        }

        @Override
        public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
            return FormBlockBehavior.light(state, state.getLightEmission(), level, pos);
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState,
                                boolean movedByPiston) {
            FormDrops.onRemove(level, pos, state, newState);
            super.onRemove(state, level, pos, newState, movedByPiston);
        }

        @Override
        public boolean isSignalSource(BlockState state) {
            return FormBlockBehavior.isSignalSource(state);
        }

        @Override
        public int getSignal(BlockState state, BlockGetter level, BlockPos pos,
                             Direction direction) {
            return FormBlockBehavior.signal(state, level, pos, direction);
        }

        @Override
        protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block,
                                       BlockPos neighborPos, boolean movedByPiston) {
            super.neighborChanged(state, level, pos, block, neighborPos, movedByPiston);
            FormBlockBehavior.neighborChanged(state, level, pos);
        }

        @Override
        public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state,
                                  BlockEntity blockEntity, ItemStack tool) {
            FormDrops.playerDestroy(this, level, player, pos, state, blockEntity, tool);
        }
    }
}
