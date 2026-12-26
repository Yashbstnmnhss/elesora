package com.agsl.elesora.binding;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.biology.Biomass;
import com.agsl.elesora.binding.compile.BindingSolver;
import com.agsl.elesora.binding.compile.MassAudit;
import com.agsl.elesora.binding.compile.MassLedger;
import com.agsl.elesora.binding.compile.MassReferenceAudit;
import com.agsl.elesora.binding.compile.RecipeSupportAudit;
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
import com.agsl.elesora.binding.view.ContainerContentSpec;
import com.agsl.elesora.binding.view.OreView;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public final class BindingAudit {
    private static final int MAX_ELEMENTS = 3;
    private static final net.minecraft.tags.TagKey<Item> INSTANCE_ONLY = net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.ITEM, ResourceLocation.parse("elesora:binding_instance_only"));

    private BindingAudit() {
    }

    enum Status {
        RESOLVED,
        OPAQUE,
        UNKNOWN
    }

    static Status statusOf(ResourceLocation id, Binding binding) {
        if (BindingSolver.ignoredByTag(id)) {
            return Status.OPAQUE;
        }
        return statusOf(false, binding.opaque(), !binding.opaque() && hasSourceEvidence(id));
    }

    static Status statusOf(boolean explicitlyIgnored, boolean unresolved, boolean evidence) {
        if (explicitlyIgnored) {
            return Status.OPAQUE;
        }
        return unresolved || !evidence ? Status.UNKNOWN : Status.RESOLVED;
    }

    static boolean hasSourceEvidence(ResourceLocation id) {
        var biomass = Biomass.generated(id);
        return RecipeGraph.derived(id)
                || ContainerView.of(id).present()
                || BindingSolver.projectionFamilyOf(id) != null
                || Composites.applied(id)
                || Anchors.anchored(id)
                || BindingRulesHolder.get().items().containsKey(id)
                || SourceHolder.has(id)
                || LootSourceHolder.isWorldObtainable(id)
                || LootSourceHolder.isEntityDrop(id)
                || SubstanceGroups.physicalSource(id) != null
                || SubstanceGroups.chemicalBase(id) != null
                || ReactionHolder.byProduct(id) != null
                || (biomass != null && biomass.resolved());
    }

    static boolean featureAcquisitionDisabled(ResourceLocation id,MinecraftServer server) {
        if(!BuiltInRegistries.ITEM.containsKey(id)) return false;
        var item=BuiltInRegistries.ITEM.get(id);
        var features=server.overworld().enabledFeatures();
        return !item.isEnabled(features) || item instanceof net.minecraft.world.item.BundleItem
                && !features.contains(net.minecraft.world.flag.FeatureFlags.BUNDLE);
    }

    static String unknownReason(ResourceLocation id,MinecraftServer server) {
        return featureAcquisitionDisabled(id,server)?"feature-disabled":unknownReason(id);
    }

    static String unknownReason(ResourceLocation id) {
        if (ContainerContentSpec.uncharacterized(ContainerView.of(id))) return "uncharacterized-container-payload";
        if (instanceOnly(id)) return "instance-component-identity";
        if (RecipeGraph.dynamicRecipes().stream().anyMatch(recipe -> id.equals(recipe.advertised()))) return "dynamic-recipe-output";
        String ignored = BindingSolver.ignoredReason(id);
        if ("unobtainable".equals(ignored)) {
            return "acquisition-not-indexed";
        }
        if (!ignored.isEmpty()) {
            return ignored;
        }
        return hasSourceEvidence(id) ? "unresolved-evidence" : unsourcedReason(id);
    }

    static boolean instanceOnly(ResourceLocation id) {
        return BuiltInRegistries.ITEM.containsKey(id) && BuiltInRegistries.ITEM.get(id).getDefaultInstance().is(INSTANCE_ONLY);
    }

    record ElementAudit(Primitive.Kind kind, int elements, int limit, boolean exemptMixture) {
        boolean tooLong() {
            return exceedsElementLimit(kind, elements, limit, exemptMixture);
        }
    }

    static ElementAudit elementAudit(ResourceLocation id, Set<ResourceLocation> ores) {
        var choice = Primitive.of(id, MAX_ELEMENTS);
        var kind = ContainerView.of(id).present()
                ? Primitive.Kind.CONTENT
                : choice.kind();
        return new ElementAudit(kind, elementKinds(CompositionStore.get(id)), Primitive.capOf(choice, id, MAX_ELEMENTS),
                ores.contains(id) || AlloyHolder.byResult(id) != null);
    }

    static boolean isLimitedKind(Primitive.Kind kind) {
        return switch (kind) {
            case FORM, EXTRACT, SUBSTANCE -> true;
            default -> false;
        };
    }

    static boolean exceedsElementLimit(Primitive.Kind kind, int elements, int limit, boolean ore) {
        return isLimitedKind(kind) && !ore && elements > limit;
    }

    static int elementKinds(List<ElementCount> counts) {
        return ((int) counts.stream().filter(i -> i.count() > 0).map(ElementCount::elementIndex).distinct().count());
    }

    public static Report run(MinecraftServer server, Path root) {
        var snapshot=com.agsl.elesora.binding.query.BindingSavedData.get(server.overworld());
        var materialEvidenceById=MaterialEvidenceAudit.snapshot(server);
        if (root != null) {
            RecipeSupportAudit.write(root);
            MassReferenceAudit.write(server, root);
        }
        Set<ResourceLocation> ores = OreView.oreIds(server);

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
        lines.add(
                "id\tformula\telements\tphase\tmass\tledger\tedge\tforced\tcounts\tforcedCounts\tprimitive\tcomponent\tedges\tartifact\tparts\tunstable\tflags\tform\tvariant_counts");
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
        int unknown = 0;
        Map<String, Integer> formulaCounts = new LinkedHashMap<>();
        List<String> worst = new ArrayList<>();
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            Binding binding = BindingSolver.resolve(id);
            var status = statusOf(id, binding);

            if (status == Status.OPAQUE) {
                opaque++;
                continue;
            }
            items++;

            if (status == Status.UNKNOWN) {
                unknown++;
                String why = unknownReason(id,server);
                if (!hasSourceEvidence(id)) {
                    unsourcedCount++;
                    if (unsourcedSamples.size() < 12) {
                        unsourcedSamples.add(id.getPath());
                    }
                }
                review.add(id + "\tunknown\t\t0\t" + why);
                lines.add(String.join("\t", id.toString(), "", "0", "-",
                        "0", "-", "-", "false", "", "", "UNKNOWN", "", "",
                        "false", "", "false", "unknown", "-", ""));
                continue;
            }

            var diagnostic=snapshot.compileDiagnostic(id).orElse(null);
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

            var check = elementAudit(id, ores);
            int elements = check.elements();
            var primitiveKind = check.kind();
            var tooLong = check.tooLong();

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
            if (tooLong) {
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

            var yields = MassAudit.yields(id, binding);
            double band = MassAudit.conservedBand(id);
            var gain = yields.stream().anyMatch(y -> y.gain(band));
            var loss = yields.stream().anyMatch(y -> y.loss(band));
            var possibleGain = yields.stream().anyMatch(y -> !y.gain(band) && y.maxRatio() > 1.0 + band);
            var varied = yieldSpread(yields) > MassAudit.tolerance(id);
            var residual = MassAudit.unallocated(id, binding);
            var cycle = (loss || varied) && sameKindCycle(id);

            if (unstable)
                unstableMass++;
            if (varied)
                multiYield++;
            if (residual.isPresent())
                unallocated++;
            if (cycle)
                convention++;

            String edgeInfo = edgeInfo(id);
            String verdict = "ok";
            String reason = "";
            if (tooLong) {
                verdict = "long";
                reason = "elements=" + elements;
            } else if (needsParts) {
                verdict = "noParts";
            }
            boolean massUnverified = MassAudit.eligibleEdges(id) > yields.size();
            String e = id.getPath() + " " + binding.formula()
                    + " m=" + String.format("%.2f", binding.mass());
            if (!Double.isFinite(binding.mass()) || binding.mass() <= 0.0) {
                ledgerError++;
                verdict = "mass_invalid";
                reason = "mass=" + binding.mass();
            } else if (!MassAudit.massPathsAgree(id, binding)) {
                ledgerError++;
                verdict = "ledgerError";
                reason = "path-mismatch m=" + String.format("%.2f", binding.mass())
                        + " volume=" + String.format("%.2f", MassAudit.volumeMassOf(id));
                if (ledgerSamples.size() < 10) {
                    ledgerSamples.add(
                            e);
                }
            } else if (gain) {
                ledgerError++;
                verdict = "gain";
                reason = "yields[" + yieldPlan(yields) + "]";
                if (ledgerSamples.size() < 10) {
                    ledgerSamples.add(e);
                }
            }
            List<String> notes = new ArrayList<>();
            if (loss)
                notes.add("loss");
            if (varied)
                notes.add("multiYield");
            if (possibleGain)
                notes.add("possible_gain");
            if (massUnverified)
                notes.add("mass_unverified");
            if (cycle)
                notes.add("convention");
            if (residual.isPresent()) {
                var proof = residual.get();
                notes.add("unallocated=" + proof.extraMass());
            }
            if (!notes.isEmpty()) {
                notes.add("yields[" + yieldPlan(yields) + "]");
                reason += (reason.isEmpty() ? "" : "; ")
                        + String.join("; ", notes);
            }
            var materialEvidence=materialEvidenceById.get(id).support();
            if ("ok".equals(verdict) && materialEvidence==MaterialEvidenceAudit.Support.ACQUISITION_ONLY) {
                verdict="provisional";
                reason+=(reason.isEmpty()?"":"; ")+"acquisition-only; formula not materially constrained";
            } else if ("ok".equals(verdict) && materialEvidence==MaterialEvidenceAudit.Support.PROVISIONAL_DEPENDENCY) {
                verdict="provisional";
                reason+=(reason.isEmpty()?"":"; ")+"recipe dependence on uncharacterized material";
            } else if ("ok".equals(verdict) && MaterialEvidenceAudit.functionalModel(materialEvidence)) {
                verdict="modeled";
                reason+=(reason.isEmpty()?"":"; ")+"declared game-world functional material model";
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
                    diagnostic==null?"UNKNOWN_ARCHIVED":Boolean.toString(diagnostic.forced()),
                    counts(CompositionStore.get(id)),
                    diagnostic==null?"UNKNOWN_ARCHIVED":counts(diagnostic.forced()?diagnostic.forcedCounts():null),
                    primitiveKind.name(),
                    diagnostic==null?"UNKNOWN_ARCHIVED":componentInfo(diagnostic.component()),
                    edgeList(id),
                    Boolean.toString(artifact),
                    String.join(" | ", parts),
                    Boolean.toString(unstable),
                    (tooLong ? "long " : "")
                            + (needsParts ? "noParts " : "")
                            + (mismatchNow ? "mismatch " : "")
                            + (form.unknown() ? "form_unknown " : "")
                            + (form.violation() ? "form_violation " : "")
                            + (residual.isPresent() ? "unallocated " : "")
                            + (unstable ? "mass " : "")
                            + (loss ? "loss " : "")
                            + (varied ? "multiYield " : "")
                            + (possibleGain ? "possible_gain " : "")
                            + (massUnverified ? "mass_unverified " : "")
                            + (gain ? "gain " : "")
                            + (cycle ? "convention " : ""),
                    form.form() == null ? "-" : form.form().toString(),
                    variantCounts(CompositionStore.get(id))));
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
                multiYield, convention, ledgerError, unsourcedCount, unknown, mismatch,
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

    private static double yieldSpread(List<MassAudit.Yield> yields) {
        if (yields.size() < 2)
            return 0.0;
        double low = yields.stream()
                .mapToDouble(MassAudit.Yield::maxRatio)
                .min().orElse(0.0);
        double high = yields.stream()
                .mapToDouble(MassAudit.Yield::minRatio)
                .max().orElse(0.0);
        return Math.max(0.0, high - low);
    }

    private static String componentInfo(List<ResourceLocation> component) {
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

    private static String variantCounts(List<ElementCount> composition) {
        return String.join(",", composition.stream().map(count -> count.elementIndex() + ":"
                + count.variantId() + ":" + count.count()).toList());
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

    private static String yieldPlan(List<MassAudit.Yield> yields) {
        List<String> parts = new ArrayList<>();
        for (var y : yields) {
            parts.add(String.format(Locale.ROOT,
                    "%sx%d r=%.2f~%.2f",
                    y.edge().type(), y.edge().count(),
                    y.minRatio(), y.maxRatio()));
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
            int multiYield, int convention, int ledgerError, int unsourced, int unknown,
            int mismatch, int formUnknown, int formViolation,
            List<String> worst, List<String> ledgerSamples,
            List<String> unsourcedSamples, List<String> mismatchSamples,
            List<String> formUnknownSamples, List<String> formViolationSamples,
            Path file) {
    }
}
