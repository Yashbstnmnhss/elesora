package com.agsl.elesora.rules;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.*;
import com.agsl.elesora.binding.biology.Biomass;
import com.agsl.elesora.binding.biology.EnvironmentHolder;
import com.agsl.elesora.binding.biology.EnvironmentSpec;
import com.agsl.elesora.binding.biology.OrganHolder;
import com.agsl.elesora.binding.biology.OrganSpec;
import com.agsl.elesora.binding.compile.SolverStages;
import com.agsl.elesora.binding.conversion.ConversionHolder;
import com.agsl.elesora.binding.conversion.ConversionSpec;
import com.agsl.elesora.binding.domain.AssetIndex;
import com.agsl.elesora.binding.domain.ColorRules;
import com.agsl.elesora.binding.domain.DomainHolder;
import com.agsl.elesora.binding.domain.DomainSpec;
import com.agsl.elesora.binding.domain.food.FoodAudit;
import com.agsl.elesora.binding.domain.food.FoodObservable;
import com.agsl.elesora.binding.domain.food.FoodOverrideSpec;
import com.agsl.elesora.binding.domain.food.FoodOverrides;
import com.agsl.elesora.binding.domain.food.FoodSystem;
import com.agsl.elesora.binding.firework.FireworkRules;
import com.agsl.elesora.binding.firework.FireworkRulesHolder;
import com.agsl.elesora.binding.firework.FireworkSpec;
import com.agsl.elesora.binding.form.FormRules;
import com.agsl.elesora.binding.form.FormRulesHolder;
import com.agsl.elesora.binding.isotope.IsotopeRules;
import com.agsl.elesora.binding.medium.MediumHolder;
import com.agsl.elesora.binding.medium.MediumSpec;
import com.agsl.elesora.binding.medium.RoleHolder;
import com.agsl.elesora.binding.medium.RoleSpec;
import com.agsl.elesora.binding.query.Porosity;
import com.agsl.elesora.binding.source.SourceHolder;
import com.agsl.elesora.binding.source.SourceSpec;
import com.agsl.elesora.binding.trait.TraitRuleSpec;
import com.agsl.elesora.binding.trait.TraitRules;
import com.agsl.elesora.binding.view.ContainerContentSpec;
import com.agsl.elesora.binding.view.ContainerViewSpec;
import com.agsl.elesora.container.*;
import com.agsl.elesora.materialize.form.FormCapabilitiesRules;
import com.agsl.elesora.materialize.form.FormConversionRules;
import com.agsl.elesora.materialize.form.FormKineticsRules;
import com.agsl.elesora.materialize.form.FormPropertiesRules;
import com.agsl.elesora.materialize.gas.engine.GasRules;
import com.agsl.elesora.materialize.gas.engine.GasRulesHolder;
import com.agsl.elesora.materialize.liquid.AbsorbentSpec;
import com.agsl.elesora.materialize.liquid.DebugSceneRules;
import com.agsl.elesora.materialize.liquid.ExtractionRules;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.HeatRules;
import com.agsl.elesora.materialize.liquid.ReservoirRules;
import com.agsl.elesora.presentation.lang.LanguageRules;
import com.agsl.elesora.presentation.lang.LocalizedNames;
import com.agsl.elesora.presentation.lang.NamingRules;
import com.agsl.elesora.reaction.KineticsHolder;
import com.agsl.elesora.reaction.KineticsRules;
import com.agsl.elesora.substance.element.*;
import com.agsl.elesora.thermo.ThermoHolder;
import com.agsl.elesora.thermo.ThermoRules;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.NotNull;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

public final class RulesReloadListener implements PreparableReloadListener {
    public static final RulesReloadListener INSTANCE = new RulesReloadListener();
    private static final RulePublication PUBLICATION = new RulePublication(
            RulesReloadListener::afterPublish);

    private RulesReloadListener() {
    }

    public static long contentHash() {
        return PUBLICATION.contentHash();
    }

    private static long hashResources(ResourceManager manager) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            Map<ResourceLocation, List<Resource>> resources = new TreeMap<>();
            for (String directory : List.of("binding", "rules", "preds", "lang", "tags", "recipe", "loot_table", "structure")) {
                boolean shared = directory.equals("binding") || directory.equals("tags")
                        || directory.equals("recipe") || directory.equals("loot_table");
                var stacks = manager.listResourceStacks(directory, id -> (shared || id.getNamespace().equals(Elesora.MODID))
                        && (id.getPath().endsWith(".json") || directory.equals("structure") && id.getPath().endsWith(".nbt")));
                stacks.forEach((id, stack) -> {
                    if (!stack.isEmpty()) {
                        resources.put(id, directory.equals("tags") ? List.copyOf(stack) : List.of(stack.getLast()));
                    }
                });
            }
            byte[] buffer = new byte[8192];
            for (var entry : resources.entrySet()) {
                byte[] name = entry.getKey().toString().getBytes(StandardCharsets.UTF_8);
                digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(name.length).array());
                digest.update(name);
                digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(entry.getValue().size()).array());
                for (var resource : entry.getValue()) {
                    var perResource = MessageDigest.getInstance("SHA-256");
                    try (var stream = resource.open()) {
                        int read;
                        while ((read = stream.read(buffer)) >= 0) {
                            perResource.update(buffer, 0, read);
                        }
                    }
                    digest.update(perResource.digest());
                }
            }
            if (resources.isEmpty()) {
                throw new IllegalStateException("Binding resource fingerprint is empty");
            }
            return ByteBuffer.wrap(digest.digest()).getLong();
        } catch (Exception error) {
            throw new IllegalStateException("Cannot fingerprint effective binding resources", error);
        }
    }

    private static Map<ResourceLocation, JsonElement> loadTree(ResourceManager manager, String directory) {
        Map<ResourceLocation, JsonElement> result = new TreeMap<>();
        for (RuleResources.Entry entry : RuleResources.collect(manager, directory,
                id -> id.getPath().endsWith(".json"))) {
            ResourceLocation id = entry.source();
            try (InputStream stream = entry.open()) {
                result.put(id, JsonParser.parseReader(
                        new InputStreamReader(stream, StandardCharsets.UTF_8)));
            } catch (Exception e) {
                Elesora.LOGGER.warn("Failed to load {}: {}", id, e.getMessage());
            }
        }
        return result;
    }

    private static <T> List<T> decodeAll(Map<ResourceLocation, JsonElement> tree, String type,
            Function<JsonElement, DataResult<T>> decoder,
            Consumer<RuleValidation.Diagnostic> reporter) {
        String prefix = "binding/" + type + "/";
        List<T> result = new ArrayList<>();
        for (Map.Entry<ResourceLocation, JsonElement> entry : tree.entrySet()) {
            if (!entry.getKey().getPath().startsWith(prefix)) {
                continue;
            }
            JsonElement value = entry.getValue();
            DataResult<T> decoded = decoder.apply(value);
            if (decoded.isSuccess()) {
                decoded.result().ifPresentOrElse(result::add,
                        () -> Elesora.LOGGER.warn("Failed to parse {}", entry.getKey()));
            } else {
                RuleValidation.Diagnostic diagnostic = RuleValidation.decode(entry.getKey().toString(), decoded);
                Elesora.LOGGER.warn("Failed to parse {}", diagnostic.resource());
                if (reporter != null) {
                    reporter.accept(diagnostic);
                }
            }
        }
        return List.copyOf(result);
    }

    private static Map<ResourceLocation, NumberProvider> loadProviders(ResourceManager manager, String directory,
            String idPrefix) {
        Map<ResourceLocation, NumberProvider> result = new HashMap<>();
        for (RuleResources.Entry entry : RuleResources.collect(manager, directory,
                id -> id.getPath().endsWith(".json"))) {
            ResourceLocation file = entry.source();
            String path = file.getPath();
            if (!path.endsWith(".json")) {
                continue;
            }
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(file.getNamespace(),
                    idPrefix + "/" + path.substring(directory.length() + 1,
                            path.length() - ".json".length()));
            try (InputStream stream = entry.open()) {
                JsonElement json = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
                result.put(id, NumberProvider.of(json));
            } catch (Exception e) {
                Elesora.LOGGER.warn("Failed to load number provider {}: {}", id, e.getMessage());
            }
        }
        return Map.copyOf(result);
    }

    private static Map<ResourceLocation, JsonElement> loadPredicates(ResourceManager manager) {
        Map<ResourceLocation, JsonElement> result = new LinkedHashMap<>();
        for (RuleResources.Entry entry : RuleResources.collectByNamespace(manager, "preds",
                id -> id.getPath().endsWith(".json"))) {
            ResourceLocation file = entry.source();
            String path = file.getPath();
            String trimmed = path.substring("preds/".length(), path.length() - ".json".length());
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(file.getNamespace(), trimmed);
            try (InputStream stream = entry.open()) {
                JsonElement json = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
                if (json == null || json.isJsonNull() || (!json.isJsonObject() && !json.isJsonArray())) {
                    Elesora.LOGGER.warn("predicate {}: expected object or array", id);
                    continue;
                }
                result.put(id, json);
            } catch (Exception error) {
                Elesora.LOGGER.warn("predicate {}: {}", id, error.getMessage());
            }
        }
        return Map.copyOf(result);
    }

    private static ContainerRules loadContainers(ResourceManager manager) {
        Map<ResourceLocation, ContainerSpec> direct = new LinkedHashMap<>();
        List<ContainerRules.TagRule> tagged = new ArrayList<>();
        List<ContainerRules.ConditionalRule> conditional = new ArrayList<>();
        for (RuleResources.Entry entry : RuleResources.collect(manager, "binding/container",
                id -> id.getPath().endsWith(".json"))) {
            ResourceLocation file = entry.source();
            try (InputStream stream = entry.open()) {
                JsonElement element = JsonParser.parseReader(
                        new InputStreamReader(stream, StandardCharsets.UTF_8));
                if (!element.isJsonObject()) {
                    Elesora.LOGGER.warn("container rule {} must be an object", file);
                    continue;
                }
                JsonObject json = element.getAsJsonObject();
                ContainerSpec spec = ContainerSpec.CODEC.parse(JsonOps.INSTANCE, json)
                        .result().orElse(null);
                if (spec == null) {
                    Elesora.LOGGER.warn("Failed to parse container rule {}", file);
                    continue;
                }
                List<ResourceLocation> ids = idsOf(json);
                List<ResourceLocation> tags = tagsOf(json);
                Predicate<ResourceLocation> when = whenOf(json);
                if (ids.isEmpty() && tags.isEmpty()) {
                    if (when != null) {
                        conditional.add(new ContainerRules.ConditionalRule(spec, when));
                    } else {
                        ResourceLocation fallback = keyOf(file);
                        if (fallback != null) {
                            ids = List.of(fallback);
                        }
                    }
                }
                for (ResourceLocation id : ids) {
                    if (when == null || when.test(id)) {
                        direct.put(id, spec);
                    }
                }
                for (ResourceLocation tag : tags) {
                    tagged.add(new ContainerRules.TagRule(tag, spec, when));
                }
            } catch (Exception e) {
                Elesora.LOGGER.warn("Failed to load container rule {}: {}", file, e.getMessage());
            }
        }
        return new ContainerRules(Map.copyOf(direct), List.copyOf(tagged), List.copyOf(conditional));
    }

    private static Predicate<ResourceLocation> whenOf(JsonObject json) {
        if (!json.has("when")) {
            return null;
        }
        JsonElement when = json.get("when");
        return id -> Predicates.test(when, id);
    }

    private static List<ResourceLocation> idsOf(JsonObject json) {
        List<ResourceLocation> ids = new ArrayList<>();
        if (json.has("ids") && json.get("ids").isJsonArray()) {
            for (JsonElement element : json.getAsJsonArray("ids")) {
                ResourceLocation id = ResourceLocation.tryParse(element.getAsString());
                if (id != null) {
                    ids.add(id);
                }
            }
        }
        if (json.has("id")) {
            ResourceLocation id = ResourceLocation.tryParse(json.get("id").getAsString());
            if (id != null) {
                ids.add(id);
            }
        }
        return ids;
    }

    private static List<ResourceLocation> tagsOf(JsonObject json) {
        List<ResourceLocation> tags = new ArrayList<>();
        if (json.has("tags") && json.get("tags").isJsonArray()) {
            for (JsonElement element : json.getAsJsonArray("tags")) {
                ResourceLocation tag = tagId(element.getAsString());
                if (tag != null) {
                    tags.add(tag);
                }
            }
        }
        if (json.has("tag")) {
            ResourceLocation tag = tagId(json.get("tag").getAsString());
            if (tag != null) {
                tags.add(tag);
            }
        }
        return tags;
    }

    private static ResourceLocation tagId(String raw) {
        return ResourceLocation.tryParse(raw.startsWith("#") ? raw.substring(1) : raw);
    }

    private static ResourceLocation keyOf(ResourceLocation file) {
        String path = file.getPath();
        String prefix = "binding/container" + "/";
        if (!path.startsWith(prefix) || !path.endsWith(".json")) {
            return null;
        }
        String tail = path.substring(prefix.length(), path.length() - ".json".length());
        int slash = tail.indexOf('/');
        if (slash <= 0 || slash == tail.length() - 1) {
            return null;
        }
        return ResourceLocation.tryParse(tail.substring(0, slash) + ":" + tail.substring(slash + 1));
    }

    private static String simpleName(ResourceLocation file, String registry) {
        String path = file.getPath();
        String prefix = registry + "/";
        if (!path.startsWith(prefix) || !path.endsWith(".json")) {
            return null;
        }
        String tail = path.substring(prefix.length(), path.length() - ".json".length());
        return tail.isEmpty() ? null : tail;
    }

    private static double number(JsonObject json, String key, double fallback) {
        return json.has(key) ? json.get(key).getAsDouble() : fallback;
    }

    private static Observables loadObservables(ResourceManager manager) {
        Map<String, Double> weights = new LinkedHashMap<>();
        for (RuleResources.Entry entry : RuleResources.collect(manager, "binding/observable",
                id -> id.getPath().endsWith(".json"))) {
            ResourceLocation file = entry.source();
            try (InputStream stream = entry.open()) {
                JsonObject json = JsonParser.parseReader(
                        new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
                String id = json.has("id") ? json.get("id").getAsString() : simpleName(file, "binding/observable");
                double weight = number(json, "weight", number(json, "value", 0.0));
                if (id != null) {
                    weights.put(id, weight);
                }
            } catch (Exception e) {
                Elesora.LOGGER.warn("Failed to load observable {}: {}", file, e.getMessage());
            }
        }
        return new Observables(Map.copyOf(weights));
    }

    private static AxisMap loadAxes(ResourceManager manager) {
        Map<String, Map<String, Double>> axes = new LinkedHashMap<>();
        double[] mdl = { 0.1 };
        for (RuleResources.Entry entry : RuleResources.collect(manager, "binding/axis",
                id -> id.getPath().endsWith(".json"))) {
            ResourceLocation file = entry.source();
            try (InputStream stream = entry.open()) {
                JsonObject json = JsonParser.parseReader(
                        new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
                if (json.has("mdl_per_atom")) {
                    mdl[0] = json.get("mdl_per_atom").getAsDouble();
                    continue;
                }
                String id = json.has("id") ? json.get("id").getAsString() : simpleName(file, "binding/axis");
                Map<String, Double> weights = new LinkedHashMap<>();
                JsonElement element = json.get("weights");
                if (element != null && element.isJsonObject()) {
                    for (Map.Entry<String, JsonElement> weight : element.getAsJsonObject().entrySet()) {
                        weights.put(weight.getKey(), weight.getValue().getAsDouble());
                    }
                }
                if (id != null) {
                    axes.put(id, Map.copyOf(weights));
                }
            } catch (Exception e) {
                Elesora.LOGGER.warn("Failed to load axis {}: {}", file, e.getMessage());
            }
        }
        return new AxisMap(Map.copyOf(axes), mdl[0]);
    }

    private static VolumeRules loadVolumes(ResourceManager manager) {
        double[] fallback = { 1.0 };
        Map<String, Double> tags = new LinkedHashMap<>();
        for (RuleResources.Entry entry : RuleResources.collect(manager, "binding/volume",
                id -> id.getPath().endsWith(".json"))) {
            ResourceLocation file = entry.source();
            try (InputStream stream = entry.open()) {
                JsonObject json = JsonParser.parseReader(
                        new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
                String name = simpleName(file, "binding/volume");
                if ("default".equals(name) && !json.has("tag") && !json.has("id")) {
                    fallback[0] = number(json, "value", number(json, "default", 1.0));
                    continue;
                }
                String tag = json.has("tag") ? json.get("tag").getAsString()
                        : json.has("id") ? json.get("id").getAsString() : "#" + name;
                double volume = number(json, "volume", number(json, "value", fallback[0]));
                tags.put(tag, volume);
            } catch (Exception e) {
                Elesora.LOGGER.warn("Failed to load volume {}: {}", file, e.getMessage());
            }
        }
        return new VolumeRules(fallback[0], Map.copyOf(tags));
    }

    private static MineralRules loadMineralRules(ResourceManager manager) {
        List<String> tags = new ArrayList<>();
        for (RuleResources.Entry entry : RuleResources.collect(manager, "binding/ore",
                id -> id.getPath().endsWith(".json"))) {
            ResourceLocation file = entry.source();
            try (InputStream stream = entry.open()) {
                JsonObject json = JsonParser.parseReader(
                        new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
                if (json.has("tag")) {
                    tags.add(json.get("tag").getAsString());
                } else if (json.has("id")) {
                    tags.add(json.get("id").getAsString());
                }
            } catch (Exception e) {
                Elesora.LOGGER.warn("Failed to load ore {}: {}", file, e.getMessage());
            }
        }
        return new MineralRules(List.copyOf(tags));
    }

    private static Map<ResourceLocation, ItemBindingSpec> loadItems(ResourceManager manager) {
        Map<ResourceLocation, ItemBindingSpec> result = new HashMap<>();
        for (RuleResources.Entry entry : RuleResources.collect(manager, "binding/item",
                id -> id.getPath().endsWith(".json"))) {
            ResourceLocation file = entry.source();
            try (InputStream stream = entry.open()) {
                JsonElement json = GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
                ResourceLocation itemId = json.isJsonObject() && json.getAsJsonObject().has("id")
                        ? ResourceLocation.tryParse(json.getAsJsonObject().get("id").getAsString())
                        : itemIdOf(file);
                if (itemId == null) {
                    Elesora.LOGGER.warn("bad item binding path: {}", file);
                    continue;
                }
                ItemBindingSpec.CODEC.parse(JsonOps.INSTANCE, json)
                        .result()
                        .ifPresentOrElse(spec -> result.put(itemId, spec),
                                () -> Elesora.LOGGER.warn("Failed to parse {}", file));
            } catch (Exception e) {
                Elesora.LOGGER.warn("Failed to load {}: {}", file, e.getMessage());
            }
        }
        return Map.copyOf(result);
    }

    private static List<FoodOverrideSpec> loadFoodOverrides(ResourceManager manager) {
        Map<ResourceLocation, FoodOverrideSpec> result = new TreeMap<>(
                Comparator.comparing(ResourceLocation::toString));
        for (RuleResources.Entry entry : RuleResources.collectByNamespace(manager, "binding/food/overrides",
                id -> id.getPath().endsWith(".json"))) {
            ResourceLocation file = entry.source();
            ResourceLocation pathId = foodOverrideIdOf(file);
            try (InputStream stream = entry.open()) {
                JsonElement json = JsonParser.parseReader(
                        new InputStreamReader(stream, StandardCharsets.UTF_8));
                FoodOverrideSpec.decode(json, pathId).result().ifPresentOrElse(spec -> {
                    if (BuiltInRegistries.ITEM.containsKey(spec.id())) {
                        Item item = BuiltInRegistries.ITEM.get(spec.id());
                        if (Block.byItem(item) != Blocks.AIR) {
                            Elesora.LOGGER.warn("food override {} targets a block item", spec.id());
                            return;
                        }
                    }
                    if (result.put(spec.id(), spec) != null) {
                        Elesora.LOGGER.warn("duplicate food override {}", spec.id());
                    }
                }, () -> Elesora.LOGGER.warn("Failed to parse {}", file));
            } catch (Exception error) {
                Elesora.LOGGER.warn("Failed to load food override {}: {}",
                        file, error.getMessage());
            }
        }
        return List.copyOf(result.values());
    }

    private static ResourceLocation foodOverrideIdOf(ResourceLocation file) {
        String path = file.getPath();
        String prefix = "binding/food/overrides/";
        if (!path.startsWith(prefix) || !path.endsWith(".json")) {
            return null;
        }
        String tail = path.substring(prefix.length(), path.length() - ".json".length());
        int slash = tail.indexOf('/');
        if (slash > 0 && slash < tail.length() - 1) {
            return ResourceLocation.tryParse(
                    tail.substring(0, slash) + ":" + tail.substring(slash + 1));
        }
        return ResourceLocation.tryParse(tail);
    }

    private static void loadRecipeJson(ResourceManager manager, Set<ResourceLocation> outputs,
            Set<ResourceLocation> inputs,
            List<RecipeJsonHolder.JsonRecipe> recipes) {
        for (RuleResources.Entry entry : RuleResources.collect(manager, "recipe",
                id -> id.getPath().endsWith(".json"))) {
            ResourceLocation id = entry.source();
            try (InputStream stream = entry.open()) {
                JsonElement json = GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
                if (!json.isJsonObject()) {
                    continue;
                }
                Set<ResourceLocation> outs = new HashSet<>();
                Set<ResourceLocation> ins = new HashSet<>();
                collectRecipe(json.getAsJsonObject(), outs, ins);
                inputs.addAll(ins);
                for (ResourceLocation out : outs) {
                    outputs.add(out);
                    if (!ins.isEmpty()) {
                        recipes.add(new RecipeJsonHolder.JsonRecipe(out, List.copyOf(ins)));
                    }
                }
            } catch (Exception e) {
                Elesora.LOGGER.warn("Failed to load recipe {}: {}", id, e.getMessage());
            }
        }
    }

    private static void collectRecipe(JsonObject object, Set<ResourceLocation> outputs,
            Set<ResourceLocation> inputs) {
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            String key = entry.getKey();
            if ("result".equals(key) || "output".equals(key)) {
                collectItemIds(entry.getValue(), outputs);
            } else if ("ingredient".equals(key) || "ingredients".equals(key) || "key".equals(key)
                    || "template".equals(key) || "base".equals(key) || "addition".equals(key)) {
                collectItemIds(entry.getValue(), inputs);
            } else if (entry.getValue().isJsonObject()) {
                collectRecipe(entry.getValue().getAsJsonObject(), outputs, inputs);
            }
        }
    }

    private static void collectItemIds(JsonElement element, Set<ResourceLocation> out) {
        if (element == null) {
            return;
        }
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                collectItemIds(child, out);
            }
            return;
        }
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            for (String idKey : new String[] { "id", "item" }) {
                if (object.has(idKey) && object.get(idKey).isJsonPrimitive()) {
                    addItem(object.get(idKey).getAsString(), out);
                }
            }
            for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
                if (entry.getValue().isJsonArray() || entry.getValue().isJsonObject()) {
                    collectItemIds(entry.getValue(), out);
                }
            }
            return;
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            addItem(element.getAsString(), out);
        }
    }

    private static void addItem(String name, Set<ResourceLocation> out) {
        if (name.startsWith("#")) {
            return;
        }
        ResourceLocation parsed = ResourceLocation.tryParse(name);
        if (parsed != null) {
            out.add(parsed);
        }
    }

    private static Set<ResourceLocation> loadLootItems(ResourceManager manager, Set<ResourceLocation> entityDrops,
            Map<ResourceLocation, Set<ResourceLocation>> entitySources,
            Set<ResourceLocation> worldTags,
            Set<ResourceLocation> entityTags) {
        Set<ResourceLocation> result = new HashSet<>();
        for (RuleResources.Entry entry : RuleResources.collect(manager, "loot_table",
                id -> id.getPath().endsWith(".json"))) {
            ResourceLocation id = entry.source();
            boolean entityTable = id.getPath().startsWith("loot_table/entities/");
            ResourceLocation entityId = entityTable ? entityFromLootTable(id) : null;
            Set<ResourceLocation> found = new HashSet<>();
            try (InputStream stream = entry.open()) {
                JsonElement json = GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
                collectNames(json, found, entityTable, worldTags, entityTags);
            } catch (Exception e) {
                Elesora.LOGGER.warn("Failed to load loot {}: {}", id, e.getMessage());
                continue;
            }
            result.addAll(found);
            if (entityTable) {
                entityDrops.addAll(found);
                if (entityId != null) {
                    for (ResourceLocation item : found) {
                        entitySources.computeIfAbsent(item, key -> new TreeSet<>()).add(entityId);
                    }
                }
            }
        }
        return Set.copyOf(result);
    }

    private static ResourceLocation entityFromLootTable(ResourceLocation file) {
        String path = file.getPath();
        String prefix = "loot_table/entities/";
        if (!path.startsWith(prefix) || !path.endsWith(".json")) {
            return null;
        }
        String tail = path.substring(prefix.length(), path.length() - ".json".length());
        if (tail.isEmpty()) {
            return null;
        }
        return ResourceLocation.tryParse(file.getNamespace() + ":" + tail);
    }

    private static void collectNames(JsonElement element, Set<ResourceLocation> out, boolean entityTable,
            Set<ResourceLocation> worldTags, Set<ResourceLocation> entityTags) {
        if (element == null) {
            return;
        }
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                collectNames(child, out, entityTable, worldTags, entityTags);
            }
            return;
        }
        if (!element.isJsonObject()) {
            return;
        }
        JsonObject object = element.getAsJsonObject();
        if (object.has("name") && object.get("name").isJsonPrimitive()) {
            String name = object.get("name").getAsString();
            boolean tagEntry = object.has("type")
                    && "minecraft:tag".equals(object.get("type").getAsString());
            if (tagEntry || name.startsWith("#")) {
                ResourceLocation tag = ResourceLocation.tryParse(
                        name.startsWith("#") ? name.substring(1) : name);
                if (tag != null) {
                    (entityTable ? entityTags : worldTags).add(tag);
                }
            } else {
                ResourceLocation parsed = ResourceLocation.tryParse(name);
                if (parsed != null) {
                    out.add(parsed);
                }
            }
        }
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            collectNames(entry.getValue(), out, entityTable, worldTags, entityTags);
        }
    }

    private static ResourceLocation itemIdOf(ResourceLocation file) {
        String path = file.getPath();
        String prefix = "binding/item/";
        if (!path.startsWith(prefix) || !path.endsWith(".json")) {
            return null;
        }
        String tail = path.substring(prefix.length(), path.length() - ".json".length());
        int slash = tail.indexOf('/');
        if (slash <= 0 || slash == tail.length() - 1) {
            return null;
        }
        return ResourceLocation.tryParse(tail.substring(0, slash) + ":" + tail.substring(slash + 1));
    }

    private static FormRules loadForms(ResourceManager manager) {
        ResourceLocation id = ResourceLocation.parse("elesora:rules/forms.json");
        try {
            var resource = RuleResources.get(manager, id);
            if (resource.isEmpty()) {
                Elesora.LOGGER.warn("Missing required rules: {}", id);
                return FormRules.EMPTY;
            }
            try (InputStream stream = resource.get().open()) {
                JsonElement json = GsonHelper.parse(
                        new InputStreamReader(stream, StandardCharsets.UTF_8));
                return FormRules.load(json, Elesora.LOGGER::warn);
            }
        } catch (Exception error) {
            Elesora.LOGGER.warn("Failed to load {}: {}", id, error.getMessage());
            return FormRules.EMPTY;
        }
    }

    private static <T> T load(ResourceManager manager, String path, Codec<T> codec, T fallback) {
        ResourceLocation id = ResourceLocation.parse("elesora:" + path);
        try {
            var resource = RuleResources.get(manager, id);
            if (resource.isEmpty()) {
                return fallback;
            }
            try (InputStream stream = resource.get().open()) {
                JsonElement json = GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
                return codec.parse(JsonOps.INSTANCE, json).result().orElseGet(() -> {
                    Elesora.LOGGER.warn("Failed to parse {}, using defaults", id);
                    return fallback;
                });
            }
        } catch (Exception e) {
            Elesora.LOGGER.warn("Failed to load {}, using defaults: {}", id, e.getMessage());
            return fallback;
        }
    }

    private static <T> T loadRequired(ResourceManager manager, String path, Codec<T> codec) {
        ResourceLocation id = ResourceLocation.parse("elesora:" + path);
        try {
            var resource = RuleResources.get(manager, id);
            if (resource.isEmpty()) {
                throw new IllegalStateException("Missing required rules: " + id);
            }
            try (InputStream stream = resource.get().open()) {
                JsonElement json = GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
                return codec.parse(JsonOps.INSTANCE, json).result()
                        .orElseThrow(() -> new IllegalStateException("Failed to parse required rules: " + id));
            }
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to load required rules: " + id, e);
        }
    }

    private static void publishFood(RuleSlices slices) {
        FoodSystem.setObservables(slices.foodObservables());
        FoodSystem.setOverrides(slices.foodOverrides());
    }

    @Override
    public @NotNull CompletableFuture<Void> reload(PreparationBarrier barrier, @NotNull ResourceManager manager,
            @NotNull ProfilerFiller prepareProfiler, @NotNull ProfilerFiller applyProfiler,
            @NotNull Executor prepareExecutor, @NotNull Executor applyExecutor) {
        AtomicReference<RulePublication.Generation> candidate = new AtomicReference<>();
        CompletableFuture<RulesSnapshot> prepared = CompletableFuture.supplyAsync(() -> {
            long baseHash = PUBLICATION.contentHash();
            long contentHash = hashResources(manager);
            List<RuleValidation.Diagnostic> diagnostics = new ArrayList<>();
            PeriodicLaw law = load(manager, "rules/periodic_law.json", PeriodicLaw.CODEC, PeriodicLaw.DEFAULT);
            MarkovNames names = load(manager, "rules/markov_en.json", MarkovNames.CODEC, MarkovNames.DEFAULT);
            TagRules tags = load(manager, "rules/tags.json", TagRules.CODEC, TagRules.DEFAULT);
            LanguageRules languages = load(manager, "rules/languages.json", LanguageRules.CODEC, LanguageRules.DEFAULT);
            EnchantRules enchant = loadRequired(manager, "rules/enchant.json", EnchantRules.CODEC);
            NamingRules naming = loadRequired(manager, "rules/naming.json", NamingRules.CODEC);
            Map<String, Map<String, String>> localized = new HashMap<>();
            for (String code : languages.codes()) {
                localized.put(code, load(manager, "lang/" + code + ".json",
                        Codec.unboundedMap(Codec.STRING, Codec.STRING), Map.of()));
            }
            ThermoRules thermo = loadRequired(manager, "rules/thermodynamics.json", ThermoRules.CODEC);
            KineticsRules kinetics = load(manager, "rules/kinetics.json", KineticsRules.CODEC, KineticsRules.DEFAULT);
            Observables observables = loadObservables(manager);
            Map<ResourceLocation, JsonElement> tree = loadTree(manager, "binding");
            List<ProjectionSpec> projections = decodeAll(tree, "projection",
                    ProjectionSpec::decode, diagnostics::add);
            List<AnchorSpec> anchors = decodeAll(tree, "anchor", AnchorSpec::decode, diagnostics::add);
            List<ContributionSpec> contributions = new ArrayList<>(
                    decodeAll(tree, "contribution", ContributionSpec::decode, diagnostics::add));
            List<GeneratedSpec> generated = decodeAll(tree, "generated", GeneratedSpec::decode, diagnostics::add);
            for (GeneratedSpec spec : generated) {
                for (RuleValidation.Diagnostic diagnostic : RuleValidation.warnings(
                        "elesora:binding/generated", spec.mismatchWarning().stream().toList())) {
                    Elesora.LOGGER.warn(diagnostic.message());
                }
            }
            Map<ResourceLocation, BlockProperties> blockProperties = GeneratedSources.blockProperties();
            for (GeneratedSpec spec : generated) {
                if ("block/properties".equals(spec.source())) {
                    Map<ResourceLocation, BlockProperties> properties = new LinkedHashMap<>(blockProperties);
                    for (BlockPropertyOverride override : decodeAll(tree, "block_property",
                            BlockPropertyOverride::decode, diagnostics::add)) {
                        BlockProperties base = properties.get(override.id());
                        if (base != null) {
                            properties.put(override.id(), override.apply(base));
                        }
                    }
                    blockProperties = Map.copyOf(properties);
                }
            }
            contributions.addAll(GeneratedSources.contributions(generated, contributions));
            List<ReactionSpec> reactions = decodeAll(tree, "reaction", ReactionSpec::decode, diagnostics::add);
            List<RoleSpec> roles = decodeAll(tree, "role", RoleSpec::decode, diagnostics::add);
            List<MediumSpec> media = decodeAll(tree, "medium", MediumSpec::decode, diagnostics::add);
            List<ConversionSpec> conversions = decodeAll(tree, "conversion", ConversionSpec::decode, diagnostics::add);
            List<DomainSpec> domains = decodeAll(tree, "domain", DomainSpec::decode, diagnostics::add);

            var traits = decodeAll(tree, "trait", TraitRuleSpec::decode, diagnostics::add);
            if (traits.stream().map(TraitRuleSpec::id)
                    .distinct().count() != traits.size()) {
                throw new IllegalArgumentException("Duplicate trait rule ids");
            }

            Map<String, String> palette = load(manager, "rules/palette.json",
                    Codec.unboundedMap(Codec.STRING, Codec.STRING), Map.of());
            Map<String, String> assets = load(manager, "rules/assets.json",
                    Codec.unboundedMap(Codec.STRING, Codec.STRING), Map.of());
            List<ContainerViewSpec> containerViews = decodeAll(tree, "container_view",
                    ContainerViewSpec::decode, diagnostics::add);
            List<ContainerContentSpec> containerContents = decodeAll(tree, "container_content",
                    ContainerContentSpec::decode, diagnostics::add);
            List<PrimitiveSpec> primitiveSpecs = decodeAll(tree, "exception", PrimitiveSpec::decode, diagnostics::add);
            List<FieldSpec> fieldSpecs = decodeAll(tree, "field", FieldSpec::decode, diagnostics::add);
            List<StructureSpec> structureSpecs = decodeAll(tree, "structure", StructureSpec::decode, diagnostics::add);
            List<ClassSpec> classSpecs = decodeAll(tree, "class", ClassSpec::decode, diagnostics::add);
            List<OrganSpec> organs = decodeAll(tree, "organ", OrganSpec::decode, diagnostics::add);
            List<EnvironmentSpec> environments = decodeAll(tree, "environment", EnvironmentSpec::decode,
                    diagnostics::add);
            List<AbsorbentSpec> absorbents = decodeAll(tree, "absorbent", AbsorbentSpec::decode, diagnostics::add);
            List<MotifSpec> motifs = decodeAll(tree, "motif", MotifSpec::decode, diagnostics::add);
            IsotopeRules isotopes = load(manager, "rules/isotopes.json",
                    IsotopeRules.CODEC, IsotopeRules.DEFAULT);
            PotionContentRules potionContents = load(manager, "rules/potion_content.json",
                    PotionContentRules.CODEC, PotionContentRules.DEFAULT);
            List<PotionSpec> potions = decodeAll(tree, "potion", PotionSpec::decode, diagnostics::add);
            List<String> solverStages = load(manager, "rules/solver.json",
                    SolverStages.CODEC, SolverStages.DEFAULT);
            DebugSceneRules debugScene = load(manager, "rules/debug_scene.json",
                    DebugSceneRules.CODEC, DebugSceneRules.DEFAULT);
            FormRules forms = loadForms(manager);
            FormPropertiesRules formProperties = load(manager, "rules/form_properties.json",
                    FormPropertiesRules.CODEC, FormPropertiesRules.DEFAULT);
            FormKineticsRules formKinetics = load(manager, "rules/form_kinetics.json",
                    FormKineticsRules.CODEC, FormKineticsRules.DEFAULT);
            FormConversionRules formConversions = load(manager, "rules/form_conversions.json",
                    FormConversionRules.CODEC, FormConversionRules.DEFAULT);
            FormCapabilitiesRules formCapabilities = load(manager, "rules/form_capabilities.json",
                    FormCapabilitiesRules.CODEC, FormCapabilitiesRules.DEFAULT);
            FireworkRules fireworkRules = FireworkRules.load(
                    decodeAll(tree, "firework", FireworkSpec::decode, diagnostics::add),
                    Elesora.LOGGER::warn);
            List<SourceSpec> sources = decodeAll(tree, "source", SourceSpec::decode, diagnostics::add);
            List<AlloySpec> alloys = decodeAll(tree, "alloy", AlloySpec::decode, diagnostics::add);
            List<StorageSpec> storage = decodeAll(tree, "storage", StorageSpec::decode, diagnostics::add);
            for (RuleValidation.Diagnostic diagnostic : RuleValidation.storage("elesora:binding/storage", storage)) {
                Elesora.LOGGER.warn("storage rules: {}", diagnostic.message());
                diagnostics.add(diagnostic);
            }
            List<GeoEnvironmentSpec> geoEnvironments = decodeAll(tree, "geo_environment", GeoEnvironmentSpec::decode,
                    diagnostics::add);
            EquipmentRules equipmentRules = load(manager, "rules/equipment.json",
                    EquipmentRules.CODEC, EquipmentRules.DEFAULT);
            Map<ResourceLocation, EquipmentSpec> equipment = new LinkedHashMap<>();
            for (EquipmentSpec spec : EquipmentSources.tier(generated)) {
                equipment.put(spec.id(), spec);
            }
            for (EquipmentSpec spec : EquipmentSources.armor(generated)) {
                equipment.put(spec.id(), spec);
            }
            for (EquipmentSpec spec : decodeAll(tree, "equipment", EquipmentSpec::decode, diagnostics::add)) {
                equipment.put(spec.id(), spec);
            }
            BindingRules binding = new BindingRules(observables, projections, anchors, List.copyOf(contributions),
                    loadItems(manager), decodeAll(tree, "variant", VariantSpec::decode, diagnostics::add),
                    decodeAll(tree,"functional_material",FunctionalMaterialSpec::decode,diagnostics::add));
            diagnostics.addAll(RuleValidation.binding("elesora:binding", binding));
            Map<ResourceLocation, NumberProvider> baseValues = loadProviders(manager, "binding/value", "values");
            Map<ResourceLocation, NumberProvider> values = new HashMap<>(baseValues);
            Map<ResourceLocation, NumberProvider> counts = loadProviders(manager, "binding/count", "counts");
            List<FoodOverrideSpec> foodOverrides = loadFoodOverrides(manager);
            Map<ResourceLocation, FoodOverrideSpec> overrideMap = FoodOverrides.index(foodOverrides);
            Map<ResourceLocation, FoodObservable> foods = FoodOverrides.apply(
                    GeneratedSources.foods(generated), overrideMap);
            values.putAll(GeneratedSources.foodValues(foods, baseValues));
            AmbientProfile ambient = load(manager, "rules/ambient.json", AmbientProfile.CODEC, AmbientProfile.EMPTY);
            GasRules gas = load(manager, "rules/gas.json", GasRules.CODEC, GasRules.DEFAULT);
            FluidRules liquid = load(manager, "rules/fluid.json",
                    FluidRules.CODEC, FluidRules.DEFAULT);
            ExtractionRules extraction = load(manager, "rules/extraction.json",
                    ExtractionRules.CODEC, ExtractionRules.DEFAULT);
            HeatRules heat = load(manager, "rules/heat.json", HeatRules.CODEC, HeatRules.DEFAULT);
            PorosityRules porosity = load(manager, "rules/porosity.json",
                    PorosityRules.CODEC, PorosityRules.DEFAULT);
            ReservoirRules reservoir = load(manager, "rules/reservoir.json",
                    ReservoirRules.CODEC, ReservoirRules.DEFAULT);
            for (RuleValidation.Diagnostic diagnostic : RuleValidation.reservoir("elesora:rules/reservoir.json",
                    reservoir)) {
                Elesora.LOGGER.warn(diagnostic.message());
            }
            Elesora.LOGGER.info("gas rules: ambient={} diffusion={} turbulence={} vent={}",
                    gas.ambientPressure(), gas.diffusion(), gas.turbulence(), gas.boundaryVent());
            Elesora.LOGGER.info("extraction rules: medium_fraction={} exponent={} equilibrium={}",
                    extraction.mediumFraction(), extraction.distributionExponent(),
                    extraction.equilibriumRatio());
            ContainerRules containers = loadContainers(manager);
            diagnostics.addAll(RuleValidation.containers("elesora:binding/container", containers));
            MaterialClasses materialClasses = load(manager, "rules/material_classes.json",
                    MaterialClasses.CODEC, MaterialClasses.EMPTY);
            MassRules mass = load(manager, "rules/mass.json", MassRules.CODEC, MassRules.DEFAULT);
            PropertyRules properties = load(manager, "rules/properties.json",
                    PropertyRules.CODEC, PropertyRules.DEFAULT);
            BiologyRules biology = load(manager, "rules/biology.json",
                    BiologyRules.CODEC, BiologyRules.DEFAULT);
            ObjectRules objects = load(manager, "rules/objects.json",
                    ObjectRules.CODEC, ObjectRules.DEFAULT);
            ContinuityRules continuity = load(manager, "rules/continuity.json",
                    ContinuityRules.CODEC, ContinuityRules.DEFAULT);
            AxisMap axes = loadAxes(manager);
            List<NicheSpec> niches = decodeAll(tree, "niche",
                    json -> NicheSpec.CODEC.parse(JsonOps.INSTANCE, json), diagnostics::add);
            VolumeRules volumes = loadVolumes(manager);
            MineralRules minerals = loadMineralRules(manager);
            List<AtmosphereSpec> atmospheres = decodeAll(tree, "atmosphere", AtmosphereSpec::decode, diagnostics::add);
            Set<ResourceLocation> lootEntityDrops = new HashSet<>();
            Map<ResourceLocation, Set<ResourceLocation>> lootEntitySources = new TreeMap<>();
            Set<ResourceLocation> lootWorldTags = new LinkedHashSet<>();
            Set<ResourceLocation> lootEntityTags = new LinkedHashSet<>();
            Set<ResourceLocation> lootItems = loadLootItems(manager, lootEntityDrops, lootEntitySources,
                    lootWorldTags, lootEntityTags);
            Set<ResourceLocation> recipeOutputsJson = new HashSet<>();
            Set<ResourceLocation> recipeInputsJson = new HashSet<>();
            List<RecipeJsonHolder.JsonRecipe> jsonRecipes = new ArrayList<>();
            loadRecipeJson(manager, recipeOutputsJson, recipeInputsJson, jsonRecipes);
            Map<ResourceLocation, JsonElement> predicates = loadPredicates(manager);
            ViewSpecs views = new ViewSpecs(blockProperties, reactions, roles, media, conversions, domains, traits,
                    palette, assets, containerViews, containerContents, primitiveSpecs, fieldSpecs,
                    structureSpecs, classSpecs, absorbents, motifs, sources, atmospheres, recipeOutputsJson,
                    recipeInputsJson, jsonRecipes, isotopes, potionContents, potions, solverStages, gas, liquid,
                    extraction, heat, porosity, reservoir, debugScene, formProperties, formKinetics,
                    formConversions, formCapabilities, fireworkRules, contentHash);
            diagnostics.addAll(RuleValidation.stages("elesora:rules/solver.json",
                    views.solverStages(), SolverStages::known));
            RulesSnapshot snapshot = new RulesSnapshot(law, names, tags, Map.copyOf(localized), thermo, kinetics,
                    binding,
                    ambient, containers, mass, properties, biology, objects, continuity, axes, niches, volumes,
                    minerals,
                    lootItems, lootEntityDrops, Map.copyOf(values), counts, predicates, materialClasses, forms,
                    alloys, storage, geoEnvironments, equipmentRules, Map.copyOf(equipment), views,
                    organs, environments, enchant, naming, GeneratedSources.biomassEnabled(generated),
                    lootEntitySources);
            candidate.set(new RulePublication.Generation(snapshot, views,
                    new RuleSlices(snapshot, views, foods, overrideMap),
                    List.copyOf(lootWorldTags), List.copyOf(lootEntityTags),
                    List.copyOf(diagnostics), views.contentHash(), baseHash));
            return snapshot;
        }, prepareExecutor);

        CompletableFuture<?> waited = barrier.wait(prepared);
        return waited.thenRunAsync(() -> {
            RulesSnapshot snapshot = prepared.join();
            ViewSpecs views = snapshot.views();
            RulePublication.Generation publication = candidate.get();
            if (publication.snapshot() != snapshot || publication.views() != views) {
                throw new IllegalStateException("rules candidate does not match prepared snapshot");
            }
            RuleValidation.Decision decision = RuleValidation.decision(
                    PUBLICATION.current() != null, publication.diagnostics());
            if (decision != RuleValidation.Decision.PUBLISH) {
                String message = RuleValidation.rejectionMessage(publication.diagnostics());
                if (decision == RuleValidation.Decision.REJECT_FAIL_FIRST) {
                    throw new IllegalStateException("rules generation rejected on first load: " + message);
                }
                Elesora.LOGGER.warn("rules generation rejected; keeping previous generation: {}", message);
                return;
            }
            PUBLICATION.publish(publication, generation -> {
                RulesSnapshot written = generation.snapshot();
                ViewSpecs writtenViews = generation.views();
                RuleSlices writtenSlices = generation.slices();
                LootTagCollector.clear();
                for (ResourceLocation tag : generation.lootWorldTags()) {
                    LootTagCollector.add(tag, false);
                }
                for (ResourceLocation tag : generation.lootEntityTags()) {
                    LootTagCollector.add(tag, true);
                }
                publishFood(writtenSlices);
                ElesoraRules.set(written.law(), written.names());
                TagRegistry.set(written.tags());
                LocalizedNames.set(written.localized());
                EnchantRules.Holder.set(written.enchantRules());
                NamingRules.Holder.set(written.namingRules());
                ThermoHolder.set(written.thermo());
                KineticsHolder.set(written.kinetics());
                BindingRulesHolder.set(written.binding());
                NumberProviders.set(written.values(), written.counts());
                AmbientProfileHolder.set(written.ambient());
                ContainerRulesHolder.set(written.containers());
                MassRulesHolder.set(written.mass());
                ElementMass.setModel(written.mass().atomic());
                PropertyRulesHolder.set(written.properties());
                BiologyRulesHolder.set(written.biology());
                OrganHolder.set(written.organs());
                EnvironmentHolder.set(written.environments());
                Biomass.setGeneratedEnabled(written.biomassGenerated());
                ObjectRulesHolder.set(written.objects());
                ContinuityHolder.set(written.continuity());
                AxisMapHolder.set(written.axes());
                NicheHolder.set(written.niches());
                VolumeHolder.set(written.volumes());
                MineralHolder.set(written.minerals());
                AlloyHolder.set(written.alloys());
                StorageHolder.set(written.storage());
                GeoEnvironmentHolder.set(written.geoEnvironments());
                EquipmentRulesHolder.set(written.equipmentRules());
                EquipmentHolder.set(List.copyOf(written.equipment().values()));
                LootSourceHolder.set(written.entityDrops(), written.lootItems(), written.entitySources());
                PredicateSpecs.set(written.predicates());
                MaterialClassesHolder.set(written.materialClasses());
                BlockPropertiesHolder.set(writtenViews.blockProperties());
                ReactionHolder.set(writtenViews.reactions());
                RoleHolder.set(writtenViews.roles());
                MediumHolder.set(writtenViews.media());
                ConversionHolder.set(writtenViews.conversions());
                DomainHolder.set(writtenViews.domains());
                TraitRules.set(writtenViews.traitRules());
                ColorRules.set(writtenViews.palette());
                AssetIndex.set(writtenViews.assets());
                ContainerViewSpec.Holder.set(writtenViews.containerViews());
                ContainerContentSpec.Holder.set(writtenViews.containerContents());
                PrimitiveSpec.Holder.set(writtenViews.primitiveSpecs());
                FieldSpec.Holder.set(writtenViews.fieldSpecs());
                StructureSpec.Holder.set(writtenViews.structureSpecs());
                ClassSpec.Holder.set(writtenViews.classSpecs());
                AbsorbentSpec.Holder.set(writtenViews.absorbents());
                MotifSpec.Holder.set(writtenViews.motifs());
                SourceHolder.set(writtenViews.sources());
                AtmosphereHolder.set(writtenViews.atmospheres());
                RecipeJsonHolder.set(writtenViews.recipeOutputs(), writtenViews.recipeInputs(),
                        writtenViews.jsonRecipes());
                IsotopeRules.set(writtenViews.isotopes());
                PotionContentRules.set(writtenViews.potionContents());
                PotionBinding.Holder.set(writtenViews.potions());
                SolverStages.set(writtenViews.solverStages());
                GasRulesHolder.set(writtenViews.gas());
                FluidRules.set(writtenViews.fluid());
                ExtractionRules.Holder.set(writtenViews.extraction());
                HeatRules.Holder.set(writtenViews.heat());
                PorosityRules.Holder.set(writtenViews.porosity());
                ReservoirRules.Holder.set(writtenViews.reservoir());
                DebugSceneRules.Holder.set(writtenViews.debugScene());
                FormRulesHolder.set(written.forms());
                FormPropertiesRules.Holder.set(writtenViews.formProperties());
                FormKineticsRules.Holder.set(writtenViews.formKinetics());
                FormConversionRules.Holder.set(writtenViews.formConversions());
                FormCapabilitiesRules.Holder.set(writtenViews.formCapabilities());
                FireworkRulesHolder.set(writtenViews.fireworkRules());
            });
        }, applyExecutor);
    }

    private static void afterPublish(RulePublication.Generation generation) {
        RulesSnapshot snapshot = generation.snapshot();
        ViewSpecs views = generation.views();
        Elesora.LOGGER.info("equipment alloy: {} alloys, {} storage, {} geo environments, {} equipment specs",
                snapshot.alloys().size(), snapshot.storage().size(),
                snapshot.geoEnvironments().size(), snapshot.equipment().size());
        Elesora.LOGGER.info("material classes: {} item tools, {} block tools, {} item groups, {} block groups",
                snapshot.materialClasses().itemTools().size(),
                snapshot.materialClasses().blockTools().size(),
                snapshot.materialClasses().itemGroups().size(),
                snapshot.materialClasses().blockGroups().size());
        Elesora.LOGGER.info("binding potions: {} mixtures", views.potions().size());
        for (RuleValidation.Diagnostic diagnostic : RuleValidation.warnings(
                "elesora:rules/potion_content.json",
                PotionBinding.consistencyWarnings(PotionBinding.vanillaEffects()))) {
            Elesora.LOGGER.warn("potion consistency: {}", diagnostic.message());
        }
        Elesora.LOGGER.info("firework rules: {} shapes, {} trail tags, {} twinkle tags",
                views.fireworkRules().shapes().size(), views.fireworkRules().trailTags().size(),
                views.fireworkRules().twinkleTags().size());
        Elesora.LOGGER.info("forms: {} entries", snapshot.forms().size());
        Elesora.LOGGER.info("form properties: {} form profiles", views.formProperties().forms().size());
        Elesora.LOGGER.info("form conversions: {} units, {} rules",
                views.formConversions().units().size(), views.formConversions().conversions().size());
        Elesora.LOGGER.info("form capabilities: {} entries",
                views.formCapabilities().capabilities().size());
        Elesora.LOGGER.info("loot items: {} world, {} entity, {} predicates", snapshot.lootItems().size(),
                snapshot.entityDrops().size(), PredicateSpecs.size());
        for (RuleValidation.Diagnostic diagnostic : RuleValidation.containers("elesora:binding/container",
                snapshot.containers())) {
            Elesora.LOGGER.warn("container rules: {}", diagnostic.message());
        }
        Elesora.LOGGER.info("number providers loaded: {} values, {} counts",
                snapshot.values().size(), snapshot.counts().size());
        Elesora.LOGGER.info("generated food: {} edible items, {} overrides",
                FoodSystem.observableCount(), FoodSystem.overrideCount());
        FoodAudit.Report foodAudit = FoodAudit.audit(FoodSystem.observables(),
                FoodSystem.overrides(), GeneratedSources.edibleItems());
        for (RuleValidation.Diagnostic diagnostic : RuleValidation.food("elesora:binding/food", foodAudit)) {
            Elesora.LOGGER.warn("food coverage: {} has no generated or override", diagnostic.target());
        }
        Elesora.LOGGER.info("binding stages: {} | container views: {}",
                SolverStages.order(),
                ContainerViewSpec.Holder.all().size());
        for (RuleValidation.Diagnostic diagnostic : RuleValidation.stages("elesora:rules/solver.json",
                SolverStages.order(),
                SolverStages::known)) {
            Elesora.LOGGER.warn("binding stage: unknown {}", diagnostic.target());
        }
        Elesora.LOGGER.info("block properties: {} blocks", BlockPropertiesHolder.size());
        Elesora.LOGGER.info("reactions: {} entries", ReactionHolder.size());
        Elesora.LOGGER.info("roles: {} entries", RoleHolder.size());
        Elesora.LOGGER.info("biology: {} organs, {} environments",
                OrganHolder.size(), EnvironmentHolder.size());
        Elesora.LOGGER.info("media: {} entries", MediumHolder.size());
        Elesora.LOGGER.info("conversions: {} entries", ConversionHolder.size());
        Elesora.LOGGER.info("motifs: {} entries", MotifSpec.Holder.size());
        Elesora.LOGGER.info("sources: {} items", SourceHolder.size());
        Elesora.LOGGER.info("atmospheres: {} dimensions", AtmosphereHolder.size());
        Elesora.LOGGER.info(
                "binding rules loaded: {} projections, {} anchors, {} contributions, {} observables, {} variants, {} containers",
                snapshot.binding().projections().size(),
                snapshot.binding().anchors().size(),
                snapshot.binding().contributions().size(),
                snapshot.binding().observables().weights().size(),
                snapshot.binding().variants().size(),
                snapshot.containers().containers().size());
        for (RuleValidation.Diagnostic diagnostic : RuleValidation.binding("elesora:binding", snapshot.binding())) {
            Elesora.LOGGER.warn("binding rules: {}", diagnostic.message());
        }
        for (RuleValidation.Diagnostic diagnostic : RuleValidation.biology("elesora:binding/organ",
                snapshot.biology())) {
            Elesora.LOGGER.warn("biology audit: {}", diagnostic.message());
        }
        Porosity.clear();
        Predicates.clear();
        CompositionSolver.stampRules(generation.contentHash());
        Elesora.markBindingsDirty();
    }
}
