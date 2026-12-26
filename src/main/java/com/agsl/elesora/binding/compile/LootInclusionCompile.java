package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.biology.Biomass;
import com.agsl.elesora.binding.form.FormProjection;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.rules.RuleResources;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.thermo.Phase;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class LootInclusionCompile {
    private LootInclusionCompile() {}
    private static final ResourceLocation RAW=ResourceLocation.parse("elesora:raw");

    public record Evidence(ResourceLocation host,ResourceLocation inclusion,ResourceLocation lootTable) {}

    static Optional<ResourceLocation> soleAlternate(JsonElement element,ResourceLocation host) {
        if (element==null || !element.isJsonObject()) return Optional.empty();
        try {
            var table=element.getAsJsonObject();
            if (!"minecraft:block".equals(table.get("type").getAsString())) return Optional.empty();
            var pools=table.getAsJsonArray("pools");
            if (pools.size()!=1) return Optional.empty();
            var pool=pools.get(0).getAsJsonObject();
            if (!pool.get("rolls").isJsonPrimitive() || pool.get("rolls").getAsDouble()!=1) return Optional.empty();
            var entries=pool.getAsJsonArray("entries");
            if (entries.size()!=1 || !"minecraft:alternatives".equals(entries.get(0).getAsJsonObject().get("type").getAsString())) return Optional.empty();
            var items=new TreeSet<ResourceLocation>();
            if (!alternatives(entries.get(0),items) || items.size()!=2 || !items.remove(host)) return Optional.empty();
            return Optional.of(items.first());
        } catch (RuntimeException error) {
            return Optional.empty();
        }
    }

    private static boolean alternatives(JsonElement element,Set<ResourceLocation> items) {
        if (!element.isJsonObject()) return false;
        var entry=element.getAsJsonObject();
        if (entry.has("functions") && !entry.getAsJsonArray("functions").isEmpty()) return false;
        String type=entry.get("type").getAsString();
        if ("minecraft:item".equals(type)) {
            var id=ResourceLocation.tryParse(entry.get("name").getAsString());
            return id!=null && (items.add(id) || items.contains(id));
        }
        if (!"minecraft:alternatives".equals(type)) return false;
        var children=entry.getAsJsonArray("children");
        for (var child:children) if (!alternatives(child,items)) return false;
        return !children.isEmpty();
    }

    public static Map<ResourceLocation,Evidence> collect(MinecraftServer server) {
        var all=new TreeMap<ResourceLocation,List<Evidence>>();
        for (var entry:RuleResources.collect(server.getResourceManager(),"loot_table/blocks",id->id.getPath().endsWith(".json"))) {
            String path=entry.source().getPath();
            var host=ResourceLocation.fromNamespaceAndPath(entry.source().getNamespace(),path.substring("loot_table/blocks/".length(),path.length()-5));
            if (!BuiltInRegistries.ITEM.containsKey(host) || Block.byItem(BuiltInRegistries.ITEM.get(host))==Blocks.AIR) continue;
            try (var stream=entry.open();var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)) {
                var id=soleAlternate(JsonParser.parseReader(reader),host).orElse(null);
                if (id==null || !BuiltInRegistries.ITEM.containsKey(id) || Block.byItem(BuiltInRegistries.ITEM.get(id))!=Blocks.AIR
                        || RecipeGraph.derived(id) || Biomass.generated(id)!=null || BindingSolver.ignored(id)
                        || !RAW.equals(FormProjection.of(id).form())) continue;
                all.computeIfAbsent(id,key->new ArrayList<>()).add(new Evidence(host,id,entry.source()));
            } catch (java.io.IOException|RuntimeException error) {
                continue;
            }
        }
        var unique=new TreeMap<ResourceLocation,Evidence>();
        all.forEach((id,list)->{if(list.size()==1)unique.put(id,list.getFirst());});
        return Collections.unmodifiableMap(unique);
    }

    static boolean retained(ElementTable table,List<ElementCount> host,List<ElementCount> candidate) {
        return !candidate.isEmpty() && candidate.size()<=2 && !host.equals(candidate)
                && MineralLineage.contains(host,candidate)
                && CompoundGenerator.validComposition(table,candidate)
                && CompositionSolver.phaseOf(table,candidate)==Phase.SOLID;
    }

    public static int prepare(MinecraftServer server,ElementTable table) {
        if (!BindingCompile.active()) throw new IllegalStateException("Outside binding compilation");
        int applied=0;
        for (var e:collect(server).values()) {
            if (CompositionSolver.forced(e.inclusion())!=null) continue;
            var host=CompositionStore.get(e.host());
            if (host.isEmpty()) continue;
            var candidates=CompositionSolver.rankedSolid(table,BindingSolver.targetsOf(e.host()),value->retained(table,host,value),1);
            if (candidates.isEmpty()) continue;
            var candidate=candidates.getFirst();
            CompositionSolver.force(e.inclusion(),candidate);
            CompositionStore.put(e.inclusion(),candidate);
            applied++;
        }
        return applied;
    }

    public static boolean frozen(ElementTable table,Evidence evidence) {
        return table!=null && evidence!=null && retained(table,CompositionStore.get(evidence.host()),CompositionStore.get(evidence.inclusion()));
    }
}
