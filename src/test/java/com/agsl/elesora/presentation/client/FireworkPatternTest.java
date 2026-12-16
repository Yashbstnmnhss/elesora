package com.agsl.elesora.presentation.client;

import com.agsl.elesora.binding.firework.FireworkBudget;
import com.agsl.elesora.binding.firework.FireworkSnapshot;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FireworkPatternTest {
    private static final ResourceLocation ID = ResourceLocation.parse("minecraft:firework_rocket");
    private static final List<Integer> TINTS = List.of(0xFF0000, 0x00FF00, 0x0000FF);

    private static FireworkSnapshot snapshot(String shape, long seed, int rays, int layers,
                                             int colors, List<Integer> tint, double energy,
                                             double cohesion, double symmetry) {
        return new FireworkSnapshot(ID, shape,
                new FireworkSnapshot.Params(symmetry, energy, cohesion, colors),
                seed, rays, layers, colors, 2, false, false, tint);
    }

    private static FireworkSnapshot standard(String shape, long seed) {
        return snapshot(shape, seed, 8, 2, TINTS.size(), TINTS, 0.7, 0.7, 0.9);
    }

    @Test
    void sameCompositionProducesIdenticalSparks() {
        FireworkSnapshot first = standard("ring", 12345L);
        FireworkSnapshot sameComposition = new FireworkSnapshot(
                ResourceLocation.parse("minecraft:firework_star"), first.shape(),
                first.params(), first.seed(), first.rays(), first.layers(), first.colors(),
                first.flight(), first.trail(), first.twinkle(), first.tint());
        FireworkSnapshot repeated = standard("ring", 12345L);
        assertEquals(FireworkPattern.of(first, FireworkBudget.DEFAULT),
                FireworkPattern.of(sameComposition, FireworkBudget.DEFAULT));
        assertEquals(FireworkPattern.of(first, FireworkBudget.DEFAULT),
                FireworkPattern.of(repeated, FireworkBudget.DEFAULT));
    }

    @Test
    void differentSeedProducesDifferentSparks() {
        FireworkSnapshot burst = standard("burst", 1L);
        FireworkSnapshot other = standard("burst", 999L);
        assertNotEquals(FireworkPattern.of(burst, FireworkBudget.DEFAULT),
                FireworkPattern.of(other, FireworkBudget.DEFAULT));
    }

    @Test
    void nullSnapshotProducesNoAllocation() {
        assertTrue(FireworkPattern.of(null, FireworkBudget.DEFAULT).isEmpty());
    }

    @Test
    void defaultBudgetCapsRaysLayersColorsAndCountExactly() {
        FireworkSnapshot huge = snapshot("burst", 7L, 1000, 100, 100,
                java.util.stream.IntStream.range(0, 100).mapToObj(i -> 0x010000 + i).toList(),
                1.0, 0.2, 0.8);
        List<FireworkPattern.Spark> sparks = FireworkPattern.of(huge, FireworkBudget.DEFAULT);
        assertEquals(64, FireworkBudget.DEFAULT.rayLayerBudget());
        assertEquals(3, FireworkBudget.DEFAULT.maxLayers());
        assertEquals(8, FireworkBudget.DEFAULT.maxColors());
        assertTrue(sparks.size() <= 64, "sparks=" + sparks.size());
        Set<Integer> layers = new LinkedHashSet<>();
        Set<Integer> colors = new LinkedHashSet<>();
        for (FireworkPattern.Spark spark : sparks) {
            layers.add(spark.layer());
            colors.add(spark.color());
            assertTrue(Double.isFinite(spark.x()) && Double.isFinite(spark.y())
                    && Double.isFinite(spark.z()));
        }
        assertTrue(layers.size() <= 3, "layers=" + layers.size());
        assertTrue(colors.size() <= 8, "colors=" + colors.size());
    }

    @Test
    void customBudgetIsHonouredExactly() {
        FireworkBudget budget = FireworkBudget.of(12, 2, 4);
        FireworkSnapshot huge = snapshot("ring", 42L, 1000, 100, 100,
                java.util.stream.IntStream.range(0, 100).mapToObj(i -> 0x020000 + i).toList(),
                0.9, 0.8, 0.9);
        List<FireworkPattern.Spark> sparks = FireworkPattern.of(huge, budget);
        assertTrue(!sparks.isEmpty());
        assertTrue(sparks.size() <= 12, "sparks=" + sparks.size());
        Set<Integer> layers = new LinkedHashSet<>();
        Set<Integer> colors = new LinkedHashSet<>();
        for (FireworkPattern.Spark spark : sparks) {
            layers.add(spark.layer());
            colors.add(spark.color());
        }
        assertEquals(2, layers.size());
        assertTrue(colors.size() <= 4, "colors=" + colors.size());
    }

    @Test
    void everyDeclaredGeneratorProducesBoundedFiniteSparks() {
        for (String shape : List.of("sphere", "ring", "star", "burst", "small_ball",
                "large_ball", "creeper")) {
            List<FireworkPattern.Spark> sparks =
                    FireworkPattern.of(standard(shape, 77L), FireworkBudget.DEFAULT);
            assertEquals(16, sparks.size(), shape);
            for (FireworkPattern.Spark spark : sparks) {
                assertTrue(Double.isFinite(spark.x()) && Double.isFinite(spark.y())
                        && Double.isFinite(spark.z()), shape);
                assertTrue(Double.isFinite(spark.vx()) && Double.isFinite(spark.vy())
                        && Double.isFinite(spark.vz()), shape);
                assertTrue(TINTS.contains(spark.color()), shape + " color=" + spark.color());
                assertTrue(spark.layer() == 0 || spark.layer() == 1, shape);
                assertFalse(spark.trail());
                assertFalse(spark.twinkle());
            }
        }
    }

    @Test
    void trailAndTwinkleFlowFromTheSnapshotOnly() {
        FireworkSnapshot base = standard("sphere", 5L);
        FireworkSnapshot decorated = new FireworkSnapshot(ID, base.shape(), base.params(),
                base.seed(), base.rays(), base.layers(), base.colors(), base.flight(),
                true, true, base.tint());
        assertTrue(FireworkPattern.of(base, FireworkBudget.DEFAULT).stream()
                .noneMatch(spark -> spark.trail() || spark.twinkle()));
        assertTrue(FireworkPattern.of(decorated, FireworkBudget.DEFAULT).stream()
                .allMatch(spark -> spark.trail() && spark.twinkle()));
    }
}
