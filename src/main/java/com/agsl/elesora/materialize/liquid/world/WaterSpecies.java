package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.view.ContainerContentSpec;
import com.agsl.elesora.binding.view.ContainerView;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class WaterSpecies {
    private WaterSpecies() {
    }

    public static CompositionData fromRules() {
        FluidRules.Anchor anchor = FluidRules.get().anchor("neutral");
        if (anchor == null) {
            return CompositionData.EMPTY;
        }
        ResourceLocation item = ResourceLocation.tryParse(anchor.item());
        if (item == null) {
            return CompositionData.EMPTY;
        }
        return fromItem(item, ElementTableHolder.get());
    }

    public static CompositionData fromItem(ResourceLocation item, ElementTable table) {
        if (item == null) {
            return CompositionData.EMPTY;
        }
        ElementTable current = table == null ? ElementTableHolder.get() : table;
        List<ElementCount> counts = CompositionStore.get(item);
        ContainerView.Content container;
        try {
            container = ContainerView.of(item);
        } catch (LinkageError | RuntimeException error) {
            container = ContainerView.NONE;
        }
        if (counts.isEmpty()) {
            return contentSpecies(current, container);
        }
        if (container.present() && container.shellId() != null) {
            List<ElementCount> shell = CompositionStore.get(container.shellId());
            if (shell.isEmpty()) {
                return CompositionData.EMPTY;
            }
            Map<ElementVariantKey, Integer> remaining = new TreeMap<>();
            for (ElementCount part : counts) {
                remaining.merge(ElementVariantKey.of(part), part.count(), Math::addExact);
            }
            for (ElementCount part : shell) {
                remaining.merge(ElementVariantKey.of(part), -part.count(), Math::addExact);
            }
            if (remaining.values().stream().anyMatch(amount -> amount < 0)) {
                return contentSpecies(current, container);
            }
            counts = remaining.entrySet().stream()
                    .filter(part -> part.getValue() > 0)
                    .map(part -> part.getKey().withCount(part.getValue()))
                    .toList();
            if (counts.isEmpty()) {
                return contentSpecies(current, container);
            }
        }
        return species(current, counts);
    }

    private static CompositionData contentSpecies(ElementTable table, ContainerView.Content container) {
        if (container == null || !container.present() || container.content() == null) {
            return CompositionData.EMPTY;
        }
        List<ElementCount> content = ContainerContentSpec.composition(table, container.content())
                .orElse(List.of());
        if (content.isEmpty()) {
            return CompositionData.EMPTY;
        }
        return species(table, content);
    }

    private static CompositionData species(ElementTable table, List<ElementCount> counts) {
        if (table == null) {
            return CompositionData.EMPTY;
        }
        return new CompositionData(GasSubstance.of(table, counts).formula(), counts);
    }
}
