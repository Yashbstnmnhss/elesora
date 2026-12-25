package com.agsl.elesora.binding;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LootSourceHolderTest {
    @AfterEach
    void clear() {
        LootSourceHolder.set(Set.of(), Set.of());
    }

    @Test
    void sourceEntityIterationIsStableAndImmutable() {
        var item = ResourceLocation.fromNamespaceAndPath("test", "drop");
        var first = ResourceLocation.fromNamespaceAndPath("test", "first");
        var last = ResourceLocation.fromNamespaceAndPath("test", "last");

        LootSourceHolder.set(Set.of(), Set.of(), Map.of(item, Set.of(last, first)));

        assertEquals(List.of(first, last), List.copyOf(LootSourceHolder.sourceEntitiesOf(item)));
        assertThrows(UnsupportedOperationException.class,
                () -> LootSourceHolder.sourceEntitiesOf(item).add(item));
    }
}
