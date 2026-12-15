package com.agsl.elesora.binding;

import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MaterialIdentityTest {
    @AfterEach
    void reset() {
        CompositionStore.clear();
    }

    @Test
    void identityFollowsCompositionNotNames() {
        ResourceLocation first = ResourceLocation.fromNamespaceAndPath("test", "alpha");
        ResourceLocation second = ResourceLocation.fromNamespaceAndPath("test", "beta");
        ResourceLocation third = ResourceLocation.fromNamespaceAndPath("test", "gamma");
        CompositionStore.put(first, List.of(new ElementCount(0, 1), new ElementCount(1, 2)));
        CompositionStore.put(second, List.of(new ElementCount(1, 2), new ElementCount(0, 1)));
        CompositionStore.put(third, List.of(new ElementCount(0, 2)));
        assertEquals(MaterialIdentity.of(first), MaterialIdentity.of(second));
        assertNotEquals(MaterialIdentity.of(first), MaterialIdentity.of(third));
        assertTrue(MaterialIdentity.of(first).startsWith("composition:"));
    }

    @Test
    void missingCompositionFallsBackToGraphNode() {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("test", "no_composition");
        assertEquals("node:" + id, MaterialIdentity.of(id));
    }
}
