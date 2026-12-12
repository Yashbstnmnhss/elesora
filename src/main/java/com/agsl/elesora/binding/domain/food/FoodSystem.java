package com.agsl.elesora.binding.domain.food;

import com.agsl.elesora.binding.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;

public final class FoodSystem {
    private static final int MAX_ATOMS = 8;

    public record Nutrients(int hydrogen, int oxygen, int carbon, int protein) {
    }

    private FoodSystem() {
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
        if (hydrogen == null || oxygen == null) {
            return Optional.empty();
        }
        List<ElementCount> composition = new ArrayList<>();
        add(composition, hydrogen, nutrients.hydrogen());
        add(composition, oxygen, nutrients.oxygen() + variant);
        if (carbon != null) {
            add(composition, carbon, nutrients.carbon());
        }
        if (nitrogen != null) {
            add(composition, nitrogen, nutrients.protein());
        }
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
}
