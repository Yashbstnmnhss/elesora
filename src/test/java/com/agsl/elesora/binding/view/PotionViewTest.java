package com.agsl.elesora.binding.view;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class PotionViewTest {
    @Test
    void effectlessVariantsAreNotReportedAsWater() {
        var first = ResourceLocation.fromNamespaceAndPath("test", "first");
        var second = ResourceLocation.fromNamespaceAndPath("test", "second");
        var active = ResourceLocation.fromNamespaceAndPath("test", "active");
        var variants = Map.of(
                first, new PotionView.Variant(first, 0, 1.0, true),
                second, new PotionView.Variant(second, 0, 1.0, true),
                active, new PotionView.Variant(active, 1, 2.0, false));

        var buckets = PotionView.effectBuckets(variants);

        assertEquals(2, buckets.get("no_effects"));
        assertEquals(1, buckets.get("effects=1"));
        assertFalse(buckets.containsKey("water"));
        assertEquals(2.0, PotionView.averageConcentration(variants));
    }
}
