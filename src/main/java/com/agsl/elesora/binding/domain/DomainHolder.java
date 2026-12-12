package com.agsl.elesora.binding.domain;

import java.util.List;

public final class DomainHolder {
    private static volatile List<DomainSpec> domains = List.of();

    private DomainHolder() {
    }

    public static void set(List<DomainSpec> value) {
        domains = value == null ? List.of() : List.copyOf(value);
    }

    public static List<DomainSpec> all() {
        return domains;
    }

    public static int size() {
        return domains.size();
    }

    public static void clear() {
        domains = List.of();
    }
}
