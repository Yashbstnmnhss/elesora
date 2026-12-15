package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContentCellTest {
    private static CompositionData species(int element, int count) {
        return new CompositionData("X", List.of(new ElementCount(element, count)));
    }

    @Test
    void speciesDifferingOnlyByVariantIdBothSurvive() {
        CompositionData main = new CompositionData("X", List.of(new ElementCount(0, 0, 2)));
        CompositionData variant = new CompositionData("X", List.of(new ElementCount(0, 1, 2)));
        Map<CompositionData, Double> raw = new java.util.LinkedHashMap<>();
        raw.put(main, 1.0);
        raw.put(variant, 2.0);
        ContentCell cell = new ContentCell(1.0, raw, 300.0);
        assertEquals(2, cell.moles().size());
        assertEquals(1.0, cell.moles().get(main), 1.0e-9);
        assertEquals(2.0, cell.moles().get(variant), 1.0e-9);
    }

    @Test
    void addAcceptsUpToCapacityAndRejectsTheRest() {
        ContentCell cell = ContentCell.of(species(0, 2), 2.0, 0.5);
        ContentCell.Transfer transfer = cell.add(species(1, 1), 4.0, 0.75, 1.0);
        assertEquals(1.0, transfer.cell().volume(), 1.0e-9);
        assertEquals(0.25, transfer.rejectedVolume(), 1.0e-9);
        assertEquals(4.0 / 3.0, transfer.rejectedMoles().get(species(1, 1)), 1.0e-9);
        assertEquals(8.0 / 3.0, transfer.cell().moles().get(species(1, 1)), 1.0e-9);
    }

    @Test
    void removeKeepsFractionsAndVolume() {
        ContentCell cell = ContentCell.of(species(0, 2), 2.0, 1.0);
        ContentCell half = cell.remove(0.5);
        assertEquals(0.5, half.volume(), 1.0e-9);
        assertEquals(1.0, half.moles().get(species(0, 2)), 1.0e-9);
    }

    @Test
    void fractionsSumToOne() {
        ContentCell cell = ContentCell.of(species(0, 2), 2.0, 0.5)
                .add(species(1, 1), 2.0, 0.25, 1.0).cell();
        double total = 0.0;
        for (double fraction : cell.fractions().values()) {
            total += fraction;
        }
        assertEquals(1.0, total, 1.0e-9);
    }

    @Test
    void mixtureWeightsByMoles() {
        ContentCell cell = ContentCell.of(species(0, 2), 3.0, 0.5)
                .add(species(1, 1), 1.0, 0.25, 1.0).cell();
        Map<Integer, Integer> atoms = new java.util.TreeMap<>();
        for (ElementCount count : cell.mixture()) {
            atoms.put(count.elementIndex(), count.count());
        }
        assertEquals(6, atoms.get(0));
        assertEquals(1, atoms.get(1));
    }

    @Test
    void mixtureKeepsEveryElementOfATinyCell() {
        ContentCell cell = ContentCell.of(species(0, 2), 0.001, 0.001)
                .add(species(1, 1), 0.001, 0.001, 1.0).cell();
        Map<Integer, Integer> atoms = new java.util.TreeMap<>();
        for (ElementCount count : cell.mixture()) {
            atoms.put(count.elementIndex(), count.count());
        }
        assertEquals(java.util.Set.of(0, 1), atoms.keySet());
        assertEquals(1, atoms.get(0));
        assertEquals(1, atoms.get(1));
    }

    @Test
    void emptyCellRejectsEverything() {
        ContentCell.Transfer transfer = ContentCell.EMPTY.add(species(0, 1), 1.0, 1.0, 0.0);
        assertEquals(1.0, transfer.rejectedVolume(), 1.0e-9);
        assertTrue(transfer.cell().empty());
    }

    @Test
    void derivedLayersConserveVolumeAndMoles() {
        com.agsl.elesora.substance.element.ElementTable table = table();
        ContentCell cell = ContentCell.of(species(0, 2), 2.0, 0.4)
                .add(new CompositionData("XY", java.util.List.of(
                        new ElementCount(0, 1), new ElementCount(1, 1))), 3.0, 0.6, 1.0).cell();
        java.util.List<LiquidLayers.Layer> layers = LiquidLayers.of(table, cell);
        assertEquals(2, layers.size());
        assertEquals(5.0, cell.totalMoles(), 1.0e-9);
        assertEquals(1.0, layers.stream().mapToDouble(LiquidLayers.Layer::volume).sum(),
                1.0e-9);
        assertEquals(5.0, layers.stream().mapToDouble(LiquidLayers.Layer::moles).sum(),
                1.0e-9);
        assertTrue(layers.get(0).density() >= layers.get(1).density());
    }

    @Test
    void removingASpeciesMapConservesFractionsAndVolume() {
        ContentCell cell = ContentCell.of(species(0, 2), 2.0, 0.4)
                .add(species(1, 2), 2.0, 0.6, 1.0).cell();
        ContentCell remaining = cell.remove(Map.of(species(0, 2), 1.0));
        assertEquals(3.0, remaining.totalMoles(), 1.0e-9);
        assertEquals(0.75, remaining.volume(), 1.0e-9);
        assertEquals(1.0, cell.totalMoles() - remaining.totalMoles(), 1.0e-9);
    }

    @Test
    void temperatureRoundTripsThroughFieldTag() {
        ContentCell cell = ContentCell.of(species(0, 2), 2.0, 0.5, 412.0);
        ContentCell loaded = ContentField.readCell(ContentField.writeCell(cell));
        assertEquals(412.0, loaded.temperature(), 1.0e-9);
        assertEquals(cell.volume(), loaded.volume(), 1.0e-9);
        assertEquals(cell.totalMoles(), loaded.totalMoles(), 1.0e-9);
    }

    @Test
    void cellRoundTripsThroughDataCodecAndStream() {
        ContentCell cell = ContentCell.of(species(0, 2), 2.0, 0.5, 412.0)
                .add(species(1, 1), 1.0, 0.5, 412.0).cell();

        CompoundTag tag = (CompoundTag) ContentCell.CODEC
                .encodeStart(NbtOps.INSTANCE, cell).getOrThrow();
        ContentCell decoded = ContentCell.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
        assertEquals(cell.volume(), decoded.volume(), 1.0e-9);
        assertEquals(cell.temperature(), decoded.temperature(), 1.0e-9);
        assertEquals(cell.moles(), decoded.moles());

        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        ContentCell.STREAM_CODEC.encode(buffer, cell);
        ContentCell streamed = ContentCell.STREAM_CODEC.decode(buffer);
        assertEquals(cell.volume(), streamed.volume(), 1.0e-9);
        assertEquals(cell.temperature(), streamed.temperature(), 1.0e-9);
        assertEquals(cell.moles(), streamed.moles());
    }

    @Test
    void spilledMixtureKeepsEverySpeciesElement() {
        ContentCell cell = ContentCell.of(species(0, 2), 2.0, 0.5)
                .add(species(1, 2), 2.0, 0.5, 1.0).cell();
        ContentCell portion = cell.remove(0.25);
        CompositionData placed = LiquidFieldTicker.placedComposition(table(), portion);
        java.util.Set<Integer> elements = new java.util.TreeSet<>();
        for (ElementCount count : placed.counts()) {
            elements.add(count.elementIndex());
        }
        assertEquals(java.util.Set.of(0, 1), elements);
    }

    private static com.agsl.elesora.substance.element.ElementTable table() {
        return new com.agsl.elesora.substance.element.ElementTable(1234L,
                java.util.List.of(
                        new com.agsl.elesora.substance.element.Element(0, 1, 1, "A", "a",
                                2, 1.0, 2.0, 4, 3.0, java.util.List.of(), false),
                        new com.agsl.elesora.substance.element.Element(1, 1, 2, "B", "b",
                                3, 9.0, 9.0, 6, 7.0, java.util.List.of(), false)));
    }
}
