package com.agsl.elesora.container;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;

public final class EnclosureScanner {
    private EnclosureScanner() {
    }

    public static Enclosure scan(Predicate<BlockPos> solid, BlockPos start, int maxVolume, int maxDistance) {
        if (solid.test(start)) {
            return Enclosure.empty(start);
        }
        Set<BlockPos> visited = new HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        List<BlockPos> escapes = new ArrayList<>();
        visited.add(start);
        queue.add(start);

        int minX = start.getX();
        int minY = start.getY();
        int minZ = start.getZ();
        int maxX = start.getX();
        int maxY = start.getY();
        int maxZ = start.getZ();

        while (!queue.isEmpty()) {
            BlockPos current = queue.poll();
            if (current.distManhattan(start) > maxDistance) {
                if (escapes.size() < 8) {
                    escapes.add(current);
                }
                continue;
            }
            if (visited.size() > maxVolume) {
                escapes.add(current);
                continue;
            }
            minX = Math.min(minX, current.getX());
            minY = Math.min(minY, current.getY());
            minZ = Math.min(minZ, current.getZ());
            maxX = Math.max(maxX, current.getX());
            maxY = Math.max(maxY, current.getY());
            maxZ = Math.max(maxZ, current.getZ());

            for (BlockPos neighbor : neighbors(current)) {
                if (visited.contains(neighbor) || solid.test(neighbor)) {
                    continue;
                }
                visited.add(neighbor);
                queue.add(neighbor);
            }
        }

        BlockPos min = new BlockPos(minX, minY, minZ);
        BlockPos max = new BlockPos(maxX, maxY, maxZ);
        List<BlockPos> interior = List.copyOf(visited);
        if (!escapes.isEmpty()) {
            return new Enclosure(false, visited.size(), visited.size(), List.copyOf(escapes), min, max,
                    interior);
        }
        return Enclosure.of(visited.size(), visited.size(), min, max, interior);
    }

    private static List<BlockPos> neighbors(BlockPos pos) {
        return List.of(pos.north(), pos.south(), pos.east(), pos.west(), pos.above(), pos.below());
    }
}
