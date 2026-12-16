package com.agsl.elesora.presentation.client;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FireworkRendererSourceTest {
    private static final Path PATTERN = Path.of(
            "src/main/java/com/agsl/elesora/presentation/client/FireworkPattern.java");
    private static final Path RENDERER = Path.of(
            "src/main/java/com/agsl/elesora/presentation/client/FireworkRenderer.java");

    @Test
    void generatorIsPureAndUsesOnlyContextHashing() throws Exception {
        String text = source(PATTERN);
        assertFalse(text.contains("net.minecraft."), "generator must not depend on Minecraft");
        for (String forbidden : new String[]{"java.util.Random", "RandomSource", "nextInt(",
                "nextDouble(", "nextFloat(", "nextGaussian(", "Math.random("}) {
            assertFalse(text.contains(forbidden), "generator must not use randomness: " + forbidden);
        }
        assertTrue(text.contains("hash(snapshot.seed(), shape, layer, ray"),
                "generator must derive variation from context hash only");
        assertTrue(text.contains("FireworkBudget"));
        assertTrue(text.contains("rays * layers > budget.rayLayerBudget()"),
                "generator must clamp the ray-layer product to the budget");
    }

    @Test
    void rendererNeverWritesBackOrRegistersAnything() throws Exception {
        String text = source(RENDERER);
        assertFalse(text.contains("DeferredRegister"), "renderer must not add a registry");
        assertFalse(text.contains("ParticleType"), "renderer must reuse vanilla particle types");
        assertFalse(text.contains("new ParticleOptions"), "renderer must not define a particle type");
        assertTrue(text.contains("DustParticleOptions"),
                "renderer must render through the existing vanilla dust particle");
        for (String forbidden : new String[]{"CompositionStore", "PartLedger", "BindingSavedData",
                "SavedData", "binding.compile", "binding.query", "setItem(", "setComponents(",
                "FireworkView.clear(", "FireworkView.accept(", "snapshots.put("}) {
            assertFalse(text.contains(forbidden), "renderer must be read-only: " + forbidden);
        }
        assertTrue(text.contains("FireworkView.of("), "renderer must consume the read-only view");
        assertTrue(text.contains("FireworkPattern.of("), "renderer must consume the pattern");
        assertFalse(text.contains("level.setBlock"), "renderer must not write to the world");
        assertFalse(text.contains("level.addEntity"), "renderer must not change gameplay entities");
    }

    @Test
    void rendererReadsBudgetsFromConfig() throws Exception {
        String text = source(RENDERER);
        assertTrue(text.contains("Config.FIREWORK_RAY_LAYER_BUDGET"));
        assertTrue(text.contains("Config.FIREWORK_MAX_LAYERS"));
        assertTrue(text.contains("Config.FIREWORK_MAX_COLORS"));
    }

    private static String source(Path path) throws Exception {
        Assumptions.assumeTrue(Files.isRegularFile(path),
                "source tree not available from " + Path.of(".").toAbsolutePath());
        return Files.readString(path, StandardCharsets.UTF_8);
    }
}
