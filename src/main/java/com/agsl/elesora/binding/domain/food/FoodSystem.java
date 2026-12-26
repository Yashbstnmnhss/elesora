package com.agsl.elesora.binding.domain.food;

import com.agsl.elesora.binding.NumberProviders;
import com.agsl.elesora.binding.Primitive;
import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.biology.Biomass;
import com.agsl.elesora.binding.biology.OrganHolder;
import com.agsl.elesora.binding.medium.RoleHolder;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.TagDefinition;
import com.agsl.elesora.substance.element.TagRegistry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.function.Function;

public final class FoodSystem {
    private static final int MAX_ATOMS = 8;
    private static volatile Map<ResourceLocation, FoodObservable> observables = Map.of();
    private static volatile Map<ResourceLocation, FoodOverrideSpec> overrides = Map.of();

    private FoodSystem() {
    }

    public static void setObservables(Map<ResourceLocation, FoodObservable> value) {
        observables = value == null ? Map.of() : Map.copyOf(value);
    }

    public static void setOverrides(Map<ResourceLocation, FoodOverrideSpec> value) {
        Map<ResourceLocation, FoodOverrideSpec> copy =
                new TreeMap<>(Comparator.comparing(ResourceLocation::toString));
        if (value != null) {
            copy.putAll(value);
        }
        overrides = Collections.unmodifiableMap(copy);
    }

    public static Map<ResourceLocation, FoodOverrideSpec> overrides() {
        return overrides;
    }

    public static int overrideCount() {
        return overrides.size();
    }

    public static Map<ResourceLocation, FoodObservable> observables() {
        return observables;
    }

    public static FoodObservable observable(ResourceLocation id) {
        return observables.get(id);
    }

    public static int observableCount() {
        return observables.size();
    }

    public static void clear() {
        observables = Map.of();
        overrides = Map.of();
    }

    private static ResourceLocation valueId(String name, ResourceLocation id) {
        return ResourceLocation.fromNamespaceAndPath("elesora",
                "values/" + name + "/" + id.getNamespace() + "/" + id.getPath());
    }

    public static int nutrition(ResourceLocation id) {
        return (int) Math.round(NumberProviders.value(valueId("food_nutrition", id), id, "food"));
    }

    public static double saturation(ResourceLocation id) {
        return NumberProviders.value(valueId("food_saturation", id), id, "food");
    }

    public static Map<String, Double> responses(ResourceLocation id) {
        return responses(observables.get(id));
    }

    public static Map<String, Double> responses(FoodObservable observable) {
        if (observable == null) {
            return Map.of();
        }
        Set<String> tags = new LinkedHashSet<>();
        for (FoodObservable.Effect effect : observable.effects()) {
            String effectId = effect.effect().getPath();
            for (TagDefinition definition : TagRegistry.get().tags()) {
                if (definition.effects().containsKey(effectId)) {
                    tags.add(definition.id());
                }
            }
        }
        return TagRegistry.resolveEffects(tags);
    }

    public record Content(Primitive.Kind kind, ResourceLocation shell, String content) {
    }

    public static Content content(ResourceLocation id) {
        return content(observables.get(id), id);
    }

    public static Content content(FoodObservable observable, ResourceLocation id) {
        if (observable == null || observable.returnedContainer() == null || id == null) {
            return null;
        }
        return new Content(Primitive.Kind.CONTENT, observable.returnedContainer(), id.getPath());
    }

    public static boolean containerInSupport(List<RecipeGraph.Edge> edges, ResourceLocation container) {
        for (RecipeGraph.Edge edge : edges) {
            if (edge.selfReferential()) {
                continue;
            }
            for (RecipeGraph.Slot slot : edge.slots()) {
                if (slot.candidates().contains(container)) {
                    return true;
                }
            }
        }
        return false;
    }

    public static Optional<List<ElementCount>> recipeContent(ResourceLocation target, ResourceLocation shell,
                                                              List<RecipeGraph.Edge> edges,
                                                              Function<ResourceLocation, List<ElementCount>> source) {
        List<ElementCount> agreed = null;
        for (var edge : edges) {
            if (edge.selfReferential() || !target.equals(edge.output())) {
                continue;
            }
            int shells = 0;
            var atoms = new ArrayList<ElementCount>();
            for (var slot : edge.slots()) {
                if (slot.candidates().equals(List.of(shell))) {
                    shells++;
                    continue;
                }
                if (slot.candidates().isEmpty() || slot.candidates().contains(shell)
                        || slot.candidates().contains(target) || slot.candidates().size() >= RecipeGraph.MAX_CANDIDATES) {
                    return Optional.empty();
                }
                List<ElementCount> slotValue = null;
                for (var candidate : slot.candidates()) {
                    var counts = source.apply(candidate);
                    if (counts == null || counts.isEmpty()) {
                        return Optional.empty();
                    }
                    var canonical = new SpeciesIdentity(counts, Optional.empty()).counts();
                    if (slotValue != null && !slotValue.equals(canonical)) {
                        return Optional.empty();
                    }
                    slotValue = canonical;
                }
                atoms.addAll(slotValue);
            }
            if (shells != 1 || atoms.isEmpty() || edge.count() != 1) {
                return Optional.empty();
            }
            var value = new SpeciesIdentity(atoms, Optional.empty()).counts();
            if (agreed != null && !agreed.equals(value)) {
                return Optional.empty();
            }
            agreed = value;
        }
        return Optional.ofNullable(agreed);
    }

    public record Cooking(Primitive.Kind kind, ResourceLocation base) {
    }

    public static Cooking cooking(List<RecipeGraph.Edge> edges) {
        ResourceLocation base = null;
        for (RecipeGraph.Edge edge : edges) {
            if (edge.selfReferential()) {
                continue;
            }
            if (!Set.of("minecraft:smelting", "minecraft:smoking", "minecraft:campfire_cooking").contains(edge.type())
                    || edge.slots().size() != 1 || edge.slots().getFirst().candidates().size() != 1) {
                return null;
            }
            var input = edge.slots().getFirst().candidates().getFirst();
            if (base != null && !base.equals(input)) {
                return null;
            }
            base = input;
        }
        return base == null ? null : new Cooking(Primitive.Kind.STATE, base);
    }

    public static Optional<List<ElementCount>> cookedComposition(ElementTable table, ResourceLocation source,
                                                                  List<ElementCount> raw) {
        var biomass = Biomass.generated(source);
        var organ = biomass == null ? null : OrganHolder.byId(biomass.organ());
        if (organ == null || organ.labileRoles().isEmpty()) {
            return Optional.empty();
        }
        var losses = new TreeMap<ElementVariantKey, Integer>();
        for (var entry : organ.labileRoles().entrySet()) {
            int element = RoleHolder.select(table, entry.getKey());
            if (element < 0) {
                return Optional.empty();
            }
            losses.merge(new ElementVariantKey(element, ElementCount.MAIN_VARIANT), entry.getValue(), Math::addExact);
        }
        return removeLabile(raw, losses);
    }

    public static Optional<List<ElementCount>> removeLabile(List<ElementCount> raw, Map<ElementVariantKey, Integer> losses) {
        var counts = new TreeMap<ElementVariantKey, Integer>();
        for (var count : raw) {
            counts.merge(ElementVariantKey.of(count), count.count(), Math::addExact);
        }
        if (losses.isEmpty()) {
            return Optional.empty();
        }
        for (var entry : losses.entrySet()) {
            int available = counts.getOrDefault(entry.getKey(), 0);
            int loss = entry.getValue();
            if (loss <= 0 || available < loss) {
                return Optional.empty();
            }
            if (available == loss) {
                counts.remove(entry.getKey());
            } else {
                counts.put(entry.getKey(), available - loss);
            }
        }
        if (counts.isEmpty()) {
            return Optional.empty();
        }
        var result = counts.entrySet().stream().map(entry -> new ElementCount(entry.getKey().elementIndex(),
                entry.getKey().variantId(), entry.getValue())).toList();
        return Optional.of(new SpeciesIdentity(result, Optional.empty()).counts());
    }

    public static Nutrients nutrients(ItemStack stack) {
        var food = stack.get(DataComponents.FOOD);
        if (food == null) {
            return null;
        }
        int nutrition = Math.max(1, Math.min(20, food.nutrition()));
        double saturation = Math.max(0.0, Math.min(20.0, food.saturation()));
        int carbon = 1 + (int) Math.round(nutrition * 0.6);
        int hydrogen = 2 + (int) Math.round(saturation * 0.5);
        int oxygen = 1 + (int) Math.round(saturation * 0.35);
        int protein = nutrition >= 12 ? 3 : nutrition >= 8 ? 2 : 1;
        return new Nutrients(hydrogen, oxygen, carbon, protein);
    }

    public static Optional<List<ElementCount>> compose(ElementTable table, Nutrients nutrients,
                                                       int variant) {
        if (table == null || table.elements().isEmpty() || nutrients == null) {
            return Optional.empty();
        }
        Element hydrogen = pick(table, element -> element.valence() == 1,
                Comparator.comparingDouble(Element::cohesion)
                        .thenComparingInt(Element::index));
        Element oxygen = pick(table, element -> element.valence() == 2,
                Comparator.comparingDouble(Element::affinity).reversed()
                        .thenComparingInt(Element::index));
        Element carbon = pick(table, element -> element.valence() >= 3,
                Comparator.comparingDouble(Element::energy).reversed()
                        .thenComparingInt(Element::index));
        Element nitrogen = pick(table, element -> element.valence() >= 3,
                Comparator.comparingDouble(Element::affinity).reversed()
                        .thenComparingInt(Element::index));
        List<ElementCount> composition = new ArrayList<>();
        add(composition, hydrogen, nutrients.hydrogen());
        add(composition, oxygen, nutrients.oxygen() + variant);
        add(composition, carbon, nutrients.carbon());
        add(composition, nitrogen, nutrients.protein());
        if (composition.isEmpty()) {
            return Optional.empty();
        }
        composition.sort(Comparator.comparingInt(ElementCount::elementIndex));
        return Optional.of(List.copyOf(composition));
    }

    private static Element pick(ElementTable table, Predicate<Element> rule,
                                Comparator<Element> order) {
        return table.elements().stream().filter(rule).min(order).orElse(null);
    }

    private static void add(List<ElementCount> composition, Element element, int count) {
        if (element == null || count <= 0) {
            return;
        }
        for (int i = 0; i < composition.size(); i++) {
            ElementCount entry = composition.get(i);
            if (entry.elementIndex() == element.index()) {
                composition.set(i, new ElementCount(entry.elementIndex(), entry.count() + count));
                return;
            }
        }
        composition.add(new ElementCount(element.index(), count));
    }

    public record Nutrients(int hydrogen, int oxygen, int carbon, int protein) {
    }
}
