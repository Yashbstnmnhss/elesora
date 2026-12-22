package com.agsl.elesora.materialize.liquid.world;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class LegacyFluidGuard {
    private static final List<String> DIMENSIONS = List.of("", "DIM-1", "DIM1");
    private static final List<String> LEGACY_FILES = List.of(
            "elesora_fluids.dat",
            "elesora_liquid.dat",
            "elesora_reservoir_heat.dat",
            "elesora_heat_ledger.dat",
            "elesora_content_ledger.dat"
    );

    private LegacyFluidGuard() {
    }

    public enum Status {
        NEW_WORLD,
        LEGACY_DETECTED
    }

    public record Inspection(Status status, List<String> legacyFiles) {
        public Inspection {
            status = status == null ? Status.NEW_WORLD : status;
            legacyFiles = List.copyOf(legacyFiles == null ? List.of() : legacyFiles);
        }

        public boolean requiresRejection() {
            return status == Status.LEGACY_DETECTED;
        }

        public String warning() {
            if (status != Status.LEGACY_DETECTED) {
                return "";
            }
            return "Elesora fluid v1 refuses legacy world fluid data: " + legacyFiles
                    + "; create a new finite-water world or back up the old world";
        }
    }

    public static Inspection inspect(Path worldRoot) {
        if (worldRoot == null) {
            throw new IllegalArgumentException("World root is required");
        }
        List<String> found = new ArrayList<>();
        if (Files.isDirectory(worldRoot)) {
            for (String dimension : DIMENSIONS) {
                Path data = dimension.isEmpty()
                        ? worldRoot.resolve("data")
                        : worldRoot.resolve(dimension).resolve("data");
                for (String name : LEGACY_FILES) {
                    Path file = data.resolve(name);
                    if (Files.isRegularFile(file)) {
                        found.add(worldRoot.relativize(file).toString().replace('\\', '/'));
                    }
                }
            }
        }
        if (found.isEmpty()) {
            return new Inspection(Status.NEW_WORLD, List.of());
        }
        found.sort(String::compareTo);
        return new Inspection(Status.LEGACY_DETECTED, found);
    }

    public static Inspection inspectOrThrow(Path worldRoot) {
        Inspection inspection = inspect(worldRoot);
        if (inspection.requiresRejection()) {
            throw new IllegalStateException(inspection.warning());
        }
        return inspection;
    }

    public static boolean isFiniteMode(FluidWorldMode mode) {
        return mode == FluidWorldMode.FINITE;
    }
}
