package com.agsl.elesora.container;

import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.materialize.form.FormBlockEntity;
import com.agsl.elesora.materialize.form.FormHeat;
import com.agsl.elesora.materialize.liquid.HeatCapacity;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class EnclosureThermal {
    private static final TagKey<Block> INSULATING = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath("elesora", "insulating"));

    private EnclosureThermal() {
    }

    public static ThermalBoundary classify(ServerLevel level, Enclosure enclosure) {
        if (!enclosure.sealed()) {
            return ThermalBoundary.CONDUCTIVE;
        }
        int insulating = 0;
        int total = 0;
        Set<BlockPos> interior = new HashSet<>(enclosure.interior());
        for (BlockPos pos : interior) {
            for (Direction direction : Direction.values()) {
                BlockPos wall = pos.relative(direction);
                if (interior.contains(wall)) {
                    continue;
                }
                if (level.isOutsideBuildHeight(wall) || !level.hasChunkAt(wall)) {
                    return ThermalBoundary.CONDUCTIVE;
                }
                BlockState state = level.getBlockState(wall);
                if (state.isAir()) {
                    continue;
                }
                total++;
                if (isInsulating(state)) {
                    insulating++;
                }
            }
        }
        if (total == 0) {
            return ThermalBoundary.CONDUCTIVE;
        }
        return insulating * 2 >= total ? ThermalBoundary.INSULATING : ThermalBoundary.CONDUCTIVE;
    }

    public static boolean isInsulating(BlockState state) {
        return state.is(INSULATING);
    }

    public static EnclosureWallSavedData.WallState loadWall(ServerLevel level, Enclosure enclosure,
                                                            ThermoSystem system) {
        double capacity = wallHeatCapacity(level, enclosure);
        double ambient = FieldManager.temperatureAt(level, enclosure.min());
        EnclosureWallSavedData.WallState state = EnclosureWallSavedData.get(level)
                .state(enclosure, capacity, ambient);
        system.setWallState(state.heatCapacity(), state.temperature());
        return state;
    }

    public static EnclosureWallSavedData.WallState saveWall(ServerLevel level, Enclosure enclosure,
                                                            ThermoSystem system) {
        double capacity = system.wallHeatCapacity() > 1.0e-9
                ? system.wallHeatCapacity() : wallHeatCapacity(level, enclosure);
        double temperature = system.wallTemperature();
        EnclosureWallSavedData.get(level).setTemperature(enclosure, capacity, temperature);
        return new EnclosureWallSavedData.WallState(capacity, temperature);
    }

    public static double wallHeatCapacity(ServerLevel level, Enclosure enclosure) {
        if (level == null || enclosure == null) {
            return 0.0;
        }
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            return 0.0;
        }
        Set<BlockPos> interior = new HashSet<>(enclosure.interior());
        Set<BlockPos> walls = new HashSet<>();
        for (BlockPos pos : enclosure.interior()) {
            for (Direction direction : Direction.values()) {
                BlockPos neighbor = pos.relative(direction);
                if (!interior.contains(neighbor)) {
                    walls.add(neighbor.immutable());
                }
            }
        }
        List<BlockPos> ordered = new ArrayList<>(walls);
        ordered.sort(Comparator.comparingInt((BlockPos pos) -> pos.getX())
                .thenComparingInt((BlockPos pos) -> pos.getY())
                .thenComparingInt((BlockPos pos) -> pos.getZ()));
        double total = 0.0;
        for (BlockPos pos : ordered) {
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) {
                continue;
            }
            if (level.getBlockEntity(pos) instanceof FormBlockEntity entity
                    && !entity.composition().empty()) {
                total += FormHeat.capacity(table, entity);
                continue;
            }
            ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(state.getBlock().asItem());
            var counts = CompositionStore.get(itemId);
            if (!counts.isEmpty()) {
                total += HeatCapacity.of(table, counts, "solid");
            }
        }
        return total;
    }
}
