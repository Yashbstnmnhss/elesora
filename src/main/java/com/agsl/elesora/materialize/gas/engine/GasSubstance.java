package com.agsl.elesora.materialize.gas.engine;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTint;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.*;

public record GasSubstance(SpeciesIdentity identity, String formula, int color, double density) {
    public GasSubstance(List<ElementCount> counts, String formula, int color, double density) {
        this(new SpeciesIdentity(counts, Optional.empty()), formula, color, density);
    }

    public List<ElementCount> counts() {
        return identity.counts();
    }

    public static GasSubstance of(ElementTable table, SpeciesIdentity identity) {
        GasSubstance view = of(table, identity.counts());
        return new GasSubstance(identity, view.formula(), view.color(), view.density());
    }

    public static final StreamCodec<FriendlyByteBuf, GasSubstance> STREAM_CODEC = StreamCodec.of(
            (buf, value) -> {
                SpeciesIdentity.STREAM_CODEC.encode(buf, value.identity());
                buf.writeUtf(value.formula(), 64);
                buf.writeInt(value.color());
                buf.writeDouble(value.density());
            },
            buf -> new GasSubstance(SpeciesIdentity.STREAM_CODEC.decode(buf), buf.readUtf(64),
                    buf.readInt(), buf.readDouble()));
    private static final double AIR_DENSITY = 0.5;
    public static final Codec<GasSubstance> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ElementCount.CODEC.listOf().optionalFieldOf("counts", List.of()).forGetter(GasSubstance::counts),
            Codec.STRING.optionalFieldOf("formula", "").forGetter(GasSubstance::formula),
            Codec.INT.optionalFieldOf("color", 0xB8C6D9).forGetter(GasSubstance::color),
            Codec.DOUBLE.optionalFieldOf("density", AIR_DENSITY).forGetter(GasSubstance::density),
            Codec.LONG.optionalFieldOf("structure_hash").forGetter(value -> value.identity().structureHash())
    ).apply(instance, (counts, formula, color, density, hash) ->
            new GasSubstance(new SpeciesIdentity(counts, hash), formula, color, density)));

    public static GasSubstance synthetic(int color, double density) {
        return new GasSubstance(List.of(), "", color, density);
    }

    public static GasSubstance of(ElementTable table, List<ElementCount> raw) {
        List<ElementCount> counts = canonical(raw);
        if (counts.isEmpty() || table == null) {
            return synthetic(0xB8C6D9, AIR_DENSITY);
        }
        StringBuilder formula = new StringBuilder();
        double mass = 0.0;
        double red = 0.0;
        double green = 0.0;
        double blue = 0.0;
        double atoms = 0.0;
        for (ElementCount entry : counts) {
            if (entry.elementIndex() < 0 || entry.elementIndex() >= table.elements().size()) {
                continue;
            }
            Element element = table.at(entry.elementIndex());
            formula.append(element.symbol());
            if (entry.count() > 1) {
                formula.append(entry.count());
            }
            double atomMass = 10.0 + 2.0 * element.cohesion();
            mass += atomMass * entry.count();
            atoms += entry.count();
            int tint = ElementTint.of(element);
            red += ((tint >> 16) & 0xFF) * entry.count();
            green += ((tint >> 8) & 0xFF) * entry.count();
            blue += (tint & 0xFF) * entry.count();
        }
        if (atoms <= 0.0) {
            return synthetic(0xB8C6D9, AIR_DENSITY);
        }
        double reference = 0.0;
        for (Element element : table.elements()) {
            reference += 10.0 + 2.0 * element.cohesion();
        }
        reference = table.elements().isEmpty() ? 20.0 : reference / table.elements().size() * 2.0;
        double density = Math.max(0.02, Math.min(2.5, AIR_DENSITY * mass / Math.max(1.0, reference)));
        int color = ((int) Math.round(red / atoms) << 16)
                | ((int) Math.round(green / atoms) << 8)
                | (int) Math.round(blue / atoms);
        return new GasSubstance(counts, formula.toString(), color, density);
    }

    public static List<ElementCount> canonical(List<ElementCount> raw) {
        Map<ElementCount, Integer> merged = new TreeMap<>(Comparator
                .comparingInt(ElementCount::elementIndex).thenComparingInt(ElementCount::variantId));
        for (ElementCount entry : raw) {
            if (entry.count() > 0) {
                merged.merge(entry, entry.count(), Math::addExact);
            }
        }
        List<ElementCount> counts = new ArrayList<>(merged.size());
        merged.forEach((key, value) -> counts.add(new ElementCount(key.elementIndex(),
                key.variantId(), value)));
        return List.copyOf(counts);
    }

    public static Map<GasSubstance, GasParcel> single(GasSubstance substance, double moles) {
        Map<GasSubstance, GasParcel> parcels = new LinkedHashMap<>();
        parcels.put(substance, new GasParcel(moles, 1.0));
        return parcels;
    }

    public boolean synthetic() {
        return counts().isEmpty();
    }

    @Override
    public boolean equals(Object other) {
        if (!(other instanceof GasSubstance gas) || !identity.equals(gas.identity)) {
            return false;
        }
        return !synthetic() || (color == gas.color && Double.compare(density, gas.density) == 0
                && formula.equals(gas.formula));
    }

    @Override
    public int hashCode() {
        return synthetic() ? Objects.hash(identity, formula, color, density) : identity.hashCode();
    }
}
