package com.agsl.elesora.binding.biology;

import com.agsl.elesora.binding.BiologyRules;
import com.agsl.elesora.binding.compile.Conservation;
import com.agsl.elesora.binding.medium.RoleHolder;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public final class Biomass {
    private static volatile boolean generatedEnabled;
    private static volatile Map<ResourceLocation, Composition> generated = Map.of();

    private Biomass() {
    }

    public static void setGeneratedEnabled(boolean value) {
        generatedEnabled = value;
        if (!value) {
            generated = Map.of();
        }
    }

    public static boolean generatedEnabled() {
        return generatedEnabled;
    }

    public static void setGenerated(Map<ResourceLocation, Composition> value) {
        generated = value == null ? Map.of() : Map.copyOf(value);
    }

    public static Composition generated(ResourceLocation item) {
        return item == null ? null : generated.get(item);
    }

    public static Map<ResourceLocation, Composition> generated() {
        return generated;
    }

    public static int generatedCount() {
        return generated.size();
    }

    public static void clearGenerated() {
        generatedEnabled = false;
        generated = Map.of();
    }

    public enum Size {
        SMALL, MEDIUM, LARGE
    }

    public record Composition(ResourceLocation organ, ResourceLocation environment, Size size,
                              int backbone, List<ElementCount> counts) {
        public Composition {
            counts = List.copyOf(counts);
        }

        public boolean resolved() {
            return organ != null && !counts.isEmpty();
        }
    }

    public static Size sizeOf(double bulk, BiologyRules rules) {
        if (bulk < rules.smallMax()) {
            return Size.SMALL;
        }
        if (bulk < rules.mediumMax()) {
            return Size.MEDIUM;
        }
        return Size.LARGE;
    }

    public static int backboneOf(Size size, BiologyRules rules) {
        return switch (size) {
            case SMALL -> rules.backboneSmall();
            case MEDIUM -> rules.backboneMedium();
            case LARGE -> rules.backboneLarge();
        };
    }

    public static Composition of(ElementTable table, ResourceLocation item, Set<String> itemTags,
                                 String category, ResourceLocation dimension, double bulk,
                                 BiologyRules rules) {
        return of(table, item, itemTags, category, dimension, Set.of(), bulk, rules);
    }

    public static Composition of(ElementTable table, ResourceLocation item, Set<String> itemTags,
                                 String category, ResourceLocation dimension, Set<String> traits,
                                 double bulk, BiologyRules rules) {
        List<OrganSpec> matches = OrganHolder.matches(item, itemTags);
        OrganSpec organ = matches.isEmpty() ? null : matches.getFirst();
        Size size = sizeOf(bulk, rules);
        EnvironmentSpec explicitDimension = EnvironmentHolder.all().stream()
                .filter(spec -> spec.matchesDimension(dimension)).findFirst().orElse(null);
        EnvironmentSpec environment = explicitDimension != null ? explicitDimension
                : organ != null && organ.environment() != null ? EnvironmentHolder.byId(organ.environment())
                : EnvironmentHolder.derive(category, dimension, traits, rules.defaultEnvironment());
        if (organ == null) {
            return new Composition(null, null, size, 0, List.of());
        }
        Map<Integer, Integer> counts = new TreeMap<>();
        int backboneElement = RoleHolder.select(table, rules.backboneRole());
        int backbone = backboneOf(size, rules);
        if (backboneElement >= 0) {
            counts.merge(backboneElement, backbone, Integer::sum);
        }
        if (organ != null && organ.elementTag() != null) {
            int organElement = selectTag(table, organ.elementTag());
            if (organElement >= 0) {
                counts.merge(organElement, 1, Integer::sum);
            }
        }
        for (var entry : organ.labileRoles().entrySet()) {
            int labile = RoleHolder.select(table, entry.getKey());
            if (labile >= 0) {
                counts.merge(labile, entry.getValue(), Integer::sum);
            }
        }
        if (organ.retainEnvironmentMaterial() && environment != null && environment.count() > 0 && environment.role() != null) {
            int environmentElement = RoleHolder.select(table, environment.role());
            if (environmentElement >= 0) {
                counts.merge(environmentElement, environment.count(), Integer::sum);
            }
        }
        var composition = organ.preserveCounts() ? counts.entrySet().stream()
                .filter(entry -> entry.getValue() > 0)
                .map(entry -> new ElementCount(entry.getKey(),entry.getValue())).toList()
                : Conservation.reduceCounts(counts);
        return new Composition(organ.id(), environment == null ? null : environment.id(), size, backbone, composition);
    }

    public static List<ElementCount> trace(ElementTable table, BiologyRules rules) {
        Map<Integer, Integer> counts = new TreeMap<>();
        int element = RoleHolder.select(table, rules.traceRole());
        if (element >= 0) {
            counts.merge(element, 1, Integer::sum);
        }
        return Conservation.reduceCounts(counts);
    }

    private static int selectTag(ElementTable table, String tag) {
        if (table == null || tag == null) {
            return -1;
        }
        int best = -1;
        for (Element element : table.elements()) {
            if (element.tags().contains(tag) && (best < 0 || element.index() < best)) {
                best = element.index();
            }
        }
        return best;
    }
}
