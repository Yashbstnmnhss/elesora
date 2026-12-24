package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.LiquidAccess;
import com.agsl.elesora.materialize.liquid.LiquidDemoSamples;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.presentation.LiquidView;
import com.agsl.elesora.materialize.liquid.presentation.LiquidViewBuilder;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class FluidDemoScene {
    private FluidDemoScene() {
    }

    public record Scene(BlockPos center, BlockPos layersPos, BlockPos milkPos, BlockPos lavaPos,
                        BlockPos contactWater, BlockPos contactHot, List<String> notes) {
    }

    public static Scene build(ServerLevel level, BlockPos center, ElementTable table,
                              CompositionData water) {
        List<String> notes = new ArrayList<>();
        if (level == null || center == null || table == null || water == null || water.empty()) {
            return new Scene(center, center, center, center, center, center, notes);
        }
        BlockPos base = center.immutable();
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                level.setBlock(base.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), 2);
                for (int dy = 0; dy <= 3; dy++) {
                    level.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        BlockPos layersPos = base.offset(-4, 0, 0);
        BlockPos milkPos = base;
        BlockPos lavaPos = base.offset(4, 0, 0);
        glassRing(level, layersPos);
        glassRing(level, milkPos);
        glassRing(level, lavaPos);
        var pair = LiquidDemoSamples.immisciblePair(table);
        if (pair.isPresent()) {
            double capacity = LiquidAccess.capacity(level, layersPos);
            double ambient = LiquidAccess.ambient(level, layersPos);
            for (int index = 0; index < 2; index++) {
                List<ElementCount> counts = pair.get().get(index);
                CompositionData species = new CompositionData(
                        GasSubstance.of(table, counts).formula(), counts);
                LiquidAccess.add(level, layersPos, species, 2.0, capacity * 0.051, ambient);
            }
            FluidContent layersCell = FluidServerRuntime.cell(level, layersPos);
            LiquidView view = LiquidViewBuilder.build(table, Map.of(layersPos, layersCell),
                    Set.of(water), water, LiquidGeometry.forLevel(level));
            int layerCount = view.cells().isEmpty() ? 0 : view.cells().getFirst().layers().size();
            notes.add("layers species=" + layersCell.amounts().size() + " layers=" + layerCount);
        }
        CompositionData milk = WaterSpecies.fromItem(ResourceLocation.parse("minecraft:milk_bucket"), table);
        if (!milk.empty()) {
            FluidServerRuntime.commit(level, Map.of(milkPos,
                    WorldgenWaterBaseline.sourceCell(table, milk, 300.0, LiquidGeometry.fullVolume())));
            notes.add("milk=" + milk.formula());
        }
        CompositionData lava = WaterSpecies.fromItem(ResourceLocation.parse("minecraft:lava_bucket"), table);
        if (!lava.empty()) {
            FluidServerRuntime.commit(level, Map.of(lavaPos,
                    WorldgenWaterBaseline.sourceCell(table, lava, 1300.0, LiquidGeometry.fullVolume())));
            notes.add("lava=" + lava.formula());
        }
        BlockPos contactWater = base.offset(-1, 0, 2);
        BlockPos contactHot = base.offset(0, 0, 2);
        level.setBlock(contactWater.below(), Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(contactHot.below(), Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(contactWater, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(contactHot, Blocks.AIR.defaultBlockState(), 2);
        if (!lava.empty()) {
            FluidServerRuntime.commit(level, Map.of(
                    contactWater, WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                            LiquidGeometry.fullVolume()),
                    contactHot, WorldgenWaterBaseline.sourceCell(table, lava, 1300.0,
                            LiquidGeometry.fullVolume())));
            notes.add("lava_water=" + BuiltInRegistries.BLOCK.getKey(
                    level.getBlockState(contactHot).getBlock()).toString());
        }
        return new Scene(base, layersPos, milkPos, lavaPos, contactWater, contactHot,
                List.copyOf(notes));
    }

    private static void glassRing(ServerLevel level, BlockPos slot) {
        level.setBlock(slot.below(), Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(slot, Blocks.AIR.defaultBlockState(), 2);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) {
                    level.setBlock(slot.offset(dx, 0, dz), Blocks.GLASS.defaultBlockState(), 2);
                }
            }
        }
    }
}
