package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.Bundle;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.MaterialIdentity;
import com.agsl.elesora.binding.compile.Conservation;
import com.agsl.elesora.binding.domain.ColorRules;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.ContentField;
import com.agsl.elesora.substance.compound.Atom;
import com.agsl.elesora.substance.compound.Bond;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import com.agsl.elesora.substance.compound.MoleculeGraph;
import com.agsl.elesora.substance.compound.StructureHash;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorIdentityConservationTest {
    @AfterEach
    void reset() {
        CompositionStore.clear();
        ColorRules.set(Map.of());
    }

    private static CompositionData data(String formula, ElementCount... counts) {
        return new CompositionData(formula, List.of(counts));
    }

    private static ElementTable table(Element element) {
        return new ElementTable(1234L, List.of(element));
    }

    private static Element base() {
        return new Element(0, 1, 1, "X", "x", 2, 5, 5, 5, 5, List.of("hard"), false);
    }

    @Test
    void sameFormulaDifferentStructureSurvivesTransferAndBothCodecs() {
        List<Atom> atoms = List.of(
                new Atom(0, 0, 0.0F, 0.0F, 0.0F),
                new Atom(1, 1, 1.0F, 0.0F, 0.0F),
                new Atom(2, 1, -1.0F, 0.0F, 0.0F));
        MoleculeGraph single = new MoleculeGraph(atoms,
                List.of(new Bond(0, 1, 1.0), new Bond(0, 2, 1.0)));
        MoleculeGraph doubleBond = new MoleculeGraph(atoms,
                List.of(new Bond(0, 1, 2.0), new Bond(0, 2, 1.0)));
        assertEquals(single.atoms(), doubleBond.atoms());
        long singleHash = StructureHash.hash(single);
        long doubleHash = StructureHash.hash(doubleBond);
        assertNotEquals(singleHash, doubleHash);
        Compound first = new Compound("XY2", "XY2",
                List.of(new ElementCount(0, 1), new ElementCount(1, 2)),
                single, singleHash, 0.0, 1.0, 1.0, 0.0, 1.0, 1.0, 0.0);
        Compound second = new Compound("XY2", "XY2",
                List.of(new ElementCount(0, 1), new ElementCount(1, 2)),
                doubleBond, doubleHash, 0.0, 1.0, 1.0, 0.0, 1.0, 1.0, 0.0);
        assertNotEquals(first, second);
        assertEquals(first.composition(), second.composition());
        CompositionData a = CompositionData.of(first);
        CompositionData b = CompositionData.of(second);
        CompositionData legacy = new CompositionData(first.formula(), first.composition());
        assertNotEquals(a.canonicalKey(), b.canonicalKey());
        assertNotEquals(MaterialIdentity.ofSpecies(a), MaterialIdentity.ofSpecies(b));
        assertNotEquals(a, legacy);
        ContentCell mixed = ContentCell.fromEntries(1.0, List.of(
                new ContentCell.Entry(a, 1.25), new ContentCell.Entry(b, 2.5),
                new ContentCell.Entry(legacy, 0.25)), 300.0);
        assertEquals(3, mixed.moles().size());
        assertEquals(mixed, ContentField.readCell(ContentField.writeCell(mixed)));
        var encoded = ContentCell.CODEC.encodeStart(JsonOps.INSTANCE, mixed).getOrThrow();
        ContentCell restored = ContentCell.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        assertEquals(mixed, restored);
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            ContentCell.STREAM_CODEC.encode(buffer, restored);
            ContentCell decoded = ContentCell.STREAM_CODEC.decode(buffer);
            assertEquals(mixed, decoded);
            assertEquals(0, buffer.readableBytes());
            assertEquals(Map.of(b, 2.5, legacy, 0.25), decoded.remove(a, 1.25).moles());
        } finally {
            buffer.release();
        }
    }

    @Test
    void sameColorDifferentCompositionKeepsDistinctMaterialIdentity() {
        ColorRules.set(Map.of("shared", "#336699"));
        ResourceLocation first = ResourceLocation.fromNamespaceAndPath("test", "shared_alpha");
        ResourceLocation second = ResourceLocation.fromNamespaceAndPath("test", "shared_beta");
        assertEquals(ColorRules.colorOf(first), ColorRules.colorOf(second));
        assertNotEquals(-1, ColorRules.colorOf(first));
        CompositionStore.put(first, List.of(new ElementCount(0, 2)));
        CompositionStore.put(second, List.of(new ElementCount(1, 3)));
        assertNotEquals(MaterialIdentity.of(first), MaterialIdentity.of(second));
        assertTrue(MaterialIdentity.of(first).startsWith("composition:"));
        assertTrue(MaterialIdentity.of(second).startsWith("composition:"));
    }

    @Test
    void legacyStackWithoutAmountCannotInferRedeemableMoles() {
        CompositionData species = data("X2", new ElementCount(0, 2));
        ContentCell small = ContentCell.of(species, 2.0, 1.0);
        ContentCell large = ContentCell.of(species, 200.0, 1.0);
        assertEquals(small.fractions(), large.fractions());
        assertNotEquals(small.totalMoles(), large.totalMoles());
        Bundle raw = Bundle.normalize(Map.of("gangue", 1.0, "mineral", 3.0));
        Bundle scaled = Bundle.normalize(Map.of("gangue", 10.0, "mineral", 30.0));
        assertEquals(raw, scaled);
        ContentCell missing = ContentCell.fromEntries(1.0,
                List.of(new ContentCell.Entry(species, 0.0)), 300.0);
        assertTrue(missing.empty());
        var legacy = JsonParser.parseString(
                "{\"species\":{\"formula\":\"X2\",\"counts\":[{\"element\":0,\"count\":2}]}}");
        assertTrue(ContentCell.Entry.CODEC.parse(JsonOps.INSTANCE, legacy).result().isEmpty());
    }

    @Test
    void oreInclusionsTransferBySpeciesAndMixturePreservesVariants() {
        Bundle ore = Bundle.normalize(Map.of("gangue", 0.7, "mineral", 0.3));
        assertEquals(0.7, ore.fractionOf("gangue"), 1.0e-9);
        assertEquals(0.3, ore.fractionOf("mineral"), 1.0e-9);
        assertEquals("gangue", ore.dominant());
        assertEquals(3.8, ore.mass(Map.of("gangue", 2.0, "mineral", 8.0)), 1.0e-9);

        CompositionData gangue = data("G", new ElementCount(0, 1));
        CompositionData mineral = data("M", new ElementCount(1, 1));
        ContentCell cell = ContentCell.of(gangue, 7.0, 0.7)
                .add(mineral, 3.0, 0.3, 1.0).cell();
        assertEquals(2, cell.moles().size());
        assertEquals(7.0, cell.moles().get(gangue), 1.0e-9);
        assertEquals(3.0, cell.moles().get(mineral), 1.0e-9);
        assertEquals(Map.of(mineral, 3.0), cell.remove(gangue, 7.0).moles());

        CompositionData light = data("X", new ElementCount(0, ElementCount.MAIN_VARIANT, 2));
        CompositionData heavy = data("X-1", new ElementCount(0, 1, 2));
        ContentCell variants = new ContentCell(1.0, Map.of(light, 1.0, heavy, 2.0), 300.0);
        List<ElementCount> mixture = variants.mixture();
        assertEquals(List.of(new ElementCount(0, 0, 2), new ElementCount(0, 1, 4)), mixture);
        assertEquals(Map.of(new ElementVariantKey(0, 0), 2.0, new ElementVariantKey(0, 1), 4.0),
                variants.atomMoles());
        ContentCell trace = ContentCell.of(heavy, 0.001, 0.1);
        assertEquals(0.002, trace.atomMoles().get(new ElementVariantKey(0, 1)), 1e-12);

        List<ElementCount> composition = List.of(new ElementCount(0, 2));
        double lightMass = CompositionSolver.molarMass(table(base()), composition);
        double heavyMass = CompositionSolver.molarMass(
                table(base().withVariant(40, 0.1, true)), composition);
        assertTrue(heavyMass > lightMass);
        assertEquals(mixture, Conservation.normalise(List.of(
                new ElementCount(0, 1, 2), new ElementCount(0, 0, 2), new ElementCount(0, 1, 2))));
    }
}
