package com.agsl.elesora.container;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.ContentCell;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public final class ContainerStateHolder {
    private static volatile Map<String, View> spaces = Map.of();

    private ContainerStateHolder() {
    }

    public record View(String spaceId, ContentCell cell) {
        public double volume() {
            return cell.volume();
        }

        public double temperature() {
            return cell.temperature();
        }

        public Map<CompositionData, Double> moles() {
            return cell.moles();
        }

        public double amount(CompositionData species) {
            return cell.moles().getOrDefault(species, 0.0);
        }
    }

    public static Map<String, View> get() {
        return spaces;
    }

    public static View view(String spaceId) {
        return spaces.get(spaceId);
    }

    static void clear() {
        spaces = Map.of();
    }

    static void publish(ContainerStateSavedData data) {
        Map<String, View> next = new LinkedHashMap<>();
        for (Map.Entry<String, ContentCell> entry : data.snapshot().entrySet()) {
            next.put(entry.getKey(), new View(entry.getKey(), entry.getValue()));
        }
        spaces = Collections.unmodifiableMap(next);
    }
}
