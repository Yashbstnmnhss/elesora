package com.agsl.elesora.binding;

import com.agsl.elesora.binding.compile.Conservation;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class RecipeGraphTest {
    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("test", path);
    }

    private static List<List<String>> slots(String... values) {
        List<List<String>> result = new ArrayList<>();
        for (String value : values) {
            result.add(List.of(value.split("\\|")));
        }
        return result;
    }

    private static Map<ResourceLocation, List<ResourceLocation>> graph(String... pairs) {
        Map<ResourceLocation, List<ResourceLocation>> adjacency = new LinkedHashMap<>();
        for (String pair : pairs) {
            String[] split = pair.split("->");
            ResourceLocation from = id(split[0]);
            List<ResourceLocation> targets = new ArrayList<>();
            if (split.length > 1 && !split[1].isBlank()) {
                for (String target : split[1].split(",")) {
                    targets.add(id(target));
                }
            }
            adjacency.put(from, List.copyOf(targets));
        }
        return adjacency;
    }

    @Test
    void dynamicRecipeAdvertisementIsNotStaticAcquisitionEvidence() {
        assertTrue(RecipeGraph.staticEvidence(true, () -> { throw new AssertionError("dynamic advertisement must not be read as evidence"); }).isEmpty());
        assertEquals("actual", RecipeGraph.staticEvidence(false, () -> "actual").orElseThrow());
    }

    @Test
    void anvilIsAPrimaryRecipe() {
        String witness = RecipeGraph.witnessOf("anvil", "Anvil",
                false,
                slots("iron_block", "iron_block", "iron_block",
                        "iron_ingot", "iron_ingot", "iron_ingot", "iron_ingot"),
                slots("Block", "Block", "Block", "null", "null", "null", "null"),
                slots("iron_block", "iron_block", "iron_block",
                        "iron_ingot", "iron_ingot", "iron_ingot", "iron_ingot"));
        assertNull(witness, "iron is not the same block class as an anvil");
    }

    @Test
    void damagedAnvilRepairIsATransform() {
        String witness = RecipeGraph.witnessOf("anvil", "Anvil",
                false,
                slots("anvil", "iron_ingot"),
                slots("Anvil", "null"),
                slots("chipped_anvil", "iron_ingot"));
        assertEquals("chipped_anvil", witness);
    }

    @Test
    void swordIsAPrimaryRecipe() {
        String witness = RecipeGraph.witnessOf("sword", null,
                false,
                slots("iron_ingot", "iron_ingot", "stick"),
                slots("null", "null", "null"),
                slots("iron_ingot", "iron_ingot", "stick"));
        assertNull(witness);
    }

    @Test
    void dyeingIsATransform() {
        String witness = RecipeGraph.witnessOf("wool", "WoolBlock",
                false,
                slots("wool", "dye"),
                slots("WoolBlock", "null"),
                slots("green_wool", "red_dye"));
        assertEquals("green_wool", witness);
    }

    @Test
    void unitConversionIsATransform() {
        String witness = RecipeGraph.witnessOf("iron_ingot", null,
                true,
                slots("iron_ingot"),
                slots("null"),
                slots("iron_ingot"));
        assertEquals("iron_ingot", witness);
    }

    @Test
    void swordDoesNotJoinTheIngotCycle() {
        Map<ResourceLocation, List<ResourceLocation>> adjacency = graph(
                "iron_sword->iron_ingot,stick",
                "iron_ingot->iron_block",
                "iron_block->iron_ingot",
                "stick->planks");
        Set<String> swordComponent = new TreeSet<>();
        for (List<ResourceLocation> component : Conservation.components(adjacency)) {
            for (ResourceLocation member : component) {
                if (member.getPath().equals("iron_sword")) {
                    component.forEach(value -> swordComponent.add(value.getPath()));
                }
            }
        }
        assertEquals(Set.of("iron_sword"), swordComponent);
    }

    @Test
    void blockAndIngotShareOneComponent() {
        Map<ResourceLocation, List<ResourceLocation>> adjacency = graph(
                "iron_ingot->iron_block",
                "iron_block->iron_ingot");
        List<List<ResourceLocation>> components = Conservation.components(adjacency);
        assertEquals(1, components.size());
        Set<String> names = new TreeSet<>();
        components.getFirst().forEach(value -> names.add(value.getPath()));
        assertEquals(Set.of("iron_block", "iron_ingot"), names);
    }

    @Test
    void chainWithoutCycleStaysSeparate() {
        Map<ResourceLocation, List<ResourceLocation>> adjacency = graph(
                "planks->logs",
                "logs->");
        List<List<ResourceLocation>> components = Conservation.components(adjacency);
        assertEquals(2, components.size());
        assertTrue(components.stream().anyMatch(component -> component.size() == 1
                && component.getFirst().getPath().equals("planks")));
    }
}
