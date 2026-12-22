package com.agsl.elesora.materialize.liquid.world;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LegacyFluidGuardTest {
    @Test
    void finiteWorldMetadataRoundTripsAndValidatesSchema() {
        FluidWorldMetadata metadata = FluidWorldMetadata.initial(42L);
        assertEquals(FluidWorldMode.FINITE, metadata.mode());
        assertTrue(metadata.current());
        FluidWorldMetadata parsed = FluidWorldMetadata.fromJson(metadata.toJson()).result().orElseThrow();
        assertEquals(metadata, parsed);
        assertFalse(new FluidWorldMetadata(0, FluidWorldMode.FINITE, 42L).current());
    }

    @Test
    void missingDataIsANewWorld(@TempDir Path root) {
        LegacyFluidGuard.Inspection inspection = LegacyFluidGuard.inspect(root);
        assertEquals(LegacyFluidGuard.Status.NEW_WORLD, inspection.status());
        assertFalse(inspection.requiresRejection());
        assertTrue(inspection.legacyFiles().isEmpty());
        assertEquals("", inspection.warning());
        assertTrue(LegacyFluidGuard.isFiniteMode(FluidWorldMode.FINITE));
    }

    @Test
    void legacyDimensionFilesAreDetectedAndPreserved(@TempDir Path root) throws Exception {
        Path overworld = root.resolve("data").resolve("elesora_fluids.dat");
        Path nether = root.resolve("DIM-1").resolve("data").resolve("elesora_liquid.dat");
        Files.createDirectories(overworld.getParent());
        Files.createDirectories(nether.getParent());
        Files.writeString(overworld, "old");
        Files.writeString(nether, "old");
        LegacyFluidGuard.Inspection inspection = LegacyFluidGuard.inspect(root);
        assertEquals(LegacyFluidGuard.Status.LEGACY_DETECTED, inspection.status());
        assertEquals(List.of("DIM-1/data/elesora_liquid.dat", "data/elesora_fluids.dat"),
                inspection.legacyFiles());
        assertTrue(inspection.requiresRejection());
        assertTrue(inspection.warning().contains("refuses legacy world fluid data"));
        assertThrows(IllegalStateException.class, () -> LegacyFluidGuard.inspectOrThrow(root));
        assertTrue(Files.exists(overworld));
        assertTrue(Files.exists(nether));
    }
}
