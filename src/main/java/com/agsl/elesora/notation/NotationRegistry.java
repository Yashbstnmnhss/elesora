package com.agsl.elesora.notation;

import java.util.List;
import java.util.Map;

public record NotationRegistry(List<String> tags, Map<String, String> shortcuts) {
    public static final List<String> CONDITION_ORDER = List.of("T", "cat", "hv", "e-", "g", "l", "s", "aq");
    public static final NotationRegistry EMPTY = new NotationRegistry(List.of(), Map.of());

    public NotationRegistry {
        tags = List.copyOf(tags);
        shortcuts = Map.copyOf(shortcuts);
    }

    public boolean hasTag(String name) {
        return tags.isEmpty() || tags.contains(name);
    }

    public String shortcut(String name) {
        return shortcuts.get(name);
    }

    public int conditionRank(String key) {
        int index = CONDITION_ORDER.indexOf(key);
        return index < 0 ? CONDITION_ORDER.size() : index;
    }
}
