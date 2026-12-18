package com.agsl.elesora.container;

import com.agsl.elesora.ThermoRulesExtension;
import com.agsl.elesora.reaction.ReactionContext;
import com.agsl.elesora.thermo.ThermoHolder;
import com.agsl.elesora.thermo.ThermoRules;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ThermoRulesExtension.class)
class H1WbEnvironmentEnclosureTest {
    private static final double EPS = 1.0e-9;
    private static final List<String> LINES = new ArrayList<>();

    private static synchronized void record(String caseName, String line) {
        String text = caseName + " | " + line;
        LINES.add(text);
        System.out.println("[H1-WB-E02] " + text);
    }

    @AfterAll
    static void saveRecords() throws IOException {
        Path root = Path.of(System.getProperty("user.dir", "."));
        Path file = root.resolve("build").resolve("h1-wb-e02-environment-unit.txt");
        Files.createDirectories(file.getParent());
        Files.writeString(file, String.join("\n", LINES) + "\n", StandardCharsets.UTF_8);
    }

    private static String fmt(double value) {
        return String.format(Locale.ROOT, "%.9f", value);
    }

    private static Predicate<BlockPos> room() {
        return pos -> {
            boolean inOuter = pos.getX() >= -2 && pos.getX() <= 2
                    && pos.getY() >= 0 && pos.getY() <= 4
                    && pos.getZ() >= -3 && pos.getZ() <= 1;
            if (!inOuter) {
                return false;
            }
            return pos.getX() == -2 || pos.getX() == 2
                    || pos.getY() == 0 || pos.getY() == 4
                    || pos.getZ() == -3 || pos.getZ() == 1;
        };
    }

    @Test
    void emptyEnvironmentQueryIsStableAndReadOnly() {
        ThermoSystem sealed = new ThermoSystem(Boundary.SEALED, ThermalBoundary.INSULATING,
                320.0, 1.0, 16);
        assertEquals(Boundary.SEALED, sealed.boundary());
        assertEquals(ThermalBoundary.INSULATING, sealed.thermal());
        assertEquals(320.0, sealed.temperature(), EPS);
        assertEquals(16.0, sealed.volume(), EPS);
        assertEquals(0, sealed.total());
        assertTrue(sealed.contents().isEmpty());
        assertEquals(0.0, sealed.pressure(), EPS);
        assertTrue(sealed.contents().isEmpty());
        assertEquals("", sealed.wallMaterial());
        assertEquals("", sealed.catalystSurface());
        assertThrows(UnsupportedOperationException.class, () -> sealed.contents().put("x", 1));
        assertEquals(0, sealed.total());

        ReactionEnvironment fixed = ReactionEnvironment.fixed(320.0, 1.0);
        assertEquals(320.0, fixed.temperature(), EPS);
        assertEquals(1.0, fixed.pressure(), EPS);
        assertEquals(0.0, fixed.volume(), EPS);
        assertEquals(Boundary.OPEN, fixed.boundary());
        assertEquals(Map.of(), fixed.contents());
        assertEquals("", fixed.wallMaterial());
        assertEquals("", fixed.catalystSurface());
        assertEquals(Map.of(), fixed.contents());

        record("empty", "thermo=|contents=0|total=0|P=" + fmt(sealed.pressure())
                + "|V=" + fmt(sealed.volume()) + "|T=" + fmt(sealed.temperature())
                + "|fixed=|contents=0|P=" + fmt(fixed.pressure())
                + "|V=" + fmt(fixed.volume()) + "|T=" + fmt(fixed.temperature())
                + "|readOnly=true|after=0");
    }

    @Test
    void singleComponentEnvironmentQueryMatchesPartialPressureAndKeepsContents() {
        ThermoRules rules = ThermoHolder.get();
        ThermoSystem system = new ThermoSystem(Boundary.SEALED, ThermalBoundary.CONDUCTIVE,
                300.0, 1.0, 16);
        system.add("a", 8);
        assertEquals(8, system.total());
        assertEquals(Map.of("a", 8), system.contents());
        double expected = 8.0 * rules.gasConstant() * 300.0 / 16.0;
        assertEquals(expected, system.pressure(), EPS);
        assertEquals(expected, system.pressure(), EPS);
        assertEquals(Map.of("a", 8), system.contents());
        assertThrows(UnsupportedOperationException.class, () -> system.contents().put("a", 1));
        assertEquals(8, system.total());

        Map<String, Integer> external = new LinkedHashMap<>();
        external.put("b", 2);
        ReactionEnvironment fixed = ReactionEnvironment.fixed(300.0, 1.0, 8.0, external,
                Boundary.SEALED, "stone", "iron");
        external.put("b", 99);
        external.put("c", 4);
        assertEquals(Map.of("b", 2), fixed.contents());
        assertEquals(2, fixed.contents().get("b"));
        assertEquals(8.0, fixed.volume(), EPS);
        assertEquals(Boundary.SEALED, fixed.boundary());
        assertEquals("stone", fixed.wallMaterial());
        assertEquals("iron", fixed.catalystSurface());
        assertThrows(UnsupportedOperationException.class, () -> fixed.contents().put("d", 1));
        assertEquals(Map.of("b", 2), fixed.contents());

        record("single", "n=8|V=" + fmt(system.volume()) + "|T=" + fmt(system.temperature())
                + "|R=" + fmt(rules.gasConstant()) + "|P_expected=" + fmt(expected)
                + "|P_actual=" + fmt(system.pressure()) + "|fixedContents=" + fixed.contents()
                + "|externalMutationIgnored=true");
    }

    @Test
    void unacceptableEnvironmentInputsKeepExistingRejectAndClampContract() {
        ThermoSystem system = new ThermoSystem(Boundary.SEALED, ThermalBoundary.INSULATING,
                300.0, 1.0, 8);
        system.add("a", 3);
        system.add("a", 0);
        system.add("a", -5);
        system.add("b", -1);
        assertEquals(3, system.total());
        assertEquals(Map.of("a", 3), system.contents());
        assertEquals(0, system.extract("missing", 4));
        assertEquals(0, system.extract("a", -2));
        assertEquals(0, system.vent());
        assertEquals(Map.of("a", 3), system.contents());
        assertEquals(3, system.extract("a", 100));
        assertEquals(0, system.total());
        assertTrue(system.contents().isEmpty());

        ReactionEnvironment fixed = ReactionEnvironment.fixed(300.0, 1.0, 4.0,
                null, null, null, null);
        assertEquals(Map.of(), fixed.contents());
        assertEquals(Boundary.OPEN, fixed.boundary());
        assertEquals("", fixed.wallMaterial());
        assertEquals("", fixed.catalystSurface());

        ReactionContext context = new ReactionContext(null, null, null, null, null);
        assertEquals(0.0, context.environment().temperature(), EPS);
        assertEquals(0.0, context.environment().pressure(), EPS);
        assertEquals(0.0, context.environment().volume(), EPS);
        assertEquals(Boundary.OPEN, context.environment().boundary());
        assertEquals(Map.of(), context.environment().contents());
        assertEquals(0.0, context.resistance(), EPS);

        record("unacceptable", "addZeroNegativeIgnored=true|extractMissing=0|extractNegative=0"
                + "|sealedVent=0|extractOver=3|remaining=0|fixedNullsNormalized=true"
                + "|nullReactionEnvironment=AGL_OPEN_0_0");
    }

    @Test
    void sealedRoomGeometryProbeReportsInteriorAndBounds() {
        BlockPos start = new BlockPos(0, 2, -1);
        EnclosureScanner.Probe probe = EnclosureScanner.probe(room(), start, 512, 12);
        Enclosure enclosure = probe.enclosure();
        assertTrue(enclosure.sealed());
        assertFalse(probe.leak());
        assertFalse(probe.truncated());
        assertTrue(probe.sawSolid());
        assertEquals(27, enclosure.volume());
        assertEquals(27, enclosure.scanned());
        assertEquals(27, enclosure.interior().size());
        assertEquals(new BlockPos(-1, 1, -2), enclosure.min());
        assertEquals(new BlockPos(1, 3, 0), enclosure.max());
        assertEquals(3, enclosure.width());
        assertEquals(3, enclosure.height());
        assertEquals(3, enclosure.depth());
        assertTrue(enclosure.escapePoints().isEmpty());
        assertTrue(enclosure.interior().contains(start));
        assertTrue(enclosure.suitableAsReactor());
        record("closed", "start=" + start.toShortString() + "|volume=" + enclosure.volume()
                + "|min=" + enclosure.min().toShortString() + "|max=" + enclosure.max().toShortString()
                + "|size=" + enclosure.width() + "x" + enclosure.height() + "x" + enclosure.depth()
                + "|sealed=" + enclosure.sealed() + "|leak=" + probe.leak()
                + "|truncated=" + probe.truncated() + "|sawSolid=" + probe.sawSolid());
    }

    @Test
    void openHoleLeaksAndWallStartIsEmptyEnclosure() {
        BlockPos start = new BlockPos(0, 2, -1);
        BlockPos hole = new BlockPos(2, 2, -1);
        Predicate<BlockPos> holed = room().and(pos -> !pos.equals(hole));
        EnclosureScanner.Probe leaked = EnclosureScanner.probe(holed, start, 512, 4);
        assertFalse(leaked.enclosure().sealed());
        assertTrue(leaked.leak());
        assertFalse(leaked.truncated());
        assertTrue(leaked.sawSolid());
        assertFalse(leaked.enclosure().escapePoints().isEmpty());
        assertFalse(leaked.enclosure().suitableAsReactor());

        BlockPos wall = new BlockPos(-2, 2, -1);
        EnclosureScanner.Probe onWall = EnclosureScanner.probe(room(), wall, 512, 4);
        Enclosure empty = onWall.enclosure();
        assertFalse(empty.sealed());
        assertEquals(0, empty.volume());
        assertEquals(0, empty.scanned());
        assertTrue(empty.interior().isEmpty());
        assertTrue(empty.escapePoints().isEmpty());
        assertEquals(wall, empty.min());
        assertEquals(wall, empty.max());
        assertEquals(1, empty.width());
        assertEquals(1, empty.height());
        assertEquals(1, empty.depth());
        assertFalse(onWall.leak());
        assertFalse(onWall.truncated());
        assertFalse(onWall.sawSolid());
        assertFalse(empty.suitableAsReactor());

        record("open", "hole=" + hole.toShortString() + "|sealed=" + leaked.enclosure().sealed()
                + "|leak=" + leaked.leak() + "|escapes=" + leaked.enclosure().escapePoints().size()
                + "|volume=" + leaked.enclosure().volume());
        record("wallStart", "start=" + wall.toShortString() + "|sealed=" + empty.sealed()
                + "|volume=" + empty.volume() + "|interior=" + empty.interior().size()
                + "|escapes=" + empty.escapePoints().size() + "|sawSolid=" + onWall.sawSolid());
    }

    @Test
    void truncatedScanIsNeitherSealedNorLeakedAndReactorLimitsMatchExistingConstants() {
        BlockPos start = new BlockPos(0, 2, -1);
        EnclosureScanner.Probe probe = EnclosureScanner.probe(room(), start, 10, 100);
        assertTrue(probe.truncated());
        assertFalse(probe.leak());
        assertFalse(probe.enclosure().sealed());
        assertTrue(probe.sawSolid());
        assertFalse(probe.enclosure().escapePoints().isEmpty());

        BlockPos origin = BlockPos.ZERO;
        Enclosure tooSmall = Enclosure.of(1, 1, origin, origin, List.of());
        Enclosure minimum = Enclosure.of(Enclosure.MIN_REACTOR_VOLUME, Enclosure.MIN_REACTOR_VOLUME,
                origin, origin, List.of());
        Enclosure maximum = Enclosure.of(Enclosure.MAX_REACTOR_VOLUME, Enclosure.MAX_REACTOR_VOLUME,
                origin, origin, List.of());
        Enclosure tooLarge = Enclosure.of(Enclosure.MAX_REACTOR_VOLUME + 1,
                Enclosure.MAX_REACTOR_VOLUME + 1, origin, origin, List.of());
        Enclosure open = Enclosure.open(List.of(origin), List.of());
        Enclosure empty = Enclosure.empty(origin);
        assertFalse(tooSmall.suitableAsReactor());
        assertTrue(minimum.suitableAsReactor());
        assertTrue(maximum.suitableAsReactor());
        assertFalse(tooLarge.suitableAsReactor());
        assertFalse(open.suitableAsReactor());
        assertFalse(empty.suitableAsReactor());

        record("truncated", "maxVolume=10|maxDistance=100|sealed=" + probe.enclosure().sealed()
                + "|leak=" + probe.leak() + "|truncated=" + probe.truncated()
                + "|volume=" + probe.enclosure().volume() + "|escapes="
                + probe.enclosure().escapePoints().size());
        record("reactorLimits", "min=" + Enclosure.MIN_REACTOR_VOLUME
                + "|max=" + Enclosure.MAX_REACTOR_VOLUME
                + "|v1=" + tooSmall.suitableAsReactor()
                + "|vMin=" + minimum.suitableAsReactor()
                + "|vMax=" + maximum.suitableAsReactor()
                + "|vMaxPlusOne=" + tooLarge.suitableAsReactor()
                + "|open=" + open.suitableAsReactor());
    }

    @Test
    void scannerReevaluatesGeometryAfterWallMutationWithoutCaching() {
        Set<BlockPos> walls = new HashSet<>();
        for (int x = -2; x <= 2; x++) {
            for (int y = 0; y <= 4; y++) {
                for (int z = -3; z <= 1; z++) {
                    boolean shell = Math.abs(x) == 2 || y == 0 || y == 4
                            || z == -3 || z == 1;
                    if (shell) {
                        walls.add(new BlockPos(x, y, z));
                    }
                }
            }
        }
        Predicate<BlockPos> solid = walls::contains;
        BlockPos start = new BlockPos(0, 2, -1);
        BlockPos hole = new BlockPos(2, 2, -1);
        assertTrue(EnclosureScanner.probe(solid, start, 512, 4).enclosure().sealed());
        walls.remove(hole);
        EnclosureScanner.Probe opened = EnclosureScanner.probe(solid, start, 512, 4);
        assertFalse(opened.enclosure().sealed());
        assertTrue(opened.leak());
        walls.add(hole);
        EnclosureScanner.Probe restored = EnclosureScanner.probe(solid, start, 512, 4);
        assertTrue(restored.enclosure().sealed());
        assertEquals(27, restored.enclosure().volume());
        record("mutableWall", "removed=" + hole.toShortString() + "|afterRemoveSealed="
                + opened.enclosure().sealed() + "|afterRemoveLeak=" + opened.leak()
                + "|afterRestoreSealed=" + restored.enclosure().sealed()
                + "|afterRestoreVolume=" + restored.enclosure().volume());
    }
}
