package com.agsl.elesora.binding;

import com.agsl.elesora.binding.compile.BindingSolver;
import com.agsl.elesora.binding.compile.ReplicaCompile;
import com.agsl.elesora.binding.compile.ArmorMatrix;
import com.agsl.elesora.binding.compile.MassAudit;
import com.agsl.elesora.binding.compile.TraitCompile;
import com.agsl.elesora.binding.domain.ColorRules;
import com.agsl.elesora.binding.domain.Domains;
import com.agsl.elesora.binding.domain.ViewKeys;
import com.agsl.elesora.binding.form.FormProjection;
import com.agsl.elesora.materialize.form.BindingFormCalibration;
import com.agsl.elesora.binding.query.Binding;
import com.agsl.elesora.binding.query.BindingPart;
import com.agsl.elesora.binding.view.ArtifactView;
import com.agsl.elesora.binding.query.BindingView;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.view.ContainerContentSpec;
import com.agsl.elesora.binding.view.ContainerView;
import com.agsl.elesora.binding.view.OreView;
import com.agsl.elesora.binding.trait.TraitMath;
import com.agsl.elesora.binding.trait.TraitRules;
import com.agsl.elesora.binding.trait.TraitRuleSpec;
import com.agsl.elesora.binding.trait.TraitSet;
import com.mojang.serialization.JsonOps;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public final class BindingDump {
    private BindingDump() {
    }

    public static Report write(MinecraftServer server, Path directory) {
        var ores = OreView.oreIds(server);
        Map<ResourceLocation, String> tabs = creativeTabs(server);
        var view = BindingView.capture();
        var traitInputs = new TreeMap<ResourceLocation, TraitSet>();
        view.allBindingIdentities().forEach((id, identity) -> traitInputs.put(id, identity.traits()));
        var traitRules = TraitRules.all();
        List<String> rows = new ArrayList<>();
        rows.add(
                "tab\tid\tformula\telements\tmass\tphase\tprimitive\troot\tedge\tslots\tparts\tflags\tcolor\tpattern\tsound\tresistance\tvolume\tstructure\tform\treason\ttraits\ttrait_issues\tpart_identities");
        int opaque = 0;
        int unknown = 0;
        int mismatch = 0;
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            Binding binding = BindingSolver.resolve(id);
            String tab = tabs.getOrDefault(id, "(none)");
            var status = BindingAudit.statusOf(id, binding);
            if (status != BindingAudit.Status.RESOLVED) {
                boolean ignored = status == BindingAudit.Status.OPAQUE;
                if (ignored) {
                    opaque++;
                } else {
                    unknown++;
                }
                var unresolved = unresolvedRow(tab,id,status,ignored?"tag":BindingAudit.unknownReason(id,server));
                var content = ContainerView.of(id);
                if (!ignored && ContainerContentSpec.uncharacterized(content) && content.shellId()!=null) {
                    var columns=unresolved.split("\t",-1);
                    columns[10]="shell "+content.shellId()+" | content "+content.content()+" (uncharacterized)";
                    columns[columns.length-1]=BindingPart.LIST_CODEC.encodeStart(JsonOps.INSTANCE,
                            view.partIdentities(id,content,false)).getOrThrow().toString();
                    unresolved=String.join("\t",columns);
                }
                rows.add(unresolved);
                continue;
            }
            var check = BindingAudit.elementAudit(id, ores);
            List<ElementCount> counts = CompositionStore.get(id);
            Set<Integer> formulaElements = new HashSet<>();
            for (var count : counts) {
                formulaElements.add(count.elementIndex());
            }
            Set<Integer> partElements = BindingView.partsElements(id);
            boolean bad = !partElements.isEmpty() && !formulaElements.containsAll(partElements);
            if (bad) {
                mismatch++;
            }
            String primitive = check.kind().name();
            ResourceLocation root = RootHolder.rootOf(id);
            String edge = RecipeGraph.edgesOf(id).isEmpty() ? "-"
                    : RecipeGraph.edgesOf(id).getFirst().type();
            int slots = RecipeGraph.edgesOf(id).stream()
                    .filter(candidate -> !candidate.selfReferential())
                    .mapToInt(candidate -> candidate.slots().size())
                    .max().orElse(0);
            String parts = String.join(" | ", BindingView.partsOf(id, BindingDump::formulaOf));
            boolean contentBad = contentPartsMismatch(id);
            var yields = MassAudit.yields(id, binding);
            double band = MassAudit.conservedBand(id);
            String flags = (bad ? "mismatch " : "") + (contentBad ? "content_parts " : "")
                    + (check.tooLong() ? "long " : "")
                    + (yields.stream().anyMatch(y -> y.gain(band)) ? "gain " : "")
                    + (MassAudit.eligibleEdges(id) > yields.size() ? "mass_unverified " : "");
            rows.add(tab + "\t" + id + "\t" + binding.formula() + "\t" + check.elements() + "\t"
                    + Double.toString(binding.mass()) + "\t"
                    + (binding.phase() == null ? "-" : binding.phase().name()) + "\t"
                    + primitive + "\t"
                    + (root == null ? "-" : root.toString()) + "\t" + edge + "\t" + slots + "\t"
                    + parts + "\t" + flags.trim() + "\t"
                    + (ColorRules.colorOf(id) < 0 ? "-"
                            : String.format("#%06X", ColorRules.colorOf(id)))
                    + "\t" + ViewKeys.patternOf(id, BuiltInRegistries.ITEM.get(id).getDefaultInstance())
                    + "\t" + ViewKeys.soundOf(id, BuiltInRegistries.ITEM.get(id).getDefaultInstance())
                    + "\t" + Domains.resistanceOf(id)
                    + "\t" + Double.toString(VolumeModel.volumeOf(id))
                    + "\t" + (StructureSpec.Holder.match(id) == null
                            ? "-"
                            : StructureSpec.Holder.match(id).name())
                    + "\t" + formOf(id) + "\t\t"
                    + traitJson(traitInputs.getOrDefault(id, TraitSet.EMPTY)) + "\t"
                    + traitIssues(id, traitInputs, traitRules) + "\t"
                    + BindingPart.LIST_CODEC.encodeStart(JsonOps.INSTANCE, view.partIdentities(id, ContainerView.of(id),
                            ArtifactView.isArtifact(id) && view.parts(id).orElse(List.of()).stream()
                                    .noneMatch(ArtifactView::isArtifact))).getOrThrow());
        }
        Path file = directory.resolve("elesora").resolve("bind_dump.tsv");
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, rows);
            OreView.writeFrozenObservations(server, file.getParent());
            BindingFormCalibration.writeAudit(server,file.getParent());
            ReplicaCompile.writeAudit(file.getParent());
            ArmorMatrix.writeAudit(file.getParent());
            MaterialEvidenceAudit.write(server,file.getParent(),ores);
        } catch (IOException error) {
            throw new RuntimeException(error);
        }
        return new Report(rows.size() - 1, new LinkedHashSet<>(tabs.values()).size(),
                opaque, mismatch, unknown, file);
    }

    static String unresolvedRow(String tab, ResourceLocation id, BindingAudit.Status status, String reason) {
        return String.join("\t", tab, id.toString(), "", "0", "0", "-", status.name(),
                "-", "-", "0", "", status.name().toLowerCase(Locale.ROOT), "-", "", "",
                "0.00", "0.0", "-", "-", reason, "{}", "", "[]");
    }

    static String traitJson(TraitSet traits) {
        return TraitSet.CODEC.encodeStart(JsonOps.INSTANCE, traits).getOrThrow().toString();
    }

    private static String traitIssues(ResourceLocation id, Map<ResourceLocation, TraitSet> inputs,
                                      Map<ResourceLocation, TraitRuleSpec> rules) {
        var current = inputs.getOrDefault(id, TraitSet.EMPTY);
        var result = TraitCompile.evaluate(id, inputs, rules);
        var declared = TraitRules.resolve(id);
        var issues = new TreeMap<>(result.issues());
        issues.putAll(declared.issues());
        result.traits().values().forEach((key, value) -> {
            if (!current.values().containsKey(key)) {
                issues.putIfAbsent(key, TraitMath.Issue.UNPROPAGATED);
            }
        });
        declared.traits().values().forEach((key, value) -> {
            var actual = current.values().get(key);
            if (actual == null) {
                issues.putIfAbsent(key, TraitMath.Issue.UNPROPAGATED);
            } else if (!value.equals(actual)) {
                issues.putIfAbsent(key, TraitMath.Issue.INCOMPATIBLE);
            }
        });
        var labels = new StringJoiner(";");
        issues.forEach((key, issue) -> labels.add(key + "=" + issue.name().toLowerCase(Locale.ROOT)));
        return labels.toString();
    }

    private static String formulaOf(ResourceLocation part) {
        return BindingSolver.resolve(part).formula();
    }

    private static String formOf(ResourceLocation id) {
        FormProjection.Result result = FormProjection.of(id);
        return result.form() == null ? "-" : result.form().toString();
    }

    private static boolean contentPartsMismatch(ResourceLocation id) {
        ContainerView.Content content = ContainerView.of(id);
        if (!content.present() || content.shellId() == null) {
            return false;
        }
        var table = ElementTableHolder.get();
        var shell = CompositionStore.get(content.shellId());
        var contentComposition = ContainerContentSpec
                .resolve(table, id, content, CompositionStore::get);
        if (contentComposition.isEmpty()) {
            return false;
        }
        var expected = ContainerContentSpec.combinePortioned(shell, contentComposition.get(), content.portions());
        var stored = CompositionStore.get(id);
        return !sameComposition(expected, stored);
    }

    static boolean sameComposition(List<ElementCount> first, List<ElementCount> second) {
        return variantCounts(first).equals(variantCounts(second));
    }

    private static Map<ElementVariantKey, Long> variantCounts(List<ElementCount> counts) {
        Map<ElementVariantKey, Long> result = new TreeMap<>();
        for (ElementCount count : counts) {
            result.merge(ElementVariantKey.of(count), (long) count.count(), Long::sum);
        }
        return result;
    }

    public static Map<String, Integer> summary(Path file) {
        Map<String, Integer> counts = new TreeMap<>();
        try {
            List<String> lines = Files.readAllLines(file);
            for (int i = 1; i < lines.size(); i++) {
                String tab = lines.get(i).split("\t", 2)[0];
                counts.merge(tab, 1, Integer::sum);
            }
        } catch (IOException ignored) {
            return counts;
        }
        return counts;
    }

    private static Map<ResourceLocation, String> creativeTabs(MinecraftServer server) {
        Map<ResourceLocation, String> tabs = new LinkedHashMap<>();
        CreativeModeTab.ItemDisplayParameters parameters = new CreativeModeTab.ItemDisplayParameters(
                FeatureFlags.VANILLA_SET, true, server.registryAccess());
        for (CreativeModeTab tab : BuiltInRegistries.CREATIVE_MODE_TAB) {
            tab.buildContents(parameters);
            ResourceLocation tabId = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
            String label = tabId == null ? "(unknown)" : tabId.getPath();
            for (ItemStack stack : tab.getDisplayItems()) {
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
                tabs.putIfAbsent(id, label);
            }
        }
        return tabs;
    }

    public record Report(int items, int tabs, int opaque, int mismatch, int unknown, Path file) {
    }
}
