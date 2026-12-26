package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import net.minecraft.resources.ResourceLocation;
import java.util.*;
import java.util.function.Function;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;

public final class ReplicaCompile {
    private ReplicaCompile() {}

    public static List<ElementCount> netComposition(RecipeGraph.Replica copy, Function<ResourceLocation,List<ElementCount>> resolve) {
        if (copy == null || copy.netSlots().isEmpty()) return List.of();
        var atoms = new ArrayList<ElementCount>();
        for (var slot : copy.netSlots()) {
            Map<ElementVariantKey,Integer> common=null;
            for (var input : slot.candidates()) {
                if (input.equals(copy.target())) return List.of();
                var source=resolve.apply(input);
                if (source==null || source.isEmpty()) return List.of();
                var counts=new TreeMap<ElementVariantKey,Integer>();
                source.forEach(atom -> counts.merge(ElementVariantKey.of(atom),atom.count(),Math::addExact));
                if (common==null) common=counts;
                else {
                    var candidate=counts;
                    common.replaceAll((key,n)->Math.min(n,candidate.getOrDefault(key,0)));
                    common.values().removeIf(n->n<=0);
                }
            }
            if (common!=null) common.forEach((key,n)->atoms.add(key.withCount(n)));
        }
        return atoms.isEmpty()?List.of():new SpeciesIdentity(atoms,Optional.empty()).counts();
    }

    public static int freeze() {
        if (!BindingCompile.active()) throw new IllegalStateException("Outside binding compilation");
        int applied=0;
        for (var copy : RecipeGraph.replicas().values()) {
            if (RecipeGraph.derived(copy.target()) || CompositionStore.get(copy.target()).isEmpty()) continue;
            var counts=netComposition(copy,CompositionStore::get);
            if (counts.isEmpty()) continue;
            CompositionSolver.force(copy.target(),counts);
            CompositionStore.put(copy.target(),counts);
            PartLedger.put(copy.target(),copy.netInputs());
            applied++;
        }
        return applied;
    }

    public static boolean frozen(ResourceLocation target) {
        var copy=RecipeGraph.replicas().get(target);
        if (copy==null || !copy.netInputs().equals(PartLedger.slotsOf(target))) return false;
        var counts=netComposition(copy,CompositionStore::get);
        return !counts.isEmpty() && counts.equals(CompositionStore.get(target));
    }

    public static void writeAudit(Path directory) throws IOException {
        var rows=new ArrayList<String>();
        rows.add("id\trecipe\tstatus\tcopy_input\tcopy_output\tnet_inputs\tcandidate_slots");
        for (var copy : RecipeGraph.replicas().values()) {
            rows.add(String.join("\t",copy.target().toString(),copy.recipe().toString(),
                    frozen(copy.target()) ? copy.exactInputs() ? "NET_REPLICA_MODEL" : "NET_REPLICA_COMMON_SUPPORT" : "NET_REPLICA_UNVERIFIED",
                    "1","2",String.join("|",copy.netInputs().stream().map(ResourceLocation::toString).toList()),
                    String.join(";",copy.netSlots().stream().map(slot ->
                            String.join("|",slot.candidates().stream().map(ResourceLocation::toString).toList())).toList())));
        }
        Files.write(directory.resolve("bind_replica_reference.tsv"),rows);
    }
}
