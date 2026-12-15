package com.agsl.elesora.materialize.form;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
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
import net.minecraft.world.level.block.state.properties.WoodType;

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
        public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state,
                                  BlockEntity blockEntity, ItemStack tool) {
            FormDrops.playerDestroy(this, level, player, pos, state, blockEntity, tool);
        }
    }

    public static class Wall extends WallBlock implements FormBlock {
        private final ResourceLocation formId;

        public Wall(ResourceLocation formId, Properties properties) {
            super(properties);
            this.formId = formId;
        }

        @Override
        public ResourceLocation formId() {
            return formId;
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
        public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state,
                                  BlockEntity blockEntity, ItemStack tool) {
            FormDrops.playerDestroy(this, level, player, pos, state, blockEntity, tool);
        }
    }
}
