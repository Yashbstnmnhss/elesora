package com.agsl.elesora.binding;

import com.agsl.elesora.binding.domain.DomainSpec;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;

class UniformPredicateTest {
    private static final ResourceLocation STONE = ResourceLocation.parse("minecraft:stone");
    private static final ResourceLocation DIRT = ResourceLocation.parse("minecraft:dirt");

    @Test
    void missingWhenAllowsEverything() {
        ProjectionSpec projection = new ProjectionSpec("elesora:test", "item_tag",
                "#minecraft:stone", true, Map.of());
        VariantSpec variant = new VariantSpec("physical", STONE,
                List.of("minecraft:stone"), null);
        DomainSpec domain = new DomainSpec(ResourceLocation.parse("elesora:test"), "exact",
                STONE, List.of("minecraft:stone"), List.of(), 0.0, null);
        AnchorSpec anchor = new AnchorSpec("elesora:test", "soft", "entity",
                JsonParser.parseString("{\"items\":[\"minecraft:stone\"]}"));

        assertTrue(projection.allows(DIRT));
        assertTrue(variant.allows(DIRT));
        assertTrue(domain.allows(DIRT));
        assertTrue(anchor.allows(DIRT));
    }
}
