package com.agsl.elesora.binding;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.compile.BindingSolver;
import com.agsl.elesora.binding.compile.MassAudit;
import com.agsl.elesora.binding.compile.MassLedger;
import com.agsl.elesora.binding.conversion.ConversionHolder;
import com.agsl.elesora.binding.conversion.ConversionSpec;
import com.agsl.elesora.binding.domain.food.FoodAudit;
import com.agsl.elesora.binding.domain.food.FoodSystem;
import com.agsl.elesora.binding.form.FormProjection;
import com.agsl.elesora.binding.query.Binding;
import com.agsl.elesora.binding.query.BindingView;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.source.SourceHolder;
import com.agsl.elesora.binding.view.ArtifactView;
import com.agsl.elesora.binding.view.ContainerView;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public final class BindingAudit {
    private static final int MAX_ELEMENTS = 3;

    private BindingAudit() {
    }

    static boolean isLimitedKind(Primitive.Kind kind) {
        return switch(kind) {
            case FORM, EXTRACT, SUBSTANCE -> true;
            default -> false;
        };
    }

    public static Report run(Path root) {
        FoodAudit.Report food = FoodAudit.audit(FoodSystem.observables(),
                FoodSystem.overrides(), GeneratedSources.edibleItems());
        Elesora.LOGGER.info(food.line());
        for (ResourceLocation missing : food.missing()) {
            Elesora.LOGGER.warn("food coverage: {} has no generated or override", missing);
        }
        BlockPropertiesHolder.Summary properties = BlockPropertiesHolder.summary();
        Elesora.LOGGER.info("binding properties: {} blocks (gravity={}, waterloggable={}, lowFriction={})",
                properties.blocks(), properties.gravity(), properties.waterloggable(), properties.lowFriction());
        Map<String, Integer> contributionTypes = new LinkedHashMap<>();
        for (ContributionSpec contribution : BindingRulesHolder.get().contributions()) {
            contributionTypes.merge(contribution.type(), 1, Integer::sum);
        }
        Elesora.LOGGER.info("binding contributions: {}", contributionTypes);
        List<String> acoustic = new ArrayList<>();
        List<String> electrical = new ArrayList<>();
        for (ResourceLocation id : BlockPropertiesHolder.all().keySet()) {
            double insulation = BindingSolver.acousticOf(id);
            if (insulation > 0.0) {
                acoustic.add(id.getPath() + "=" + insulation);
            }
            double signal = BindingSolver.electricalOf(id);
            if (signal > 0.0) {
                electrical.add(id.getPath() + "=" + signal);
            }
        }
        acoustic.sort(String::compareTo);
        electrical.sort(String::compareTo);
        Elesora.LOGGER.info("binding acoustic: {} blocks e.g. {}", acoustic.size(),
                acoustic.subList(0, Math.min(6, acoustic.size())));
        Elesora.LOGGER.info("binding electrical: {} blocks e.g. {}", electrical.size(),
                electrical.subList(0, Math.min(6, electrical.size())));
        Map<String, Integer> conversionKinds = new LinkedHashMap<>();
        int conversionRelations = 0;
        int conversionMissing = 0;
        List<String> conversionMissingSamples = new ArrayList<>();
        for (ConversionSpec conversion : ConversionHolder.all()) {
            conversionKinds.merge(conversion.kind(), 1, Integer::sum);
            for (ConversionSpec.Pair pair : conversion.pairs()) {
                conversionRelations++;
                if (resolvable(pair.from())) {
                    conversionMissing++;
                    conversionMissingSamples.add(conversion.id().getPath() + ":from:" + pair.from().display());
                }
                if (resolvable(pair.to())) {
                    conversionMissing++;
                    conversionMissingSamples.add(conversion.id().getPath() + ":to:" + pair.to().display());
                }
            }
        }
        Elesora.LOGGER.info("binding conversions: {} relations in {} groups, kinds={}, missing={} {}",
                conversionRelations, ConversionHolder.size(), conversionKinds, conversionMissing,
                conversionMissingSamples.stream().limit(6).toList());
        List<String> lines = new ArrayList<>();
        lines.add("id\tformula\telements\tphase\tmass\tledger\tedge\tforced\tcounts\tforcedCounts\tprimitive\tcomponent\tedges\tartifact\tparts\tunstable\tflags\tform");
        int items = 0;
        int opaque = 0;
        int longFormulas = 0;
        int emptyParts = 0;
        int unstableMass = 0;
        int multiYield = 0;
        int ledgerError = 0;
        int convention = 0;
        int unallocated = 0;
        int compositeLong = 0;
        int mismatch = 0;
        List<String> mismatchSamples = new ArrayList<>();
        int unsourcedCount = 0;
        List<String> ledgerSamples = new ArrayList<>();
        List<String> unsourcedSamples = new ArrayList<>();
        int formUnknown = 0;
        int formViolation = 0;
        List<String> formUnknownSamples = new ArrayList<>();
        List<String> formViolationSamples = new ArrayList<>();
        List<String> review = new ArrayList<>();
        review.add("id\tverdict\tformula\tmass\treason");
        int untagged = 0;
        Map<String, Integer> formulaCounts = new LinkedHashMap<>();
        List<String> worst = new ArrayList<>();
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            Binding binding = BindingSolver.resolve(id);
            if (BindingSolver.ignored(id) && binding.opaque()) {
                continue;
            }
            items++;
            if (binding.opaque()) {
                opaque++;
                continue;
            }
            FormProjection.Result form = FormProjection.of(id);
            if (form.unknown()) {
                formUnknown++;
                if (formUnknownSamples.size() < 12) {
                    formUnknownSamples.add(id.getPath());
                }
            }
            if (form.violation()) {
                formViolation++;
                if (formViolationSamples.size() < 12) {
                    formViolationSamples.add(id.getPath() + "=" + form.form());
                }
            }
            int elements = 0;
            for (var count : CompositionStore.get(id)) {
                if (count.count() > 0) {
                    elements++;
                }
            }
            Primitive.Kind primitiveKind = Primitive.of(id, MAX_ELEMENTS).kind();
            boolean composite = primitiveKind == Primitive.Kind.COMPOSITE
                    || primitiveKind == Primitive.Kind.CONTENT
                    || primitiveKind == Primitive.Kind.VARIANT
                    || primitiveKind == Primitive.Kind.STATE
                    || InheritedHolder.inherited(id);
            Set<Integer> partElements = BindingView.partsElements(id);
            Set<Integer> formulaElements = new HashSet<>();
            for (var count : CompositionStore.get(id)) {
                formulaElements.add(count.elementIndex());
            }
            boolean mismatchNow = !partElements.isEmpty() && !formulaElements.containsAll(partElements);
            if (mismatchNow) {
                mismatch++;
                if (mismatchSamples.size() < 12) {
                    mismatchSamples.add(id.getPath() + " " + binding.formula() + " vs "
                            + String.join(" | ", BindingView.partsOf(id, BindingAudit::formulaOf)));
                }
            }
            if (elements > MAX_ELEMENTS && !composite) {
                longFormulas++;
                if (worst.size() < 10) {
                    worst.add(id.getPath() + "=" + binding.formula());
                }
            }
            if (composite && elements > MAX_ELEMENTS) {
                compositeLong++;
            }
            boolean artifact = ArtifactView.isArtifact(id);
            List<String> parts = BindingView.partsOf(id, BindingAudit::formulaOf);
            boolean needsParts = artifact && parts.isEmpty() && multiKind(id);
            if (needsParts) {
                emptyParts++;
                if (worst.size() < 20) {
                    worst.add("noParts:" + id.getPath());
                }
            }
            boolean unstable = MassAudit.unstable(id);
            String edgeInfo = edgeInfo(id);
            String verdict = "ok";
            String reason = "";
            if (elements > MAX_ELEMENTS) {
                verdict = "long";
                reason = "elements=" + elements;
            } else if (needsParts) {
                verdict = "noParts";
            }
            boolean unsourced = !RecipeGraph.derived(id) && !ContainerView.of(id).present()
                    && BindingSolver.projectionFamilyOf(id) == null
                    && !Composites.applied(id)
                    && !Anchors.anchored(id)
                    && !SourceHolder.has(id)
                    && !LootSourceHolder.isWorldObtainable(id)
                    && !LootSourceHolder.isEntityDrop(id);
            String e = id.getPath() + " " + binding.formula()
                    + " m=" + String.format("%.2f", binding.mass());
            if (!MassAudit.massPathsAgree(id, binding)) {
                ledgerError++;
                verdict = "ledgerError";
                reason = "path-mismatch m=" + String.format("%.2f", binding.mass())
                        + " volume=" + String.format("%.2f", MassAudit.volumeMassOf(id));
                if (ledgerSamples.size() < 10) {
                    ledgerSamples.add(
                            e);
                }
            } else if (unstable) {
                unstableMass++;
                var residual = MassAudit.unallocated(id, binding);
                if (residual.isPresent()) {
                    unallocated++;
                    verdict = "unallocated";
                    var proof = residual.get();
                    reason = "base=" + proof.base() + " retained=" + proof.baseMass()
                            + " unallocated=" + proof.extraMass();
                } else if (yieldSpread(id, binding) > 0.25) {
                    multiYield++;
                    verdict = "multiYield";
                    reason = "yields[" + yieldPlan(id, binding) + "]";
                } else if (sameKindCycle(id)) {
                    convention++;
                    verdict = "convention";
                    reason = "unit-cycle";
                } else {
                    ledgerError++;
                    verdict = "ledgerError";
                    reason = edgeInfo;
                    if (ledgerSamples.size() < 10) {
                        ledgerSamples.add(e);
                    }
                }
            }
            if (unsourced && unsourcedSamples.size() < 12) {
                unsourcedSamples.add(id.getPath());
            }
            if (unsourced) {
                unsourcedCount++;
                if (verdict.equals("ok")) {
                    verdict = "unsourced";
                    reason = unsourcedReason(id);
                }
            }
            review.add(id + "\t" + verdict + "\t" + binding.formula() + "\t"
                    + String.format("%.2f", binding.mass()) + "\t" + reason);
            if (formulaCounts.merge(binding.formula(), 1, Integer::sum) == 1) {
                untagged++;
            }
            lines.add(String.join("\t",
                    id.toString(), binding.formula(), Integer.toString(elements),
                    binding.phase() == null ? "-" : binding.phase().name(),
                    String.format("%.2f", binding.mass()),
                    MassLedger.massOf(id) == null ? "-" : String.format("%.2f", MassLedger.massOf(id)),
                    edgeInfo,
                    Boolean.toString(CompositionSolver.forced(id) != null),
                    counts(CompositionStore.get(id)),
                    counts(CompositionSolver.forced(id)),
                    Primitive.of(id, 3).kind().name(),
                    componentInfo(id),
                    edgeList(id),
                    Boolean.toString(artifact),
                    String.join(" | ", parts),
                    Boolean.toString(unstable),
                    (elements > MAX_ELEMENTS && !composite ? "long " : "")
                            + (needsParts ? "noParts " : "")
                            + (unsourced ? "unsourced " : "")
                            + (mismatchNow ? "mismatch " : "")
                            + (form.unknown() ? "form_unknown " : "")
                            + (form.violation() ? "form_violation " : "")
                            + (verdict.equals("unallocated") ? "unallocated " : "")
                            + (unstable ? "mass" : ""),
                    form.form() == null ? "-" : form.form().toString()));
        }
        Elesora.LOGGER.info("binding unallocated auxiliary inputs: {} (bind_review.tsv)", unallocated);
        Elesora.LOGGER.info("binding mismatch: {} e.g. {}", mismatch,
                mismatchSamples.stream().limit(6).toList());
        Elesora.LOGGER.info("binding forms: unknown={} violation={} unknown e.g. {} violation e.g. {}",
                formUnknown, formViolation, formUnknownSamples, formViolationSamples);
        Path file = null;
        if (root != null) {
            try {
                Path dir = root.resolve("elesora");
                Files.createDirectories(dir);
                file = dir.resolve("bind_audit.tsv");
                Files.write(file, lines);
                Files.write(dir.resolve("bind_review.tsv"), review);
            } catch (IOException error) {
                file = null;
            }
        }
        return new Report(items, opaque, longFormulas, emptyParts, unstableMass,
                multiYield, convention, ledgerError, unsourcedCount, mismatch,
                formUnknown, formViolation,
                List.copyOf(worst), List.copyOf(ledgerSamples), List.copyOf(unsourcedSamples),
                List.copyOf(mismatchSamples), List.copyOf(formUnknownSamples),
                List.copyOf(formViolationSamples), file);
    }

    private static String formulaOf(ResourceLocation part) {
        return BindingSolver.resolve(part).formula();
    }

    private static boolean resolvable(ConversionSpec.Selector selector) {
        if (selector.tag()) {
            return false;
        }
        return !BuiltInRegistries.BLOCK.containsKey(selector.location())
                && !BuiltInRegistries.ITEM.containsKey(selector.location());
    }

    private static boolean sameKindCycle(ResourceLocation id) {
        for (RecipeGraph.Edge edge : RecipeGraph.edgesOf(id)) {
            for (RecipeGraph.Slot slot : edge.slots()) {
                for (ResourceLocation candidate : slot.candidates()) {
                    if (BindingSolver.resolve(candidate).opaque()) {
                        continue;
                    }
                    if (reaches(candidate, id, 3)) {
                        return true;
                    }
                    break;
                }
            }
        }
        return false;
    }

    private static boolean reaches(ResourceLocation from, ResourceLocation target, int depth) {
        if (depth <= 0) {
            return false;
        }
        for (RecipeGraph.Edge edge : RecipeGraph.edgesOf(from)) {
            for (RecipeGraph.Slot slot : edge.slots()) {
                for (ResourceLocation candidate : slot.candidates()) {
                    if (candidate.equals(target) || reaches(candidate, target, depth - 1)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static double yieldSpread(ResourceLocation id, Binding binding) {
        double low = Double.MAX_VALUE;
        double high = -Double.MAX_VALUE;
        for (RecipeGraph.Edge edge : RecipeGraph.edgesOf(id)) {
            if (edge.selfReferential()) {
                continue;
            }
            double input = 0.0;
            boolean complete = true;
            for (RecipeGraph.Slot slot : edge.slots()) {
                double best = 0.0;
                for (ResourceLocation candidate : slot.candidates()) {
                    Binding in = BindingSolver.resolve(candidate);
                    if (!in.opaque()) {
                        best = Math.max(best, in.mass());
                    }
                }
                if (best <= 0.0) {
                    complete = false;
                    break;
                }
                input += best;
            }
            if (!complete || input <= 0.0) {
                continue;
            }
            double ratio = binding.mass() * Math.max(1, edge.count()) / input;
            low = Math.min(low, ratio);
            high = Math.max(high, ratio);
        }
        if (low > high) {
            return 0.0;
        }
        return high - low;
    }

    private static String componentInfo(ResourceLocation id) {
        List<ResourceLocation> component = ComponentHolder.componentOf(id);
        StringBuilder builder = new StringBuilder().append(component.size());
        for (int i = 0; i < Math.min(3, component.size()); i++) {
            builder.append(i == 0 ? '[' : ',').append(component.get(i).getPath());
        }
        if (!component.isEmpty()) {
            builder.append(']');
        }
        return builder.toString();
    }

    private static String edgeList(ResourceLocation id) {
        StringBuilder builder = new StringBuilder();
        for (RecipeGraph.Edge edge : RecipeGraph.edgesOf(id)) {
            if (!builder.isEmpty()) {
                builder.append(' ');
            }
            builder.append(edge.type().replace("minecraft:", ""))
                    .append('x').append(edge.count())
                    .append('/').append(edge.slots().size())
                    .append(edge.secondary() ? "S:" + edge.witness() : "")
                    .append(edge.selfReferential() ? "R" : "");
        }
        return builder.isEmpty() ? "-" : builder.toString();
    }

    private static String counts(List<ElementCount> composition) {
        if (composition == null) {
            return "-";
        }
        StringBuilder builder = new StringBuilder();
        for (var count : composition) {
            if (!builder.isEmpty()) {
                builder.append(',');
            }
            builder.append(count.elementIndex()).append(':').append(count.count());
        }
        return builder.toString();
    }

    private static String edgeInfo(ResourceLocation id) {
        List<RecipeGraph.Edge> candidates = RecipeGraph.primaryEdges(id);
        if (candidates.isEmpty()) {
            candidates = RecipeGraph.edgesOf(id);
        }
        RecipeGraph.Edge best = null;
        double bestPerUnit = Double.MAX_VALUE;
        for (RecipeGraph.Edge edge : candidates) {
            if (edge.selfReferential()) {
                continue;
            }
            double total = 0.0;
            boolean complete = true;
            for (RecipeGraph.Slot slot : edge.slots()) {
                double sum = 0.0;
                int seen = 0;
                for (ResourceLocation candidate : slot.candidates()) {
                    double mass = BindingSolver.resolve(candidate).mass();
                    if (mass > 0.0) {
                        sum += mass;
                        seen++;
                    }
                }
                if (seen == 0) {
                    complete = false;
                    break;
                }
                total += sum / seen;
            }
            if (!complete || total <= 0.0) {
                continue;
            }
            double perUnit = total / Math.max(1, edge.count());
            if (perUnit < bestPerUnit) {
                bestPerUnit = perUnit;
                best = edge;
            }
        }
        if (best == null) {
            return "-";
        }
        return best.type().replace("minecraft:", "") + "x" + best.count()
                + "/" + best.slots().size() + "=" + String.format("%.2f", bestPerUnit);
    }

    private static String yieldPlan(ResourceLocation id, Binding binding) {
        List<String> parts = new ArrayList<>();
        for (RecipeGraph.Edge edge : RecipeGraph.edgesOf(id)) {
            if (edge.selfReferential()) {
                continue;
            }
            double input = 0.0;
            boolean complete = true;
            for (RecipeGraph.Slot slot : edge.slots()) {
                double sum = 0.0;
                int seen = 0;
                for (ResourceLocation candidate : slot.candidates()) {
                    Binding in = BindingSolver.resolve(candidate);
                    if (!in.opaque()) {
                        sum += in.mass();
                        seen++;
                    }
                }
                if (seen == 0) {
                    complete = false;
                    break;
                }
                input += sum / seen;
            }
            if (!complete || input <= 0.0) {
                continue;
            }
            double ratio = binding.mass() * Math.max(1, edge.count()) / input;
            parts.add(edge.type().replace("minecraft:", "") + "x" + edge.count()
                    + " r=" + String.format("%.2f", ratio));
        }
        return String.join(", ", parts);
    }

    private static String unsourcedReason(ResourceLocation id) {
        if (SourceHolder.has(id)) {
            return "declared-source:" + SourceHolder.originOf(id);
        }
        if (Anchors.anchored(id)) {
            return "datapack-source:" + Anchors.originOf(id);
        }
        if (Composites.applied(id)) {
            return "composite-of-host";
        }
        Item item = BuiltInRegistries.ITEM.get(id);
        if (Block.byItem(item) != Blocks.AIR) {
            return "natural-block-no-drop";
        }
        return "no-source-indexed";
    }

    private static boolean multiKind(ResourceLocation id) {
        for (RecipeGraph.Edge edge : RecipeGraph.edgesOf(id)) {
            if (edge.selfReferential()) {
                continue;
            }
            Set<String> kinds = new HashSet<>();
            for (RecipeGraph.Slot slot : edge.slots()) {
                for (ResourceLocation candidate : slot.candidates()) {
                    if (BindingSolver.resolve(candidate).opaque()) {
                        continue;
                    }
                    kinds.add(MaterialIdentity.of(candidate));
                    break;
                }
                if (kinds.size() > 1) {
                    return true;
                }
            }
        }
        return false;
    }

    public record Report(int items, int opaque, int longFormulas, int emptyParts, int unstableMass,
                         int multiYield, int convention, int ledgerError, int unsourced,
                         int mismatch, int formUnknown, int formViolation,
                         List<String> worst, List<String> ledgerSamples,
                         List<String> unsourcedSamples, List<String> mismatchSamples,
                         List<String> formUnknownSamples, List<String> formViolationSamples,
                         Path file) {
    }
}
