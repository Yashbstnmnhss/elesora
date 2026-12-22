package com.agsl.elesora.materialize.liquid.world;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FluidServerModeTest {
    @Test
    void emptyWorldRootIsDefaultFiniteNew(@TempDir Path root) throws Exception {
        Files.createDirectories(root);
        assertEquals(FluidServerRuntime.ServerMode.FINITE_NEW,
                FluidServerRuntime.modeForRoot(root));
    }

    @Test
    void existingV1DataIsFiniteExisting(@TempDir Path root) throws Exception {
        Path data = root.resolve("data");
        Files.createDirectories(data);
        Files.writeString(data.resolve(FluidWorldSavedData.NAME + ".dat"), "v1");
        assertEquals(FluidServerRuntime.ServerMode.FINITE_EXISTING,
                FluidServerRuntime.modeForRoot(root));
    }

    @Test
    void legacyFilesTakePrecedenceOverNewOrExisting(@TempDir Path root) throws Exception {
        Path data = root.resolve("data");
        Files.createDirectories(data);
        Files.writeString(data.resolve(FluidWorldSavedData.NAME + ".dat"), "v1");
        Files.writeString(data.resolve("elesora_fluids.dat"), "old");
        assertEquals(FluidServerRuntime.ServerMode.LEGACY,
                FluidServerRuntime.modeForRoot(root));
        Files.delete(data.resolve(FluidWorldSavedData.NAME + ".dat"));
        assertEquals(FluidServerRuntime.ServerMode.LEGACY,
                FluidServerRuntime.modeForRoot(root));
        assertEquals(FluidServerRuntime.ServerMode.LEGACY,
                FluidServerRuntime.modeForRoot(null));
    }
}
