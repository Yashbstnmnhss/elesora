package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.LootSourceHolder;
import com.agsl.elesora.binding.source.SourceHolder;
import com.agsl.elesora.binding.source.SourceSpec;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeclaredSourceBindingTest {
    @AfterEach
    void clear() {
        SourceHolder.clear();
        LootSourceHolder.set(Set.of(), Set.of());
    }

    @Test
    void declaredAndLootSourcesShareWorldSourceDecision() {
        var item = ResourceLocation.fromNamespaceAndPath("test", "item");
        SourceHolder.clear();
        LootSourceHolder.set(Set.of(), Set.of());
        assertFalse(BindingSolver.worldSource(item));

        SourceHolder.set(List.of(new SourceSpec("test:source", "test", List.of(item))));
        assertTrue(BindingSolver.worldSource(item));

        SourceHolder.clear();
        LootSourceHolder.set(Set.of(), Set.of(item));
        assertTrue(BindingSolver.worldSource(item));
    }
}
