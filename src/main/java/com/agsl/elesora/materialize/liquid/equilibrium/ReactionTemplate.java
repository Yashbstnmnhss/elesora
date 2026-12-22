package com.agsl.elesora.materialize.liquid.equilibrium;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.ElementVariantKey;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record ReactionTemplate(String id, List<Component> reactants, List<Component> products) {
    public record Component(CompositionData species, int coefficient) {
        public Component {
            if (species == null || species.empty() || coefficient == 0) {
                throw new IllegalArgumentException("Reaction component requires species and non-zero coefficient");
            }
        }
    }

    public ReactionTemplate {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Reaction id is required");
        }
        reactants = List.copyOf(reactants == null ? List.of() : reactants);
        products = List.copyOf(products == null ? List.of() : products);
        if (reactants.isEmpty() || products.isEmpty()) {
            throw new IllegalArgumentException("Reaction requires reactants and products");
        }
        validateBalance(reactants, products);
    }

    private static void validateBalance(List<Component> reactants, List<Component> products) {
        Map<ElementVariantKey, Long> balance = new LinkedHashMap<>();
        for (Component component : reactants) {
            add(component, -1L, balance);
        }
        for (Component component : products) {
            add(component, 1L, balance);
        }
        if (balance.values().stream().anyMatch(value -> value != 0L)) {
            throw new IllegalArgumentException("Reaction is not balanced by element variants");
        }
    }

    private static void add(Component component, long direction, Map<ElementVariantKey, Long> balance) {
        for (ElementCount count : component.species().counts()) {
            long value = (long) component.coefficient() * count.count() * direction;
            balance.merge(ElementVariantKey.of(count), value, Math::addExact);
        }
    }
}
