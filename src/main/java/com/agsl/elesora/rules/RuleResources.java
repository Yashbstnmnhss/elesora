package com.agsl.elesora.rules;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Predicate;

public final class RuleResources {
    private RuleResources() {
    }

    public record Entry(ResourceLocation source, Resource resource) {
        public InputStream open() throws IOException {
            return resource.open();
        }
    }

    public static List<Entry> collect(ResourceManager manager, String directory,
                                      Predicate<ResourceLocation> filter) {
        return collect(manager, directory, filter, false);
    }

    public static List<Entry> collectByNamespace(ResourceManager manager, String directory,
                                                 Predicate<ResourceLocation> filter) {
        return collect(manager, directory, filter, true);
    }

    public static Optional<Resource> get(ResourceManager manager, ResourceLocation id) {
        List<Resource> stack = manager.getResourceStack(id);
        return stack.isEmpty() ? Optional.empty() : Optional.of(stack.getLast());
    }

    private static List<Entry> collect(ResourceManager manager, String directory,
                                       Predicate<ResourceLocation> filter, boolean byNamespace) {
        Map<ResourceLocation, List<Resource>> stacks = manager.listResourceStacks(directory, filter);
        Map<ResourceLocation, List<Resource>> ordered = stacks;
        if (byNamespace) {
            ordered = new TreeMap<>(Comparator.comparing(ResourceLocation::toString));
            ordered.putAll(stacks);
        }
        List<Entry> entries = new ArrayList<>();
        for (Map.Entry<ResourceLocation, List<Resource>> item : ordered.entrySet()) {
            List<Resource> stack = item.getValue();
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            entries.add(new Entry(item.getKey(), stack.getLast()));
        }
        return List.copyOf(entries);
    }
}
