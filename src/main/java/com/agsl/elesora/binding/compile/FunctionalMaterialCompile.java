package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.BindingRules;
import com.agsl.elesora.binding.BindingRulesHolder;
import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.FunctionalMaterialSpec;
import com.agsl.elesora.binding.MaterialEvidenceAudit;
import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

public final class FunctionalMaterialCompile {
    private FunctionalMaterialCompile() {}
    public record Model(ResourceLocation prototype,List<ElementCount> counts,Map<String,Double> normalizedAxes) {}
    private record Range(double low,double high) {
        double absolute(double ratio) { return low+(high-low)*ratio; }
        double relative(double value) { return (value-low)/(high-low); }
    }
    private record Cache(ElementTable table,BindingRules rules,Map<ResourceLocation,Model> models) {}
    private static volatile Cache cache;

    private static double axisValue(Element element,String axis) {
        return switch(axis) {
            case "cohesion" -> element.cohesion();
            case "affinity" -> element.affinity();
            case "energy" -> element.energy();
            case "reactivity" -> element.reactivity();
            case "valence" -> element.valence();
            default -> throw new IllegalArgumentException("Unknown material axis "+axis);
        };
    }

    private static Map<String,Range> ranges(ElementTable table,FunctionalMaterialSpec rule) {
        var axes=new TreeSet<>(rule.targets().keySet());axes.addAll(rule.min().keySet());axes.addAll(rule.max().keySet());
        var result=new TreeMap<String,Range>();
        for(var axis:axes) {
            var values=table.elements().stream().mapToDouble(element->axisValue(element,axis)).summaryStatistics();
            if(values.getCount()==0 || !(values.getMax()>values.getMin())) return Map.of();
            result.put(axis,new Range(values.getMin(),values.getMax()));
        }
        return result;
    }

    static boolean accepts(ElementTable table,FunctionalMaterialSpec rule,List<ElementCount> counts) {
        var ranges=ranges(table,rule);
        return !ranges.isEmpty() && accepts(table,rule,counts,ranges);
    }

    private static boolean accepts(ElementTable table,FunctionalMaterialSpec rule,List<ElementCount> counts,Map<String,Range> ranges) {
        if(counts.isEmpty() || counts.size()>rule.elementsMax()) return false;
        for(var axis:ranges.entrySet()) {
            double relative=axis.getValue().relative(CompositionSolver.mean(table,counts,axis.getKey()));
            if(relative<rule.min().getOrDefault(axis.getKey(),0.0)-1.0e-9 || relative>rule.max().getOrDefault(axis.getKey(),1.0)+1.0e-9) return false;
        }
        return true;
    }

    static Optional<Model> solve(ElementTable table,FunctionalMaterialSpec rule) {
        var ranges=ranges(table,rule);
        if(ranges.isEmpty()) return Optional.empty();
        var targets=new TreeMap<String,Double>();
        rule.targets().forEach((axis,ratio)->targets.put(axis,ranges.get(axis).absolute(ratio)));
        var candidates=CompositionSolver.rankedSolid(table,targets,value->accepts(table,rule,value,ranges),1);
        if(candidates.isEmpty()) return Optional.empty();
        var counts=candidates.getFirst();
        var measured=new TreeMap<String,Double>();
        ranges.forEach((axis,range)->measured.put(axis,range.relative(CompositionSolver.mean(table,counts,axis))));
        return Optional.of(new Model(rule.id(),List.copyOf(counts),Collections.unmodifiableMap(measured)));
    }

    private static Map<ResourceLocation,Model> models(ElementTable table) {
        var rules=BindingRulesHolder.get();
        var existing=cache;
        if(existing!=null && existing.table()==table && existing.rules()==rules) return existing.models();
        var models=new TreeMap<ResourceLocation,Model>();
        for(var rule:rules.functionalMaterials()) solve(table,rule).ifPresent(model->models.put(rule.id(),model));
        var immutable=Collections.unmodifiableMap(models);
        cache=new Cache(table,rules,immutable);
        return immutable;
    }

    static Optional<FunctionalMaterialSpec> ruleOf(ResourceLocation id) {
        var matches=BindingRulesHolder.get().functionalMaterials().stream().filter(rule->rule.matches(id)).toList();
        return matches.size()==1?Optional.of(matches.getFirst()):Optional.empty();
    }

    public static Optional<Model> candidate(ElementTable table,ResourceLocation id) {
        if(table==null || BindingSolver.ignored(id) || RecipeGraph.derived(id)) return Optional.empty();
        return ruleOf(id).flatMap(rule->Optional.ofNullable(models(table).get(rule.id())));
    }

    public static Optional<Model> frozen(ElementTable table,ResourceLocation id) {
        return candidate(table,id).filter(model->model.counts().equals(CompositionStore.get(id)));
    }

    public static int prepare(ElementTable table,Set<ResourceLocation> ores,Map<ResourceLocation,LootInclusionCompile.Evidence> inclusions) {
        if(!BindingCompile.active()) throw new IllegalStateException("Outside binding compilation");
        int applied=0;
        for(var id:BuiltInRegistries.ITEM.keySet().stream().sorted().toList()) {
            if(CompositionSolver.forced(id)!=null) continue;
            var model=candidate(table,id).orElse(null);
            if(model==null) continue;
            var status=MaterialEvidenceAudit.inspect(id,ores,inclusions).support();
            if(status!=MaterialEvidenceAudit.Support.ACQUISITION_ONLY && status!=MaterialEvidenceAudit.Support.DECLARED_FUNCTIONAL_MODEL) continue;
            CompositionSolver.force(id,model.counts());
            CompositionStore.put(id,model.counts());
            applied++;
        }
        return applied;
    }
}
