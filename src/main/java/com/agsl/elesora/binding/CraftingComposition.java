package com.agsl.elesora.binding;

import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.binding.compile.BindingSolver;
import com.agsl.elesora.binding.domain.Domains;
import com.agsl.elesora.binding.compile.Conservation;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class CraftingComposition {
    private CraftingComposition() {
    }

    public static void onCrafted(PlayerEvent.ItemCraftedEvent event) {
        ItemStack result = event.getCrafting();
        if (result.isEmpty() || result.has(ElesoraComponents.COMPOSITION.get())
                || result.has(ElesoraComponents.INGREDIENT_INVENTORY.get())) {
            return;
        }
        for (int slot = 0; slot < event.getInventory().getContainerSize(); slot++) {
            if (event.getInventory().getItem(slot).has(ElesoraComponents.INGREDIENT_INVENTORY.get())) {
                return;
            }
        }
        if (result.has(DataComponents.FOOD) || result.has(DataComponents.FIREWORKS)
                || result.has(DataComponents.FIREWORK_EXPLOSION)) {
            return;
        }
        ResourceLocation outputId = BuiltInRegistries.ITEM.getKey(result.getItem());
        if (BindingSolver.ignored(outputId) || RecipeGraph.replicas().containsKey(outputId)) {
            return;
        }
        if (attachFinish(event.getInventory(), result)) {
            return;
        }
        CompositionData data = compose(event.getInventory(), outputId);
        if (data.empty()) {
            return;
        }
        result.set(ElesoraComponents.COMPOSITION.get(), data);
    }

    public static boolean attachFinish(Container grid, ItemStack result) {
        if (result.isEmpty() || result.has(ElesoraComponents.COMPOSITION.get())
                || result.has(ElesoraComponents.INGREDIENT_INVENTORY.get())) {
            return false;
        }
        ResourceLocation output = BuiltInRegistries.ITEM.getKey(result.getItem());
        ElementTable table = ElementTableHolder.get();
        List<ResourceLocation> expected = Domains.assemblySlots(output);
        if (table == null || result.getCount() != 1 || expected.size() != 2 || expected.contains(output)
                || result.has(ElesoraComponents.FINISH_ASSEMBLY.get())) {
            return false;
        }
        Map<ResourceLocation, CompositionData> actual = new HashMap<>();
        for (int slot = 0; slot < grid.getContainerSize(); slot++) {
            ItemStack input = grid.getItem(slot);
            if (input.isEmpty()) {
                continue;
            }
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(input.getItem());
            if (!expected.contains(id) || actual.containsKey(id) || input.getItem().hasCraftingRemainingItem()
                    || input.has(ElesoraComponents.CONTENT_CELL.get()) || input.has(ElesoraComponents.FINISH_ASSEMBLY.get())
                    || input.has(ElesoraComponents.INGREDIENT_INVENTORY.get())) {
                return false;
            }
            CompositionData part = input.get(ElesoraComponents.COMPOSITION.get());
            if (part == null) {
                var counts = CompositionStore.get(id);
                if (counts.isEmpty()) {
                    return false;
                }
                part = new CompositionData(CompositionSolver.formula(table, counts), counts);
            }
            actual.put(id, part);
        }
        var parts = FinishAssembly.match(expected, actual).orElse(null);
        if (parts == null) {
            return false;
        }
        var counts = parts.counts();
        var composition = new CompositionData(CompositionSolver.formula(table, counts), counts);
        result.set(ElesoraComponents.COMPOSITION.get(), composition);
        result.set(ElesoraComponents.FINISH_ASSEMBLY.get(), parts);
        return true;
    }

    public static CompositionData compose(Container container, ResourceLocation outputId) {
        return compose(container, outputId, false);
    }

    private static CompositionData compose(Container container, ResourceLocation outputId, boolean always) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return CompositionData.EMPTY;
        }
        Map<ElementVariantKey, Double> mixture = new TreeMap<>();
        boolean traced = false;
        boolean any = false;
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            CompositionData data = stack.get(ElesoraComponents.COMPOSITION.get());
            List<ElementCount> counts = data != null && !data.empty() ? data.counts() : CompositionStore.get(id);
            if (counts.isEmpty()) {
                continue;
            }
            if (data != null && !data.empty()) {
                traced = true;
            }
            double weight = weightOf(table, id, counts);
            int atoms = atoms(counts);
            if (atoms <= 0) {
                continue;
            }
            for (ElementCount count : counts) {
                mixture.merge(ElementVariantKey.of(count), weight * count.count() / atoms, Double::sum);
            }
            any = true;
        }
        if (!any || mixture.isEmpty()) {
            return CompositionData.EMPTY;
        }
        List<ElementCount> base = CompositionStore.get(outputId);
        List<ElementCount> kept = restrict(base, mixture);
        if (kept.isEmpty()) {
            return CompositionData.EMPTY;
        }
        CompositionData data = new CompositionData(CompositionSolver.formula(table, kept), kept);
        if (!always && !traced && kept.equals(base)) {
            return CompositionData.EMPTY;
        }
        return data;
    }

    public static Probe probe() {
        int polymorphic = 0;
        int differing = 0;
        List<String> samples = new ArrayList<>();
        List<Map.Entry<ResourceLocation, List<RecipeGraph.Edge>>> ranked = new ArrayList<>();
        for (Map.Entry<ResourceLocation, List<RecipeGraph.Edge>> entry : RecipeGraph.edges().entrySet()) {
            List<RecipeGraph.Edge> usable = new ArrayList<>();
            for (RecipeGraph.Edge edge : entry.getValue()) {
                if (!edge.selfReferential()) {
                    usable.add(edge);
                }
            }
            if (usable.size() < 2) {
                continue;
            }
            polymorphic++;
            ranked.add(Map.entry(entry.getKey(), usable));
        }
        ranked.sort((left, right) -> Integer.compare(right.getValue().size(), left.getValue().size()));
        for (Map.Entry<ResourceLocation, List<RecipeGraph.Edge>> entry : ranked) {
            List<RecipeGraph.Edge> usable = entry.getValue();
            String first = formula(usable.get(0), entry.getKey());
            String second = formula(usable.get(1), entry.getKey());
            if (first.isEmpty() || second.isEmpty() || first.equals(second)) {
                continue;
            }
            differing++;
            if (samples.size() < 8) {
                samples.add(entry.getKey().getPath() + "(" + usable.size() + ") "
                        + first + " | " + second);
            }
        }
        return new Probe(polymorphic, differing, List.copyOf(samples));
    }

    private static String formula(RecipeGraph.Edge edge, ResourceLocation outputId) {
        SimpleContainer container = new SimpleContainer(Math.max(1, edge.slots().size()));
        for (int i = 0; i < edge.slots().size(); i++) {
            RecipeGraph.Slot slot = edge.slots().get(i);
            if (slot.candidates().isEmpty()) {
                continue;
            }
            container.setItem(i, new ItemStack(BuiltInRegistries.ITEM.get(slot.candidates().getFirst())));
        }
        return compose(container, outputId, true).formula();
    }

    private static List<ElementCount> restrict(List<ElementCount> base, Map<ElementVariantKey, Double> mixture) {
        Map<ElementVariantKey, Double> kept = new TreeMap<>();
        double total = 0.0;
        for (Map.Entry<ElementVariantKey, Double> entry : mixture.entrySet()) {
            if (entry.getValue() <= 0.0) {
                continue;
            }
            if (base.isEmpty() || contains(base, entry.getKey().elementIndex())) {
                kept.put(entry.getKey(), entry.getValue());
                total += entry.getValue();
            }
        }
        if (kept.isEmpty()) {
            List<Map.Entry<ElementVariantKey, Double>> ranked = new ArrayList<>(mixture.entrySet());
            ranked.sort((left, right) -> {
                int byValue = Double.compare(right.getValue(), left.getValue());
                return byValue != 0 ? byValue : left.getKey().compareTo(right.getKey());
            });
            for (int i = 0; i < Math.min(3, ranked.size()); i++) {
                kept.put(ranked.get(i).getKey(), ranked.get(i).getValue());
                total += ranked.get(i).getValue();
            }
        }
        if (total <= 0.0) {
            return List.of();
        }
        List<ElementCount> counts = new ArrayList<>();
        for (Map.Entry<ElementVariantKey, Double> entry : kept.entrySet()) {
            counts.add(entry.getKey().withCount(Math.max(1, (int) Math.round(8 * entry.getValue() / total))));
        }
        return Conservation.normalise(counts);
    }

    private static double weightOf(ElementTable table, ResourceLocation id, List<ElementCount> counts) {
        double unit = CompositionSolver.molarMass(table, counts);
        double volume = 1.0;
        double factor = 1.0;
        try {
            volume = Math.max(0.01, VolumeModel.volumeOf(id));
        } catch (RuntimeException ignored) {
        }
        try {
            factor = Math.max(0.01, MassFactorHolder.factorOf(id));
        } catch (RuntimeException ignored) {
        }
        return Math.max(0.01, unit * volume * factor);
    }

    private static boolean contains(List<ElementCount> composition, int element) {
        for (ElementCount count : composition) {
            if (count.elementIndex() == element) {
                return true;
            }
        }
        return false;
    }

    private static int atoms(List<ElementCount> composition) {
        int total = 0;
        for (ElementCount count : composition) {
            total += count.count();
        }
        return total;
    }

    public record Probe(int polymorphic, int differing, List<String> samples) {
    }
}
