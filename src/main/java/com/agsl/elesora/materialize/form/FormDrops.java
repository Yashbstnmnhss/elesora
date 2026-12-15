package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.StructureKind;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.content.ElesoraComponents;
import net.minecraft.core.BlockPos;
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

    public static void onRemove(Level level, BlockPos pos, BlockState state, BlockState newState) {
        if (level instanceof ServerLevel server && !state.is(newState.getBlock())) {
            FormBlockArchive.remove(server, pos);
        }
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
        double temperature = blockEntity instanceof FormBlockEntity entity
                ? entity.temperature()
                : FormHeat.ambient();
        StructureKind structure = blockEntity instanceof FormBlockEntity entity
                ? entity.structure()
                : null;
        FormMaterializer.blockItem(form.formId(), material).ifPresent(stack -> {
            FormHeat.apply(stack, temperature, FieldManager.temperatureAt(server, pos));
            if (structure != null) {
                stack.set(ElesoraComponents.STRUCTURE.get(), new FormStructure(structure));
            }
            Block.popResource(server, pos, stack);
        });
    }

    public static void apply(Level level, BlockPos pos, CompositionData material) {
        if (material == null || material.empty()) {
            return;
        }
        if (level.getBlockEntity(pos) instanceof FormBlockEntity entity) {
            entity.setComposition(material);
        }
    }

    public static void applyTemperature(Level level, BlockPos pos, double temperature, double ambient) {
        if (level.getBlockEntity(pos) instanceof FormBlockEntity entity) {
            if (FormHeat.active(temperature, ambient)) {
                entity.setTemperature(temperature);
            }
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

    public static void applyDoor(Level level, BlockPos pos, BlockState state, ItemStack stack) {
        CompositionData material = stack.get(ElesoraComponents.COMPOSITION.get());
        applyDoor(level, pos, state, material);
        FormStructure structure = stack.get(ElesoraComponents.STRUCTURE.get());
        if (structure != null) {
            applyStructure(level, pos, structure.kind());
            if (state.hasProperty(DoorBlock.HALF)) {
                BlockPos other = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER
                        ? pos.above()
                        : pos.below();
                applyStructure(level, other, structure.kind());
            }
        }
        Double temperature = FormHeat.temperatureOf(stack);
        if (temperature == null) {
            return;
        }
        double ambient = level instanceof ServerLevel server
                ? FieldManager.temperatureAt(server, pos)
                : FormHeat.ambient();
        applyTemperature(level, pos, temperature, ambient);
        if (state.hasProperty(DoorBlock.HALF)) {
            BlockPos other = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER
                    ? pos.above()
                    : pos.below();
            applyTemperature(level, other, temperature, ambient);
        }
    }

    public static void applyStructure(Level level, BlockPos pos, StructureKind structure) {
        if (level.getBlockEntity(pos) instanceof FormBlockEntity entity) {
            entity.setStructure(structure);
        }
    }
}
