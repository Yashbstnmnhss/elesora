package com.agsl.elesora.binding.compile;

import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LootInclusionTest {
    private static final ResourceLocation HOST=ResourceLocation.parse("test:host");
    @Test
    void nestedAlternativesIdentifyOnlyOneNonSelfRetainedReference(){
        String json="""
            {"type":"minecraft:block","pools":[{"rolls":1,"entries":[{"type":"minecraft:alternatives","children":[
              {"type":"minecraft:item","name":"test:host"},
              {"type":"minecraft:alternatives","children":[{"type":"minecraft:item","name":"test:part"},{"type":"minecraft:item","name":"test:host"}]}
            ]}]}]}
            """;
        assertEquals(ResourceLocation.parse("test:part"),LootInclusionCompile.soleAlternate(JsonParser.parseString(json),HOST).orElseThrow());
        assertTrue(LootInclusionCompile.soleAlternate(JsonParser.parseString(json.replace("minecraft:alternatives","minecraft:group")),HOST).isEmpty());
        assertTrue(LootInclusionCompile.soleAlternate(JsonParser.parseString(json.replace("\"rolls\":1","\"rolls\":2")),HOST).isEmpty());
    }
}
