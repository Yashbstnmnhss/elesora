package com.agsl.elesora.presentation.client;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidFieldRendererSourceTest {
    @Test
    void quadsAreEmittedOnceWithOffsetSurface() throws Exception {
        Path source = Path.of("src/main/java/com/agsl/elesora/presentation/client/LiquidFieldRenderer.java");
        Assumptions.assumeTrue(Files.isRegularFile(source),
                "source tree not available from " + Path.of(".").toAbsolutePath());
        String text = Files.readString(source, StandardCharsets.UTF_8);
        assertFalse(text.contains("-nx, -ny, -nz"),
                "quads must not emit a mirrored coplanar back face");
        int emits = text.split("emit\\(consumer, pose,", -1).length - 1;
        assertTrue(emits == 1, "expected one vertex emission path per quad, saw " + emits);
        assertTrue(text.contains("SURFACE_OFFSET"),
                "liquid surface must be lifted off block faces");
        assertTrue(text.contains("double top = bottom + height + SURFACE_OFFSET;"),
                "box top must apply the surface offset");
    }
}
