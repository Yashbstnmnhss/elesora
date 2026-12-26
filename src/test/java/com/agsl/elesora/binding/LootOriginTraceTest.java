package com.agsl.elesora.binding;

import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class LootOriginTraceTest {
    @Test void directEntriesNeverConfuseLootTablesOrOtherNameFieldsWithItemSources(){
        var json=JsonParser.parseString("""
          {"entries":[{"type":"minecraft:item","name":"test:item"},
          {"type":"minecraft:tag","name":"test:group"},
          {"type":"minecraft:loot_table","name":"test:other"},
          {"type":"minecraft:alternatives","children":[{"type":"minecraft:item","name":"test:nested"}]}],
          "condition":{"name":"test:not_item"}}
          """);
        assertEquals(Set.of(new LootOriginTrace.Entry(ResourceLocation.parse("test:item"),false),
                new LootOriginTrace.Entry(ResourceLocation.parse("test:group"),true),
                new LootOriginTrace.Entry(ResourceLocation.parse("test:nested"),false)),LootOriginTrace.directEntries(json));
    }
}
