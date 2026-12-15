package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.CompositionData;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

public final class FormDrops {
    private FormDrops() {
    }

    public static void playerDestroy(Block block, Level level, Player player, BlockPos pos,
                                     BlockState state, BlockEntity blockEntity, ItemStack tool) {
        if (level.isClientSide || !(block instanceof FormBlock form)) {
            return;
        }
        if (block instanceof DoorBlock && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER) {
            return;
        }
        player.awardStat(Stats.BLOCK_MINED.get(block));
        player.causeFoodExhaustion(0.005F);
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        CompositionData material = blockEntity instanceof FormBlockEntity entity
                ? entity.composition()
                : CompositionData.EMPTY;
        FormMaterializer.blockItem(form.formId(), material)
                .ifPresent(stack -> Block.popResource(server, pos, stack));
    }

    public static void apply(Level level, BlockPos pos, CompositionData material) {
        if (material == null || material.empty()) {
            return;
        }
        if (level.getBlockEntity(pos) instanceof FormBlockEntity entity) {
            entity.setComposition(material);
        }
    }

    public static void applyDoor(Level level, BlockPos pos, BlockState state, CompositionData material) {
        if (material == null || material.empty()) {
            return;
        }
        apply(level, pos, material);
        if (state.getBlock() instanceof DoorBlock && state.hasProperty(DoorBlock.HALF)) {
            BlockPos other = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER
                    ? pos.above()
                    : pos.below();
            apply(level, other, material);
        }
    }
}
