package com.agsl.elesora.container;

import com.agsl.elesora.reaction.ReactionContext;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReactionEnvironmentTest {
    @Test
    void thermosystemExposesReactionEnvironmentFields() {
        ThermoSystem system = new ThermoSystem(Boundary.OPEN, 320.0, 2.0, 16);
        system.add("a", 4);
        system.setWallMaterial("stone");
        system.setCatalystSurface("iron");
        ReactionEnvironment environment = system;
        assertEquals(320.0, environment.temperature(), 1.0e-9);
        assertEquals(2.0, environment.pressure(), 1.0e-9);
        assertEquals(16.0, environment.volume(), 1.0e-9);
        assertEquals(Map.of("a", 4), environment.contents());
        assertEquals(Boundary.OPEN, environment.boundary());
        assertEquals("stone", environment.wallMaterial());
        assertEquals("iron", environment.catalystSurface());
    }

    @Test
    void reactionContextCarriesEnvironmentInsteadOfRawThermodynamics() {
        ReactionEnvironment environment = ReactionEnvironment.fixed(600.0, 1.0);
        ReactionContext context = new ReactionContext(null, null, null, environment);
        assertSame(environment, context.environment());
        assertEquals(0.0, context.resistance(), 1.0e-9);
        Set<String> components = Arrays.stream(ReactionContext.class.getRecordComponents())
                .map(component -> component.getName())
                .collect(Collectors.toSet());
        assertTrue(components.contains("environment"));
        assertFalse(components.contains("temperature"));
        assertFalse(components.contains("pressure"));
    }

    @Test
    void fixedEnvironmentNormalizesOptionalFields() {
        ReactionEnvironment environment = ReactionEnvironment.fixed(300.0, 1.0, 8.0,
                Map.of("b", 2), null, null, null);
        assertEquals(8.0, environment.volume(), 1.0e-9);
        assertEquals(Map.of("b", 2), environment.contents());
        assertEquals(Boundary.OPEN, environment.boundary());
        assertEquals("", environment.wallMaterial());
        assertEquals("", environment.catalystSurface());
        assertEquals(0.0, ReactionEnvironment.fixed(300.0, 1.0).volume(), 1.0e-9);
    }
}
