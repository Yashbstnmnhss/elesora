package com.agsl.elesora.binding;

import com.agsl.elesora.binding.biology.Biomass;
import com.agsl.elesora.binding.compile.ArmorMatrix;
import com.agsl.elesora.binding.compile.LuminousMineralCompile;
import com.agsl.elesora.binding.compile.LootInclusionCompile;
import com.agsl.elesora.binding.compile.ObservedDurabilityCompile;
import com.agsl.elesora.binding.compile.ObservedLuminousAssemblyCompile;
import com.agsl.elesora.binding.compile.FunctionalMaterialCompile;
import com.agsl.elesora.binding.compile.BindingSolver;
import com.agsl.elesora.binding.compile.ReplicaCompile;
import com.agsl.elesora.binding.compile.ThermalTransform;
import com.agsl.elesora.binding.view.ContainerContentSpec;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.agsl.elesora.binding.domain.Domains;
import com.agsl.elesora.binding.domain.food.FoodSystem;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.source.SourceHolder;
import com.agsl.elesora.binding.view.ContainerView;
import com.agsl.elesora.binding.view.OreView;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public final class MaterialEvidenceAudit {
    private MaterialEvidenceAudit() {}

    public enum Support {
        EXPLICITLY_IGNORED, UNRESOLVED, PARTIAL_CONTAINER_REFERENCE, RECIPE_REFERENCE, REPLICA_NET_MODEL, REPLICA_COMMON_SUPPORT,
        REPAIR_MATRIX_ONLY, BIOLOGICAL_PROFILE, CONTAINER_MODEL, DECLARED_MATERIAL_RELATION,
        MINERAL_MODEL, OBSERVED_LUMINOUS_MINERAL, RETAINED_LOOT_INCLUSION, DECLARED_PHASE_OR_WET_ASSEMBLY, OBSERVED_BLOCK_PROFILE, OBSERVED_FOOD_PROFILE, OBSERVED_DURABILITY_MODEL, OBSERVED_LUMINOUS_ASSEMBLY, ACQUISITION_ONLY, PROVISIONAL_DEPENDENCY, DECLARED_FUNCTIONAL_MODEL, RECIPE_FUNCTIONAL_MODEL, ASSEMBLY_FUNCTIONAL_MODEL
    }

    public record Evidence(ResourceLocation item,Support support,List<String> origins,List<String> observations) {}
    private record Snapshot(java.lang.ref.WeakReference<MinecraftServer> server,long revision,Map<ResourceLocation,Evidence> evidence) {}
    private static volatile Snapshot snapshot;

    public static Map<ResourceLocation,Evidence> snapshot(MinecraftServer server) {
        long revision=CompositionStore.revision();
        var existing=snapshot;
        if(existing!=null && existing.server().get()==server && existing.revision()==revision) return existing.evidence();
        var evidence=new TreeMap<>(inspectAll(OreView.oreIds(server),LootInclusionCompile.collect(server)));
        evidence.replaceAll((id,item)-> {
            if(item.support()!=Support.UNRESOLVED || !BindingAudit.featureAcquisitionDisabled(id,server)) return item;
            var observed=new TreeSet<>(item.observations());
            observed.removeIf(value->value.startsWith("unresolved_reason:"));
            observed.add("unresolved_reason:feature-disabled");
            return new Evidence(id,item.support(),item.origins(),List.copyOf(observed));
        });
        var immutable=Collections.unmodifiableMap(evidence);
        snapshot=new Snapshot(new java.lang.ref.WeakReference<>(server),CompositionStore.revision(),immutable);
        return immutable;
    }

    public static Optional<Support> cachedSupport(ResourceLocation id) {
        var existing=snapshot;
        return existing==null || existing.server().get()==null || existing.revision()!=CompositionStore.revision()?Optional.empty():
                Optional.ofNullable(existing.evidence().get(id)).map(Evidence::support);
    }

    public static boolean hasConstrainedReference(Support support) {
        return support!=null && switch(support) {
            case ACQUISITION_ONLY, PROVISIONAL_DEPENDENCY, PARTIAL_CONTAINER_REFERENCE, UNRESOLVED, EXPLICITLY_IGNORED,
                    REPAIR_MATRIX_ONLY, REPLICA_COMMON_SUPPORT -> false;
            default -> true;
        };
    }


    public static Evidence inspect(ResourceLocation id,Set<ResourceLocation> ores,Map<ResourceLocation,LootInclusionCompile.Evidence> inclusions) {
        var item=BuiltInRegistries.ITEM.get(id);
        var stack=item.getDefaultInstance();
        var binding=BindingSolver.resolve(id);
        var origins=new TreeSet<String>();
        var observed=new TreeSet<String>();
        if (LootSourceHolder.isWorldObtainable(id)) origins.add("world_loot");
        if (LootSourceHolder.isEntityDrop(id)) origins.add("entity_drop");
        LootSourceHolder.sourceEntitiesOf(id).forEach(entity->origins.add("entity:"+entity));
        if (SourceHolder.has(id)) origins.add("declared:"+SourceHolder.originOf(id));
        if (RecipeGraph.derived(id)) origins.add("recipe");
        var root=RootHolder.rootOf(id);
        if (root!=null) origins.add("root:"+root);
        var luminous=LuminousMineralCompile.frozen(ElementTableHolder.get(),id);
        var inclusion=inclusions.get(id);
        boolean retained=LootInclusionCompile.frozen(ElementTableHolder.get(),inclusion);
        if (retained) observed.add("loot_inclusion_host:"+inclusion.host()+":table="+inclusion.lootTable());
        luminous.ifPresent(e->observed.add("luminous_block:"+e.block()+":light="+e.light()+":inputs="+e.inputCount()));
        var playable=stack.get(DataComponents.JUKEBOX_PLAYABLE);
        if (playable!=null) observed.add("recording:"+playable.song().key().location());
        if (stack.getMaxDamage()>0) observed.add("durability:"+stack.getMaxDamage());
        if (stack.has(DataComponents.FOOD)) observed.add("food");
        Support support;
        if (BindingAudit.statusOf(id,binding)==BindingAudit.Status.OPAQUE) support=Support.EXPLICITLY_IGNORED;
        else if (ContainerContentSpec.uncharacterized(ContainerView.of(id))) {
            support=Support.PARTIAL_CONTAINER_REFERENCE;
            observed.add("known_shell:"+ContainerView.of(id).shellId());
            observed.add("uncharacterized_payload:"+ContainerView.of(id).content());
        } else if (BindingAudit.statusOf(id,binding)==BindingAudit.Status.UNKNOWN) {
            support=Support.UNRESOLVED;
            observed.add("unresolved_reason:"+BindingAudit.unknownReason(id));
            RecipeGraph.dynamicRecipes().stream().filter(recipe->id.equals(recipe.advertised())).forEach(recipe->
                    origins.add("dynamic_recipe:"+recipe.id()));
        }
        else if (ReplicaCompile.frozen(id)) support=RecipeGraph.replicas().get(id).exactInputs()?Support.REPLICA_NET_MODEL:Support.REPLICA_COMMON_SUPPORT;
        else if (ArmorMatrix.frozen(id).isPresent()) {
            support=Support.REPAIR_MATRIX_ONLY;
            observed.add("repair_source:"+ArmorMatrix.frozen(id).orElseThrow().repairSource());
        } else if (ContainerView.of(id).present()) support=Support.CONTAINER_MODEL;
        else if (ContainerContentSpec.Holder.all().stream().anyMatch(spec->spec.phaseMembers().contains(id))
                || ThermalTransform.wetAssembly(ElementTableHolder.get(),id,CompositionStore::get)!=null)
            support=Support.DECLARED_PHASE_OR_WET_ASSEMBLY;
        else if (luminous.isPresent()) support=Support.OBSERVED_LUMINOUS_MINERAL;
        else if (retained) support=Support.RETAINED_LOOT_INCLUSION;
        else if (ores.contains(id) || Primitive.mineralSource(id)) support=Support.MINERAL_MODEL;
        else if (Biomass.generated(id)!=null && Biomass.generated(id).resolved()) support=Support.BIOLOGICAL_PROFILE;
        else if (BindingRulesHolder.get().projections().stream().anyMatch(spec->spec.id().equals(BindingSolver.projectionFamilyOf(id))
                && !spec.profile().isEmpty())) support=Support.DECLARED_MATERIAL_RELATION;
        else if (RecipeGraph.derived(id)) support=Support.RECIPE_REFERENCE;
        else if (Domains.traitLink(id)!=null || Domains.exactBaseMembers(id) || SubstanceGroups.physicalSource(id)!=null || SubstanceGroups.chemicalBase(id)!=null
                || ReactionHolder.byProduct(id)!=null || Anchors.anchored(id)
                || BindingRulesHolder.get().items().containsKey(id) || BindingSolver.projectionFamilyOf(id)!=null) support=Support.DECLARED_MATERIAL_RELATION;
        else if (Block.byItem(item)!=Blocks.AIR && !BindingSolver.targetsOf(id).isEmpty()) support=Support.OBSERVED_BLOCK_PROFILE;
        else if (FoodSystem.observable(id)!=null) support=Support.OBSERVED_FOOD_PROFILE;
        else {
            var durability=ObservedDurabilityCompile.frozen(ElementTableHolder.get(),id);
            var assembly=ObservedLuminousAssemblyCompile.frozen(ElementTableHolder.get(),id);
            var declared=FunctionalMaterialCompile.frozen(ElementTableHolder.get(),id);
            support=durability.isPresent()?Support.OBSERVED_DURABILITY_MODEL:
                    assembly.isPresent()?Support.OBSERVED_LUMINOUS_ASSEMBLY:
                            declared.isPresent()?Support.DECLARED_FUNCTIONAL_MODEL:Support.ACQUISITION_ONLY;
            declared.ifPresent(value->observed.add("declared_functional_prototype:"+value.prototype()+":normalized_axes="+value.normalizedAxes()));
            assembly.ifPresent(model->observed.add("luminous_assembly:"+model.output()+":light="+model.light()
                    +":independent_nonluminous="+model.independentInputs()));
            durability.ifPresent(model->observed.add("durability_peer_rank:"+model.peerRank()+":targets="+new TreeMap<>(model.targets())));
            RecipeGraph.edges().forEach((output,edges)-> {
                for (var edge:edges) {
                    if (edge.selfReferential()) continue;
                    long exact=edge.slots().stream().filter(slot->slot.candidates().equals(List.of(id))).count();
                    long alternative=edge.slots().stream().filter(slot->slot.candidates().size()>1 && slot.candidates().contains(id)).count();
                    if (exact>0 || alternative>0) observed.add("recipe_use:"+output+":type="+edge.type()
                            +":exact_slots="+exact+":alternative_slots="+alternative);
                }
            });
        }
        return new Evidence(id,support,List.copyOf(origins),List.copyOf(observed));
    }

    static Set<ResourceLocation> provenRecipeClosure(Map<ResourceLocation,List<RecipeGraph.Edge>> edges,
                                                     Set<ResourceLocation> anchors,Set<ResourceLocation> recipeTargets) {
        var known=new TreeSet<>(anchors);
        boolean changed;
        do {
            changed=false;
            for(var id:new TreeSet<>(recipeTargets)) {
                if(known.contains(id)) continue;
                boolean supported=edges.getOrDefault(id,List.of()).stream().anyMatch(edge->!edge.selfReferential()
                        && !edge.slots().isEmpty() && edge.slots().stream().allMatch(slot->slot.candidates().stream().anyMatch(known::contains)));
                if(supported) changed|=known.add(id);
            }
        } while(changed);
        return Collections.unmodifiableSet(known);
    }

    public static boolean functionalModel(Support support) {
        return support==Support.DECLARED_FUNCTIONAL_MODEL || support==Support.RECIPE_FUNCTIONAL_MODEL
                || support==Support.ASSEMBLY_FUNCTIONAL_MODEL;
    }

    static void propagatePartDependencies(Map<ResourceLocation,Evidence> evidence,Map<ResourceLocation,Set<ResourceLocation>> dependencies) {
        boolean changed;
        do {
            changed=false;
            for(var entry:dependencies.entrySet()) {
                var id=entry.getKey();var current=evidence.get(id);
                if(current==null || current.support()==Support.DECLARED_FUNCTIONAL_MODEL || current.support()==Support.UNRESOLVED
                        || current.support()==Support.EXPLICITLY_IGNORED || current.support()==Support.PARTIAL_CONTAINER_REFERENCE
                        || current.support()==Support.ACQUISITION_ONLY || current.support()==Support.PROVISIONAL_DEPENDENCY) continue;
                var unknown=new TreeSet<ResourceLocation>();var modeled=new TreeSet<ResourceLocation>();
                for(var input:entry.getValue()) {
                    if(input.equals(id) || !evidence.containsKey(input)) continue;
                    var support=evidence.get(input).support();
                    if(support==Support.ACQUISITION_ONLY || support==Support.PROVISIONAL_DEPENDENCY || support==Support.UNRESOLVED
                            || support==Support.PARTIAL_CONTAINER_REFERENCE) unknown.add(input);
                    else if(functionalModel(support)) modeled.add(input);
                }
                Support next=!unknown.isEmpty()?Support.PROVISIONAL_DEPENDENCY:
                        !modeled.isEmpty() && !functionalModel(current.support())?Support.ASSEMBLY_FUNCTIONAL_MODEL:current.support();
                if(next==current.support()) continue;
                var observations=new TreeSet<>(current.observations());
                observations.add((next==Support.PROVISIONAL_DEPENDENCY?"unconstrained_part_dependencies:":"functional_model_dependencies:")
                        +(next==Support.PROVISIONAL_DEPENDENCY?unknown:modeled));
                evidence.put(id,new Evidence(id,next,current.origins(),List.copyOf(observations)));
                changed=true;
            }
        } while(changed);
    }

    public static Map<ResourceLocation,Evidence> inspectAll(Set<ResourceLocation> ores, Map<ResourceLocation,LootInclusionCompile.Evidence> inclusions) {
        var evidence=new TreeMap<ResourceLocation,Evidence>();
        var anchors=new TreeSet<ResourceLocation>();
        var recipeTargets=new TreeSet<ResourceLocation>();
        var declaredModels=new TreeSet<ResourceLocation>();
        for(var id:BuiltInRegistries.ITEM.keySet().stream().sorted().toList()) {
            var item=inspect(id,ores,inclusions);
            evidence.put(id,item);
            switch(item.support()) {
                case RECIPE_REFERENCE -> recipeTargets.add(id);
                case DECLARED_FUNCTIONAL_MODEL -> declaredModels.add(id);
                case EXPLICITLY_IGNORED, UNRESOLVED, PARTIAL_CONTAINER_REFERENCE, ACQUISITION_ONLY, PROVISIONAL_DEPENDENCY -> { }
                default -> anchors.add(id);
            }
        }
        var known=provenRecipeClosure(RecipeGraph.edges(),anchors,recipeTargets);
        var modeledAnchors=new TreeSet<>(anchors);modeledAnchors.addAll(declaredModels);
        var modeled=provenRecipeClosure(RecipeGraph.edges(),modeledAnchors,recipeTargets);
        for(var id:recipeTargets) {
            if(known.contains(id)) continue;
            var old=evidence.get(id);
            var observations=new TreeSet<>(old.observations());
            var blocked=new TreeSet<ResourceLocation>();
            for(var edge:RecipeGraph.edgesOf(id)) {
                if(edge.selfReferential()) continue;
                for(var slot:edge.slots()) {
                    if(slot.candidates().stream().noneMatch(known::contains)) blocked.addAll(slot.candidates());
                }
            }
            boolean modeledRecipe=modeled.contains(id);
            observations.add((modeledRecipe?"functional_model_dependencies:":"unconstrained_recipe_dependencies:")+blocked);
            evidence.put(id,new Evidence(id,modeledRecipe?Support.RECIPE_FUNCTIONAL_MODEL:Support.PROVISIONAL_DEPENDENCY,
                    old.origins(),List.copyOf(observations)));
        }
        var dependencies=new TreeMap<ResourceLocation,Set<ResourceLocation>>();
        for(var id:evidence.keySet()) {
            var parts=new TreeSet<>(PartLedger.partsOf(id));
            var content=ContainerView.of(id);
            if(content.present()) {
                if(content.shellId()!=null) parts.add(content.shellId());
                parts.addAll(content.additives());
                var source=ContainerContentSpec.sourceItem(content);
                if(source!=null) parts.add(source);
            }
            if(!parts.isEmpty()) dependencies.put(id,parts);
        }
        propagatePartDependencies(evidence,dependencies);
        return Collections.unmodifiableMap(evidence);
    }

    public static void write(MinecraftServer server,Path directory,Set<ResourceLocation> ores) throws IOException {
        var rows=new ArrayList<String>();
        rows.add("id\tmaterial_evidence\tacquisition_origins\tobservations\tquantities");
        var trace=LootOriginTrace.fromLoadedTables(server);
        for (var entry:snapshot(server).entrySet()) {
            var id=entry.getKey();
            var e=entry.getValue();
            var origins=new TreeSet<>(e.origins());
            origins.addAll(trace.getOrDefault(id,Set.of()));
            rows.add(String.join("\t",id.toString(),e.support().name(),String.join("|",origins),String.join("|",e.observations()),
                    "NO_OWNED_QUANTITY_ASSERTED"));
        }
        Files.write(directory.resolve("bind_material_evidence.tsv"),rows);
    }
}
