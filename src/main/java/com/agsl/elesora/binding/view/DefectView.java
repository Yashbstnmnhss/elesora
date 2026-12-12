package com.agsl.elesora.binding.view;

import com.agsl.elesora.binding.query.Binding;
import com.agsl.elesora.binding.compile.BindingSolver;
import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.query.CompositionStore;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.thermo.Phase;

public final class DefectView {
    public record Spectrum(double latticeOrder, double defectCapacity) {
    }

    private DefectView() {
    }

    public static Spectrum spectrum(ElementTable table, Binding binding) {
        if (binding == null || binding.opaque()) {
            return new Spectrum(0.0, 0.0);
        }
        double order = latticeOrder(table, binding);
        return new Spectrum(order, 1.0 - order);
    }

    public static double latticeOrder(ElementTable table, Binding binding) {
        if (table == null || binding == null || binding.opaque()) {
            return 0.0;
        }
        List<ElementCount> composition = CompositionStore.get(binding.target());
        if (composition.isEmpty()) {
            return 0.5;
        }
        double reactivity = CompositionSolver.mean(table, composition, "reactivity");
        double low = Double.MAX_VALUE;
        double high = -Double.MAX_VALUE;
        for (var element : table.elements()) {
            low = Math.min(low, element.reactivity());
            high = Math.max(high, element.reactivity());
        }
        double span = high - low;
        double normalized = span <= 1.0e-9 ? 0.5 : (reactivity - low) / span;
        return 1.0 - Math.min(1.0, Math.max(0.0, normalized));
    }

    public record StackSpectrum(int enchant, int fatigue, double order, double capacity) {
    }

    public static StackSpectrum spectrumOf(ElementTable table, ItemStack stack) {
        int enchant = enchantLevels(stack);
        int fatigue = fatigueLevels(stack);
        double order = latticeOrder(table, BindingSolver.resolve(
                BuiltInRegistries.ITEM.getKey(stack.getItem())));
        return new StackSpectrum(enchant, fatigue, order, Math.max(0.0, 1.0 - order));
    }

    public static int enchantLevels(ItemStack stack) {
        var enchantments = stack.get(DataComponents.ENCHANTMENTS);
        if (enchantments == null) {
            return 0;
        }
        int levels = 0;
        for (var entry : enchantments.entrySet()) {
            levels += entry.getIntValue();
        }
        return levels;
    }

    public static int fatigueLevels(ItemStack stack) {
        int max = stack.getMaxDamage();
        if (max <= 0 || !stack.isDamaged()) {
            return 0;
        }
        return (int) Math.round(3.0 * stack.getDamageValue() / max);
    }

    public static int defectLevels(ItemStack stack) {
        return enchantLevels(stack) + fatigueLevels(stack);
    }

    public static Map<String, Integer> distribution(ElementTable table) {
        Map<String, Integer> buckets = new LinkedHashMap<>();
        buckets.put("ordered", 0);
        buckets.put("mixed", 0);
        buckets.put("defective", 0);
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            if (BindingSolver.ignored(id)) {
                continue;
            }
            Binding binding = BindingSolver.resolve(id);
            if (binding.opaque()) {
                continue;
            }
            double order = latticeOrder(table, binding);
            if (order >= 0.66) {
                buckets.merge("ordered", 1, Integer::sum);
            } else if (order >= 0.33) {
                buckets.merge("mixed", 1, Integer::sum);
            } else {
                buckets.merge("defective", 1, Integer::sum);
            }
        }
        return buckets;
    }

    public static List<String> samples(ElementTable table) {
        List<String> samples = new ArrayList<>();
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            if (samples.size() >= 5) {
                break;
            }
            Binding binding = BindingSolver.resolve(id);
            if (binding.opaque() || binding.phase() != Phase.SOLID) {
                continue;
            }
            samples.add(id.getPath() + " order=" + Math.round(latticeOrder(table, binding) * 100) / 100.0);
        }
        return samples;
    }
}
