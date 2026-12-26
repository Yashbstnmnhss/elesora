package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.SourceBlocks;
import com.agsl.elesora.binding.form.FormProjection;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.thermo.Phase;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import java.util.*;

public final class LuminousMineralCompile {
    private LuminousMineralCompile() {}
    private static final ResourceLocation DUST=ResourceLocation.parse("elesora:dust");

    public record Evidence(ResourceLocation dust,ResourceLocation block,int light,int inputCount) {}

    public static Optional<Evidence> evidence(ResourceLocation dust) {
        if (dust==null || BindingSolver.ignored(dust) || !DUST.equals(FormProjection.of(dust).form())) return Optional.empty();
        var host=SourceBlocks.blockOf(dust);
        if (host==null || !BuiltInRegistries.ITEM.containsKey(host)) return Optional.empty();
        Block block=Block.byItem(BuiltInRegistries.ITEM.get(host));
        if (block==Blocks.AIR) return Optional.empty();
        int light=block.defaultBlockState().getLightEmission();
        if (light<=0) return Optional.empty();
        var edges=RecipeGraph.edgesOf(host);
        var counts=new TreeSet<Integer>();
        for (var edge:edges) {
            if (!"minecraft:crafting".equals(edge.type()) || edge.count()!=1 || edge.slots().size()<2
                    || edge.selfReferential() || edge.slots().stream().anyMatch(slot->!slot.candidates().equals(List.of(dust)))) continue;
            counts.add(edge.slots().size());
        }
        return counts.size()==1?Optional.of(new Evidence(dust,host,light,counts.first())):Optional.empty();
    }

    static boolean material(ElementTable table,List<ElementCount> composition) {
        return !composition.isEmpty() && composition.size()<=2
                && composition.stream().anyMatch(atom -> atom.elementIndex()>=0 && atom.elementIndex()<table.elements().size()
                && table.at(atom.elementIndex()).tags().contains("luminescent"))
                && CompoundGenerator.validComposition(table,composition)
                && CompositionSolver.phaseOf(table,composition)==Phase.SOLID;
    }

    public static int prepare(ElementTable table) {
        if (!BindingCompile.active()) throw new IllegalStateException("Outside binding compilation");
        int applied=0;
        for (var id:BuiltInRegistries.ITEM.keySet().stream().sorted().toList()) {
            var e=evidence(id).orElse(null);
            if (e==null || CompositionSolver.forced(id)!=null || CompositionSolver.forced(e.block())!=null) continue;
            var targets=BindingSolver.targetsOf(e.block());
            var candidates=CompositionSolver.rankedSolid(table,targets,value->material(table,value),1);
            if (candidates.isEmpty()) continue;
            var chosen=candidates.getFirst();
            CompositionSolver.force(id,chosen);
            CompositionStore.put(id,chosen);
            CompositionSolver.force(e.block(),chosen);
            CompositionStore.put(e.block(),chosen);
            applied++;
        }
        return applied;
    }

    public static Optional<Evidence> frozen(ElementTable table,ResourceLocation dust) {
        if (table==null) return Optional.empty();
        return evidence(dust).filter(e->CompositionStore.get(e.dust()).equals(CompositionStore.get(e.block()))
                && material(table,CompositionStore.get(e.dust())));
    }
}
