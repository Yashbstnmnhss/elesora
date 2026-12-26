package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.BindingIdentity;
import com.agsl.elesora.binding.BundleHolder;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.MaterialEvidenceAudit;
import com.agsl.elesora.binding.compile.IngredientAllocation.Amount;
import com.agsl.elesora.binding.compile.UnitCalibration;
import com.agsl.elesora.binding.form.FormProjection;
import com.agsl.elesora.binding.form.FormRulesHolder;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.query.WorldMassBasis;
import com.agsl.elesora.binding.query.WorldMassBasisSavedData;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.server.MinecraftServer;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import com.agsl.elesora.binding.view.ContainerView;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.*;

public final class BindingFormCalibration {
    private BindingFormCalibration() {}

    public record Proof(ResourceLocation item, ResourceLocation form, BindingIdentity identity, int moles,
                        ResourceLocation anchor) {}
    public record Reference(Proof proof, UnitCalibration.Quantity quantity) {}
    private record Cache(long compositionRevision, String massBasis, Map<ResourceLocation, Proof> proofs) {}
    private static volatile Cache cache;

    public static Optional<Reference> one(ItemStack stack, ElementTable table, WorldMassBasis basis, WorldFormUnits units) {
        if (stack == null || stack.isEmpty() || basis == null || units == null || !basis.compatible(table)
                || !ItemStack.isSameItemSameComponents(stack, stack.getItem().getDefaultInstance())
                || stack.has(ElesoraComponents.INGREDIENT_INVENTORY.get())) {
            return Optional.empty();
        }
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (MaterialEvidenceAudit.cachedSupport(id).filter(support->!MaterialEvidenceAudit.hasConstrainedReference(support)).isPresent())
            return Optional.empty();
        var proof = proofs(basis, units).get(id);
        if (proof == null) {
            return Optional.empty();
        }
        return UnitCalibration.fromMoles(proof.identity().species(), Amount.of(proof.moles(),1),basis.basis())
                .map(quantity -> new Reference(proof,quantity));
    }

    public static Map<ResourceLocation, Proof> proofs(WorldMassBasis basis, WorldFormUnits units) {
        if (basis == null || units == null || !units.compatible(basis.basis().fingerprint())) {
            return Map.of();
        }
        long revision = CompositionStore.revision();
        String fingerprint = basis.basis().fingerprint();
        var current = cache;
        if (current != null && current.compositionRevision()==revision && current.massBasis().equals(fingerprint)) {
            return current.proofs();
        }
        var graphs = new TreeMap<ResourceLocation, Set<ResourceLocation>>();
        var verified = new TreeMap<ResourceLocation, Proof>();
        RecipeGraph.reversiblePacking().forEach((packed, unit) -> {
            var a = candidate(packed, fingerprint, units);
            var b = candidate(unit, fingerprint, units);
            int ratio = packingRatio(packed, unit, RecipeGraph.edgesOf(packed), RecipeGraph.edgesOf(unit));
            if (a == null || b == null || !a.identity().equals(b.identity()) || ratio <= 1
                    || (long)b.moles()*ratio != a.moles()) {
                return;
            }
            verified.put(packed,a);
            verified.put(unit,b);
            graphs.computeIfAbsent(packed,key->new TreeSet<>()).add(unit);
            graphs.computeIfAbsent(unit,key->new TreeSet<>()).add(packed);
        });
        var anchors = new TreeSet<ResourceLocation>();
        verified.forEach((id, proof) -> {
            var rule = FormRulesHolder.get().byId(proof.form());
            if (rule != null && rule.calibrationAnchor()) {
                anchors.add(id);
            }
        });
        var result = new TreeMap<ResourceLocation, Proof>();
        for (var anchor : anchors) {
            var queue = new ArrayDeque<ResourceLocation>();
            var visited = new HashSet<ResourceLocation>();
            queue.add(anchor);
            while (!queue.isEmpty()) {
                var item = queue.removeFirst();
                if (!visited.add(item)) {
                    continue;
                }
                var v = verified.get(item);
                result.putIfAbsent(item,new Proof(item,v.form(),v.identity(),v.moles(),anchor));
                queue.addAll(graphs.getOrDefault(item,Set.of()));
            }
        }
        var immutable = Collections.unmodifiableMap(result);
        cache = new Cache(revision, fingerprint, immutable);
        return immutable;
    }

    public static void writeAudit(MinecraftServer server, Path directory) throws IOException {
        var rows = new ArrayList<String>();
        rows.add("id\tstatus\tform\tanchor\tbasis\tunit_moles\tunit_mass_numerator\tunit_mass_denominator\tmolar_mass_numerator\tmolar_mass_denominator");
        var level = server.overworld();
        var table = ElementTableHolder.get();
        var basis = WorldMassBasisSavedData.get(level).compatible(table).orElse(null);
        var units = WorldFormUnits.get(level);
        if (basis != null) {
            for (var proof : proofs(basis, units).values()) {
                var reference = one(BuiltInRegistries.ITEM.get(proof.item()).getDefaultInstance(),table,basis,units);
                if (reference.isEmpty()) {
                    rows.add(String.join("\t",proof.item().toString(),"UNVERIFIED",proof.form().toString(),
                            proof.anchor().toString(),basis.basis().fingerprint(),"","","","",""));
                    continue;
                }
                var quantity = reference.orElseThrow().quantity();
                rows.add(String.join("\t",proof.item().toString(),"INDEPENDENT_FORM_MODEL",proof.form().toString(),
                        proof.anchor().toString(),basis.basis().fingerprint(),Integer.toString(proof.moles()),
                        quantity.unitMass().numerator().toString(),quantity.unitMass().denominator().toString(),
                        quantity.molarMass().numerator().toString(),quantity.molarMass().denominator().toString()));
            }
        }
        Files.write(directory.resolve("bind_form_calibration.tsv"),rows);
    }

    private static Proof candidate(ResourceLocation item, String basis, WorldFormUnits units) {
        var identity = CompositionStore.identityOf(item).orElse(null);
        var form = FormProjection.of(item);
        var bundle = BundleHolder.bundleOf(item);
        if (identity == null || identity.species().counts().isEmpty() || form.status()!=FormProjection.Status.OK
                || !PartLedger.slotsOf(item).isEmpty() || ContainerView.of(item).present()
                || bundle!=null && !bundle.single()) {
            return null;
        }
        int moles = units.units(form.form(),basis);
        return moles>0 ? new Proof(item,form.form(),identity,moles,item) : null;
    }

    static int packingRatio(ResourceLocation packed, ResourceLocation unit, List<RecipeGraph.Edge> pack,
                            List<RecipeGraph.Edge> unpack) {
        var ratios = new TreeSet<Integer>();
        for (var edge : pack) {
            if (edge.selfReferential() || !"minecraft:crafting".equals(edge.type()) || edge.count()!=1
                    || edge.slots().size()<2 || !edge.slots().stream().allMatch(slot->slot.candidates().equals(List.of(unit)))) {
                continue;
            }
            int ratio=edge.slots().size();
            if (unpack.stream().anyMatch(reverse->!reverse.selfReferential() && reverse.type().equals(edge.type())
                    && reverse.count()==ratio && reverse.slots().size()==1
                    && reverse.slots().getFirst().candidates().equals(List.of(packed)))) {
                ratios.add(ratio);
            }
        }
        return ratios.size()==1 ? ratios.first() : 0;
    }
}
