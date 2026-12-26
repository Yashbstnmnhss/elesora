package com.agsl.elesora.binding;

import com.agsl.elesora.rules.RuleResources;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class LootOriginTrace {
    private LootOriginTrace() {}
    record Entry(ResourceLocation name,boolean tag) {}

    static Set<Entry> directEntries(JsonElement json) {
        var found=new LinkedHashSet<Entry>();
        collect(json,found);
        return Set.copyOf(found);
    }

    private static void collect(JsonElement json,Set<Entry> found) {
        if (json==null || json.isJsonNull()) return;
        if (json.isJsonArray()) {
            json.getAsJsonArray().forEach(child->collect(child,found));
        } else if (json.isJsonObject()) {
            var obj=json.getAsJsonObject();
            if (obj.has("type") && obj.get("type").isJsonPrimitive() && obj.has("name") && obj.get("name").isJsonPrimitive()) {
                String type=obj.get("type").getAsString();
                if (Set.of("minecraft:item","minecraft:tag").contains(type)) {
                    boolean tag=type.equals("minecraft:tag");
                    var name=ResourceLocation.tryParse(obj.get("name").getAsString().replaceFirst("^#",""));
                    if(name!=null) found.add(new Entry(name,tag));
                }
            }
            obj.entrySet().forEach(entry->collect(entry.getValue(),found));
        }
    }

    public static Map<ResourceLocation,Set<String>> fromLoadedTables(MinecraftServer server) {
        var locations=new TreeMap<ResourceLocation,Set<String>>();
        for (var resource:RuleResources.collectByNamespace(server.getResourceManager(),"loot_table",id->id.getPath().endsWith(".json"))) {
            try(var input=resource.open();var reader=new InputStreamReader(input,StandardCharsets.UTF_8)) {
                for(var entry:directEntries(JsonParser.parseReader(reader))) {
                    if(entry.tag()) {
                        BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM,entry.name())).ifPresent(tag->tag.forEach(holder->
                             locations.computeIfAbsent(BuiltInRegistries.ITEM.getKey(holder.value()),key->new TreeSet<>())
                             .add("loot:"+resource.source()+"#"+entry.name())));
                    } else if(BuiltInRegistries.ITEM.containsKey(entry.name())) {
                        locations.computeIfAbsent(entry.name(),key->new TreeSet<>()).add("loot:"+resource.source());
                    }
                }
            } catch(IOException|RuntimeException error) {
                continue;
            }
        }
        var immutable=new TreeMap<ResourceLocation,Set<String>>();
        locations.forEach((id,origins)->immutable.put(id,Collections.unmodifiableSet(new TreeSet<>(origins))));
        return Collections.unmodifiableMap(immutable);
    }
}
