package com.agsl.elesora.field;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import com.agsl.elesora.container.Ambient;
import com.agsl.elesora.materialize.gas.GasGrid;
import com.agsl.elesora.container.AmbientSampler;
import com.agsl.elesora.container.ContainerResolver;
import com.agsl.elesora.container.Enclosure;
import com.agsl.elesora.container.EnclosureScanner;
import com.agsl.elesora.container.EnclosureThermal;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.container.FieldState;
import com.agsl.elesora.container.ThermalBoundary;
import com.agsl.elesora.container.ThermoSystem;

public final class FieldCells {
    private static final int MAX_INTERIOR = 512;
    private static final int MAX_WALLS = 4096;
    private static final int MAX_CONTAINERS = 64;

    private FieldCells() {
    }

    public static FieldDebugPayload sample(ServerLevel level, BlockPos center,
                                           int radius, int cellSize) {
        FieldState state = FieldManager.state(level);
        int step = Math.max(1, cellSize);
        double radiusSq = (double) radius * radius;
        List<FieldDebugPayload.Label> labels = new ArrayList<>();
        List<FieldDebugPayload.Box> boxes = new ArrayList<>();
        List<GasGrid.Body> bodies = new ArrayList<>(state.gasBodies());
        bodies.sort((first, second) -> Double.compare(second.amount(), first.amount()));
        double total = 0.0;
        for (GasGrid.Body body : bodies) {
            total += body.amount();
        }
        labels.add(new FieldDebugPayload.Label(center.above(2),
                String.format(java.util.Locale.ROOT, "total gas %.1f  bodies %d", total, bodies.size()),
                0xFFFFFF));
        for (GasGrid.Body body : bodies) {
            if (body.amount() < 0.001) {
                continue;
            }
            double dx = body.centerX() - center.getX();
            double dy = body.centerY() - center.getY();
            double dz = body.centerZ() - center.getZ();
            if (dx * dx + dy * dy + dz * dz > radiusSq) {
                continue;
            }
            BlockPos pos = BlockPos.containing(body.centerX(), body.centerY() + 0.9, body.centerZ());
            String text = String.format(java.util.Locale.ROOT, "gas %.1f  vol %d  P%.2f  %.0fK  dens=%.2f",
                    body.amount(), body.volume(),
                    GasGrid.pressure(body.amount(), body.temperature()) / Math.max(1, body.volume()),
                    body.temperature(), body.density());
            labels.add(new FieldDebugPayload.Label(pos, text, body.color()));
        }
        return new FieldDebugPayload(List.of(), step,
                FieldDebugPayload.EnclosureView.EMPTY, List.copyOf(labels), List.copyOf(boxes));
    }

    private static FieldDebugPayload.EnclosureView enclosureView(ServerLevel level, BlockPos center,
                                                                 int radius) {
        Enclosure enclosure = EnclosureScanner.scan(
                pos -> level.getBlockState(pos).isSolid(), center, MAX_INTERIOR, radius);
        Ambient ambient = AmbientSampler.sample(level, center);
        ThermalBoundary thermal = EnclosureThermal.classify(level, enclosure);
        ThermoSystem system = ContainerResolver.reactorSystem(enclosure, ambient, thermal);
        List<BlockPos> walls = walls(level, enclosure);
        return new FieldDebugPayload.EnclosureView(enclosure.sealed(), enclosure.volume(),
                (float) system.temperature(), (float) system.pressure(),
                enclosure.min(), enclosure.max(), walls, containers(level, center, radius));
    }

    private static List<BlockPos> walls(ServerLevel level, Enclosure enclosure) {
        if (enclosure.interior().isEmpty()) {
            return List.of();
        }
        Set<BlockPos> walls = new LinkedHashSet<>();
        Set<BlockPos> interiorSet = new LinkedHashSet<>(enclosure.interior());
        for (BlockPos interior : enclosure.interior()) {
            for (int axis = 0; axis < 3; axis++) {
                for (int sign = -1; sign <= 1; sign += 2) {
                    BlockPos neighbor = axis == 0 ? interior.offset(sign, 0, 0)
                            : axis == 1 ? interior.offset(0, sign, 0) : interior.offset(0, 0, sign);
                    if (interiorSet.contains(neighbor)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(neighbor);
                    if (state.isSolid()) {
                        walls.add(neighbor.immutable());
                        if (walls.size() >= MAX_WALLS) {
                            return List.copyOf(walls);
                        }
                    }
                }
            }
        }
        return List.copyOf(walls);
    }

    private static List<BlockPos> containers(ServerLevel level, BlockPos center, int radius) {
        List<BlockPos> found = new ArrayList<>();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    cursor.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    if (ContainerResolver.resolve(level.getBlockState(cursor)).isPresent()) {
                        found.add(cursor.immutable());
                        if (found.size() >= MAX_CONTAINERS) {
                            return List.copyOf(found);
                        }
                    }
                }
            }
        }
        return List.copyOf(found);
    }
}
