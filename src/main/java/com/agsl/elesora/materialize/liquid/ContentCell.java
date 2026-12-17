package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.CompoundMetrics;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import com.agsl.elesora.substance.element.ElementTable;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public record ContentCell(double volume, Map<CompositionData, Double> moles,
                          double temperature) {
    public static final ContentCell EMPTY = new ContentCell(0.0, Map.of(),
            HeatRules.Holder.get().standard());

    public static final Codec<ContentCell> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.optionalFieldOf("volume", 0.0).forGetter(ContentCell::volume),
            Entry.CODEC.listOf().optionalFieldOf("species", List.of())
                    .forGetter(cell -> entries(cell.moles())),
            Codec.DOUBLE.optionalFieldOf("temperature", 300.0)
                    .forGetter(ContentCell::temperature)
    ).apply(instance, ContentCell::fromEntries));

    public static final StreamCodec<FriendlyByteBuf, ContentCell> STREAM_CODEC = StreamCodec.of(
            (buf, cell) -> {
                buf.writeDouble(cell.volume());
                buf.writeDouble(cell.temperature());
                buf.writeVarInt(cell.moles().size());
                for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
                    CompositionData.STREAM_CODEC.encode(buf, entry.getKey());
                    buf.writeDouble(entry.getValue());
                }
            },
            buf -> {
                double volume = buf.readDouble();
                double temperature = buf.readDouble();
                int size = buf.readVarInt();
                Map<CompositionData, Double> moles = new LinkedHashMap<>();
                for (int index = 0; index < size; index++) {
                    CompositionData species = CompositionData.STREAM_CODEC.decode(buf);
                    moles.merge(species, buf.readDouble(), Double::sum);
                }
                return new ContentCell(volume, moles, temperature);
            });

    public ContentCell {
        volume = LiquidVolume.clamp(volume);
        moles = canonical(moles);
        temperature = HeatRules.Holder.get().clamp(temperature);
    }

    public ContentCell(double volume, Map<CompositionData, Double> moles) {
        this(volume, moles, HeatRules.Holder.get().standard());
    }

    public static ContentCell of(CompositionData species, double amount, double volume) {
        return of(species, amount, volume, HeatRules.Holder.get().standard());
    }

    public static ContentCell of(CompositionData species, double amount, double volume,
                                 double temperature) {
        if (species == null || species.empty() || !Double.isFinite(amount) || amount <= 0.0
                || !Double.isFinite(volume) || volume <= 0.0) {
            return EMPTY;
        }
        return new ContentCell(volume, Map.of(species, amount), temperature);
    }

    static ContentCell fromVolume(ElementTable table, CompositionData species, double volume,
                                  double temperature) {
        if (table == null || species == null || species.empty() || volume <= 0.0) {
            return EMPTY;
        }
        double concentration = molesPerVolume(table, species);
        double measured = LiquidVolume.clamp(volume);
        return of(species, concentration * measured, measured, temperature);
    }

    public static double molesPerVolume(ElementTable table, CompositionData species) {
        if (table == null || species == null || species.empty()) {
            return 0.0;
        }
        double molarMass = CompoundMetrics.of(table, species.counts()).mass();
        return molarMass > 0.0 ? LiquidLayers.density(table, species) / molarMass : 0.0;
    }

    public static ContentCell fromEntries(double volume, List<Entry> entries, double temperature) {
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        for (Entry entry : entries) {
            if (entry.species() != null && !entry.species().empty() && entry.moles() > 0.0) {
                moles.merge(entry.species(), entry.moles(), Double::sum);
            }
        }
        return new ContentCell(volume, moles, temperature);
    }

    private static List<Entry> entries(Map<CompositionData, Double> moles) {
        List<Entry> entries = new ArrayList<>(moles.size());
        for (Map.Entry<CompositionData, Double> entry : moles.entrySet()) {
            entries.add(new Entry(entry.getKey(), entry.getValue()));
        }
        return List.copyOf(entries);
    }

    private static Map<CompositionData, Double> canonical(Map<CompositionData, Double> moles) {
        Map<String, CompositionData> sorted = new TreeMap<>();
        for (Map.Entry<CompositionData, Double> entry : moles.entrySet()) {
            if (entry.getKey() != null && !entry.getKey().empty() && entry.getValue() > 0.0) {
                sorted.put(entry.getKey().displayOrderKey(), entry.getKey());
            }
        }
        Map<CompositionData, Double> ordered = new LinkedHashMap<>();
        for (CompositionData species : sorted.values()) {
            ordered.put(species, moles.get(species));
        }
        return Collections.unmodifiableMap(ordered);
    }

    public record Entry(CompositionData species, double moles) {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                CompositionData.CODEC.fieldOf("species").forGetter(Entry::species),
                Codec.DOUBLE.fieldOf("moles").forGetter(Entry::moles)
        ).apply(instance, Entry::new));
    }

    public ContentCell withTemperature(double value) {
        return new ContentCell(volume, moles, value);
    }

    public ContentCell relaxTo(double ambient, double rate) {
        return withTemperature(HeatCapacity.relax(temperature, ambient, rate));
    }

    public Transfer add(CompositionData species, double amount, double volume, double capacity) {
        if (species == null || species.empty() || !Double.isFinite(amount) || amount <= 0.0
                || !Double.isFinite(volume) || volume <= 0.0 || !Double.isFinite(capacity)) {
            return new Transfer(this, 0.0, Map.of());
        }
        double free = Math.max(0.0, Math.min(capacity, LiquidVolume.FULL) - this.volume);
        double acceptedVolume = Math.min(volume, free);
        double ratio = acceptedVolume / volume;
        double acceptedMoles = amount * ratio;
        if (acceptedMoles <= 0.0 || !Double.isFinite(moles.getOrDefault(species, 0.0) + acceptedMoles)) {
            return new Transfer(this, volume, Map.of(species, amount));
        }
        double rejectedVolume = volume - acceptedVolume;
        Map<CompositionData, Double> rejected = rejectedVolume <= 0.0
                ? Map.of()
                : Map.of(species, amount - acceptedMoles);
        Map<CompositionData, Double> merged = new LinkedHashMap<>(moles);
        merged.merge(species, acceptedMoles, Double::sum);
        return new Transfer(new ContentCell(this.volume + acceptedVolume, merged, temperature),
                rejectedVolume, rejected);
    }

    Transfer addAtTemperature(ElementTable table, CompositionData species, double amount,
                              double volume, double capacity, double incomingTemperature) {
        Transfer transfer = add(species, amount, volume, capacity);
        if (transfer.cell() == this) {
            return transfer;
        }
        double accepted = amount - transfer.rejectedMoles().getOrDefault(species, 0.0);
        double mixed = empty() ? incomingTemperature : HeatCapacity.mix(temperature,
                HeatCapacity.of(table, this), incomingTemperature, HeatCapacity.of(table, species) * accepted);
        return new Transfer(transfer.cell().withTemperature(mixed), transfer.rejectedVolume(),
                transfer.rejectedMoles());
    }

    public ContentCell remove(double volume) {
        if (!Double.isFinite(volume) || volume <= 0.0) {
            return this;
        }
        double taken = PortionMath.portion(this.volume, volume, LiquidVolume.FULL);
        if (taken <= 0.0 || this.volume <= 0.0) {
            return this;
        }
        double keep = 1.0 - PortionMath.ratio(taken, this.volume);
        Map<CompositionData, Double> remaining = new LinkedHashMap<>();
        for (Map.Entry<CompositionData, Double> entry : moles.entrySet()) {
            double amount = entry.getValue() * keep;
            if (amount > 0.0) {
                remaining.put(entry.getKey(), amount);
            }
        }
        return new ContentCell(this.volume - taken, remaining, temperature);
    }

    private static boolean validRequest(Map<CompositionData, Double> amounts) {
        if (amounts == null || amounts.isEmpty()) {
            return false;
        }
        for (var entry : amounts.entrySet()) {
            Double amount = entry.getValue();
            if (entry.getKey() == null || amount == null || !Double.isFinite(amount) || amount < 0.0) {
                return false;
            }
        }
        return true;
    }

    public ContentCell remove(Map<CompositionData, Double> amounts) {
        if (!validRequest(amounts)) {
            return this;
        }
        double total = totalMoles();
        if (total <= 0.0) {
            return this;
        }
        Map<CompositionData, Double> remaining = new LinkedHashMap<>(moles);
        double removed = 0.0;
        for (Map.Entry<CompositionData, Double> entry : amounts.entrySet()) {
            Double current = remaining.get(entry.getKey());
            if (current == null) {
                continue;
            }
            double taken = Math.min(Math.max(0.0, entry.getValue()), current);
            removed += taken;
            if (current <= taken) {
                remaining.remove(entry.getKey());
            } else {
                remaining.put(entry.getKey(), current - taken);
            }
        }
        if (removed <= 0.0) {
            return this;
        }
        return new ContentCell(this.volume * (1.0 - removed / total), remaining, temperature);
    }

    public ContentCell removeFraction(Map<CompositionData, Double> taken, double takenVolume) {
        if (!validRequest(taken) || !Double.isFinite(takenVolume) || takenVolume <= 0.0) {
            return this;
        }
        Map<CompositionData, Double> remaining = new LinkedHashMap<>(moles);
        boolean changed = false;
        for (Map.Entry<CompositionData, Double> entry : taken.entrySet()) {
            Double current = remaining.get(entry.getKey());
            if (current == null) {
                continue;
            }
            changed |= entry.getValue() > 0.0;
            double left = current - entry.getValue();
            if (left <= 0.0) {
                remaining.remove(entry.getKey());
            } else {
                remaining.put(entry.getKey(), left);
            }
        }
        if (!changed) {
            return this;
        }
        double volume = this.volume - Math.min(takenVolume, this.volume);
        return new ContentCell(volume, remaining, temperature);
    }

    public ContentCell remove(CompositionData species, double amount) {
        Double current = moles.get(species);
        if (current == null || !Double.isFinite(amount) || amount <= 0.0) {
            return this;
        }
        double taken = Math.min(amount, current);
        double total = totalMoles();
        Map<CompositionData, Double> remaining = new LinkedHashMap<>(moles);
        if (current <= taken) {
            remaining.remove(species);
        } else {
            remaining.put(species, current - taken);
        }
        double volumeShare = total <= 0.0 ? 0.0 : taken / total;
        return new ContentCell(this.volume * (1.0 - volumeShare), remaining, temperature);
    }

    public double totalMoles() {
        double total = 0.0;
        for (double amount : moles.values()) {
            total += amount;
        }
        return total;
    }

    public boolean empty() {
        return volume <= 0.0 || moles.isEmpty();
    }

    public Map<CompositionData, Double> fractions() {
        double total = totalMoles();
        Map<CompositionData, Double> fractions = new LinkedHashMap<>();
        if (total <= 0.0) {
            return Map.of();
        }
        for (Map.Entry<CompositionData, Double> entry : moles.entrySet()) {
            fractions.put(entry.getKey(), entry.getValue() / total);
        }
        return Collections.unmodifiableMap(fractions);
    }

    public List<ElementCount> mixture() {
        return mixture(moles);
    }

    public static List<ElementCount> mixture(Map<CompositionData, Double> moles) {
        Map<ElementVariantKey, Double> totals = atomMoles(moles);
        List<ElementCount> merged = new ArrayList<>(totals.size());
        for (var entry : totals.entrySet()) {
            if (entry.getValue() > 0.0) {
                long rounded = Math.round(entry.getValue());
                merged.add(entry.getKey().withCount((int) Math.clamp(rounded, 1L, Integer.MAX_VALUE)));
            }
        }
        return List.copyOf(merged);
    }

    public Map<ElementVariantKey, Double> atomMoles() {
        return atomMoles(moles);
    }

    private static Map<ElementVariantKey, Double> atomMoles(Map<CompositionData, Double> moles) {
        Map<ElementVariantKey, Double> totals = new TreeMap<>();
        for (Map.Entry<CompositionData, Double> entry : moles.entrySet()) {
            for (ElementCount count : entry.getKey().counts()) {
                totals.merge(ElementVariantKey.of(count), count.count() * entry.getValue(),
                        Double::sum);
            }
        }
        return Collections.unmodifiableMap(totals);
    }

    public record Transfer(ContentCell cell, double rejectedVolume,
                           Map<CompositionData, Double> rejectedMoles) {
    }
}
