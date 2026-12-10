package com.agsl.elesora.binding;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.resources.ResourceLocation;

public final class FamilyUnion {
    private final Map<ResourceLocation, ResourceLocation> parent = new HashMap<>();

    public ResourceLocation find(ResourceLocation id) {
        ResourceLocation current = parent.get(id);
        if (current == null) {
            parent.put(id, id);
            return id;
        }
        if (current.equals(id)) {
            return id;
        }
        ResourceLocation root = find(current);
        parent.put(id, root);
        return root;
    }

    public boolean union(ResourceLocation first, ResourceLocation second) {
        ResourceLocation a = find(first);
        ResourceLocation b = find(second);
        if (a.equals(b)) {
            return false;
        }
        ResourceLocation keep = a.compareTo(b) <= 0 ? a : b;
        ResourceLocation drop = keep.equals(a) ? b : a;
        parent.put(drop, keep);
        return true;
    }

    public Map<ResourceLocation, ResourceLocation> snapshot() {
        Map<ResourceLocation, ResourceLocation> result = new HashMap<>();
        for (ResourceLocation id : new ArrayList<>(parent.keySet())) {
            result.put(id, find(id));
        }
        return Map.copyOf(result);
    }

    public int memberCount() {
        return parent.size();
    }

    public List<ResourceLocation> groups() {
        return snapshot().values().stream().distinct().sorted(Comparator.naturalOrder()).toList();
    }
}
