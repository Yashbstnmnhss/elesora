package com.agsl.elesora.substance;

import com.agsl.elesora.binding.isotope.IsotopeVariants;
import com.agsl.elesora.substance.compound.Atom;
import com.agsl.elesora.substance.compound.Bond;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import com.agsl.elesora.substance.compound.MoleculeGraph;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.compound.StructureHash;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;
import com.agsl.elesora.substance.element.isotope.IsotopeParameters;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H1WbIdentityDeterminismTest {
    private static ElementTable table(long seed) {
        return ElementTableGenerator.generate(seed, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
    }

    @Test
    void elementVariantCodecRoundTripPreservesVariantIdentity() {
        Element base = new Element(3, 2, 4, "Y", "y", 3, 4, 6, 2, 7,
                List.of("toxic"), true);
        Element rare = base.withVariant(9, 0.12, false);
        JsonElement json = Element.CODEC.encodeStart(JsonOps.INSTANCE, rare).result().orElseThrow();
        Element decoded = Element.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
        assertEquals(rare, decoded);
        assertNotEquals(base, decoded);
        assertEquals(base.index(), decoded.index());
        assertEquals(base.symbol(), decoded.symbol());
        assertEquals(base.key(), decoded.key());
        assertEquals(base.valence(), decoded.valence());
        assertEquals(base.affinity(), decoded.affinity());
        assertEquals(base.cohesion(), decoded.cohesion());
        assertEquals(base.reactivity(), decoded.reactivity());
        assertEquals(base.energy(), decoded.energy());
        assertEquals(base.tags(), decoded.tags());
        assertEquals(base.anomalous(), decoded.anomalous());
        assertEquals(9, decoded.coreCount());
        assertEquals(0.12, decoded.abundance(), 1.0e-12);
        assertFalse(decoded.stable());
    }

    @Test
    void elementCodecLegacyDefaultsAndUnknownFields() {
        JsonObject legacy = new JsonObject();
        legacy.addProperty("index", 2);
        legacy.addProperty("period", 3);
        legacy.addProperty("group", 5);
        legacy.addProperty("symbol", "Z");
        legacy.addProperty("key", "z");
        legacy.addProperty("valence", 2);
        legacy.addProperty("affinity", 1.5);
        legacy.addProperty("cohesion", 2.5);
        legacy.addProperty("reactivity", 3.5);
        legacy.addProperty("energy", 4.5);
        JsonArray tags = new JsonArray();
        tags.add("soft");
        legacy.add("tags", tags);
        legacy.addProperty("anomalous", false);
        Element decoded = Element.CODEC.parse(JsonOps.INSTANCE, legacy).result().orElseThrow();
        Element expected = new Element(2, 3, 5, "Z", "z", 2, 1.5, 2.5, 3.5, 4.5,
                List.of("soft"), false);
        assertEquals(expected, decoded);
        assertEquals(0, decoded.coreCount());
        assertEquals(1.0, decoded.abundance(), 1.0e-12);
        assertTrue(decoded.stable());

        JsonObject withUnknown = legacy.deepCopy();
        withUnknown.addProperty("future_field", "ignored");
        Element parsed = Element.CODEC.parse(JsonOps.INSTANCE, withUnknown).result().orElseThrow();
        assertEquals(expected, parsed);
    }

    @Test
    void elementCountCodecAndStreamPreserveVariantWithLegacyDefault() {
        ElementCount rare = new ElementCount(4, 2, 3);
        JsonElement json = ElementCount.CODEC.encodeStart(JsonOps.INSTANCE, rare).result().orElseThrow();
        ElementCount decoded = ElementCount.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
        assertEquals(rare, decoded);

        JsonObject legacy = JsonParser.parseString("{\"element\":4,\"count\":3,\"future\":true}")
                .getAsJsonObject();
        ElementCount old = ElementCount.CODEC.parse(JsonOps.INSTANCE, legacy).result().orElseThrow();
        assertEquals(new ElementCount(4, 0, 3), old);
        assertTrue(old.mainVariant());

        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        ElementCount.STREAM_CODEC.encode(buffer, rare);
        ElementCount restored = ElementCount.STREAM_CODEC.decode(buffer);
        assertEquals(rare, restored);
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    void elementVariantKeySortsByElementThenVariantAndKeepsIdentity() {
        List<ElementVariantKey> keys = new ArrayList<>(List.of(
                new ElementVariantKey(2, 1),
                new ElementVariantKey(0, 3),
                new ElementVariantKey(0, 0),
                new ElementVariantKey(1, 2),
                new ElementVariantKey(2, 0)));
        Collections.sort(keys);
        assertEquals(List.of(
                new ElementVariantKey(0, 0),
                new ElementVariantKey(0, 3),
                new ElementVariantKey(1, 2),
                new ElementVariantKey(2, 0),
                new ElementVariantKey(2, 1)), keys);

        ElementVariantKey key = ElementVariantKey.of(new ElementCount(2, 1, 5));
        assertEquals(new ElementVariantKey(2, 1), key);
        assertEquals(new ElementCount(2, 1, 7), key.withCount(7));
        assertTrue(new ElementVariantKey(0, 2).compareTo(new ElementVariantKey(1, 0)) < 0);
        assertTrue(new ElementVariantKey(1, 0).compareTo(new ElementVariantKey(1, 1)) < 0);

        TreeMap<ElementVariantKey, Integer> merged = new TreeMap<>();
        merged.merge(new ElementVariantKey(1, 1), 2, Integer::sum);
        merged.merge(new ElementVariantKey(0, 2), 3, Integer::sum);
        merged.merge(new ElementVariantKey(1, 0), 4, Integer::sum);
        assertEquals(List.of(
                new ElementVariantKey(0, 2),
                new ElementVariantKey(1, 0),
                new ElementVariantKey(1, 1)), List.copyOf(merged.keySet()));
    }

    @Test
    void structureHashIsInvariantUnderHomogeneousRelabelAndBondOrder() {
        MoleculeGraph ringA = new MoleculeGraph(List.of(
                new Atom(0, 0, 0.0F, 0.0F, 0.0F),
                new Atom(1, 0, 1.0F, 0.0F, 0.0F),
                new Atom(2, 0, 1.0F, 1.0F, 0.0F),
                new Atom(3, 0, 0.0F, 1.0F, 0.0F)),
                List.of(new Bond(0, 1, 1.0), new Bond(1, 2, 1.0),
                        new Bond(2, 3, 1.0), new Bond(3, 0, 1.0)));
        MoleculeGraph ringB = new MoleculeGraph(List.of(
                new Atom(0, 0, 0.0F, 0.0F, 0.0F),
                new Atom(1, 0, 1.0F, 1.0F, 0.0F),
                new Atom(2, 0, 1.0F, 0.0F, 0.0F),
                new Atom(3, 0, 0.0F, 1.0F, 0.0F)),
                List.of(new Bond(1, 3, 1.0), new Bond(0, 1, 1.0),
                        new Bond(2, 0, 1.0), new Bond(3, 2, 1.0)));
        assertEquals(StructureHash.hash(ringA), StructureHash.hash(ringB));

        MoleculeGraph chain = new MoleculeGraph(List.of(
                new Atom(0, 0, 0.0F, 0.0F, 0.0F),
                new Atom(1, 1, 1.0F, 0.0F, 0.0F),
                new Atom(2, 2, 2.0F, 0.0F, 0.0F)),
                List.of(new Bond(0, 1, 1.0), new Bond(1, 2, 2.0)));
        MoleculeGraph chainReorderedBonds = new MoleculeGraph(List.of(
                new Atom(0, 0, 0.0F, 0.0F, 0.0F),
                new Atom(1, 1, 1.0F, 0.0F, 0.0F),
                new Atom(2, 2, 2.0F, 0.0F, 0.0F)),
                List.of(new Bond(1, 2, 2.0), new Bond(0, 1, 1.0)));
        assertEquals(StructureHash.hash(chain), StructureHash.hash(chainReorderedBonds));
    }

    @Test
    void structureHashSeparatesSameCompositionDifferentConnectivity() {
        List<Atom> atoms = List.of(
                new Atom(0, 0, 0.0F, 0.0F, 0.0F),
                new Atom(1, 0, 1.0F, 0.0F, 0.0F),
                new Atom(2, 0, 2.0F, 0.0F, 0.0F),
                new Atom(3, 0, 3.0F, 0.0F, 0.0F));
        MoleculeGraph chain = new MoleculeGraph(atoms, List.of(
                new Bond(0, 1, 1.0), new Bond(1, 2, 1.0), new Bond(2, 3, 1.0)));
        MoleculeGraph ring = new MoleculeGraph(atoms, List.of(
                new Bond(0, 1, 1.0), new Bond(1, 2, 1.0),
                new Bond(2, 3, 1.0), new Bond(3, 0, 1.0)));
        assertNotEquals(StructureHash.hash(chain), StructureHash.hash(ring));
        List<ElementCount> composition = List.of(new ElementCount(0, 4));
        assertNotEquals(
                new SpeciesIdentity(composition, Optional.of(StructureHash.hash(chain))),
                new SpeciesIdentity(composition, Optional.of(StructureHash.hash(ring))));

        List<Atom> six = List.of(
                new Atom(0, 0, 0.0F, 0.0F, 0.0F),
                new Atom(1, 0, 1.0F, 0.0F, 0.0F),
                new Atom(2, 0, 2.0F, 0.0F, 0.0F),
                new Atom(3, 0, 3.0F, 0.0F, 0.0F),
                new Atom(4, 0, 4.0F, 0.0F, 0.0F),
                new Atom(5, 0, 5.0F, 0.0F, 0.0F));
        MoleculeGraph hexagon = new MoleculeGraph(six, List.of(
                new Bond(0, 1, 1.0), new Bond(1, 2, 1.0), new Bond(2, 3, 1.0),
                new Bond(3, 4, 1.0), new Bond(4, 5, 1.0), new Bond(5, 0, 1.0)));
        MoleculeGraph triangles = new MoleculeGraph(six, List.of(
                new Bond(0, 1, 1.0), new Bond(1, 2, 1.0), new Bond(2, 0, 1.0),
                new Bond(3, 4, 1.0), new Bond(4, 5, 1.0), new Bond(5, 3, 1.0)));
        assertNotEquals(StructureHash.hash(hexagon), StructureHash.hash(triangles));
    }

    @Test
    void compoundGenerationIsDeterministicForFixedSeedAndOrder() {
        ElementTable first = table(4242L);
        ElementTable second = table(4242L);
        List<Compound> forward = CompoundGenerator.generate(first);
        List<Compound> replay = CompoundGenerator.generate(second);
        assertFalse(forward.isEmpty());
        assertEquals(forward, replay);
        List<String> keys = forward.stream().map(Compound::key).toList();
        assertEquals(keys.stream().sorted().distinct().toList(), keys);
        for (Compound compound : forward) {
            assertFalse(compound.composition().isEmpty());
            int atoms = 0;
            for (ElementCount entry : compound.composition()) {
                assertTrue(entry.count() > 0);
                assertTrue(entry.elementIndex() >= 0 && entry.elementIndex() < first.elements().size());
                atoms += entry.count();
            }
            assertEquals(atoms, compound.graph().size());
            assertTrue(compound.mass() > 0.0);
            assertEquals(StructureHash.hash(compound.graph()), compound.structureHash());
        }
    }

    @Test
    void compoundCreationIsDeterministicForFixedInputOrder() {
        ElementTable table = table(5150L);
        Element a = table.elements().stream().filter(e -> e.valence() > 0).findFirst().orElseThrow();
        Element b = table.elements().stream()
                .filter(e -> e.valence() > 0 && e.index() != a.index()).findFirst().orElseThrow();
        List<ElementCount> forward = List.of(
                new ElementCount(a.index(), 2), new ElementCount(b.index(), 1));
        Compound first = CompoundGenerator.create(table, forward);
        Compound replay = CompoundGenerator.create(table, forward);
        assertEquals(first, replay);
        assertEquals(first.key(), replay.key());
        assertEquals(first.structureHash(), replay.structureHash());
        assertEquals(SpeciesIdentity.of(first), SpeciesIdentity.of(replay));
        assertEquals(StructureHash.hash(first.graph()), first.structureHash());
        assertEquals(3, first.graph().size());
        assertTrue(first.mass() > 0.0);
    }

    @Test
    void reversedElementOrderCurrentlyChangesCompoundIdentity() {
        ElementTable table = table(5150L);
        Element a = table.elements().stream().filter(e -> e.valence() > 0).findFirst().orElseThrow();
        Element b = table.elements().stream()
                .filter(e -> e.valence() > 0 && e.index() != a.index()).findFirst().orElseThrow();
        List<ElementCount> forward = List.of(
                new ElementCount(a.index(), 2), new ElementCount(b.index(), 1));
        List<ElementCount> reversed = forward.reversed();
        Compound first = CompoundGenerator.create(table, forward);
        Compound second = CompoundGenerator.create(table, reversed);
        List<ElementCount> sortedFirst = forward.stream()
                .sorted(Comparator.comparingInt(ElementCount::elementIndex)).toList();
        List<ElementCount> sortedSecond = reversed.stream()
                .sorted(Comparator.comparingInt(ElementCount::elementIndex)).toList();
        assertEquals(sortedFirst, sortedSecond, "the two inputs describe the same multiset of atoms");
        System.out.println("H1WbIdentityDeterminism | compound | reversed-order-counterexample"
                + " | composition=" + sortedFirst
                + " | forwardKey=" + first.key() + " | reversedKey=" + second.key()
                + " | forwardHash=" + first.structureHash()
                + " | reversedHash=" + second.structureHash());
        assertNotEquals(first.key(), second.key(),
                "DEFECT for H1: reversing the element list changes the compound key; identity must canonicalize counts");
        assertNotEquals(first.structureHash(), second.structureHash(),
                "DEFECT for H1: reversing the element list changes the structure hash");
        assertNotEquals(SpeciesIdentity.of(first), SpeciesIdentity.of(second),
                "DEFECT for H1: reversing the element list changes the species identity");
    }

    @Test
    void rareVariantGenerationIsDeterministicAndObeysRuleConstraints() {
        IsotopeParameters parameters = IsotopeParameters.get();
        for (long seed : new long[]{1L, 1234L, 9876L}) {
            ElementTable table = table(seed);
            for (int index = 0; index < Math.min(6, table.elements().size()); index++) {
                Element element = table.at(index);
                List<IsotopeVariants.Variant> first = IsotopeVariants.of(table, element);
                List<IsotopeVariants.Variant> second = IsotopeVariants.of(table, element);
                assertEquals(first, second);
                int min = Math.min(parameters.minVariants(), parameters.maxVariants());
                int max = Math.max(parameters.minVariants(), parameters.maxVariants());
                assertTrue(first.size() >= min && first.size() <= max);
                double total = 0.0;
                for (IsotopeVariants.Variant variant : first) {
                    total += variant.abundance();
                    assertTrue(variant.abundance() >= 0.0);
                }
                assertEquals(1.0, total, 1.0e-6);
                IsotopeVariants.Variant main = first.get(0);
                assertTrue(main.stable());
                assertTrue(main.abundance() >= parameters.mainMin() - 1.0e-12
                        && main.abundance() <= parameters.mainMax() + 1.0e-12);
                int base = element.period() * 4 + element.group() + (int) Math.round(element.cohesion());
                int jitter = (int) Math.ceil(Math.abs(parameters.coreJitter()) * 10.0);
                for (IsotopeVariants.Variant variant : first) {
                    assertTrue(Math.abs(variant.coreCount() - base) <= jitter);
                }
            }
        }
    }

    @Test
    void unstableRareVariantLowersStabilityDeterministically() {
        for (long seed = 1L; seed <= 200L; seed++) {
            ElementTable table = table(seed);
            for (int index = 0; index < table.elements().size(); index++) {
                for (int variantId = 1; variantId < 4; variantId++) {
                    IsotopeVariants.Variant variant = table.variantView(index, variantId);
                    if (variant == null || variant.stable()) {
                        continue;
                    }
                    Compound main = CompoundGenerator.create(table,
                            List.of(new ElementCount(index, 2)));
                    Compound unstable = CompoundGenerator.create(table,
                            List.of(new ElementCount(index, variantId, 2)));
                    assertEquals(main, CompoundGenerator.create(table,
                            List.of(new ElementCount(index, 2))));
                    assertEquals(unstable, CompoundGenerator.create(table,
                            List.of(new ElementCount(index, variantId, 2))));
                    assertTrue(unstable.stability() < main.stability(),
                            () -> "unstable variant must lower stability: "
                                    + main.stability() + " -> " + unstable.stability());
                    return;
                }
            }
        }
        throw new AssertionError("no unstable variant found in seed range");
    }
}
