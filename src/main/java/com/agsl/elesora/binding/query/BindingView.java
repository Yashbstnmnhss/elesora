package com.agsl.elesora.binding.query;

import com.agsl.elesora.binding.BindingIdentity;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.RootHolder;
import com.agsl.elesora.binding.compile.MassLedger;
import com.agsl.elesora.binding.compile.ReplicaCompile;
import com.agsl.elesora.binding.trait.TraitValue;
import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.compile.SolubleExtraction;
import com.agsl.elesora.binding.compile.ThermalTransform;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.agsl.elesora.binding.compile.MassReferenceAudit;
import com.agsl.elesora.binding.view.ArtifactView;
import com.agsl.elesora.binding.view.ContainerView;
import com.agsl.elesora.binding.view.ContainerContentSpec;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

public final class BindingView {
    public static final BindingView EMPTY = new BindingView(Long.MIN_VALUE, Map.of(), Map.of(), Map.of(), Map.of(), Map.of());

    private final long version;
    private final Map<ResourceLocation, BindingIdentity> identities;
    private final Map<ResourceLocation, List<ResourceLocation>> parts;
    private final Map<ResourceLocation, ResourceLocation> sources;
    private final Map<ResourceLocation, MassReferenceAudit.Reference> massReferences;
    private final Map<ResourceLocation,RecipeGraph.Replica> replicas;
    private static final ResourceLocation ARMOR_MATERIAL=ResourceLocation.parse("elesora:armor_material");
    private static final ResourceLocation ARMOR_SLOT=ResourceLocation.parse("elesora:armor_slot");

    private BindingView(long version,
            Map<ResourceLocation, BindingIdentity> identities,
            Map<ResourceLocation, List<ResourceLocation>> parts,
            Map<ResourceLocation, ResourceLocation> sources,
            Map<ResourceLocation, MassReferenceAudit.Reference> massReferences, Map<ResourceLocation,RecipeGraph.Replica> replicas) {
        this.version = version;
        this.identities = immutableValues(identities);
        this.parts = immutableLists(parts);
        this.sources = immutableValues(sources);
        this.massReferences = immutableValues(massReferences);
        this.replicas = immutableValues(replicas);
    }

    public static BindingView capture(long version) {
        return new BindingView(
                version, CompositionStore.allIdentities(),
                PartLedger.slotsAll(), RootHolder.all(), MassLedger.references(), RecipeGraph.replicas());
    }

    public static BindingView capture() {
        return capture(CompositionStore.revision());
    }

    public Optional<MassReferenceAudit.Reference> massReference(ResourceLocation target) {
        return Optional.ofNullable(massReferences.get(target));
    }

    public Optional<BindingIdentity> bindingIdentity(ResourceLocation target) {
        return target == null ? Optional.empty()
                : Optional.ofNullable(identities.get(target));
    }

    public Optional<List<ElementCount>> identity(ResourceLocation target) {
        return bindingIdentity(target)
                .map(id -> id.species().counts());
    }

    public Map<ResourceLocation, BindingIdentity> allBindingIdentities() {
        return identities;
    }

    public Map<ResourceLocation, List<ElementCount>> allIdentities() {
        var result = new TreeMap<ResourceLocation, List<ElementCount>>();
        identities.forEach((id, identity) -> result.put(id, identity.species().counts()));
        return Collections.unmodifiableMap(result);
    }

    public static BindingView of(long version,
            Map<ResourceLocation, List<ElementCount>> identities,
            Map<ResourceLocation, List<ResourceLocation>> parts,
            Map<ResourceLocation, ResourceLocation> sources) {
        if (identities == null && parts == null && sources == null) {
            return EMPTY;
        }
        var full = new TreeMap<ResourceLocation, BindingIdentity>();

        if (identities != null) {
            identities.forEach((id, counts) -> {
                if (id != null && counts != null && !counts.isEmpty()) {
                    full.put(id, new BindingIdentity(
                            new SpeciesIdentity(counts, Optional.empty())));
                }
            });
        }

        return new BindingView(version, full, parts, sources, Map.of(), Map.of());
    }

    public static Set<Integer> partsElements(ResourceLocation id) {
        Set<Integer> elements = new HashSet<>();
        List<ResourceLocation> parts = PartLedger.partsOf(id);
        for (ResourceLocation part : parts) {
            for (ElementCount count : CompositionStore.get(part)) {
                elements.add(count.elementIndex());
            }
        }
        return elements;
    }

    public static List<String> partsOf(ResourceLocation id,
            Function<ResourceLocation, String> formulaOf) {
        ContainerView.Content content = ContainerView.of(id);
        if (content.present()) {
            String formula = formulaOf.apply(content.shellId());
            return List.of(content.shell() + " " + formula, "content " + content.content());
        }
        List<ResourceLocation> chosen = PartLedger.partsOf(id);
        if (chosen.size() < 2) {
            return List.of();
        }
        boolean tool = ArtifactView.isArtifact(id)
                && chosen.stream().noneMatch(ArtifactView::isArtifact);
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < chosen.size(); i++) {
            ResourceLocation candidate = chosen.get(i);
            String formula = formulaOf.apply(candidate);
            if (formula.isEmpty()) {
                continue;
            }
            String label = tool ? (i == 0 ? "head" : i == chosen.size() - 1 ? "handle" : "binding")
                    : candidate.toString().length() + formula.length() + 1 <= 96
                            ? candidate.toString()
                            : candidate.getPath();
            parts.add(label + " " + formula);
        }
        return List.copyOf(parts);
    }

    public List<BindingPart> partIdentities(ResourceLocation target, ContainerView.Content content, boolean tool) {
        var result = new ArrayList<BindingPart>();
        var quantities = new LinkedHashMap<ResourceLocation, Integer>();
        parts.getOrDefault(target, List.of()).forEach(id -> quantities.merge(id, 1, Math::addExact));
        var own=bindingIdentity(target).orElse(null);
        var ledger=parts.getOrDefault(target,List.of());
        if (own!=null && ledger.size()==1
                && own.traits().values().get(ARMOR_MATERIAL) instanceof TraitValue.Symbol
                && own.traits().values().get(ARMOR_SLOT) instanceof TraitValue.Symbol) {
            var reference=ledger.getFirst();
            if (bindingIdentity(reference).filter(base->base.species().equals(own.species())).isPresent()) {
                result.add(new BindingPart("repair_matrix_reference",reference.toString(),1,bindingIdentity(reference),true));
                return List.copyOf(result);
            }
        }
        var replica=replicas.get(target);
        if (own!=null && replica!=null && replica.netInputs().equals(ledger)
                && own.species().counts().equals(ReplicaCompile.netComposition(replica,id->identity(id).orElse(List.of())))) {
            quantities.forEach((id,count)->result.add(new BindingPart("net_copy_input",id.toString(),count,bindingIdentity(id),true)));
            for (var slot:replica.netSlots()) {
                if (slot.candidates().size()>1) {
                    for (var candidate:slot.candidates()) {
                        result.add(new BindingPart("copy_alternative",candidate.toString(),1,bindingIdentity(candidate),true));
                    }
                }
            }
            return List.copyOf(result);
        }
        if (content.present() && content.shellId() != null) {
            var shell = content.shellId();
            result.add(new BindingPart("shell", shell.toString(), 1, bindingIdentity(shell), false));
            var solution = ContainerContentSpec.frozenSolution(target, content, this);
            if (solution == null) {
                result.add(new BindingPart("content", content.content(), 1,
                        ContainerContentSpec.frozenBaseIdentity(target, content, this), false, content.portions(),
                        Optional.ofNullable(ContainerContentSpec.phaseOfContent(content)).map(Enum::name),
                        Optional.ofNullable(ContainerContentSpec.structureOfContent(content)).map(Enum::name)));
            } else {
                result.add(new BindingPart("content", solution.solventReference().toString(), 1,
                        Optional.of(new BindingIdentity(new SpeciesIdentity(solution.solvent(), Optional.empty()))), false, content.portions(),
                        Optional.ofNullable(ContainerContentSpec.phaseOfContent(content)).map(Enum::name), Optional.empty()));
                result.add(new BindingPart("solute", solution.product().toString(), solution.soluteUnits(),
                        bindingIdentity(solution.product()), false, content.portions()));
            }
            quantities.remove(shell);
            quantities.remove(ContainerContentSpec.sourceItem(content));
            var additives = new LinkedHashMap<ResourceLocation, Integer>();
            content.additives().forEach(id -> additives.merge(id, 1, Math::addExact));
            additives.forEach((id, count) -> {
                boolean contentOnly = content.contentOnlyAdditives().contains(id);
                var identity = contentOnly ? ContainerContentSpec.frozenIdentity(id, ContainerView.of(id), this) : bindingIdentity(id);
                var additiveView = contentOnly ? ContainerView.of(id) : ContainerView.NONE;
                result.add(new BindingPart(contentOnly ? "additive_content" : "additive", id.toString(), count, identity, false, content.portions(),
                        Optional.ofNullable(ContainerContentSpec.phaseOfContent(additiveView)).map(Enum::name),
                        Optional.ofNullable(ContainerContentSpec.structureOfContent(additiveView)).map(Enum::name)));
                quantities.remove(id);
            });
            quantities.forEach((id, count) -> result.add(new BindingPart("ingredient", id.toString(), count,
                    bindingIdentity(id), true)));
        } else if (SolubleExtraction.packedSolution(target) != null) {
            var solution = SolubleExtraction.packedSolution(target);
            var packing = ContainerContentSpec.packingOf(target);
            if (packing != null && identity(target).filter(solution.aggregate()::equals).isPresent()) {
                result.add(new BindingPart("content", solution.solventReference().toString(), packing.units(),
                        Optional.of(new BindingIdentity(new SpeciesIdentity(solution.solvent(), Optional.empty()))), false));
                result.add(new BindingPart("solute", solution.product().toString(), Math.multiplyExact(solution.soluteUnits(), packing.units()),
                        bindingIdentity(solution.product()), false));
            }
        } else {
            var wet = ThermalTransform.wetAssembly(ElementTableHolder.get(), target, id -> identity(id).orElse(List.of()));
            if (wet != null) {
                result.add(new BindingPart("retained_matrix", wet.dryProduct().toString(), wet.packingUnits(),
                        bindingIdentity(wet.dryProduct()), false));
                result.add(new BindingPart("volatile_content", wet.volatileContent().toString(),
                        Math.multiplyExact(wet.releaseUnits(), wet.packingUnits()),
                        Optional.of(new BindingIdentity(new SpeciesIdentity(wet.release(), Optional.empty()))), false));
                return List.copyOf(result);
            }
            if (quantities.size() < 2) {
                return List.copyOf(result);
            }
            int index = 0;
            for (var part : quantities.entrySet()) {
                String role = tool ? index == 0 ? "head" : index == quantities.size() - 1 ? "handle" : "binding" : "part";
                result.add(new BindingPart(role, part.getKey().toString(), part.getValue(),
                        bindingIdentity(part.getKey()), true));
                index++;
            }
        }
        return List.copyOf(result);
    }

    public long version() {
        return version;
    }

    public boolean matches(long candidate) {
        return version == candidate;
    }

    public Optional<List<ResourceLocation>> parts(ResourceLocation target) {
        return Optional.ofNullable(parts.get(target));
    }

    public Optional<ResourceLocation> source(ResourceLocation target) {
        return Optional.ofNullable(sources.get(target));
    }

    public boolean known(ResourceLocation target) {
        return target != null && (identities.containsKey(target)
                || parts.containsKey(target) || sources.containsKey(target));
    }

    public Map<ResourceLocation, List<ResourceLocation>> allParts() {
        return parts;
    }

    public Map<ResourceLocation, ResourceLocation> allSources() {
        return sources;
    }

    public int size() {
        return identities.size();
    }

    public int partCount() {
        return parts.size();
    }

    public int sourceCount() {
        return sources.size();
    }

    private static <T> Map<ResourceLocation, List<T>> immutableLists(
            Map<ResourceLocation, List<T>> source) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        Map<ResourceLocation, List<T>> copy = new TreeMap<>();
        for (Map.Entry<ResourceLocation, List<T>> entry : source.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null || entry.getValue().isEmpty()) {
                continue;
            }
            copy.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        return Collections.unmodifiableMap(copy);
    }

    private static <T> Map<ResourceLocation, T> immutableValues(
            Map<ResourceLocation, T> source) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        Map<ResourceLocation, T> copy = new TreeMap<>();
        for (Map.Entry<ResourceLocation, T> entry : source.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            copy.put(entry.getKey(), entry.getValue());
        }
        return Collections.unmodifiableMap(copy);
    }
}
