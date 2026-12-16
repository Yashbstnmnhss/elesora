package com.agsl.elesora.presentation.client;

import com.agsl.elesora.binding.firework.FireworkBudget;
import com.agsl.elesora.binding.firework.FireworkSnapshot;

import java.util.ArrayList;
import java.util.List;

public final class FireworkPattern {
    private static final long GOLDEN = 0x9E3779B97F4A7C15L;
    private static final long MIX_A = 0xBF58476D1CE4E5B9L;
    private static final long MIX_B = 0x94D049BB133111EBL;
    private static final long MIX_C = 0xC2B2AE3D27D4EB4FL;
    private static final long DOUBLE_MASK = (1L << 53) - 1L;
    private static final int DEFAULT_COLOR = 0xFFFFFF;
    private static final int SPHERE = 0;
    private static final int RING = 1;
    private static final int STAR = 2;
    private static final int BURST = 3;
    private static final int SMALL_BALL = 4;
    private static final int LARGE_BALL = 5;
    private static final int CREEPER = 6;

    public record Spark(double x, double y, double z, double vx, double vy, double vz,
                        int color, int layer, boolean trail, boolean twinkle) {
    }

    private FireworkPattern() {
    }

    public static List<Spark> of(FireworkSnapshot snapshot, FireworkBudget budget) {
        if (snapshot == null) {
            return List.of();
        }
        int layers = clamp(snapshot.layers(), 1, budget.maxLayers());
        int colors = clamp(Math.min(snapshot.colors(), snapshot.tint().size()), 1, budget.maxColors());
        int rays = clamp(snapshot.rays(), 1, budget.rayLayerBudget());
        while (rays * layers > budget.rayLayerBudget() && rays > 1) {
            rays--;
        }
        while (rays * layers > budget.rayLayerBudget() && layers > 1) {
            layers--;
        }
        int shape = shapeOrdinal(snapshot.shape());
        double energy = clamp01(snapshot.params().energy());
        double cohesion = clamp01(snapshot.params().cohesion());
        double symmetry = clamp01(snapshot.params().symmetry());
        double baseRadius = radius(shape, energy, cohesion, symmetry);
        double speed = 0.12 + 0.45 * energy;
        boolean trail = snapshot.trail();
        boolean twinkle = snapshot.twinkle();
        List<Spark> result = new ArrayList<>(rays * layers);
        for (int layer = 0; layer < layers; layer++) {
            double radius = baseRadius * (1.0 + 0.35 * layer);
            double layerSpeed = speed * (1.0 + 0.08 * layer);
            for (int ray = 0; ray < rays; ray++) {
                double[] direction = direction(shape, rays, layer, ray, snapshot.seed(), symmetry);
                double reach = radius * direction[3];
                int color = colorAt(snapshot, colors, shape, layer, ray);
                result.add(new Spark(direction[0] * reach, direction[1] * reach,
                        direction[2] * reach, direction[0] * layerSpeed,
                        direction[1] * layerSpeed, direction[2] * layerSpeed,
                        color, layer, trail, twinkle));
            }
        }
        return List.copyOf(result);
    }

    private static double[] direction(int shape, int rays, int layer, int ray, long seed,
                                      double symmetry) {
        if (shape == RING) {
            double angle = Math.PI * 2.0 * ray / rays
                    + (contextUnit(seed, shape, layer, ray, 1) - 0.5) * 0.06;
            double height = (layer - 1) * 0.12
                    + (contextUnit(seed, shape, layer, ray, 2) - 0.5) * 0.04;
            return new double[]{Math.cos(angle), height, Math.sin(angle), 1.0};
        }
        if (shape == STAR) {
            double angle = Math.PI * 2.0 * ray / rays
                    + (contextUnit(seed, shape, layer, ray, 1) - 0.5) * 0.04;
            double tip = ray % 2 == 0 ? 1.0 : 0.45 + 0.1 * symmetry;
            return new double[]{Math.cos(angle) * tip,
                    (contextUnit(seed, shape, layer, ray, 2) - 0.5) * 0.08,
                    Math.sin(angle) * tip, 1.0};
        }
        if (shape == BURST) {
            double u = contextUnit(seed, shape, layer, ray, 1) * 2.0 - 1.0;
            double angle = contextUnit(seed, shape, layer, ray, 2) * Math.PI * 2.0;
            double horizontal = Math.sqrt(Math.max(0.0, 1.0 - u * u));
            double reach = 0.8 + 0.5 * contextUnit(seed, shape, layer, ray, 3);
            return new double[]{horizontal * Math.cos(angle), u,
                    horizontal * Math.sin(angle), reach};
        }
        double k = ray + 0.5;
        double polar = Math.acos(1.0 - 2.0 * k / rays);
        double azimuth = Math.PI * (1.0 + Math.sqrt(5.0)) * k;
        double tilt = (contextUnit(seed, shape, layer, ray, 1) - 0.5) * 0.04;
        double horizontal = Math.sin(polar);
        return new double[]{horizontal * Math.cos(azimuth), Math.cos(polar) + tilt,
                horizontal * Math.sin(azimuth), 1.0};
    }

    private static double radius(int shape, double energy, double cohesion, double symmetry) {
        double base;
        if (shape == RING) {
            base = 1.2 + 1.0 * energy;
        } else if (shape == STAR) {
            base = 1.0 + 1.5 * energy;
        } else if (shape == BURST) {
            base = 0.8 + 2.0 * energy;
        } else if (shape == SMALL_BALL) {
            base = (1.0 + 1.4 * energy) * 0.7;
        } else if (shape == LARGE_BALL) {
            base = (1.0 + 1.4 * energy) * 1.25;
        } else if (shape == CREEPER) {
            base = (1.0 + 1.4 * energy) * 0.85;
        } else {
            base = 1.0 + 1.4 * energy;
        }
        return base * (1.3 - 0.5 * cohesion) * (0.9 + 0.2 * symmetry);
    }

    private static int colorAt(FireworkSnapshot snapshot, int colors, int shape, int layer,
                               int ray) {
        if (colors <= 0 || snapshot.tint().isEmpty()) {
            return DEFAULT_COLOR;
        }
        int index = (int) Math.floorMod(hash(snapshot.seed(), shape, layer, ray, 7), colors);
        if (index < snapshot.tint().size()) {
            Integer tint = snapshot.tint().get(index);
            if (tint != null && tint >= 0) {
                return tint;
            }
        }
        return DEFAULT_COLOR;
    }

    private static int shapeOrdinal(String shape) {
        if (shape == null) {
            return SPHERE;
        }
        return switch (shape) {
            case "ring" -> RING;
            case "star" -> STAR;
            case "burst" -> BURST;
            case "small_ball" -> SMALL_BALL;
            case "large_ball" -> LARGE_BALL;
            case "creeper" -> CREEPER;
            default -> SPHERE;
        };
    }

    private static long hash(long seed, int shape, int layer, int ray, int channel) {
        long value = seed + GOLDEN;
        value = mix(value ^ (long) shape * MIX_A);
        value = mix(value ^ (long) layer * MIX_B);
        value = mix(value ^ (long) ray * GOLDEN);
        value = mix(value ^ (long) channel * MIX_C);
        return mix(value);
    }

    private static long mix(long value) {
        value = (value ^ (value >>> 30)) * MIX_A;
        value = (value ^ (value >>> 27)) * MIX_B;
        return value ^ (value >>> 31);
    }

    private static double contextUnit(long seed, int shape, int layer, int ray, int channel) {
        return ((hash(seed, shape, layer, ray, channel) >>> 11) & DOUBLE_MASK)
                / (double) (1L << 53);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(Math.max(min, max), value));
    }

    private static double clamp01(double value) {
        if (Double.isNaN(value)) {
            return 0.5;
        }
        return Math.max(0.0, Math.min(1.0, value));
    }
}
