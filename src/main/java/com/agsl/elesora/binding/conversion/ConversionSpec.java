package com.agsl.elesora.binding.conversion;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public record ConversionSpec(ResourceLocation id, List<Selector> from, List<Selector> to,
                             String method, String kind, GrowthFields growth, boolean unitPreserving) {
    public ConversionSpec(ResourceLocation id, List<Selector> from, List<Selector> to,
                          String method, String kind, GrowthFields growth) {
        this(id, from, to, method, kind, growth, false);
    }
    public ConversionSpec(ResourceLocation id, List<Selector> from, List<Selector> to,
                          String method, String kind) {
        this(id, from, to, method, kind, GrowthFields.EMPTY);
    }

    public static DataResult<ConversionSpec> decode(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return DataResult.error(() -> "conversion must be a json object");
        }
        JsonObject object = element.getAsJsonObject();
        if (!object.has("id") || !object.has("from") || !object.has("to")) {
            return DataResult.error(() -> "conversion requires id, from and to");
        }
        ResourceLocation id = ResourceLocation.tryParse(object.get("id").getAsString());
        if (id == null) {
            return DataResult.error(() -> "conversion id must be a resource location");
        }
        DataResult<List<Selector>> from = selectors(object.get("from"));
        DataResult<List<Selector>> to = selectors(object.get("to"));
        if (from.error().isPresent()) {
            return DataResult.error(() -> from.error().get().message());
        }
        if (to.error().isPresent()) {
            return DataResult.error(() -> to.error().get().message());
        }
        List<Selector> sources = from.result().orElseThrow();
        List<Selector> targets = to.result().orElseThrow();
        if (sources.isEmpty()) {
            return DataResult.error(() -> "conversion requires at least one source");
        }
        if (targets.size() != 1 && targets.size() != sources.size()) {
            return DataResult.error(() -> "conversion targets must be one or match the source count");
        }
        for (Selector target : targets) {
            if (target.tag()) {
                return DataResult.error(() -> "conversion target must be a concrete block: " + target.display());
            }
        }
        String method = object.has("method") ? object.get("method").getAsString() : "unknown";
        String kind = object.has("kind") ? object.get("kind").getAsString() : "conversion";
        GrowthFields growth = GrowthFields.EMPTY;
        if (object.has("growth")) {
            DataResult<GrowthFields> decodedGrowth = GrowthFields.decode(object.get("growth"));
            if (decodedGrowth.error().isPresent()) {
                return DataResult.error(() -> decodedGrowth.error().get().message());
            }
            growth = decodedGrowth.result().orElseThrow();
        }
        boolean unitPreserving = object.has("unit_preserving") && object.get("unit_preserving").getAsBoolean();
        if (unitPreserving && (!"physical".equals(kind) || sources.stream().anyMatch(Selector::tag))) {
            return DataResult.error(() -> "unit_preserving requires concrete physical conversions");
        }
        return DataResult.success(new ConversionSpec(id, List.copyOf(sources), List.copyOf(targets),
                method, kind, growth, unitPreserving));
    }

    private static DataResult<List<Selector>> selectors(JsonElement element) {
        List<Selector> selectors = new ArrayList<>();
        if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            for (JsonElement entry : array) {
                DataResult<Selector> decoded = Selector.decode(entry);
                if (decoded.error().isPresent()) {
                    return DataResult.error(() -> decoded.error().get().message());
                }
                decoded.result().ifPresent(selectors::add);
            }
            return DataResult.success(selectors);
        }
        DataResult<Selector> decoded = Selector.decode(element);
        if (decoded.error().isPresent()) {
            return DataResult.error(() -> decoded.error().get().message());
        }
        decoded.result().ifPresent(selectors::add);
        return DataResult.success(selectors);
    }

    public List<Pair> pairs() {
        List<Pair> pairs = new ArrayList<>(from.size());
        if (to.size() == 1) {
            for (Selector source : from) {
                pairs.add(new Pair(source, to.getFirst()));
            }
            return pairs;
        }
        for (int index = 0; index < from.size(); index++) {
            pairs.add(new Pair(from.get(index), to.get(index)));
        }
        return pairs;
    }

    public record Selector(ResourceLocation location, boolean tag) {
        static DataResult<Selector> decode(JsonElement element) {
            if (element == null || !element.isJsonPrimitive()) {
                return DataResult.error(() -> "conversion selector must be a string");
            }
            String text = element.getAsString();
            boolean tag = text.startsWith("#");
            ResourceLocation location = ResourceLocation.tryParse(tag ? text.substring(1) : text);
            if (location == null) {
                return DataResult.error(() -> "conversion selector is not a resource location: " + text);
            }
            return DataResult.success(new Selector(location, tag));
        }

        public String display() {
            return (tag ? "#" : "") + location;
        }
    }

    public record Pair(Selector from, Selector to) {
    }
}
