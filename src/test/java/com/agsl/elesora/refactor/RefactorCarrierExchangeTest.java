package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.CarrierTransferPhases;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.substance.compound.ElementCount;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorCarrierExchangeTest {
    private static final Path ROOT = Path.of("src/main/java/com/agsl/elesora");
    private static final Path CONTRACT = ROOT.resolve("container/CarrierTransferPhases.java");
    private static final Path ENTRY = ROOT.resolve("container/ContainerCarrierTransfer.java");
    private static final Path BLOCK = ROOT.resolve("container/ContainerBlock.java");
    private static final Path EXCHANGE = ROOT.resolve("materialize/liquid/CarrierExchange.java");
    private static final Path STATE = ROOT.resolve("container/ContainerStateBlockEntity.java");

    @Test
    void contractDoesNotImportMaterialize() throws IOException {
        List<String> lines = lines(CONTRACT);
        List<String> violations = lines.stream()
                .filter(line -> line.contains("com.agsl.elesora.materialize")
                        || line.contains("ContentField")
                        || line.contains("LiquidFieldManager"))
                .toList();
        assertTrue(violations.isEmpty(),
                "L2.5 carrier contract must not import L4 materialize: " + violations);
    }

    @Test
    void entryAndBlockDoNotWriteTheLiquidCellThemselves() throws IOException {
        for (Path source : List.of(ENTRY, BLOCK)) {
            List<String> lines = lines(source);
            List<String> violations = lines.stream()
                    .filter(line -> line.contains("ContentField")
                            || line.contains("LiquidFieldManager"))
                    .toList();
            assertTrue(violations.isEmpty(),
                    source + " must delegate liquid-cell writes to CarrierExchange: " + violations);
            assertTrue(lines.stream().anyMatch(line -> line.contains("CarrierExchange")),
                    source + " must wire through CarrierExchange");
        }
    }

    @Test
    void exchangeOwnsTheLiquidCellCoordination() throws IOException {
        String text = text(EXCHANGE);
        assertTrue(text.contains("LiquidAccess.put(level, pos, cell)"));
        assertTrue(text.contains("LiquidAccess.put(level, pos, ContentCell.EMPTY)"));
        assertFalse(text.contains("ContentField"));
        assertFalse(text.contains("LiquidFieldManager"));
    }

    @Test
    void containerStateStillOwnsTheSavedCell() throws IOException {
        String state = text(STATE);
        assertTrue(state.contains("ContainerStateSavedData.get(server).put(id, cell)"));
        String entry = text(ENTRY);
        assertTrue(entry.contains("container.setCell(carried)"));
        assertTrue(entry.contains("container.setCell(ContentCell.EMPTY)"));
    }

    @Test
    void carrierShellIsKeptAcrossDepositAndWithdraw() throws IOException {
        String entry = text(ENTRY);
        assertTrue(entry.contains("stack.remove(ElesoraComponents.CONTENT_CELL.get())"));
        assertTrue(entry.contains("stack.remove(ElesoraComponents.COMPOSITION.get())"));
        assertTrue(entry.contains("stack.set(ElesoraComponents.CONTENT_CELL.get(), stored)"));
        int sample = entry.indexOf("var sample = LiquidCarrier.sampleOf(stored)");
        int debit = entry.indexOf("container.setCell(ContentCell.EMPTY)");
        int credit = entry.indexOf("stack.set(ElesoraComponents.COMPOSITION.get(), sample)");
        int notify = entry.indexOf("container.publishCarrierChange(server)", debit);
        assertTrue(sample >= 0 && sample < debit && debit < credit && credit < notify);
    }

    @Test
    void gateMatchesThePreMoveDecision() {
        ContentCell carried = cell(0.4);
        ContentCell nothing = ContentCell.EMPTY;
        for (boolean stackEmpty : List.of(true, false)) {
            for (ContentCell value : List.of(nothing, carried)) {
                for (boolean compatible : List.of(true, false)) {
                    for (boolean hasContent : List.of(true, false)) {
                        CarrierTransferPhases.Gate expected = oldGate(stackEmpty, value,
                                compatible, hasContent);
                        CarrierTransferPhases.Gate actual = CarrierTransferPhases.gate(stackEmpty,
                                value != null && !value.empty(), compatible, hasContent);
                        assertEquals(expected, actual);
                    }
                }
            }
        }
        assertEquals(CarrierTransferPhases.Gate.DEPOSIT, CarrierTransferPhases.gate(false,
                true, false, true));
        assertEquals(CarrierTransferPhases.Gate.REFUSE_NOT_EMPTY, CarrierTransferPhases.gate(
                false, false, true, true));
    }

    @Test
    void depositPlanMatchesThePreMoveDecision() {
        ContentCell empty = ContentCell.EMPTY;
        ContentCell partial = cell(0.5);
        ContentCell full = cell(1.0);
        List<ContentCell> containers = List.of(empty, partial);
        List<Double> capacities = List.of(-1.0, 0.0, 0.5, 1.0);
        List<ContentCell> carried = List.of(empty, cell(0.4), full, cell(1.1));
        for (ContentCell container : containers) {
            for (double capacity : capacities) {
                for (ContentCell value : carried) {
                    String expected = oldDeposit(container, capacity, value);
                    CarrierTransferPhases.DepositPlan plan = CarrierTransferPhases.planDeposit(
                            container.empty(), capacity, value.volume());
                    assertEquals(expected, plan.refusal());
                    assertEquals(expected == null, plan.accepted());
                    assertEquals(value.volume(), plan.amount());
                }
            }
        }
    }

    @Test
    void withdrawPlanMatchesThePreMoveDecision() {
        List<Double> capacities = List.of(-1.0, 0.0, 1.0);
        List<ContentCell> stored = List.of(ContentCell.EMPTY, cell(0.25));
        for (double capacity : capacities) {
            for (ContentCell value : stored) {
                String expected = oldWithdraw(capacity, value);
                CarrierTransferPhases.WithdrawPlan plan = CarrierTransferPhases.planWithdraw(
                        capacity, value.empty(), value.volume());
                assertEquals(expected, plan.refusal());
                assertEquals(expected == null, plan.accepted());
                assertEquals(value.empty() || capacity <= 0.0 ? 0.0 : value.volume(),
                        plan.amount());
            }
        }
    }

    @Test
    void depositCapacityToleranceIsUnchanged() {
        assertTrue(CarrierTransferPhases.planDeposit(true, 1.0, 1.0 + 5.0e-10).accepted());
        assertFalse(CarrierTransferPhases.planDeposit(true, 1.0, 1.0 + 2.0e-9).accepted());
    }

    private static CarrierTransferPhases.Gate oldGate(boolean stackEmpty, ContentCell carried,
                                                       boolean compatible, boolean hasContent) {
        if (stackEmpty) {
            return CarrierTransferPhases.Gate.PASS;
        }
        if (carried != null && !carried.empty()) {
            return CarrierTransferPhases.Gate.DEPOSIT;
        }
        if (!compatible) {
            return CarrierTransferPhases.Gate.PASS;
        }
        if (hasContent) {
            return CarrierTransferPhases.Gate.REFUSE_NOT_EMPTY;
        }
        return CarrierTransferPhases.Gate.WITHDRAW;
    }

    private static String oldDeposit(ContentCell containerCell, double capacity,
                                     ContentCell carried) {
        if (!containerCell.empty()) {
            return "container not empty";
        }
        if (capacity <= 0.0) {
            return "container has no capacity";
        }
        if (carried.volume() > capacity + 1.0e-9) {
            return "cell exceeds container capacity";
        }
        return null;
    }

    private static String oldWithdraw(double capacity, ContentCell stored) {
        if (capacity <= 0.0) {
            return "container has no capacity";
        }
        if (stored.empty()) {
            return "container is empty";
        }
        return null;
    }

    private static ContentCell cell(double volume) {
        CompositionData species = new CompositionData("X", List.of(new ElementCount(0, 1)));
        return new ContentCell(volume, Map.of(species, 1.0), 300.0);
    }

    private static int count(String text, String needle) {
        int total = 0;
        int from = 0;
        while (true) {
            int at = text.indexOf(needle, from);
            if (at < 0) {
                return total;
            }
            total++;
            from = at + needle.length();
        }
    }

    private static List<String> lines(Path path) throws IOException {
        return text(path).lines().toList();
    }

    private static String text(Path path) throws IOException {
        Assumptions.assumeTrue(Files.isRegularFile(path),
                "source not available from " + Path.of(".").toAbsolutePath() + ": " + path);
        return Files.readString(path, StandardCharsets.UTF_8);
    }
}
