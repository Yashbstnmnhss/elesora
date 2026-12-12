package com.agsl.elesora.substance.compound;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.agsl.elesora.substance.element.ElementTable;

public final class CompoundLibrary {
    private static final int MAX_ENTRIES = 2048;
    private static final Map<String, Compound> CACHE = new LinkedHashMap<String, Compound>(256, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Compound> eldest) {
            return size() > MAX_ENTRIES;
        }
    };

    private CompoundLibrary() {
    }

    public static Compound get(ElementTable table, List<ElementCount> composition) {
        String key = compositionKey(composition);
        synchronized (CACHE) {
            Compound cached = CACHE.get(key);
            if (cached != null) {
                return cached;
            }
        }
        Compound compound = CompoundGenerator.create(table, composition);
        synchronized (CACHE) {
            CACHE.put(key, compound);
        }
        return compound;
    }

    public static void clear() {
        synchronized (CACHE) {
            CACHE.clear();
        }
    }

    private static String compositionKey(List<ElementCount> composition) {
        List<ElementCount> sorted = new ArrayList<>(composition);
        sorted.sort(Comparator.comparingInt(ElementCount::elementIndex));
        StringBuilder builder = new StringBuilder();
        for (ElementCount entry : sorted) {
            builder.append(entry.elementIndex()).append(':').append(entry.count()).append(';');
        }
        return builder.toString();
    }
}
