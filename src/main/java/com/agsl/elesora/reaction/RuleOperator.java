package com.agsl.elesora.reaction;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.agsl.elesora.compound.Compound;
import com.agsl.elesora.compound.CompoundGenerator;
import com.agsl.elesora.compound.ElementCount;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;

public sealed interface RuleOperator {
    Map<String, Codec<RuleOperator>> TYPES = createTypes();

    @SuppressWarnings("unchecked")
    private static Codec<RuleOperator> cast(Codec<? extends RuleOperator> codec) {
        return (Codec<RuleOperator>) codec;
    }

    private static Map<String, Codec<RuleOperator>> createTypes() {
        Map<String, Codec<RuleOperator>> types = new HashMap<>();
        types.put("combine", cast(Combine.CODEC));
        types.put("split", cast(Split.CODEC));
        types.put("add", cast(Add.CODEC));
        types.put("eliminate", cast(Eliminate.CODEC));
        types.put("polymerize", cast(Polymerize.CODEC));
        types.put("ionize", cast(Ionize.CODEC));
        return Map.copyOf(types);
    }

    Codec<RuleOperator> CODEC = Codec.PASSTHROUGH.comapFlatMap(
            dynamic -> {
                JsonElement json = (JsonElement) dynamic.getValue();
                String type = json.getAsJsonObject().get("type").getAsString();
                Codec<RuleOperator> codec = TYPES.get(type);
                if (codec == null) {
                    return DataResult.error(() -> "unknown operator: " + type);
                }
                return codec.parse(JsonOps.INSTANCE, json).result()
                        .map(DataResult::success)
                        .orElseGet(() -> DataResult.error(() -> "failed to parse operator: " + type));
            },
            operator -> {
                Codec<RuleOperator> codec = TYPES.get(operator.type());
                JsonElement encoded = codec == null ? new JsonObject()
                        : codec.encodeStart(JsonOps.INSTANCE, operator).result().orElse(new JsonObject());
                return new Dynamic<>(JsonOps.INSTANCE, encoded);
            }
    );

    private static Codec<? extends RuleOperator> codecFor(String id) {
        return TYPES.get(id);
    }

    String type();

    List<Operand> reactants(ReactionContext context);

    List<Operand> products(ReactionContext context);

    record Combine() implements RuleOperator {
        public static final Codec<Combine> CODEC = Codec.unit(new Combine());

        @Override
        public String type() {
            return "combine";
        }

        @Override
        public List<Operand> reactants(ReactionContext context) {
            return pairReactants(context);
        }

        @Override
        public List<Operand> products(ReactionContext context) {
            return merged(context);
        }
    }

    record Split() implements RuleOperator {
        public static final Codec<Split> CODEC = Codec.unit(new Split());

        @Override
        public String type() {
            return "split";
        }

        @Override
        public List<Operand> reactants(ReactionContext context) {
            return single(context);
        }

        @Override
        public List<Operand> products(ReactionContext context) {
            return atoms(context);
        }
    }

    record Add() implements RuleOperator {
        public static final Codec<Add> CODEC = Codec.unit(new Add());

        @Override
        public String type() {
            return "add";
        }

        @Override
        public List<Operand> reactants(ReactionContext context) {
            return pairReactants(context);
        }

        @Override
        public List<Operand> products(ReactionContext context) {
            return merged(context);
        }
    }

    record Eliminate() implements RuleOperator {
        public static final Codec<Eliminate> CODEC = Codec.unit(new Eliminate());

        @Override
        public String type() {
            return "eliminate";
        }

        @Override
        public List<Operand> reactants(ReactionContext context) {
            return single(context);
        }

        @Override
        public List<Operand> products(ReactionContext context) {
            return eliminated(context);
        }
    }

    record Polymerize() implements RuleOperator {
        public static final Codec<Polymerize> CODEC = Codec.unit(new Polymerize());

        @Override
        public String type() {
            return "polymerize";
        }

        @Override
        public List<Operand> reactants(ReactionContext context) {
            return context.a() == null ? List.of() : List.of(new Operand(context.a(), 2));
        }

        @Override
        public List<Operand> products(ReactionContext context) {
            if (context.a() == null) {
                return List.of();
            }
            List<ElementCount> composition = new ArrayList<>();
            for (ElementCount entry : context.a().composition()) {
                composition.add(new ElementCount(entry.elementIndex(), entry.count() * 2));
            }
            return List.of(new Operand(CompoundGenerator.create(context.table(), composition), 1));
        }
    }

    record Ionize() implements RuleOperator {
        public static final Codec<Ionize> CODEC = Codec.unit(new Ionize());

        @Override
        public String type() {
            return "ionize";
        }

        @Override
        public List<Operand> reactants(ReactionContext context) {
            return single(context);
        }

        @Override
        public List<Operand> products(ReactionContext context) {
            return atoms(context);
        }
    }

    static List<Operand> pairReactants(ReactionContext context) {
        List<Operand> operands = new ArrayList<>();
        if (context.a() != null) {
            operands.add(new Operand(context.a(), 1));
        }
        if (context.b() != null) {
            operands.add(new Operand(context.b(), 1));
        }
        return operands;
    }

    static List<Operand> single(ReactionContext context) {
        return context.a() == null ? List.of() : List.of(new Operand(context.a(), 1));
    }

    static List<Operand> merged(ReactionContext context) {
        if (context.a() == null || context.b() == null) {
            return List.of();
        }
        Map<Integer, Integer> counts = new TreeMap<>();
        addAll(counts, context.a());
        addAll(counts, context.b());
        List<ElementCount> composition = new ArrayList<>();
        for (Map.Entry<Integer, Integer> entry : counts.entrySet()) {
            composition.add(new ElementCount(entry.getKey(), entry.getValue()));
        }
        return List.of(new Operand(CompoundGenerator.create(context.table(), composition), 1));
    }

    static List<Operand> atoms(ReactionContext context) {
        if (context.a() == null) {
            return List.of();
        }
        List<Operand> result = new ArrayList<>();
        for (ElementCount entry : context.a().composition()) {
            Compound atom = CompoundGenerator.create(context.table(),
                    List.of(new ElementCount(entry.elementIndex(), 1)));
            result.add(new Operand(atom, entry.count()));
        }
        return result;
    }

    static List<Operand> eliminated(ReactionContext context) {
        if (context.a() == null || context.a().composition().size() <= 1) {
            return List.of();
        }
        ElementCount removed = context.a().composition().get(0);
        List<ElementCount> remainder = new ArrayList<>();
        if (removed.count() > 1) {
            remainder.add(new ElementCount(removed.elementIndex(), removed.count() - 1));
        }
        for (int i = 1; i < context.a().composition().size(); i++) {
            remainder.add(context.a().composition().get(i));
        }
        Compound rest = CompoundGenerator.create(context.table(), remainder);
        Compound atom = CompoundGenerator.create(context.table(),
                List.of(new ElementCount(removed.elementIndex(), 1)));
        return List.of(new Operand(rest, 1), new Operand(atom, 1));
    }

    static void addAll(Map<Integer, Integer> counts, Compound compound) {
        for (ElementCount entry : compound.composition()) {
            counts.merge(entry.elementIndex(), entry.count(), Integer::sum);
        }
    }

}
