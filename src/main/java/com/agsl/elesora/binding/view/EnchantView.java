package com.agsl.elesora.binding.view;

import com.agsl.elesora.binding.Bundle;
import com.agsl.elesora.binding.EnchantRules;
import com.agsl.elesora.binding.StructureKind;
import com.agsl.elesora.binding.compile.BindingSolver;
import com.agsl.elesora.binding.query.Binding;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class EnchantView {
    private EnchantView() {
    }

    public static Axes axes(ElementTable table, Binding binding, StructureKind kind, EnchantRules rules) {
        if (binding == null || binding.opaque() || rules == null) {
            return new Axes(0.0, 0.0, 0.0);
        }
        return new Axes(rules.crystallinity(kind), purity(binding), DefectView.latticeOrder(table, binding));
    }

    private static double purity(Binding binding) {
        Map<String, Double> fractions = binding.composition().fractions();
        if (fractions.isEmpty()) {
            return 0.0;
        }
        double dominant = 0.0;
        for (double fraction : fractions.values()) {
            dominant = Math.max(dominant, fraction);
        }
        return Math.min(1.0, Math.max(0.0, dominant));
    }

    public static double capacity(Axes axes, EnchantRules rules) {
        if (axes == null || rules == null) {
            return 0.0;
        }
        double value = rules.weight("crystallinity") * axes.crystallinity()
                + rules.weight("purity") * axes.purity()
                + rules.weight("lattice_order") * axes.latticeOrder();
        return Math.max(0.0, Math.min(1.0, value));
    }

    public static Projection project(ElementTable table, Binding binding, StructureKind kind,
                                     Map<ResourceLocation, Integer> enchantments, int fatigue,
                                     EnchantRules rules) {
        Axes axes = axes(table, binding, kind, rules);
        int levels = 0;
        List<String> attributes = new ArrayList<>();
        for (Map.Entry<ResourceLocation, Integer> entry : new TreeMap<>(enchantments).entrySet()) {
            levels += entry.getValue();
            String attribute = rules.attribute(entry.getKey().toString());
            if (!attributes.contains(attribute)) {
                attributes.add(attribute);
            }
        }
        return new Projection(levels, fatigue, capacity(axes, rules), List.copyOf(attributes),
                binding.target(), binding.composition());
    }

    public static List<String> compatibilityWarnings(ResourceLocation target, int vanillaEnchantable,
                                                     double derivedCapacity, EnchantRules rules) {
        if (rules == null || rules.vanillaScale() <= 0.0 || vanillaEnchantable <= 0) {
            return List.of();
        }
        double derived = derivedCapacity * rules.vanillaScale();
        double relative = Math.abs(vanillaEnchantable - derived) / vanillaEnchantable;
        if (relative <= rules.tolerance()) {
            return List.of();
        }
        return List.of(target + " enchantable=" + vanillaEnchantable + " projected=" + derived);
    }

    public static Projection of(ItemStack stack, ElementTable table, EnchantRules rules, StructureKind kind) {
        ResourceLocation target = BuiltInRegistries.ITEM.getKey(stack.getItem());
        Binding binding = BindingSolver.resolve(target);
        Map<ResourceLocation, Integer> enchantments = new TreeMap<>();
        var component = stack.get(DataComponents.ENCHANTMENTS);
        if (component != null) {
            for (var entry : component.entrySet()) {
                String name = entry.getKey().getRegisteredName();
                ResourceLocation id = name == null ? null : ResourceLocation.tryParse(name);
                if (id != null) {
                    enchantments.put(id, entry.getIntValue());
                }
            }
        }
        return project(table, binding, kind, enchantments, DefectView.fatigueLevels(stack), rules);
    }

    public record Axes(double crystallinity, double purity, double latticeOrder) {
    }

    public record Projection(int levels, int fatigue, double capacity, List<String> attributes,
                             ResourceLocation bindingTarget, Bundle composition) {
    }
}
