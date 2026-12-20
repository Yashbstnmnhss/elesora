package com.agsl.elesora.binding;

import com.agsl.elesora.binding.compile.IngredientAllocation;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.function.IntUnaryOperator;

public record IngredientInventory(String basisFingerprint, List<Part> parts) {
    private static final int FORMAT_VERSION = 1;
    private static final int MAX_FINGERPRINT = 128;
    private static final int MAX_PARTS = 81;
    private static final int MAX_ENTRIES = 128;
    private static final int MAX_DIGITS = 78;

    private record RawAmount(String numerator, String denominator) {
    }

    private static final Codec<RawAmount> RAW_AMOUNT_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("numerator").forGetter(RawAmount::numerator),
            Codec.STRING.fieldOf("denominator").forGetter(RawAmount::denominator)
    ).apply(instance, RawAmount::new));

    private static final Codec<IngredientAllocation.Amount> AMOUNT_CODEC = RAW_AMOUNT_CODEC.flatXmap(
            raw -> amountResult(raw.numerator(), raw.denominator()),
            amount -> DataResult.success(new RawAmount(amount.numerator().toString(), amount.denominator().toString())));

    private record RawIdentity(List<ElementCount> counts, Optional<Long> structureHash) {
    }

    private static final Codec<RawIdentity> RAW_IDENTITY_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ElementCount.CODEC.sizeLimitedListOf(MAX_ENTRIES).fieldOf("counts").forGetter(RawIdentity::counts),
            Codec.LONG.optionalFieldOf("structure_hash").forGetter(RawIdentity::structureHash)
    ).apply(instance, RawIdentity::new));

    private static final Codec<SpeciesIdentity> IDENTITY_CODEC = RAW_IDENTITY_CODEC.flatXmap(raw -> {
        try {
            validateAtoms(raw.counts());
            return DataResult.success(new SpeciesIdentity(raw.counts(), raw.structureHash()));
        } catch (RuntimeException error) {
            return DataResult.error(() -> "Invalid ingredient identity");
        }
    }, identity -> DataResult.success(new RawIdentity(identity.counts(), identity.structureHash())));

    public record Entry(SpeciesIdentity identity, IngredientAllocation.Amount amount) {
    }

    private static final Codec<Entry> ENTRY_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            IDENTITY_CODEC.fieldOf("species").forGetter(Entry::identity),
            AMOUNT_CODEC.fieldOf("amount").forGetter(Entry::amount)
    ).apply(instance, Entry::new));

    public record Part(ResourceLocation source, List<Entry> entries) {
        public Part {
            entries = List.copyOf(entries);
        }
    }

    private static final Codec<Part> PART_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("source").forGetter(Part::source),
            ENTRY_CODEC.sizeLimitedListOf(MAX_ENTRIES).fieldOf("entries").forGetter(Part::entries)
    ).apply(instance, Part::new));

    private record RawInventory(int version, String basisFingerprint, List<Part> parts) {
    }

    private static final Codec<RawInventory> RAW_INVENTORY_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("version").forGetter(RawInventory::version),
            Codec.STRING.fieldOf("basis").forGetter(RawInventory::basisFingerprint),
            PART_CODEC.sizeLimitedListOf(MAX_PARTS).fieldOf("parts").forGetter(RawInventory::parts)
    ).apply(instance, RawInventory::new));

    public static final Codec<IngredientInventory> CODEC = RAW_INVENTORY_CODEC.flatXmap(
            IngredientInventory::validated,
            inventory -> DataResult.success(new RawInventory(FORMAT_VERSION, inventory.basisFingerprint(), inventory.parts())));

    public static final StreamCodec<FriendlyByteBuf, IngredientInventory> STREAM_CODEC = StreamCodec.of(
            (buf, inventory) -> {
                buf.writeVarInt(FORMAT_VERSION);
                buf.writeUtf(inventory.basisFingerprint(), MAX_FINGERPRINT);
                buf.writeVarInt(inventory.parts().size());
                for (Part part : inventory.parts()) {
                    buf.writeResourceLocation(part.source());
                    buf.writeVarInt(part.entries().size());
                    for (Entry entry : part.entries()) {
                        SpeciesIdentity.STREAM_CODEC.encode(buf, entry.identity());
                        buf.writeUtf(entry.amount().numerator().toString(), MAX_DIGITS);
                        buf.writeUtf(entry.amount().denominator().toString(), MAX_DIGITS);
                    }
                }
            }, buf -> {
                if (buf.readVarInt() != FORMAT_VERSION) {
                    throw new IllegalArgumentException("Unsupported ingredient inventory version");
                }
                String basis = buf.readUtf(MAX_FINGERPRINT);
                int size = buf.readVarInt();
                if (size <= 0 || size > MAX_PARTS) {
                    throw new IllegalArgumentException("Invalid ingredient part count");
                }
                List<Part> parts = new ArrayList<>(size);
                int total = 0;
                for (int i = 0; i < size; i++) {
                    ResourceLocation source = buf.readResourceLocation();
                    int count = buf.readVarInt();
                    if (count <= 0 || count > MAX_ENTRIES || (total += count) > MAX_ENTRIES) {
                        throw new IllegalArgumentException("Invalid ingredient species count");
                    }
                    List<Entry> entries = new ArrayList<>(count);
                    for (int j = 0; j < count; j++) {
                        SpeciesIdentity identity = readIdentity(buf);
                        IngredientAllocation.Amount amount = parseAmount(buf.readUtf(MAX_DIGITS), buf.readUtf(MAX_DIGITS));
                        entries.add(new Entry(identity, amount));
                    }
                    parts.add(new Part(source, entries));
                }
                return new IngredientInventory(basis, parts);
            });

    public IngredientInventory {
        if (basisFingerprint == null || basisFingerprint.isBlank() || basisFingerprint.length() > MAX_FINGERPRINT
                || parts == null || parts.isEmpty() || parts.size() > MAX_PARTS) {
            throw new IllegalArgumentException("Invalid ingredient parts");
        }
        List<Part> ordered = new ArrayList<>(parts.size());
        int total = 0;
        for (Part part : parts) {
            if (part == null || part.source() == null || part.entries().isEmpty()
                    || (total += part.entries().size()) > MAX_ENTRIES) {
                throw new IllegalArgumentException("Invalid ingredient part");
            }
            Set<SpeciesIdentity> seen = new HashSet<>();
            List<Entry> entries = new ArrayList<>(part.entries());
            for (Entry entry : entries) {
                if (entry == null || entry.identity() == null
                        || entry.amount() == null || !entry.amount().positive() || !seen.add(entry.identity())) {
                    throw new IllegalArgumentException("Invalid ingredient species");
                }
                validateAtoms(entry.identity().counts());
            }
            entries.sort(Comparator.comparing(entry -> entry.identity().key()));
            ordered.add(new Part(part.source(), entries));
        }
        ordered.sort(Comparator.comparing(IngredientInventory::partKey));
        parts = List.copyOf(ordered);
    }

    public static IngredientInventory fromPlan(IngredientAllocation.Plan plan, IntFunction<ResourceLocation> sourceOf,
                                               String basisFingerprint) {
        return fromPlan(plan, sourceOf, slot -> null, basisFingerprint);
    }

    public static IngredientInventory fromPlan(IngredientAllocation.Plan plan, IntFunction<ResourceLocation> sourceOf,
                                               IntFunction<IngredientInventory> inventoryOf, String basisFingerprint) {
        return fromPlan(plan, sourceOf, inventoryOf, slot -> null, slot -> 0, basisFingerprint);
    }

    public static IngredientInventory fromPlan(IngredientAllocation.Plan plan, IntFunction<ResourceLocation> sourceOf,
                                               IntFunction<IngredientInventory> inventoryOf,
                                               IntFunction<IngredientInventory> returnedOf,
                                               IntUnaryOperator returnedCountOf, String basisFingerprint) {
        if (plan == null || sourceOf == null || inventoryOf == null || returnedOf == null || returnedCountOf == null) {
            throw new IllegalArgumentException("Missing ingredient plan");
        }
        List<IngredientAllocation.Source> sources = new ArrayList<>();
        Set<Integer> slots = new HashSet<>();
        for (var portion : plan.portions()) {
            if (portion.slot() < 0 || !slots.add(portion.slot())) {
                throw new IllegalArgumentException("Invalid ingredient slot");
            }
            if (portion.consumed().isEmpty()) {
                if (!portion.perOutput().isEmpty()) {
                    throw new IllegalArgumentException("Invalid empty ingredient portion");
                }
                continue;
            }
            sources.add(new IngredientAllocation.Source(portion.slot(), true, portion.consumed(), Map.of()));
        }
        IngredientAllocation.Plan checked = IngredientAllocation.plan(sources, plan.outputCount())
                .orElseThrow(() -> new IllegalArgumentException("Invalid ingredient plan"));
        if (!checked.perOutput().equals(plan.perOutput())) {
            throw new IllegalArgumentException("Inconsistent ingredient total");
        }
        for (var portion : checked.portions()) {
            var original = plan.portions().stream().filter(value -> value.slot() == portion.slot())
                    .findFirst().orElseThrow();
            if (!original.perOutput().equals(portion.perOutput())) {
                throw new IllegalArgumentException("Inconsistent ingredient portion");
            }
        }
        List<Part> parts = new ArrayList<>();
        for (var portion : plan.portions()) {
            IngredientInventory nested = inventoryOf.apply(portion.slot());
            IngredientInventory returned = returnedOf.apply(portion.slot());
            int returnedCount = returnedCountOf.applyAsInt(portion.slot());
            if (nested != null) {
                if (!nested.basisFingerprint().equals(basisFingerprint)) {
                    throw new IllegalArgumentException("Incompatible ingredient basis");
                }
                Map<SpeciesIdentity, IngredientAllocation.Amount> check = new HashMap<>();
                List<Part> allocated = partition(nested, returned, returnedCount, plan.outputCount());
                for (Part part : allocated) {
                    for (Entry entry : part.entries()) {
                        check.merge(entry.identity(), entry.amount(), IngredientAllocation.Amount::add);
                    }
                    parts.add(part);
                }
                if (!check.equals(portion.perOutput())) {
                    throw new IllegalArgumentException("Inconsistent nested ingredient inventory");
                }
                continue;
            }
            if (returned != null || returnedCount != 0) {
                throw new IllegalArgumentException("Unexpected nested ingredient return");
            }
            if (portion.perOutput().isEmpty()) {
                continue;
            }
            ResourceLocation source = sourceOf.apply(portion.slot());
            List<Entry> entries = portion.perOutput().entrySet().stream()
                    .map(entry -> new Entry(entry.getKey(), entry.getValue())).toList();
            parts.add(new Part(source, entries));
        }
        return new IngredientInventory(basisFingerprint, parts);
    }

    private record OriginSpecies(ResourceLocation source, SpeciesIdentity identity) {
    }

    public static List<Part> partition(IngredientInventory owned, IngredientInventory returned,
                                       int returnedCount, int outputCount) {
        if (owned == null || outputCount <= 0 || returnedCount < 0
                || returned == null && returnedCount != 0 || returned != null && returnedCount == 0
                || returned != null && !owned.basisFingerprint().equals(returned.basisFingerprint())) {
            throw new IllegalArgumentException("Invalid ingredient return");
        }
        Set<OriginSpecies> seen = new HashSet<>();
        Set<OriginSpecies> ambiguous = new HashSet<>();
        for (Part part : owned.parts()) {
            for (Entry entry : part.entries()) {
                OriginSpecies key = new OriginSpecies(part.source(), entry.identity());
                if (!seen.add(key)) {
                    ambiguous.add(key);
                }
            }
        }
        Map<OriginSpecies, IngredientAllocation.Amount> requested = new HashMap<>();
        if (returned != null) {
            for (Part part : returned.parts()) {
                for (Entry entry : part.entries()) {
                    OriginSpecies key = new OriginSpecies(part.source(), entry.identity());
                    if (!seen.contains(key) || ambiguous.contains(key)) {
                        throw new IllegalArgumentException("Unknown returned ingredient origin");
                    }
                    requested.merge(key, entry.amount().multiply(returnedCount), IngredientAllocation.Amount::add);
                }
            }
        }
        List<Part> parts = new ArrayList<>();
        for (Part part : owned.parts()) {
            List<Entry> entries = new ArrayList<>();
            for (Entry entry : part.entries()) {
                OriginSpecies key = new OriginSpecies(part.source(), entry.identity());
                IngredientAllocation.Amount returnedAmount = requested.remove(key);
                IngredientAllocation.Amount remaining = returnedAmount == null ? entry.amount()
                        : entry.amount().subtract(returnedAmount);
                if (remaining.positive()) {
                    entries.add(new Entry(entry.identity(), remaining.divide(outputCount)));
                }
            }
            if (!entries.isEmpty()) {
                parts.add(new Part(part.source(), entries));
            }
        }
        if (!requested.isEmpty()) {
            throw new IllegalArgumentException("Unknown returned ingredient origin");
        }
        return List.copyOf(parts);
    }

    private static DataResult<IngredientInventory> validated(RawInventory raw) {
        try {
            if (raw.version() != FORMAT_VERSION) {
                return DataResult.error(() -> "Unsupported ingredient inventory version");
            }
            return DataResult.success(new IngredientInventory(raw.basisFingerprint(), raw.parts()));
        } catch (RuntimeException error) {
            return DataResult.error(() -> "Invalid ingredient inventory: " + error.getMessage());
        }
    }

    private static DataResult<IngredientAllocation.Amount> amountResult(String numerator, String denominator) {
        try {
            return DataResult.success(parseAmount(numerator, denominator));
        } catch (RuntimeException error) {
            return DataResult.error(() -> "Invalid ingredient amount");
        }
    }

    private static IngredientAllocation.Amount parseAmount(String numerator, String denominator) {
        if (numerator.isEmpty() || denominator.isEmpty() || numerator.length() > MAX_DIGITS
                || denominator.length() > MAX_DIGITS || !numerator.chars().allMatch(Character::isDigit)
                || !denominator.chars().allMatch(Character::isDigit)) {
            throw new IllegalArgumentException("Invalid ingredient amount");
        }
        return new IngredientAllocation.Amount(new BigInteger(numerator), new BigInteger(denominator));
    }

    private static SpeciesIdentity readIdentity(FriendlyByteBuf buf) {
        int header = buf.readVarInt();
        int count = header < 0 ? ~header : header;
        if (count <= 0 || count > MAX_ENTRIES) {
            throw new IllegalArgumentException("Invalid ingredient identity size");
        }
        Optional<Long> hash = header < 0 ? Optional.of(buf.readLong()) : Optional.empty();
        List<ElementCount> atoms = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            atoms.add(ElementCount.STREAM_CODEC.decode(buf));
        }
        validateAtoms(atoms);
        return new SpeciesIdentity(atoms, hash);
    }

    private static void validateAtoms(List<ElementCount> atoms) {
        if (atoms == null || atoms.isEmpty() || atoms.size() > MAX_ENTRIES) {
            throw new IllegalArgumentException("Invalid ingredient atoms");
        }
        Set<ElementVariantKey> seen = new HashSet<>();
        for (ElementCount atom : atoms) {
            if (atom == null || atom.elementIndex() < 0 || atom.variantId() < 0 || atom.count() <= 0
                    || !seen.add(ElementVariantKey.of(atom))) {
                throw new IllegalArgumentException("Invalid ingredient atoms");
            }
        }
    }

    private static String partKey(Part part) {
        StringBuilder key = new StringBuilder(part.source().toString()).append('|');
        for (Entry entry : part.entries()) {
            key.append(entry.identity().key()).append('=')
                    .append(entry.amount().numerator()).append('/').append(entry.amount().denominator()).append(';');
        }
        return key.toString();
    }
}
