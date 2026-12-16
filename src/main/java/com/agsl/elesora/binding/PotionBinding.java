package com.agsl.elesora.binding;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.alchemy.Potion;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;

public final class PotionBinding {
    public static final String FUNCTIONAL_ROLE = "elesora:functional";
    private static final String INVERT_KIND = "invert";
    private static volatile Map<ResourceLocation, PotionSpec> specs = Map.of();

    private PotionBinding() {
    }

    public static final class Holder {
        private Holder() {
        }

        public static void set(List<PotionSpec> value) {
            Map<ResourceLocation, PotionSpec> next = new TreeMap<>();
            if (value != null) {
                for (PotionSpec spec : value) {
                    next.put(spec.id(), spec);
                }
            }
            specs = Collections.unmodifiableMap(next);
        }

        public static List<PotionSpec> all() {
            return List.copyOf(specs.values());
        }

        public static PotionSpec get(ResourceLocation id) {
            return specs.get(id);
        }

        public static int size() {
            return specs.size();
        }

        public static void clear() {
            specs = Map.of();
        }
    }

    public static Composite composite(PotionSpec spec) {
        return new Composite(spec.container().orElse(null), content(spec));
    }

    public static Bundle content(PotionSpec spec) {
        Map<String, Double> raw = new LinkedHashMap<>();
        for (PotionSpec.Component component : spec.components()) {
            raw.merge(component.ingredient().toString(), (double) component.parts(), Double::sum);
        }
        return Bundle.normalize(raw);
    }

    public static double concentration(PotionSpec spec) {
        double total = 0.0;
        double active = 0.0;
        List<String> roles = PotionContentRules.get().concentrationRoles();
        for (PotionSpec.Component component : spec.components()) {
            double parts = Math.max(0, component.parts());
            total += parts;
            if (roles.contains(component.role())) {
                active += parts;
            }
        }
        return total <= 0.0 ? 0.0 : active / total;
    }

    public static MediumActives formulation(PotionSpec spec) {
        Bundle whole = content(spec);
        Map<String, Double> medium = new LinkedHashMap<>();
        Map<String, Double> actives = new LinkedHashMap<>();
        List<String> roles = PotionContentRules.get().concentrationRoles();
        for (PotionSpec.Component component : spec.components()) {
            String key = component.ingredient().toString();
            double fraction = whole.fractionOf(key);
            if (roles.contains(component.role())) {
                actives.merge(key, fraction, Double::sum);
            } else {
                medium.merge(key, fraction, Double::sum);
            }
        }
        return new MediumActives(Bundle.normalize(medium), Bundle.normalize(actives));
    }

    public static Set<String> containerSupport(PotionSpec spec, Function<String, Set<String>> supportOf) {
        Set<String> result = new TreeSet<>();
        spec.container().ifPresent(id -> result.addAll(supportOf.apply(id.toString())));
        return Collections.unmodifiableSet(result);
    }

    public static Set<String> mixtureSupport(PotionSpec spec, Function<String, Set<String>> supportOf) {
        Set<String> result = new TreeSet<>();
        for (PotionSpec.Component component : spec.components()) {
            result.addAll(supportOf.apply(component.ingredient().toString()));
        }
        return Collections.unmodifiableSet(result);
    }

    public static Set<String> ingredientSupport(PotionSpec spec, Function<String, Set<String>> supportOf) {
        Set<String> result = new TreeSet<>();
        Optional<PotionSpec.Relation> relation = spec.relation();
        if (relation.isEmpty()) {
            result.addAll(mixtureSupport(spec, supportOf));
            return Collections.unmodifiableSet(result);
        }
        result.addAll(supportOf.apply(relation.get().base().toString()));
        result.addAll(supportOf.apply(relation.get().ingredient().toString()));
        relation.get().replacement()
                .ifPresent(component -> result.addAll(supportOf.apply(component.ingredient().toString())));
        return Collections.unmodifiableSet(result);
    }

    public static Conservation conservation(PotionSpec spec, Function<String, Set<String>> supportOf) {
        Set<String> container = containerSupport(spec, supportOf);
        Set<String> mixture = mixtureSupport(spec, supportOf);
        Set<String> ingredients = ingredientSupport(spec, supportOf);
        Set<String> item = new TreeSet<>(container);
        item.addAll(mixture);
        boolean contained = ingredients.containsAll(mixture);
        return new Conservation(Collections.unmodifiableSet(item), mixture, ingredients, contained);
    }

    public static PotionSpec invert(PotionSpec spec) {
        Optional<PotionSpec.Relation> relation = spec.relation();
        if (relation.isEmpty() || !INVERT_KIND.equals(relation.get().kind())
                || relation.get().replacement().isEmpty()) {
            return spec;
        }
        PotionSpec.Component replacement = relation.get().replacement().get();
        List<PotionSpec.Component> next = new ArrayList<>();
        boolean replaced = false;
        for (PotionSpec.Component component : spec.components()) {
            if (FUNCTIONAL_ROLE.equals(component.role())) {
                if (!replaced) {
                    next.add(replacement);
                    replaced = true;
                }
                continue;
            }
            next.add(component);
        }
        if (!replaced) {
            next.add(replacement);
        }
        next.sort(Comparator.comparing(PotionSpec.Component::role)
                .thenComparing(component -> component.ingredient().toString()));
        return new PotionSpec(spec.id(), spec.container(), List.copyOf(next), relation, spec.arrowCount());
    }

    public static List<String> predictedEffects(PotionSpec spec) {
        Set<String> effects = new TreeSet<>();
        for (PotionSpec.Component component : spec.components()) {
            String tag = component.tag().orElse("");
            if (tag.isEmpty()) {
                continue;
            }
            String effect = PotionContentRules.effectFor(tag);
            if (effect != null) {
                effects.add(effect);
            }
        }
        return List.copyOf(effects);
    }

    public static List<String> effectWarnings(PotionSpec spec, Set<String> vanillaEffects) {
        List<String> warnings = new ArrayList<>();
        for (PotionSpec.Component component : spec.components()) {
            String tag = component.tag().orElse("");
            if (tag.isEmpty()) {
                continue;
            }
            String effect = PotionContentRules.effectFor(tag);
            if (effect == null) {
                warnings.add("unmapped functional tag: " + tag);
                continue;
            }
            if (!vanillaEffects.contains(effect)) {
                warnings.add("effect missing from vanilla potion registry: " + effect);
            }
        }
        return List.copyOf(warnings);
    }

    public static List<String> consistencyWarnings(Set<String> vanillaEffects) {
        List<String> warnings = new ArrayList<>();
        for (PotionSpec spec : Holder.all()) {
            warnings.addAll(effectWarnings(spec, vanillaEffects));
        }
        return List.copyOf(warnings);
    }

    public static Set<String> vanillaEffects() {
        Set<String> effects = new TreeSet<>();
        for (Potion potion : BuiltInRegistries.POTION) {
            for (MobEffectInstance instance : potion.getEffects()) {
                instance.getEffect().unwrapKey()
                        .map(key -> key.location().toString())
                        .ifPresent(effects::add);
            }
        }
        return Collections.unmodifiableSet(effects);
    }

    public static String tooltip(PotionSpec spec, boolean shift) {
        StringBuilder text = new StringBuilder("potion ").append(spec.id())
                .append(" components=").append(spec.components().size())
                .append(" concentration=").append(round2(concentration(spec)));
        List<String> effects = predictedEffects(spec);
        if (!effects.isEmpty()) {
            text.append(" effects=").append(String.join(",", effects));
        }
        if (shift) {
            Bundle bundle = content(spec);
            for (PotionSpec.Component component : spec.components()) {
                String tag = component.tag().orElse("");
                text.append('\n').append(component.role());
                if (!tag.isEmpty()) {
                    text.append('/').append(tag);
                }
                text.append(" parts=").append(component.parts())
                        .append(" fraction=").append(round2(bundle.fractionOf(component.ingredient().toString())));
            }
        }
        return text.toString();
    }

    public static int arrowDuration(PotionSpec spec) {
        return (int) Math.round(concentration(spec) * spec.arrowCount()
                * PotionContentRules.get().arrowDurationScale());
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    public record Composite(ResourceLocation container, Bundle content) {
    }

    public record MediumActives(Bundle medium, Bundle actives) {
    }

    public record Conservation(Set<String> itemSupport, Set<String> mixtureSupport, Set<String> ingredientSupport,
                               boolean contained) {
        public String report() {
            return "mixture=" + mixtureSupport.size() + " ingredients=" + ingredientSupport.size()
                    + " contained=" + contained;
        }
    }
}
