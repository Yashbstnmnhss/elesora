package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.AxisMapHolder;
import com.agsl.elesora.binding.BindingDetailHolder;
import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.MaterialEvidenceAudit;
import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.*;

public final class ObservedDurabilityCompile {
    private ObservedDurabilityCompile() {}

    public record Evidence(int durability, double peerRank, Map<String,Double> targets, List<ElementCount> counts) {}

    static OptionalDouble peerRank(List<Integer> peers, int observed) {
        if (observed<=0 || peers.size()<2) return OptionalDouble.empty();
        long lower=peers.stream().filter(value->value<observed).count();
        long equal=peers.stream().filter(value->value==observed).count();
        if(equal==0) return OptionalDouble.empty();
        return OptionalDouble.of((lower+(equal-1)/2.0)/(peers.size()-1));
    }

    public static Optional<Evidence> candidate(ElementTable table,ResourceLocation id) {
        if (table==null || id==null || !BuiltInRegistries.ITEM.containsKey(id) || BindingSolver.ignored(id)
                || RecipeGraph.derived(id)) return Optional.empty();
        var item=BuiltInRegistries.ITEM.get(id);
        if (Block.byItem(item)!=Blocks.AIR || ArmorMatrix.evidence(id).isPresent()) return Optional.empty();
        int durability=item.getDefaultInstance().getMaxDamage();
        if(durability<=0) return Optional.empty();
        var peers=BuiltInRegistries.ITEM.stream().map(itemType->itemType.getDefaultInstance().getMaxDamage())
                .filter(value->value>0).toList();
        var rank=peerRank(peers,durability);
        if(rank.isEmpty()) return Optional.empty();
        var targets=AxisMapHolder.get().projectObserved(Map.of("durability",BindingDetailHolder.quantize(rank.getAsDouble())),table);
        if(targets.isEmpty()) return Optional.empty();
        var candidates=CompositionSolver.rankedSolid(table,targets,counts->counts.size()<=3,1);
        if(candidates.isEmpty()) return Optional.empty();
        return Optional.of(new Evidence(durability,rank.getAsDouble(),targets,candidates.getFirst()));
    }

    public static int prepare(ElementTable table,Set<ResourceLocation> ores,
                              Map<ResourceLocation,LootInclusionCompile.Evidence> inclusions) {
        if (!BindingCompile.active()) throw new IllegalStateException("Outside binding compilation");
        int applied=0;
        for(var id:BuiltInRegistries.ITEM.keySet().stream().sorted().toList()) {
            if (BuiltInRegistries.ITEM.get(id).getDefaultInstance().getMaxDamage()<=0 || RecipeGraph.derived(id)
                    || CompositionSolver.forced(id)!=null || ArmorMatrix.evidence(id).isPresent()) continue;
            var support=MaterialEvidenceAudit.inspect(id,ores,inclusions).support();
            if(support!=MaterialEvidenceAudit.Support.ACQUISITION_ONLY) continue;
            var evidence=candidate(table,id).orElse(null);
            if(evidence==null) continue;
            CompositionSolver.force(id,evidence.counts());
            CompositionStore.put(id,evidence.counts());
            applied++;
        }
        return applied;
    }

    public static Optional<Evidence> frozen(ElementTable table,ResourceLocation id) {
        return candidate(table,id).filter(evidence->evidence.counts().equals(CompositionStore.get(id)));
    }
}
