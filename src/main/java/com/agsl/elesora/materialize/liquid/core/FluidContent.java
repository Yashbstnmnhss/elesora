package com.agsl.elesora.materialize.liquid.core;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.HeatRules;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public record FluidContent(Map<CompositionData, Double> amounts, double temperature) {
    public static final FluidContent EMPTY = new FluidContent(Map.of(), HeatRules.Holder.get().standard());

    public static final Codec<FluidContent> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Entry.CODEC.listOf().optionalFieldOf("species", List.of()).forGetter(FluidContent::entries),
            Codec.DOUBLE.optionalFieldOf("temperature", HeatRules.Holder.get().standard())
                    .forGetter(FluidContent::temperature)
    ).apply(instance, FluidContent::fromEntries));

    public FluidContent {
        if (amounts == null) {
            throw new IllegalArgumentException("Fluid content amounts are required");
        }
        if (!Double.isFinite(temperature)) {
            throw new IllegalArgumentException("Fluid temperature must be finite");
        }
        TreeMap<String, Map.Entry<CompositionData, Double>> ordered = new TreeMap<>();
        for (Map.Entry<CompositionData, Double> entry : amounts.entrySet()) {
            CompositionData species = entry.getKey();
            Double amount = entry.getValue();
            if (species == null || species.empty()) {
                throw new IllegalArgumentException("Fluid species must not be empty");
            }
            if (amount == null || !Double.isFinite(amount) || amount < 0.0) {
                throw new IllegalArgumentException("Fluid amount must be a finite non-negative number");
            }
            if (amount > 0.0) {
                ordered.put(species.displayOrderKey(), Map.entry(species, amount));
            }
        }
        Map<CompositionData, Double> canonical = new LinkedHashMap<>();
        for (Map.Entry<CompositionData, Double> entry : ordered.values()) {
            canonical.put(entry.getKey(), entry.getValue());
        }
        amounts = Collections.unmodifiableMap(canonical);
        temperature = HeatRules.Holder.get().clamp(temperature);
    }

    public FluidContent(Map<CompositionData, Double> amounts) {
        this(amounts, HeatRules.Holder.get().standard());
    }

    public static FluidContent of(CompositionData species, double amount) {
        return new FluidContent(Map.of(species, amount));
    }

    public static FluidContent of(CompositionData species, double amount, double temperature) {
        return new FluidContent(Map.of(species, amount), temperature);
    }

    public static FluidContent fromEntries(List<Entry> entries, double temperature) {
        Map<CompositionData, Double> amounts = new LinkedHashMap<>();
        if (entries != null) {
            for (Entry entry : entries) {
                if (entry == null || entry.species() == null || entry.species().empty()
                        || !Double.isFinite(entry.amount()) || entry.amount() <= 0.0) {
                    throw new IllegalArgumentException("Invalid fluid entry");
                }
                amounts.merge(entry.species(), entry.amount(), Double::sum);
            }
        }
        return new FluidContent(amounts, temperature);
    }

    public static FluidContent combine(FluidContent first, FluidContent second) {
        if (first == null || first.empty()) {
            return second == null ? EMPTY : second;
        }
        if (second == null || second.empty()) {
            return first;
        }
        Map<CompositionData, Double> amounts = new LinkedHashMap<>(first.amounts);
        for (Map.Entry<CompositionData, Double> entry : second.amounts.entrySet()) {
            amounts.merge(entry.getKey(), entry.getValue(), Double::sum);
        }
        return new FluidContent(amounts, first.temperature);
    }

    public List<Entry> entries() {
        List<Entry> entries = new ArrayList<>(amounts.size());
        for (Map.Entry<CompositionData, Double> entry : amounts.entrySet()) {
            entries.add(new Entry(entry.getKey(), entry.getValue()));
        }
        return List.copyOf(entries);
    }

    public boolean empty() {
        return amounts.isEmpty();
    }

    public double totalMoles() {
        double total = 0.0;
        for (double amount : amounts.values()) {
            total += amount;
        }
        return total;
    }

    public double fraction(CompositionData species) {
        double total = totalMoles();
        return total <= 0.0 ? 0.0 : amounts.getOrDefault(species, 0.0) / total;
    }

    public Map<ElementVariantKey, Double> atomMoles() {
        TreeMap<ElementVariantKey, Double> totals = new TreeMap<>();
        for (Map.Entry<CompositionData, Double> entry : amounts.entrySet()) {
            for (ElementCount count : entry.getKey().counts()) {
                totals.merge(ElementVariantKey.of(count), count.count() * entry.getValue(), Double::sum);
            }
        }
        return Collections.unmodifiableMap(new LinkedHashMap<>(totals));
    }

    public FluidContent withTemperature(double value) {
        return new FluidContent(amounts, value);
    }

    public FluidContent withAmount(CompositionData species, double amount) {
        Map<CompositionData, Double> next = new LinkedHashMap<>(amounts);
        if (amount <= 0.0) {
            next.remove(species);
        } else {
            next.put(species, amount);
        }
        return new FluidContent(next, temperature);
    }

    public record Entry(CompositionData species, double amount) {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                CompositionData.CODEC.fieldOf("species").forGetter(Entry::species),
                Codec.DOUBLE.fieldOf("moles").forGetter(Entry::amount)
        ).apply(instance, Entry::new));
    }
}
