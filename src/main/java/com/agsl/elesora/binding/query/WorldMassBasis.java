package com.agsl.elesora.binding.query;

import com.agsl.elesora.binding.compile.IngredientAllocation.Amount;
import com.agsl.elesora.binding.compile.UnitCalibration;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementMassModel;
import com.agsl.elesora.substance.element.isotope.IsotopeGenerator;
import com.agsl.elesora.substance.element.isotope.IsotopeParameters;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.math.BigDecimal;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

public final class WorldMassBasis {
    private static final int VERSION = 1;
    private static final int MAX_ROWS = 4096;
    private static final int MAX_KEY = 256;
    private static final int MAX_DIGITS = 78;

    public record Entry(ElementVariantKey key, String elementKey, int coreCount, Amount mass) {
        public Entry {
            if (key == null || key.elementIndex() < 0 || key.variantId() < 0 || elementKey == null
                    || elementKey.isBlank() || elementKey.length() > MAX_KEY || mass == null || !mass.positive()) {
                throw new IllegalArgumentException("Invalid mass basis entry");
            }
        }
    }

    private final long tableSeed;
    private final List<Entry> entries;
    private final UnitCalibration.MassBasis basis;
    private volatile Compatibility compatibility;

    private record Compatibility(ElementTable table, IsotopeParameters parameters, boolean valid) {
    }

    private WorldMassBasis(long tableSeed, List<Entry> entries) {
        if (entries == null || entries.isEmpty() || entries.size() > MAX_ROWS) {
            throw new IllegalArgumentException("Invalid mass basis size");
        }
        TreeMap<ElementVariantKey, Entry> ordered = new TreeMap<>();
        for (Entry entry : entries) {
            if (entry == null || ordered.put(entry.key(), entry) != null) {
                throw new IllegalArgumentException("Duplicate mass basis entry");
            }
        }
        this.tableSeed = tableSeed;
        this.entries = List.copyOf(ordered.values());
        Map<ElementVariantKey, Amount> masses = new TreeMap<>();
        this.entries.forEach(entry -> masses.put(entry.key(), entry.mass()));
        this.basis = new UnitCalibration.MassBasis(fingerprint(tableSeed, this.entries), masses);
    }

    public static Optional<WorldMassBasis> create(ElementTable table, Map<ElementVariantKey, Amount> masses) {
        if (table == null || masses == null || masses.isEmpty() || masses.size() > MAX_ROWS) {
            return Optional.empty();
        }
        try {
            IsotopeParameters parameters = IsotopeParameters.get();
            if (table.elements().isEmpty() || table.elements().size() > MAX_ROWS
                    || parameters.minVariants() <= 0 || parameters.maxVariants() < parameters.minVariants()
                    || parameters.maxVariants() > MAX_ROWS) {
                return Optional.empty();
            }
            List<Entry> entries = new ArrayList<>();
            for (int index = 0; index < table.elements().size(); index++) {
                Element element = table.elements().get(index);
                if (element == null || element.index() != index) {
                    return Optional.empty();
                }
                var variants = IsotopeGenerator.generate(table.seed(), element, parameters);
                if (variants.isEmpty() || element.coreCount() > 0
                        && variants.get(0).coreCount() != element.coreCount()) {
                    return Optional.empty();
                }
                for (int variant = 0; variant < variants.size(); variant++) {
                    var key = new ElementVariantKey(index, variant);
                    Amount mass = masses.get(key);
                    if (mass == null || entries.size() >= MAX_ROWS) {
                        return Optional.empty();
                    }
                    entries.add(new Entry(key, element.key(), variants.get(variant).coreCount(), mass));
                }
            }
            if (entries.size() != masses.size()) {
                return Optional.empty();
            }
            return Optional.of(new WorldMassBasis(table.seed(), entries));
        } catch (IllegalArgumentException | ArithmeticException error) {
            return Optional.empty();
        }
    }

    public UnitCalibration.MassBasis basis() {
        return basis;
    }

    public static Optional<WorldMassBasis> fromModel(ElementTable table, ElementMassModel model) {
        if (table == null || model == null || table.elements().isEmpty() || table.elements().size() > MAX_ROWS) {
            return Optional.empty();
        }
        try {
            Map<ElementVariantKey, Amount> masses = new TreeMap<>();
            IsotopeParameters parameters = IsotopeParameters.get();
            if (parameters.minVariants() <= 0 || parameters.maxVariants() < parameters.minVariants()
                    || parameters.maxVariants() > MAX_ROWS) {
                return Optional.empty();
            }
            for (int index = 0; index < table.elements().size(); index++) {
                Element element = table.elements().get(index);
                var variants = IsotopeGenerator.generate(table.seed(), element, parameters);
                for (int variant = 0; variant < variants.size(); variant++) {
                    if (masses.size() >= MAX_ROWS) {
                        return Optional.empty();
                    }
                    BigDecimal value = model.mass(element, variants.get(variant).coreCount());
                    int scale = value.scale();
                    if (Math.abs((long) scale) > 76) {
                        return Optional.empty();
                    }
                    BigInteger numerator = value.unscaledValue();
                    BigInteger denominator = BigInteger.ONE;
                    if (scale > 0) {
                        denominator = BigInteger.TEN.pow(scale);
                    } else if (scale < 0) {
                        numerator = numerator.multiply(BigInteger.TEN.pow(-scale));
                    }
                    masses.put(new ElementVariantKey(index, variant), new Amount(numerator, denominator));
                }
            }
            return create(table, masses);
        } catch (ArithmeticException | IllegalArgumentException error) {
            return Optional.empty();
        }
    }

    public Map<ElementVariantKey, Double> numericMasses() {
        Map<ElementVariantKey, Double> result = new TreeMap<>();
        basis.atomMasses().forEach((key, amount) -> {
            double value = amount.numerator().doubleValue() / amount.denominator().doubleValue();
            if (!Double.isFinite(value) || value <= 0.0) {
                throw new IllegalArgumentException("Mass cannot be represented numerically");
            }
            result.put(key, value);
        });
        return Map.copyOf(result);
    }

    public boolean compatible(ElementTable table) {
        if (table == null || table.seed() != tableSeed) {
            return false;
        }
        IsotopeParameters parameters = IsotopeParameters.get();
        Compatibility cached = compatibility;
        if (cached != null && cached.table() == table && cached.parameters().equals(parameters)) {
            return cached.valid();
        }
        var current = create(table, basis.atomMasses());
        boolean valid = current.isPresent() && basis.fingerprint().equals(current.get().basis.fingerprint());
        compatibility = new Compatibility(table, parameters, valid);
        return valid;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("version", VERSION);
        tag.putLong("table_seed", tableSeed);
        tag.putString("fingerprint", basis.fingerprint());
        ListTag rows = new ListTag();
        for (Entry entry : entries) {
            CompoundTag row = new CompoundTag();
            row.putInt("element", entry.key().elementIndex());
            row.putInt("variant", entry.key().variantId());
            row.putString("element_key", entry.elementKey());
            row.putInt("core", entry.coreCount());
            row.putString("numerator", entry.mass().numerator().toString());
            row.putString("denominator", entry.mass().denominator().toString());
            rows.add(row);
        }
        tag.put("entries", rows);
        return tag;
    }

    public static WorldMassBasis load(CompoundTag tag) {
        if (!tag.contains("version", Tag.TAG_INT) || tag.getInt("version") != VERSION
                || !tag.contains("table_seed", Tag.TAG_LONG) || !tag.contains("fingerprint", Tag.TAG_STRING)
                || !(tag.get("entries") instanceof ListTag rows) || rows.isEmpty()
                || rows.size() > MAX_ROWS || rows.getElementType() != Tag.TAG_COMPOUND) {
            throw new IllegalArgumentException("Invalid mass basis snapshot");
        }
        List<Entry> entries = new ArrayList<>(rows.size());
        for (int i = 0; i < rows.size(); i++) {
            CompoundTag row = rows.getCompound(i);
            if (!row.contains("element", Tag.TAG_INT) || !row.contains("variant", Tag.TAG_INT)
                    || !row.contains("element_key", Tag.TAG_STRING) || !row.contains("core", Tag.TAG_INT)
                    || !row.contains("numerator", Tag.TAG_STRING) || !row.contains("denominator", Tag.TAG_STRING)) {
                throw new IllegalArgumentException("Invalid mass basis row");
            }
            String numerator = row.getString("numerator");
            String denominator = row.getString("denominator");
            if (!digits(numerator) || !digits(denominator)) {
                throw new IllegalArgumentException("Invalid mass basis amount");
            }
            entries.add(new Entry(new ElementVariantKey(row.getInt("element"), row.getInt("variant")),
                    row.getString("element_key"), row.getInt("core"),
                    new Amount(new BigInteger(numerator), new BigInteger(denominator))));
        }
        WorldMassBasis result = new WorldMassBasis(tag.getLong("table_seed"), entries);
        if (!result.basis.fingerprint().equals(tag.getString("fingerprint"))) {
            throw new IllegalArgumentException("Mass basis fingerprint mismatch");
        }
        return result;
    }

    private static boolean digits(String value) {
        return !value.isEmpty() && value.length() <= MAX_DIGITS && value.chars().allMatch(c -> c >= '0' && c <= '9');
    }

    private static String fingerprint(long seed, List<Entry> entries) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream out = new DataOutputStream(bytes)) {
                out.writeInt(VERSION);
                out.writeLong(seed);
                out.writeInt(entries.size());
                for (Entry entry : entries) {
                    out.writeInt(entry.key().elementIndex());
                    out.writeInt(entry.key().variantId());
                    out.writeUTF(entry.elementKey());
                    out.writeInt(entry.coreCount());
                    out.writeUTF(entry.mass().numerator().toString());
                    out.writeUTF(entry.mass().denominator().toString());
                }
            }
            return "sha256:" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
        } catch (IOException | NoSuchAlgorithmException error) {
            throw new IllegalStateException("Cannot calculate mass basis fingerprint", error);
        }
    }
}
