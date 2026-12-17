package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.PotionBinding;
import com.agsl.elesora.binding.PotionContentRules;
import com.agsl.elesora.binding.PotionSpec;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorBrewingDoseTest {
    private static final double EPS = 1e-9;
    private static final ResourceLocation BOTTLE = ResourceLocation.parse("elesora:bottle");
    private static final ResourceLocation WATER = ResourceLocation.parse("elesora:water");
    private static final ResourceLocation WART = ResourceLocation.parse("elesora:wart");
    private static final ResourceLocation SUGAR = ResourceLocation.parse("elesora:sugar");
    private static final String WATER_ID = WATER.toString();
    private static final String WART_ID = WART.toString();
    private static final String SUGAR_ID = SUGAR.toString();
    private static final Map<String, Set<String>> SUPPORT = Map.of(
            BOTTLE.toString(), Set.of("shell"),
            WATER_ID, Set.of("A"),
            WART_ID, Set.of("B"),
            SUGAR_ID, Set.of("C"),
            "elesora:awkward", Set.of("A", "B"));
    private static final Function<String, Set<String>> SUPPORT_OF =
            id -> SUPPORT.getOrDefault(id, Set.of());

    @BeforeEach
    void setUp() {
        PotionContentRules.set(new PotionContentRules("potion_base", Map.of(),
                Map.of("energy", "minecraft:speed", "toxic", "minecraft:poison"),
                List.of("elesora:functional", "elesora:concentrator"), 20.0));
        PotionBinding.Holder.clear();
    }

    @AfterEach
    void reset() {
        PotionContentRules.set(PotionContentRules.DEFAULT);
        PotionBinding.Holder.clear();
    }

    @Test
    void singleBottleSeparatesEffectProjectionFromSpeciesLedger() {
        PotionSpec spec = spec(Optional.of(BOTTLE), 1, 8);
        Ledger ledger = fillBottles(spec, dose(1), 1);

        assertEquals(List.of("minecraft:speed"), ledger.effects());
        assertEquals(PotionBinding.predictedEffects(spec), ledger.effects());
        assertEquals(1, ledger.filled());
        assertEquals(0, ledger.returned());
        assertEquals(1, ledger.vessels().size());
        assertSpecies(ledger.vessels().get(0),
                Map.of(WATER_ID, 1.0, WART_ID, 1.0, SUGAR_ID, 1.0));
        assertEquals(ledger.vessels().get(0), ledger.allocated());
        assertTrue(ledger.remainder().isEmpty());
        assertBalances(dose(1), ledger);
        for (String effect : ledger.effects()) {
            assertFalse(ledger.allocated().containsKey(effect));
        }
        assertEquals(BOTTLE, PotionBinding.composite(spec).container());
        PotionBinding.Conservation conservation = PotionBinding.conservation(spec, SUPPORT_OF);
        assertTrue(conservation.contained());
        assertEquals(Set.of("A", "B", "C"), conservation.mixtureSupport());
    }

    @Test
    void multiBottleNeverBooksOneInputIntoMoreThanOneBottle() {
        PotionSpec spec = spec(Optional.of(BOTTLE), 1, 8);
        List<String> effects = PotionBinding.predictedEffects(spec);

        Ledger scarce = fillBottles(spec, dose(1), 3);
        assertEquals(effects, scarce.effects());
        assertEquals(1, scarce.filled());
        assertEquals(2, scarce.returned());
        assertSpecies(scarce.vessels().get(0),
                Map.of(WATER_ID, 1.0, WART_ID, 1.0, SUGAR_ID, 1.0));
        assertTrue(scarce.vessels().get(1).isEmpty());
        assertTrue(scarce.vessels().get(2).isEmpty());
        assertSpecies(scarce.allocated(),
                Map.of(WATER_ID, 1.0, WART_ID, 1.0, SUGAR_ID, 1.0));
        assertTrue(scarce.remainder().isEmpty());
        assertBalances(dose(1), scarce);

        Ledger exact = fillBottles(spec, dose(3), 3);
        assertEquals(effects, exact.effects());
        assertEquals(3, exact.filled());
        assertEquals(0, exact.returned());
        for (Map<String, Double> vessel : exact.vessels()) {
            assertSpecies(vessel, Map.of(WATER_ID, 1.0, WART_ID, 1.0, SUGAR_ID, 1.0));
        }
        assertSpecies(exact.allocated(),
                Map.of(WATER_ID, 3.0, WART_ID, 3.0, SUGAR_ID, 3.0));
        assertTrue(exact.remainder().isEmpty());
        assertBalances(dose(3), exact);

        Map<String, Integer> surplus = Map.of(WATER_ID, 4, WART_ID, 3, SUGAR_ID, 3);
        Ledger returned = fillBottles(spec, surplus, 3);
        assertEquals(effects, returned.effects());
        assertEquals(3, returned.filled());
        assertEquals(1, returned.returned());
        assertSpecies(returned.allocated(),
                Map.of(WATER_ID, 3.0, WART_ID, 3.0, SUGAR_ID, 3.0));
        assertSpecies(returned.remainder(), Map.of(WATER_ID, 1.0));
        assertBalances(surplus, returned);
        assertEquals(returned.remainder(), Map.of(WATER_ID, 1.0));
        assertEquals(0.0, PotionBinding.concentration(spec) - 1.0 / 3.0, EPS);
    }

    @Test
    void arrowsHaveNoBottleAndSplitOneDoseAcrossEightCarriers() {
        PotionSpec bottle = spec(Optional.of(BOTTLE), 1, 8);
        PotionSpec arrow = spec(Optional.empty(), 1, 8);
        Ledger ledger = fillArrows(arrow, dose(1));

        assertEquals(PotionBinding.predictedEffects(bottle), ledger.effects());
        assertEquals(List.of("minecraft:speed"), ledger.effects());
        assertTrue(PotionBinding.containerSupport(arrow, SUPPORT_OF).isEmpty());
        assertEquals(8, arrow.arrowCount());
        assertEquals((int) Math.round(PotionBinding.concentration(arrow) * 8 * 20.0),
                PotionBinding.arrowDuration(arrow));
        assertEquals(PotionBinding.arrowDuration(arrow),
                PotionBinding.arrowDuration(spec(Optional.empty(), 2, 8)));
        assertEquals(8, ledger.filled());
        assertEquals(0, ledger.returned());
        assertEquals(8, ledger.vessels().size());
        Map<String, Double> perArrow = Map.of(WATER_ID, 0.125, WART_ID, 0.125, SUGAR_ID, 0.125);
        for (Map<String, Double> vessel : ledger.vessels()) {
            assertSpecies(vessel, perArrow);
        }
        assertSpecies(ledger.allocated(),
                Map.of(WATER_ID, 1.0, WART_ID, 1.0, SUGAR_ID, 1.0));
        assertTrue(ledger.remainder().isEmpty());
        assertBalances(dose(1), ledger);
    }

    private static PotionSpec spec(Optional<ResourceLocation> container, int scale, int arrows) {
        return new PotionSpec(ResourceLocation.parse("elesora:swiftness"), container,
                List.of(component("elesora:solvent", scale, null, WATER),
                        component("elesora:primer", scale, null, WART),
                        component("elesora:functional", scale, "energy", SUGAR)),
                Optional.of(new PotionSpec.Relation("brew", ResourceLocation.parse("elesora:awkward"),
                        SUGAR, ResourceLocation.parse("elesora:swiftness"), Optional.empty())),
                arrows);
    }

    private static PotionSpec.Component component(String role, int parts, String tag,
                                                  ResourceLocation ingredient) {
        return new PotionSpec.Component(role, parts, tag, ingredient);
    }

    private static Map<String, Integer> dose(int scale) {
        Map<String, Integer> input = new TreeMap<>();
        input.put(WATER_ID, scale);
        input.put(WART_ID, scale);
        input.put(SUGAR_ID, scale);
        return Collections.unmodifiableMap(input);
    }

    private static Ledger fillBottles(PotionSpec spec, Map<String, Integer> input, int bottles) {
        DosePool pool = new DosePool(input);
        List<Map<String, Double>> vessels = new ArrayList<>();
        int filled = 0;
        for (int i = 0; i < bottles; i++) {
            Map<String, Double> taken = takeDose(pool, spec, 1);
            if (complete(taken, spec, 1)) {
                filled++;
            }
            vessels.add(Collections.unmodifiableMap(taken));
        }
        Map<String, Double> remainder = pool.remainder();
        int returned = bottles - filled + (remainder.isEmpty() ? 0 : 1);
        return new Ledger(PotionBinding.predictedEffects(spec), sum(vessels), remainder,
                List.copyOf(vessels), filled, returned);
    }

    private static Ledger fillArrows(PotionSpec spec, Map<String, Integer> input) {
        DosePool pool = new DosePool(input);
        List<Map<String, Double>> vessels = new ArrayList<>();
        int filled = 0;
        for (int i = 0; i < spec.arrowCount(); i++) {
            Map<String, Double> taken = takeDose(pool, spec, spec.arrowCount());
            if (complete(taken, spec, spec.arrowCount())) {
                filled++;
            }
            vessels.add(Collections.unmodifiableMap(taken));
        }
        Map<String, Double> remainder = pool.remainder();
        return new Ledger(PotionBinding.predictedEffects(spec), sum(vessels), remainder,
                List.copyOf(vessels), filled, 0);
    }

    private static Map<String, Double> takeDose(DosePool pool, PotionSpec spec, int portions) {
        Map<String, Double> taken = new TreeMap<>();
        for (PotionSpec.Component component : spec.components()) {
            double share = component.parts() / (double) portions;
            double got = pool.take(component.ingredient().toString(), share);
            if (got > 0.0) {
                taken.merge(component.ingredient().toString(), got, Double::sum);
            }
        }
        return taken;
    }

    private static boolean complete(Map<String, Double> taken, PotionSpec spec, int portions) {
        for (PotionSpec.Component component : spec.components()) {
            double share = component.parts() / (double) portions;
            if (Math.abs(taken.getOrDefault(component.ingredient().toString(), 0.0) - share) > EPS) {
                return false;
            }
        }
        return true;
    }

    private static Map<String, Double> sum(List<Map<String, Double>> parts) {
        Map<String, Double> total = new TreeMap<>();
        for (Map<String, Double> part : parts) {
            part.forEach((key, value) -> total.merge(key, value, Double::sum));
        }
        return Collections.unmodifiableMap(total);
    }

    private static void assertBalances(Map<String, Integer> input, Ledger ledger) {
        Map<String, Double> total = new TreeMap<>(ledger.allocated());
        ledger.remainder().forEach((key, value) -> total.merge(key, value, Double::sum));
        assertEquals(input.size(), total.size());
        for (Map.Entry<String, Integer> entry : input.entrySet()) {
            assertEquals(entry.getValue().doubleValue(),
                    total.getOrDefault(entry.getKey(), 0.0), EPS, entry.getKey());
        }
    }

    private static void assertSpecies(Map<String, Double> actual, Map<String, Double> expected) {
        assertEquals(expected.size(), actual.size());
        for (Map.Entry<String, Double> entry : expected.entrySet()) {
            assertEquals(entry.getValue(), actual.getOrDefault(entry.getKey(), 0.0), EPS,
                    entry.getKey());
        }
    }

    private static final class DosePool {
        private final Map<String, Double> stock = new TreeMap<>();

        DosePool(Map<String, Integer> input) {
            input.forEach((key, value) -> stock.put(key, value.doubleValue()));
        }

        double take(String species, double amount) {
            double available = stock.getOrDefault(species, 0.0);
            double taken = Math.min(available, Math.max(0.0, amount));
            double left = available - taken;
            if (left <= EPS) {
                stock.remove(species);
            } else {
                stock.put(species, left);
            }
            return taken;
        }

        Map<String, Double> remainder() {
            return Collections.unmodifiableMap(new TreeMap<>(stock));
        }
    }

    private record Ledger(List<String> effects, Map<String, Double> allocated,
                          Map<String, Double> remainder, List<Map<String, Double>> vessels,
                          int filled, int returned) {
    }
}
