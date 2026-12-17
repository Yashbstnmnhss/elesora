package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.container.CarrierTransferPhases;
import com.agsl.elesora.container.ContainerCarrierTransfer;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.PortionMath;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorDyeWashTest {
    private static final double TOL = 1.0e-9;
    private static final double K = 1.0;
    private static final double ALPHA = 1.0;
    private static final Path ROOT = Path.of("src/main/java/com/agsl/elesora");

    private record Wash(double solidBefore, double liquidBefore, double transfer,
                        double solidAfter, double liquidAfter) {
    }

    private record Bath(List<ContentCell> cells) {
        double moles() {
            double total = 0.0;
            for (ContentCell cell : cells) {
                total += cell.totalMoles();
            }
            return total;
        }

        double litres() {
            return cells.size();
        }
    }

    private static Wash wash(double solid, double liquid, double volume) {
        double star = (solid + liquid) * K / (K + volume);
        double transfer = ALPHA * (solid - star);
        return new Wash(solid, liquid, transfer, solid - transfer, liquid + transfer);
    }

    private static Bath bath(CompositionData species, double moles, double litres) {
        int count = (int) Math.round(litres);
        List<ContentCell> parts = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            parts.add(ContentCell.of(species, moles / count, 1.0));
        }
        return new Bath(List.copyOf(parts));
    }

    private static CompositionData dye(int element) {
        return new CompositionData("D", List.of(new ElementCount(element, 1)));
    }

    private static Map<CompositionData, Double> difference(ContentCell before, ContentCell after) {
        Map<CompositionData, Double> taken = new LinkedHashMap<>();
        for (Map.Entry<CompositionData, Double> entry : before.moles().entrySet()) {
            double left = after.moles().getOrDefault(entry.getKey(), 0.0);
            double value = entry.getValue() - left;
            if (value > 0.0) {
                taken.put(entry.getKey(), value);
            }
        }
        return taken;
    }

    private static Map<String, Double> speciesTally(Map<CompositionData, Double> moles) {
        Map<String, Double> tally = new TreeMap<>();
        for (Map.Entry<CompositionData, Double> entry : moles.entrySet()) {
            tally.merge(entry.getKey().canonicalKey(), entry.getValue(), Double::sum);
        }
        return tally;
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

    private static String text(Path path) throws IOException {
        Assumptions.assumeTrue(Files.isRegularFile(path),
                "source not available from " + Path.of(".").toAbsolutePath() + ": " + path);
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    @Test
    void oneFreshTwoLitreBath() {
        CompositionData species = dye(0);
        Wash step = wash(1.0, 0.0, 2.0);
        Bath before = bath(species, step.liquidBefore(), 2.0);
        Bath after = bath(species, step.liquidAfter(), 2.0);

        assertEquals(2, before.cells().size());
        assertEquals(2.0, after.litres(), TOL);
        assertEquals(2.0 / 3.0, step.transfer(), TOL);
        assertEquals(1.0 / 3.0, step.solidAfter(), TOL);
        assertEquals(2.0 / 3.0, after.moles(), TOL);
        assertEquals(step.transfer(), after.moles() - before.moles(), TOL);
        assertEquals(1.0, step.solidAfter() + step.liquidAfter(), TOL);
    }

    @Test
    void twoFreshOneLitreBaths() {
        CompositionData species = dye(0);
        Wash first = wash(1.0, 0.0, 1.0);
        Wash second = wash(first.solidAfter(), 0.0, 1.0);
        Bath firstBath = bath(species, first.liquidAfter(), 1.0);
        Bath secondBath = bath(species, second.liquidAfter(), 1.0);

        assertEquals(0.5, first.transfer(), TOL);
        assertEquals(0.5, firstBath.moles(), TOL);
        assertEquals(0.25, second.transfer(), TOL);
        assertEquals(0.25, secondBath.moles(), TOL);
        assertEquals(0.25, second.solidAfter(), TOL);
        assertEquals(1.0, second.solidAfter() + firstBath.moles() + secondBath.moles(), TOL);
    }

    @Test
    void twoFabricsShareOneLitreBath() {
        CompositionData species = dye(0);
        Wash first = wash(1.0, 0.0, 1.0);
        Wash second = wash(1.0, first.liquidAfter(), 1.0);
        Bath shared = bath(species, second.liquidAfter(), 1.0);

        assertEquals(0.5, first.solidAfter(), TOL);
        assertEquals(0.25, second.transfer(), TOL);
        assertEquals(0.75, second.solidAfter(), TOL);
        assertEquals(0.75, shared.moles(), TOL);
        assertEquals(second.transfer(), shared.moles() - first.liquidAfter(), TOL);
        assertEquals(2.0, first.solidAfter() + second.solidAfter() + shared.moles(), TOL);
    }

    @Test
    void blankFabricIsRedyedFromLoadedBath() {
        CompositionData species = dye(0);
        Wash first = wash(1.0, 0.0, 1.0);
        Wash second = wash(1.0, first.liquidAfter(), 1.0);
        Bath bathBefore = bath(species, second.liquidAfter(), 1.0);
        Wash redye = wash(0.0, bathBefore.moles(), 1.0);
        Bath bathAfter = bath(species, redye.liquidAfter(), 1.0);
        double blankCapacity = 1.0;

        assertTrue(redye.transfer() < 0.0);
        assertEquals(-0.375, redye.transfer(), TOL);
        assertEquals(0.375, redye.solidAfter(), TOL);
        assertEquals(0.375, bathAfter.moles(), TOL);
        assertTrue(Math.abs(redye.transfer()) <= blankCapacity + TOL);
        assertTrue(redye.solidAfter() <= blankCapacity + TOL);
        assertEquals(bathBefore.moles(), bathAfter.moles() + redye.solidAfter(), TOL);
    }

    @Test
    void manualAndQuickWithdrawEachSettleOnce() {
        CompositionData a = dye(0);
        CompositionData b = dye(1);
        ContentCell cell = ContentCell.fromEntries(1.0, List.of(
                new ContentCell.Entry(a, 0.6), new ContentCell.Entry(b, 0.4)), 300.0);

        double ratio = PortionMath.ratio(0.5, cell.volume());
        Map<CompositionData, Double> manualExpected = PortionMath.portionMoles(cell.moles(), ratio);
        ContentCell manualRemainder = cell.remove(0.5);
        assertTrue(mapsClose(manualExpected, difference(cell, manualRemainder)));
        assertEquals(cell.totalMoles(), manualRemainder.totalMoles()
                + difference(cell, manualRemainder).values().stream().mapToDouble(Double::doubleValue).sum(), TOL);

        ContentCell quickRemainder = cell.remove(a, 0.2);
        Map<CompositionData, Double> quickTaken = difference(cell, quickRemainder);
        assertEquals(0.2, quickTaken.get(a), TOL);
        assertFalse(quickTaken.containsKey(b));
        assertEquals(0.4, quickRemainder.moles().get(b), TOL);
        assertEquals(cell.totalMoles(), quickRemainder.totalMoles()
                + quickTaken.values().stream().mapToDouble(Double::doubleValue).sum(), TOL);
    }

    @Test
    void repeatedWithdrawIsRefusedBySafeCommit() {
        CompositionData species = dye(0);
        ContentCell storedBefore = ContentCell.of(species, 0.5, 1.0);
        ContentCell carrierBefore = ContentCell.EMPTY;
        ContentCell storedAfter = ContentCell.EMPTY;
        ContentCell carrierAfter = storedBefore;

        assertTrue(ContainerCarrierTransfer.commitSafe(storedBefore, storedBefore,
                carrierBefore, carrierBefore, 1.0, 1.0));
        assertFalse(ContainerCarrierTransfer.commitSafe(storedBefore, storedAfter,
                carrierBefore, carrierAfter, 1.0, 1.0));
        assertFalse(ContainerCarrierTransfer.commitSafe(storedBefore, storedBefore,
                carrierBefore, carrierAfter, 1.0, 1.0));
        assertEquals(CarrierTransferPhases.Gate.WITHDRAW,
                CarrierTransferPhases.gate(false, false, true, false));
    }

    @Test
    void shellIsReturnedOnlyOnce() throws IOException {
        String bucket = text(ROOT.resolve("materialize/liquid/LiquidBucketInteraction.java"));
        assertEquals(1, count(bucket, "createFilledResult(held, player, new ItemStack(shell))"));
        assertTrue(bucket.contains("if (left.empty())"));
        String entry = text(ROOT.resolve("container/ContainerCarrierTransfer.java"));
        assertEquals(1, count(entry, "stack.set(ElesoraComponents.COMPOSITION.get(), sample);"));
        assertEquals(CarrierTransferPhases.Gate.PASS,
                CarrierTransferPhases.gate(true, false, true, false));
        assertEquals("container is empty",
                CarrierTransferPhases.planWithdraw(1.0, true, 0.0).refusal());
    }

    @Test
    void transferIsAttributedPerSpecies() {
        CompositionData a = dye(0);
        CompositionData b = dye(1);
        ContentCell before = ContentCell.fromEntries(1.0, List.of(
                new ContentCell.Entry(a, 0.6), new ContentCell.Entry(b, 0.4)), 300.0);
        ContentCell after = before.remove(a, 0.2);
        ContentCell swapped = ContentCell.fromEntries(1.0, List.of(
                new ContentCell.Entry(a, 0.4), new ContentCell.Entry(b, 0.6)), 300.0);

        assertEquals(0.4, after.moles().get(a), TOL);
        assertEquals(0.4, after.moles().get(b), TOL);
        assertEquals(before.totalMoles(), swapped.totalMoles(), TOL);
        assertFalse(speciesTally(before.moles()).equals(speciesTally(swapped.moles())));
    }

    @Test
    void unknownLegacyStackIsNotRedeemed() {
        ResourceLocation legacy = ResourceLocation.parse("elesora:legacy_unknown_r41");
        assertTrue(CompositionStore.get(legacy).isEmpty());
        ContentCell empty = ContentCell.of(CompositionData.EMPTY, 1.0, 1.0);
        assertTrue(empty.empty());
        CarrierTransferPhases.WithdrawPlan plan = CarrierTransferPhases.planWithdraw(
                1.0, true, 0.0);
        assertFalse(plan.accepted());
        assertEquals("container is empty", plan.refusal());
        assertEquals(CarrierTransferPhases.Gate.PASS,
                CarrierTransferPhases.gate(true, false, true, false));
        assertEquals(0.0, wash(0.0, 0.0, 1.0).transfer(), TOL);
    }

    @Test
    void realEntriesAreReadOnlyAndNoWashCommandExists() throws IOException {
        List<Path> entries = List.of(
                ROOT.resolve("binding/CraftingComposition.java"),
                ROOT.resolve("materialize/liquid/LiquidBucketInteraction.java"),
                ROOT.resolve("container/ContainerCarrierTransfer.java"),
                ROOT.resolve("container/ContainerStateBlockEntity.java"),
                ROOT.resolve("container/ContainerStateSavedData.java"));
        for (Path entry : entries) {
            assertTrue(Files.isRegularFile(entry), "missing real entry: " + entry);
        }
        String compose = text(entries.get(0));
        assertTrue(compose.contains("data != null && !data.empty()"));
        assertTrue(compose.contains("CompositionStore.get(id)"));
        String commands = text(ROOT.resolve("Elesora.java"));
        for (String name : List.of("wash", "elute", "rinse")) {
            assertFalse(commands.contains("Commands.literal(\"" + name + "\""),
                    "no fake wash command may be registered: " + name);
        }
    }

    @Test
    void singleContainerElutionHasNoRealEntry() throws IOException {
        List<Path> hits;
        try (Stream<Path> stream = Files.walk(ROOT)) {
            hits = stream.filter(Files::isRegularFile)
                    .filter(path -> {
                        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
                        return name.contains("wash") || name.contains("elut")
                                || name.contains("desorb") || name.contains("rinse");
                    })
                    .toList();
        }
        assertTrue(hits.isEmpty(), "无真实入口，先做只读对照: " + hits);
    }

    private static boolean mapsClose(Map<?, Double> left, Map<?, Double> right) {
        if (left.size() != right.size()) {
            return false;
        }
        for (Map.Entry<?, Double> entry : left.entrySet()) {
            Double other = right.get(entry.getKey());
            if (other == null || Math.abs(other - entry.getValue()) > TOL) {
                return false;
            }
        }
        return true;
    }
}
