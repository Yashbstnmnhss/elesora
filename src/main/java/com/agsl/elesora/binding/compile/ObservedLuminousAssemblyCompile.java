package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.MaterialEvidenceAudit;
import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.ReactionHolder;
import com.agsl.elesora.binding.biology.Biomass;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.*;
import java.util.function.Predicate;

public final class ObservedLuminousAssemblyCompile {
    private ObservedLuminousAssemblyCompile() {}
    public record Evidence(ResourceLocation source,ResourceLocation output,int light,List<ResourceLocation> independentInputs) {}

    static List<ResourceLocation> independentInputs(RecipeGraph.Edge edge,ResourceLocation source,Predicate<ResourceLocation> independent) {
        if(edge.selfReferential() || !"minecraft:crafting".equals(edge.type()) || edge.count()!=1
                || edge.slots().stream().anyMatch(slot->slot.candidates().size()!=1)) return List.of();
        var ids=edge.slots().stream().map(slot->slot.candidates().getFirst()).toList();
        if(!ids.contains(source)) return List.of();
        var others=ids.stream().filter(id->!id.equals(source)).distinct().sorted().toList();
        return others.isEmpty() || others.stream().anyMatch(independent.negate())?List.of():others;
    }

    private static boolean luminous(ElementTable table,List<ElementCount> composition) {
        return composition.stream().anyMatch(atom->atom.elementIndex()>=0 && atom.elementIndex()<table.elements().size()
                && table.at(atom.elementIndex()).tags().contains("luminescent"));
    }

    private static boolean independentNonLuminousBio(ElementTable table,ResourceLocation id) {
        var biomass=Biomass.generated(id);
        var counts=CompositionStore.get(id);
        return biomass!=null && biomass.resolved() && !counts.isEmpty() && !luminous(table,counts);
    }

    public static Optional<Evidence> evidence(ElementTable table,ResourceLocation source) {
        if(table==null || source==null || BindingSolver.ignored(source) || RecipeGraph.derived(source)
                || !RecipeGraph.ingredient(source)) return Optional.empty();
        var found=new ArrayList<Evidence>();
        for(var entry:RecipeGraph.edges().entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
            var id=entry.getKey();
            if(!BuiltInRegistries.ITEM.containsKey(id) || ReactionHolder.byProduct(id)!=null) continue;
            var block=Block.byItem(BuiltInRegistries.ITEM.get(id));
            if(block==Blocks.AIR) continue;
            int light=block.defaultBlockState().getLightEmission();
            if(light<=0) continue;
            for(var edge:entry.getValue()) {
                var inputs=independentInputs(edge,source,material->independentNonLuminousBio(table,material));
                if(!inputs.isEmpty()) found.add(new Evidence(source,id,light,inputs));
            }
        }
        var distinct=found.stream().distinct().toList();
        return distinct.size()==1?Optional.of(distinct.getFirst()):Optional.empty();
    }

    public static int prepare(ElementTable table,Set<ResourceLocation> ores,Map<ResourceLocation,LootInclusionCompile.Evidence> inclusions) {
        if(!BindingCompile.active()) throw new IllegalStateException("Outside binding compilation");
        int applied=0;
        for(var id:BuiltInRegistries.ITEM.keySet().stream().sorted().toList()) {
            if(!RecipeGraph.ingredient(id) || RecipeGraph.derived(id) || CompositionSolver.forced(id)!=null) continue;
            var support=MaterialEvidenceAudit.inspect(id,ores,inclusions).support();
            if(support!=MaterialEvidenceAudit.Support.ACQUISITION_ONLY) continue;
            var evidence=evidence(table,id).orElse(null);
            if(evidence==null) continue;
            var candidates=CompositionSolver.rankedSolid(table,BindingSolver.targetsOf(evidence.output()),
                    value->LuminousMineralCompile.material(table,value),1);
            if(candidates.isEmpty()) continue;
            CompositionSolver.force(id,candidates.getFirst());
            CompositionStore.put(id,candidates.getFirst());
            applied++;
        }
        return applied;
    }

    public static Optional<Evidence> frozen(ElementTable table,ResourceLocation source) {
        if(table==null || !LuminousMineralCompile.material(table,CompositionStore.get(source))) return Optional.empty();
        return evidence(table,source).filter(value->luminous(table,CompositionStore.get(value.output())));
    }
}
