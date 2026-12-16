package com.agsl.elesora.notation;

import com.agsl.elesora.notation.Token.Kind;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

public final class NotationCompiler {
    private NotationCompiler() {
    }

    public static JsonObject compile(List<Token> tokens) {
        JsonArray terms = new JsonArray();
        for (List<Token> term : terms(tokens)) {
            JsonArray conditions = new JsonArray();
            for (Token token : term) {
                JsonObject predicate = condition(token);
                if (predicate != null) {
                    conditions.add(predicate);
                }
            }
            JsonObject group = new JsonObject();
            group.addProperty("condition", "minecraft:all_of");
            group.add("terms", conditions);
            terms.add(group);
        }
        JsonObject result = new JsonObject();
        result.addProperty("condition", "minecraft:all_of");
        result.add("terms", terms);
        List<NotationBinding.Group> groups = NotationBinding.compile(tokens);
        if (!groups.isEmpty()) {
            JsonArray bindings = new JsonArray();
            for (NotationBinding.Group group : groups) {
                bindings.add(group.spec());
            }
            result.add("bindings", bindings);
        }
        return result;
    }

    public static List<List<Token>> terms(List<Token> tokens) {
        List<List<Token>> groups = new ArrayList<>();
        List<Token> current = new ArrayList<>();
        for (Token token : tokens) {
            Kind kind = token.kind();
            if (kind == Kind.DOT || kind == Kind.ARROW) {
                flush(groups, current);
            } else if (kind == Kind.CONDITION) {
                flush(groups, current);
                groups.add(List.of(token));
            } else {
                current.add(token);
            }
        }
        flush(groups, current);
        return groups;
    }

    private static void flush(List<List<Token>> groups, List<Token> current) {
        if (!current.isEmpty()) {
            groups.add(List.copyOf(current));
            current.clear();
        }
    }

    private static JsonObject condition(Token token) {
        JsonObject predicate = new JsonObject();
        switch (token.kind()) {
            case VALENCE -> {
                predicate.addProperty("condition", "elesora:valence");
                predicate.addProperty("equals", token.number());
            }
            case POLARITY -> {
                predicate.addProperty("condition", "elesora:affinity");
                predicate.addProperty("regime", token.value());
            }
            case TAG -> {
                predicate.addProperty("condition", "elesora:has_tag");
                predicate.addProperty("tag", token.value());
            }
            case BOND -> {
                predicate.addProperty("condition", "elesora:bond_order");
                predicate.addProperty("order", token.number());
            }
            case RING -> {
                predicate.addProperty("condition", "elesora:ring_size");
                predicate.addProperty("size", token.number());
            }
            case ATTACH -> predicate.addProperty("condition", "elesora:open_valence");
            case CONDITION -> {
                predicate.addProperty("condition", "elesora:environment");
                predicate.addProperty("key", token.value());
                if (token.number() >= 0) {
                    predicate.addProperty("min", token.number());
                }
            }
            case UNKNOWN, ANY -> {
                predicate.addProperty("condition", "minecraft:all_of");
                predicate.add("terms", new JsonArray());
            }
            default -> {
                return null;
            }
        }
        return predicate;
    }
}
