package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.materialize.liquid.LiquidVolume;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class LiquidFlowSystem {
    private LiquidFlowSystem() {
    }

    public interface Geometry {
        double capacity(BlockPos pos);

        default boolean contained(BlockPos pos) {
            return false;
        }

        default boolean sealed(BlockPos pos) {
            return false;
        }

        default double openFraction(BlockPos from, BlockPos to) {
            return 1.0;
        }

        default double capacityFor(BlockPos pos, FluidContent content, ElementTable table) {
            return capacity(pos);
        }

        default double surfaceElevation(BlockPos pos, double volume, double capacity,
                                        FluidContent content, ElementTable table) {
            return pos.getY() + volume / Math.max(1.0e-9, capacity);
        }

        default double flowScale(BlockPos pos, FluidContent content, ElementTable table) {
            return 1.0;
        }
    }

    public static Map<BlockPos, FluidContent> step(ElementTable table,
                                                   Map<BlockPos, FluidContent> initial,
                                                   Geometry geometry) {
        if (table == null || initial == null || initial.isEmpty() || geometry == null) {
            return initial == null ? Map.of() : Collections.unmodifiableMap(new TreeMap<>(initial));
        }
        TreeMap<BlockPos, FluidContent> base = new TreeMap<>();
        for (Map.Entry<BlockPos, FluidContent> entry : initial.entrySet()) {
            if (entry.getValue() != null && !entry.getValue().empty()) {
                base.put(entry.getKey(), entry.getValue());
            }
        }
        Map<BlockPos, Double> capacities = new TreeMap<>();
        List<LiquidFlow.Edge> edges = new ArrayList<>();
        for (Map.Entry<BlockPos, FluidContent> entry : base.entrySet()) {
            BlockPos pos = entry.getKey();
            FluidContent content = entry.getValue();
            double sourceVolume = VolumeModel.volume(table, content);
            double sourceCapacity = geometry.capacityFor(pos, content, table);
            capacities.put(pos, Math.max(sourceVolume, sourceCapacity));
            if (geometry.sealed(pos)) {
                continue;
            }
            BlockPos below = pos.below();
            double belowCapacity = geometry.sealed(below) ? 0.0
                    : geometry.capacityFor(below, content, table);
            if (belowCapacity > 1.0e-9 && geometry.openFraction(pos, below) > 1.0e-6) {
                capacities.put(below, belowCapacity);
                FluidContent belowContent = base.getOrDefault(below, FluidContent.EMPTY);
                if (VolumeModel.volume(table, belowContent) < belowCapacity - 1.0e-9) {
                    double residual = 0.0;
                    if (!base.getOrDefault(pos.above(), FluidContent.EMPTY).empty()) {
                        residual = Math.min(sourceVolume * 0.5,
                                LiquidVolume.FULL / (LiquidVolume.LEVELS * 2.0));
                    }
                    double request = (sourceVolume - residual)
                            * geometry.flowScale(pos, content, table);
                    if (request > 1.0e-12) {
                        edges.add(new LiquidFlow.Edge(pos, below, request, true));
                    }
                }
                continue;
            }
            List<BlockPos> sides = new ArrayList<>();
            List<BlockPos> wet = new ArrayList<>();
            double sourceHead = geometry.surfaceElevation(pos, sourceVolume, sourceCapacity,
                    content, table);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) {
                        continue;
                    }
                    if (dx != 0 && dz != 0 && (geometry.capacityFor(pos.offset(dx, 0, 0), content, table) <= 1.0e-9
                            || geometry.capacityFor(pos.offset(0, 0, dz), content, table) <= 1.0e-9)) {
                        continue;
                    }
                    BlockPos next = pos.offset(dx, 0, dz);
                    if (geometry.sealed(next)) {
                        continue;
                    }
                    if (dx != 0 && dz != 0) {
                        if (geometry.contained(pos)) {
                            continue;
                        }
                        BlockPos xMid = pos.offset(dx, 0, 0);
                        BlockPos zMid = pos.offset(0, 0, dz);
                        boolean xWet = VolumeModel.volume(table,
                                base.getOrDefault(xMid, FluidContent.EMPTY)) > 1.0e-12;
                        boolean zWet = VolumeModel.volume(table,
                                base.getOrDefault(zMid, FluidContent.EMPTY)) > 1.0e-12;
                        boolean viaX = xWet && geometry.openFraction(pos, xMid) > 1.0e-6
                                && geometry.openFraction(xMid, next) > 1.0e-6;
                        boolean viaZ = zWet && geometry.openFraction(pos, zMid) > 1.0e-6
                                && geometry.openFraction(zMid, next) > 1.0e-6;
                        if (!viaX && !viaZ) {
                            continue;
                        }
                        BlockPos support = next.below();
                        double supportCapacity = geometry.capacityFor(support, content, table);
                        if (supportCapacity > 1.0e-9
                                && VolumeModel.volume(table, base.getOrDefault(support,
                                FluidContent.EMPTY)) < supportCapacity - 1.0e-9) {
                            continue;
                        }
                    }
                    double nextCapacity = geometry.capacityFor(next, content, table);
                    if (nextCapacity <= 1.0e-9) {
                        continue;
                    }
                    if (geometry.openFraction(pos, next) <= 1.0e-6) {
                        continue;
                    }
                    capacities.put(next, nextCapacity);
                    FluidContent nextContent = base.getOrDefault(next, FluidContent.EMPTY);
                    double nextVolume = VolumeModel.volume(table, nextContent);
                    double nextHead = geometry.surfaceElevation(next, nextVolume, nextCapacity,
                            content, table);
                    if (sourceHead > nextHead + 1.0e-9) {
                        sides.add(next);
                        if (nextVolume > 1.0e-12) {
                            wet.add(next);
                        }
                    }
                }
            }
            if (sides.isEmpty()) {
                continue;
            }
            double minimumFilm = LiquidVolume.FULL / (LiquidVolume.LEVELS * 2.0);
            if (!geometry.contained(pos) && wet.size() < sides.size()
                    && sourceVolume * 0.5 / sides.size() < minimumFilm) {
                List<BlockPos> outlets = new ArrayList<>(wet);
                for (BlockPos side : sides) {
                    if (wet.contains(side)) {
                        continue;
                    }
                    BlockPos down = side.below();
                    boolean outlet = geometry.capacityFor(down, content, table) > 1.0e-9
                            && geometry.openFraction(side, down) > 1.0e-6;
                    int sdx = Integer.signum(side.getX() - pos.getX());
                    int sdz = Integer.signum(side.getZ() - pos.getZ());
                    if (!outlet && sdx != 0 && sdz != 0) {
                        outlet = wet.contains(pos.offset(sdx, 0, 0))
                                && wet.contains(pos.offset(0, 0, sdz));
                    }
                    if (outlet) {
                        outlets.add(side);
                    }
                }
                sides = outlets;
            }
            if (sides.isEmpty()) {
                continue;
            }
            double minSideHead = sides.stream()
                    .mapToDouble(side -> {
                        double capacity = geometry.capacityFor(side, content, table);
                        double volume = VolumeModel.volume(table,
                                base.getOrDefault(side, FluidContent.EMPTY));
                        return geometry.surfaceElevation(side, volume, capacity, content, table);
                    })
                    .min().orElse(sourceHead);
            double difference = Math.max(0.0, Math.min(1.0, sourceHead - minSideHead));
            double request = difference * 0.5 * sourceCapacity / sides.size()
                    * geometry.flowScale(pos, content, table);
            if (request <= 1.0e-12) {
                continue;
            }
            for (BlockPos side : sides) {
                edges.add(new LiquidFlow.Edge(pos, side, request, false));
            }
        }
        if (edges.isEmpty()) {
            return Collections.unmodifiableMap(base);
        }
        return LiquidFlow.settle(table, base, capacities, edges);
    }

    public static Map<BlockPos, FluidContent> changes(Map<BlockPos, FluidContent> before,
                                                      Map<BlockPos, FluidContent> after) {
        TreeMap<BlockPos, FluidContent> result = new TreeMap<>();
        if (before != null) {
            for (Map.Entry<BlockPos, FluidContent> entry : before.entrySet()) {
                FluidContent next = after == null ? FluidContent.EMPTY : after.getOrDefault(entry.getKey(), FluidContent.EMPTY);
                if (!entry.getValue().equals(next)) {
                    result.put(entry.getKey(), next);
                }
            }
        }
        if (after != null) {
            for (Map.Entry<BlockPos, FluidContent> entry : after.entrySet()) {
                if (before == null || !before.containsKey(entry.getKey())) {
                    result.put(entry.getKey(), entry.getValue());
                }
            }
        }
        return result;
    }
}
