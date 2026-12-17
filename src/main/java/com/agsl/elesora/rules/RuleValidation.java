package com.agsl.elesora.rules;

import com.agsl.elesora.binding.BindingRules;
import com.agsl.elesora.binding.BiologyRules;
import com.agsl.elesora.binding.StorageRelations;
import com.agsl.elesora.binding.StorageSpec;
import com.agsl.elesora.binding.biology.BiologyAudit;
import com.agsl.elesora.binding.domain.food.FoodAudit;
import com.agsl.elesora.container.ContainerRules;
import com.agsl.elesora.materialize.liquid.ReservoirRules;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;

public final class RuleValidation {
    private RuleValidation() {
    }

    public enum Kind {
        DECODE, MISSING_REFERENCE, CYCLE, DUPLICATE_KEY, ILLEGAL_UNIT, NON_FINITE,
        TAG_NOT_READY, EMPTY_MATCH, OTHER
    }

    public record Diagnostic(Kind kind, String resource, String field, String target,
                             List<String> chain, String message) {
        public Diagnostic {
            chain = List.copyOf(chain);
        }

        public String line() {
            return resource + " | field=" + field + " | target=" + target
                    + " | chain=" + String.join(" -> ", chain) + " | " + message;
        }

        @Override
        public String toString() {
            return line();
        }
    }

    public static List<Diagnostic> storage(String resource, List<StorageSpec> specs) {
        List<Diagnostic> result = new ArrayList<>();
        for (String error : StorageRelations.validate(specs)) {
            Diagnostic diagnostic = diagnostic(resource, error);
            if ("storage relation forms a cycle".equals(error)) {
                List<String> chain = new ArrayList<>();
                chain.add(resource);
                for (StorageSpec spec : specs) {
                    chain.add(spec.block() + " -> " + spec.ingot());
                }
                diagnostic = new Diagnostic(diagnostic.kind(), resource, diagnostic.field(),
                        specs.isEmpty() ? "storage relation" : specs.get(0).block().toString(),
                        chain, diagnostic.message());
            }
            result.add(diagnostic);
        }
        return List.copyOf(result);
    }

    public static List<Diagnostic> containers(String resource, ContainerRules rules) {
        return diagnostics(resource, rules.validate());
    }

    public static List<Diagnostic> binding(String resource, BindingRules rules) {
        return diagnostics(resource, rules.validate());
    }

    public static List<Diagnostic> biology(String resource, BiologyRules rules) {
        return diagnostics(resource, BiologyAudit.audit(rules));
    }

    public static List<Diagnostic> reservoir(String resource, ReservoirRules rules) {
        return diagnostics(resource, ReservoirRules.warnings(rules));
    }

    public static List<Diagnostic> warnings(String resource, Collection<String> messages) {
        return diagnostics(resource, messages);
    }

    public static List<Diagnostic> food(String resource, FoodAudit.Report report) {
        List<Diagnostic> result = new ArrayList<>();
        for (ResourceLocation id : report.missing()) {
            result.add(new Diagnostic(Kind.EMPTY_MATCH, resource, "food", id.toString(),
                    List.of(resource, "food=" + id), id + " has no generated or override"));
        }
        return List.copyOf(result);
    }

    public static List<Diagnostic> stages(String resource, List<String> order, Predicate<String> known) {
        List<Diagnostic> result = new ArrayList<>();
        for (String stage : order) {
            if (!known.test(stage)) {
                result.add(new Diagnostic(Kind.MISSING_REFERENCE, resource, "stage", stage,
                        List.of(resource, "stage=" + stage), "binding stage: unknown " + stage));
            }
        }
        return List.copyOf(result);
    }

    public static Diagnostic decode(String resource, DataResult<?> result) {
        String message = result.error().map(error -> error.message()).orElse("decode failed");
        Diagnostic base = diagnostic(resource, message);
        return new Diagnostic(Kind.DECODE, base.resource(), base.field(), base.target(),
                base.chain(), base.message());
    }

    public enum Decision {
        PUBLISH, REJECT_KEEP_OLD, REJECT_FAIL_FIRST
    }

    public record Partition(List<Diagnostic> fatal, List<Diagnostic> warnings) {
        public Partition {
            fatal = List.copyOf(fatal);
            warnings = List.copyOf(warnings);
        }
    }

    public static boolean fatal(Diagnostic diagnostic) {
        if (diagnostic == null) {
            return false;
        }
        Kind kind = diagnostic.kind();
        if (kind == Kind.TAG_NOT_READY || kind == Kind.EMPTY_MATCH) {
            return false;
        }
        if (kind == Kind.DECODE || kind == Kind.MISSING_REFERENCE || kind == Kind.CYCLE
                || kind == Kind.DUPLICATE_KEY || kind == Kind.NON_FINITE || kind == Kind.ILLEGAL_UNIT) {
            return true;
        }
        String message = diagnostic.message();
        return message.contains("mode must be")
                || message.contains("conductance must be >= 0")
                || message.contains("negative environment count")
                || message.contains("needs tag, blocks or state")
                || message.contains("is empty");
    }

    public static Partition partition(Collection<Diagnostic> diagnostics) {
        List<Diagnostic> fatal = new ArrayList<>();
        List<Diagnostic> warnings = new ArrayList<>();
        for (Diagnostic diagnostic : diagnostics) {
            if (fatal(diagnostic)) {
                fatal.add(diagnostic);
            } else {
                warnings.add(diagnostic);
            }
        }
        return new Partition(fatal, warnings);
    }

    public static Decision decision(boolean generationPublished, Collection<Diagnostic> diagnostics) {
        if (partition(diagnostics).fatal().isEmpty()) {
            return Decision.PUBLISH;
        }
        return generationPublished ? Decision.REJECT_KEEP_OLD : Decision.REJECT_FAIL_FIRST;
    }

    public static String rejectionMessage(Collection<Diagnostic> diagnostics) {
        StringBuilder message = new StringBuilder();
        for (Diagnostic diagnostic : partition(diagnostics).fatal()) {
            if (!message.isEmpty()) {
                message.append("; ");
            }
            message.append(diagnostic.line());
        }
        return message.toString();
    }

    private static List<Diagnostic> diagnostics(String resource, Collection<String> messages) {
        List<Diagnostic> result = new ArrayList<>();
        for (String message : messages) {
            result.add(diagnostic(resource, message));
        }
        return List.copyOf(result);
    }

    private static Diagnostic diagnostic(String resource, String message) {
        Kind kind = Kind.OTHER;
        String field = "";
        String target = "";
        List<String> chain = new ArrayList<>();
        chain.add(resource);
        String tail = message;
        if (message.startsWith("duplicate storage block ")) {
            kind = Kind.DUPLICATE_KEY;
            field = "block";
            target = after(message, "duplicate storage block ");
        } else if (message.startsWith("storage block and ingot are the same ")) {
            kind = Kind.CYCLE;
            field = "ingot";
            target = after(message, "storage block and ingot are the same ");
        } else if (message.equals("storage relation forms a cycle")) {
            kind = Kind.CYCLE;
            field = "ingot";
            target = "";
        } else if (message.startsWith("duplicate organ id: ")) {
            kind = Kind.DUPLICATE_KEY;
            field = "id";
            target = after(message, "duplicate organ id: ");
        } else if (message.startsWith("duplicate food override ")) {
            kind = Kind.DUPLICATE_KEY;
            field = "id";
            target = after(message, "duplicate food override ");
        } else if (message.startsWith("organ without element tag: ")) {
            kind = Kind.TAG_NOT_READY;
            field = "element_tag";
            target = after(message, "organ without element tag: ");
        } else if (message.contains("uses unknown modifier: ")) {
            kind = Kind.MISSING_REFERENCE;
            field = "modifiers";
            target = after(message, "uses unknown modifier: ");
            chain.add(sourceOf(message, " uses unknown modifier"));
        } else if (message.contains("uses unknown role: ")) {
            kind = Kind.MISSING_REFERENCE;
            field = "role";
            target = after(message, "uses unknown role: ");
            chain.add(sourceOf(message, " uses unknown role"));
        } else if (message.startsWith("default environment is not declared: ")) {
            kind = Kind.MISSING_REFERENCE;
            field = "default_environment";
            target = after(message, "default environment is not declared: ");
        } else if (message.startsWith("biomass item hits ")) {
            int count = Integer.parseInt(message.substring("biomass item hits ".length(),
                    message.indexOf(' ', "biomass item hits ".length())));
            String id = after(message, " organs: ");
            kind = count == 0 ? Kind.EMPTY_MATCH : Kind.DUPLICATE_KEY;
            field = "ids";
            target = id;
            chain.add("hits=" + count);
        } else if (message.contains("has no generated or override")) {
            kind = Kind.EMPTY_MATCH;
            field = "food";
            target = message.substring(0, message.indexOf(" has no generated or override"));
        } else if (message.contains(": unknown predicate ")) {
            kind = Kind.MISSING_REFERENCE;
            field = "condition";
            target = after(message, ": unknown predicate ");
            chain.add(sourceOf(message, ": unknown predicate "));
        } else if (message.contains(": unknown constraint type ")) {
            kind = Kind.MISSING_REFERENCE;
            field = "type";
            target = after(message, ": unknown constraint type ");
            chain.add(sourceOf(message, ": unknown constraint type "));
        } else if (message.contains(": unknown type ")) {
            kind = Kind.MISSING_REFERENCE;
            field = "type";
            target = after(message, ": unknown type ");
            chain.add(sourceOf(message, ": unknown type "));
        } else if (message.contains(": unknown kind ")) {
            kind = Kind.MISSING_REFERENCE;
            field = "kind";
            target = after(message, ": unknown kind ");
            chain.add(sourceOf(message, ": unknown kind "));
        } else if (message.startsWith("predicate reference '")) {
            kind = Kind.MISSING_REFERENCE;
            field = "name";
            target = message.substring("predicate reference '".length(), message.indexOf("' not found"));
        } else if (message.contains(": tag is required for ")) {
            kind = Kind.TAG_NOT_READY;
            field = "tag";
            target = after(message, ": tag is required for ");
            chain.add(sourceOf(message, ": tag is required for "));
        } else if (message.contains(": tag should start with #")) {
            kind = Kind.TAG_NOT_READY;
            field = "tag";
            target = "#";
            chain.add(sourceOf(message, ": tag should start with #"));
        } else if (message.contains("must be finite") || message.contains("NaN")
                || message.contains("Infinity")) {
            kind = Kind.NON_FINITE;
            field = message.contains("order") ? "order" : "value";
            target = field;
        } else if (message.contains(": conductance must be >= 0")) {
            field = "conductance";
            chain.add(sourceOf(message, ": conductance must be >= 0"));
        } else if (message.contains("negative environment count: ")) {
            field = "count";
            target = after(message, "negative environment count: ");
        } else if (message.contains("needs tag, blocks or state")) {
            field = "tag";
            target = "tag/blocks/state";
            chain.add(sourceOf(message, " needs tag"));
        } else if (message.contains("is empty")) {
            field = tail.contains("outputs") ? "outputs" : tail.contains("members") ? "members" : "input";
        }
        String finalField = field;
        String finalTarget = target;
        if (!finalField.isBlank() && !finalTarget.isBlank()
                && chain.stream().noneMatch(step -> step.equals(finalField + "=" + finalTarget))) {
            chain.add(finalField + "=" + finalTarget);
        }
        return new Diagnostic(kind, resource, field, target, chain, message);
    }

    private static String after(String message, String prefix) {
        int index = message.indexOf(prefix);
        return index < 0 ? "" : message.substring(index + prefix.length());
    }

    private static String sourceOf(String message, String delimiter) {
        int index = message.indexOf(delimiter);
        return index < 0 ? "" : message.substring(0, index);
    }
}
