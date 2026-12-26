package com.agsl.elesora.platform.network;

import com.agsl.elesora.binding.BindingIdentity;
import com.agsl.elesora.binding.MaterialEvidenceAudit;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.VolumeModel;
import com.agsl.elesora.binding.compile.BindingSolver;
import com.agsl.elesora.binding.compile.MassAudit;
import com.agsl.elesora.binding.domain.ColorRules;
import com.agsl.elesora.binding.domain.ViewKeys;
import com.agsl.elesora.binding.form.FormProjection;
import com.agsl.elesora.binding.query.Binding;
import com.agsl.elesora.binding.query.BindingPart;
import com.agsl.elesora.binding.query.BindingView;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.view.ArtifactView;
import com.agsl.elesora.binding.view.AssemblyView;
import com.agsl.elesora.binding.view.ContainerView;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.NotNull;

import java.util.*;

public record BindingSnapshotPayload(List<Entry> entries) implements CustomPacketPayload {
    public static final Type<BindingSnapshotPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("elesora", "binding_snapshot"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BindingSnapshotPayload> CODEC = new StreamCodec<>() {
        @Override
        public @NotNull BindingSnapshotPayload decode(RegistryFriendlyByteBuf buf) {
            int size = buf.readVarInt();
            List<Entry> entries = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                ResourceLocation id = buf.readResourceLocation();
                String formula = buf.readUtf(64);
                int color = buf.readVarInt();
                String pattern = buf.readUtf(96);
                String sound = buf.readUtf(96);
                String form = buf.readUtf(96);
                int phase = buf.readVarInt();
                float mass = buf.readFloat();
                float volume = buf.readFloat();
                float melting = buf.readFloat();
                float boiling = buf.readFloat();
                boolean artifact = buf.readBoolean();
                boolean massUnstable = buf.readBoolean();
                int partCount = buf.readVarInt();
                List<String> parts = new ArrayList<>(partCount);
                for (int part = 0; part < partCount; part++) {
                    parts.add(buf.readUtf(96));
                }
                int countSize = buf.readVarInt();
                var identity = BindingIdentity.STREAM_CODEC.decode(buf);
                var partIdentities = BindingPart.STREAM_CODEC.decode(buf);
                String evidence=buf.readUtf(48);
                entries.add(new Entry(id, formula, color, pattern, sound, form, phase, mass, volume,
                        melting, boiling, artifact, massUnstable, List.copyOf(parts),
                        identity, partIdentities, evidence));
            }
            return new BindingSnapshotPayload(List.copyOf(entries));
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, BindingSnapshotPayload payload) {
            buf.writeVarInt(payload.entries().size());
            for (Entry entry : payload.entries()) {
                buf.writeResourceLocation(entry.id());
                buf.writeUtf(entry.formula(), 64);
                buf.writeVarInt(entry.color());
                buf.writeUtf(entry.pattern(), 96);
                buf.writeUtf(entry.sound(), 96);
                buf.writeUtf(entry.form(), 96);
                buf.writeVarInt(entry.phase());
                buf.writeFloat(entry.mass());
                buf.writeFloat(entry.volume());
                buf.writeFloat(entry.melting());
                buf.writeFloat(entry.boiling());
                buf.writeBoolean(entry.artifact());
                buf.writeBoolean(entry.massUnstable());
                buf.writeVarInt(entry.parts().size());
                for (String part : entry.parts()) {
                    buf.writeUtf(part, 96);
                }
                buf.writeVarInt(entry.counts().size());
                BindingIdentity.STREAM_CODEC.encode(buf, entry.identity());
                BindingPart.STREAM_CODEC.encode(buf, entry.partIdentities());
                buf.writeUtf(entry.materialEvidence(),48);
            }
        }
    };

    public static BindingSnapshotPayload snapshot(MinecraftServer server) {
        Map<ResourceLocation, Binding> bindings = new HashMap<>();
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            bindings.put(id, BindingSolver.resolve(id));
        }
        List<Entry> entries = new ArrayList<>();
        var view = BindingView.capture();
        var materialEvidence=MaterialEvidenceAudit.snapshot(server);
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            Binding binding = bindings.get(id);
            var material=materialEvidence.get(id);
            if(material.support()==MaterialEvidenceAudit.Support.EXPLICITLY_IGNORED) continue;
            boolean partial=material.support()==MaterialEvidenceAudit.Support.PARTIAL_CONTAINER_REFERENCE;
            boolean unresolved=material.support()==MaterialEvidenceAudit.Support.UNRESOLVED;
            String evidence=unresolved && material.observations().contains("unresolved_reason:feature-disabled")
                    ?"FEATURE_DISABLED":material.support().name();
            boolean artifact = ArtifactView.isArtifact(id);
            String formula = AssemblyView.stoichiometry(id, part -> {
                Binding known = bindings.get(part);
                return known != null ? known.formula() : BindingSolver.resolve(part).formula();
            });
            if (formula.isEmpty()) {
                formula = binding.formula();
            }
            if (partial || unresolved) formula="";
            FormProjection.Result form = FormProjection.of(id);
            entries.add(new Entry(id, formula, ColorRules.colorOf(id),
                    ViewKeys.patternOf(id, BuiltInRegistries.ITEM.get(id).getDefaultInstance()),
                    ViewKeys.soundOf(id, BuiltInRegistries.ITEM.get(id).getDefaultInstance()),
                    form.form() == null ? "" : form.form().toString(),
                    unresolved || binding.phase()==null ? -1 : binding.phase().ordinal(),
                    unresolved?0.0f:(float) binding.mass(), unresolved?0.0f:(float) VolumeModel.volumeOf(id),
                    unresolved?0.0f:(float) binding.melting(), unresolved?0.0f:(float) binding.boiling(), artifact,
                    !unresolved && MassAudit.unstable(id), unresolved?List.of():parts(id, binding, artifact),
                    unresolved?new BindingIdentity(new SpeciesIdentity(List.of(),Optional.empty())):view.bindingIdentity(id)
                            .orElseGet(() -> new BindingIdentity(new SpeciesIdentity(List.of(), Optional.empty()))),
                    unresolved?List.of():view.partIdentities(id, ContainerView.of(id), artifact
                            && view.parts(id).orElse(List.of()).stream().noneMatch(ArtifactView::isArtifact)),evidence));
        }
        return new BindingSnapshotPayload(List.copyOf(entries));
    }

    private static List<String> parts(ResourceLocation id, Binding binding, boolean artifact) {
        List<String> parts = partsOf(id);
        if (!parts.isEmpty()) {
            return parts;
        }
        return List.of();
    }

    public static List<ResourceLocation> chosenParts(ResourceLocation id) {
        RecipeGraph.Edge best = null;
        double bestMass = -1.0;
        for (RecipeGraph.Edge edge : RecipeGraph.edgesOf(id)) {
            if (edge.selfReferential()) {
                continue;
            }
            if (edge.slots().size() < 2) {
                continue;
            }
            double mass = 0.0;
            for (RecipeGraph.Slot slot : edge.slots()) {
                double slotMass = 0.0;
                for (ResourceLocation option : slot.candidates()) {
                    slotMass = Math.max(slotMass, BindingSolver.resolve(option).mass());
                }
                mass += slotMass;
            }
            if (mass > bestMass) {
                bestMass = mass;
                best = edge;
            }
        }
        if (best == null) {
            return List.of();
        }
        Map<ResourceLocation, Double> weights = new LinkedHashMap<>();
        List<ElementCount> expected = CompositionStore.get(id);
        for (RecipeGraph.Slot slot : best.slots()) {
            ResourceLocation candidate = null;
            double bestScore = -1.0;
            for (ResourceLocation option : slot.candidates()) {
                Binding binding = BindingSolver.resolve(option);
                if (binding.opaque()) {
                    continue;
                }
                double overlap = 0.0;
                for (ElementCount count : CompositionStore.get(option)) {
                    for (ElementCount want : expected) {
                        if (want.elementIndex() == count.elementIndex()) {
                            overlap += count.count();
                            break;
                        }
                    }
                }
                double score = overlap * 1000.0 + binding.mass();
                if (score > bestScore) {
                    bestScore = score;
                    candidate = option;
                }
            }
            if (candidate != null) {
                weights.merge(candidate, Math.max(0.01, bestScore % 1000.0 + 0.01), Double::sum);
            }
        }
        List<Map.Entry<ResourceLocation, Double>> ranked = new ArrayList<>(weights.entrySet());
        ranked.sort((left, right) -> Double.compare(right.getValue(), left.getValue()));
        List<ResourceLocation> parts = new ArrayList<>();
        for (int i = 0; i < Math.min(3, ranked.size()); i++) {
            parts.add(ranked.get(i).getKey());
        }
        return List.copyOf(parts);
    }

    public static List<String> partsOf(ResourceLocation id) {
        ContainerView.Content content = ContainerView.of(id);
        if (content.present()) {
            String formula = BindingSolver.resolve(content.shellId()).formula();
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
            String formula = BindingSolver.resolve(candidate).formula();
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

    private static boolean consistent(ResourceLocation id, List<Map.Entry<ResourceLocation, Double>> parts) {
        List<ElementCount> expected = CompositionStore.get(id);
        if (expected.isEmpty()) {
            return false;
        }
        Map<Integer, Double> mixture = new TreeMap<>();
        for (Map.Entry<ResourceLocation, Double> part : parts) {
            List<ElementCount> counts = CompositionStore.get(part.getKey());
            if (counts.isEmpty()) {
                return false;
            }
            int atoms = 0;
            for (ElementCount count : counts) {
                atoms += count.count();
            }
            if (atoms <= 0) {
                return false;
            }
            for (ElementCount count : counts) {
                mixture.merge(count.elementIndex(), part.getValue() * count.count() / atoms, Double::sum);
            }
        }
        double total = 0.0;
        for (ElementCount count : expected) {
            total += mixture.getOrDefault(count.elementIndex(), 0.0);
        }
        if (total <= 0.0) {
            return false;
        }
        int expectedTop = expected.get(0).elementIndex();
        int expectedSecond = expected.size() > 1 ? expected.get(1).elementIndex() : expectedTop;
        for (ElementCount count : expected) {
            if (mixture.getOrDefault(count.elementIndex(), 0.0) <= 0.0) {
                return false;
            }
            if (count.count() > mixture.getOrDefault(expectedTop, 0.0) && count.elementIndex() != expectedTop) {
                expectedTop = count.elementIndex();
            }
        }
        int mixtureTop = mixture.entrySet().stream()
                .max(Comparator.comparingDouble(Map.Entry::getValue))
                .map(Map.Entry::getKey)
                .orElse(-1);
        return mixtureTop == expectedTop || mixtureTop == expectedSecond;
    }

    @Override
    public @NotNull Type<BindingSnapshotPayload> type() {
        return TYPE;
    }

    public record Entry(ResourceLocation id, String formula, int color, String pattern, String sound,
            String form, int phase, float mass, float volume, float melting, float boiling,
            boolean artifact, boolean massUnstable, List<String> parts,
            BindingIdentity identity, List<BindingPart> partIdentities, String materialEvidence) {
        public Entry {
            parts = List.copyOf(parts);
            partIdentities = List.copyOf(partIdentities);
            materialEvidence = Objects.requireNonNull(materialEvidence);
        }

        public Entry(ResourceLocation id, String formula, int color, String pattern, String sound,
                     String form, int phase, float mass, float volume, float melting, float boiling,
                     boolean artifact, boolean massUnstable, List<String> parts, BindingIdentity identity,
                     List<BindingPart> partIdentities) {
            this(id,formula,color,pattern,sound,form,phase,mass,volume,melting,boiling,artifact,massUnstable,
                    parts,identity,partIdentities,"");
        }

        public Entry(ResourceLocation id, String formula, int color, String pattern, String sound,
                     String form, int phase, float mass, float volume, float melting, float boiling,
                     boolean artifact, boolean massUnstable, List<String> parts, BindingIdentity identity) {
            this(id, formula, color, pattern, sound, form, phase, mass, volume, melting, boiling,
                    artifact, massUnstable, parts, identity, List.of());
        }

        public Entry(ResourceLocation id, String formula,
                int color, String pattern, String sound,
                String form, int phase, float mass, float volume,
                float melting, float boiling,
                boolean artifact, boolean massUnstable,
                List<String> parts, List<ElementCount> counts) {
            this(id, formula, color, pattern, sound, form, phase,
                    mass, volume, melting, boiling, artifact,
                    massUnstable, parts,
                    new BindingIdentity(
                            new SpeciesIdentity(counts, Optional.empty())));
        }

        public List<ElementCount> counts() {
            return identity.species().counts();
        }
    }
}
