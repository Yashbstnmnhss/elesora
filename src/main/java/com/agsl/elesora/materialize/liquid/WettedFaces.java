package com.agsl.elesora.materialize.liquid;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

final class WettedFaces {
    private record Rect(double u0, double u1, double v0, double v1) {
        double overlap(Rect other) {
            return Math.max(0, Math.min(u1, other.u1) - Math.max(u0, other.u0))
                    * Math.max(0, Math.min(v1, other.v1) - Math.max(v0, other.v0));
        }
    }

    private final double[] heights;
    private final List<AABB> solids;

    WettedFaces(List<LiquidLayers.Layer> layers, List<AABB> solids) {
        this.solids = solids;
        heights = new double[layers.size() + 1];
        double volume = 0.0;
        for (int i = 0; i < layers.size(); i++) {
            volume += layers.get(i).volume();
            heights[i + 1] = height(volume);
        }
    }

    private double height(double volume) {
        if (solids.isEmpty()) {
            return Math.min(1.0, volume);
        }
        double lo = 0.0;
        double hi = 1.0;
        for (int step = 0; step < 42; step++) {
            double mid = (lo + hi) * 0.5;
            double free = mid;
            for (AABB box : solids) {
                free -= span(box.minX, box.maxX, 1) * span(box.minZ, box.maxZ, 1)
                        * span(box.minY, box.maxY, mid);
            }
            if (free < volume) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        return hi;
    }

    private static double span(double start, double end, double limit) {
        return Math.max(0.0, Math.min(limit, end) - Math.max(0.0, start));
    }

    private static List<Rect> mask(List<AABB> boxes, Direction direction) {
        List<Rect> result = new ArrayList<>();
        for (AABB box : boxes) {
            boolean touches = switch (direction) {
                case UP -> box.maxY >= 1 && box.minY < 1;
                case DOWN -> box.minY <= 0 && box.maxY > 0;
                case NORTH -> box.minZ <= 0 && box.maxZ > 0;
                case SOUTH -> box.maxZ >= 1 && box.minZ < 1;
                case EAST -> box.maxX >= 1 && box.minX < 1;
                case WEST -> box.minX <= 0 && box.maxX > 0;
            };
            if (touches) {
                result.add(switch (direction) {
                    case UP, DOWN -> new Rect(box.minX, box.maxX, box.minZ, box.maxZ);
                    case NORTH, SOUTH -> new Rect(box.minX, box.maxX, box.minY, box.maxY);
                    case EAST, WEST -> new Rect(box.minZ, box.maxZ, box.minY, box.maxY);
                });
            }
        }
        return result;
    }

    void add(double[] areas, Direction face, double neighborHeight, List<AABB> neighbor) {
        if (neighborHeight <= 0 || (face == Direction.DOWN && neighborHeight < 1.0)) {
            return;
        }
        var here = mask(solids, face);
        var there = mask(neighbor, face.getOpposite());
        for (int i = 0; i < areas.length; i++) {
            if (face == Direction.DOWN && i != 0
                    || face == Direction.UP && (i != areas.length - 1 || heights[i + 1] < 1.0 - 1e-10)) {
                continue;
            }
            Rect wet = face == Direction.UP || face == Direction.DOWN
                    ? new Rect(0, 1, 0, 1)
                    : new Rect(0, 1, heights[i], Math.min(heights[i + 1], neighborHeight));
            double area = wet.overlap(wet);
            for (Rect a : here) {
                area -= wet.overlap(a);
                Rect clipped = new Rect(Math.max(0, a.u0), Math.min(1, a.u1),
                        Math.max(wet.v0, a.v0), Math.min(wet.v1, a.v1));
                for (Rect b : there) {
                    area += clipped.overlap(b);
                }
            }
            for (Rect b : there) {
                area -= wet.overlap(b);
            }
            areas[i] = Math.min(1.0, areas[i] + Math.max(0.0, area));
        }
    }
}
