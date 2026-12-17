package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.compile.BindingSolver;
import com.agsl.elesora.binding.query.BindingView;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.query.Porosity;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorQueryMigrationTest {
    private static final Path SOURCE_ROOT = Path.of("src/main/java");
    private static final String BASE = "com/agsl/elesora/";
    private static final ResourceLocation STONE = ResourceLocation.parse("minecraft:stone");

    private Map<ResourceLocation, List<ElementCount>> compositionsBefore;
    private ElementTable tableBefore;

    @BeforeEach
    void snapshot() {
        compositionsBefore = CompositionStore.all();
        tableBefore = ElementTableHolder.get();
        CompositionStore.clear();
        Porosity.clear();
        BindingSolver.resetSources();
        ElementTableHolder.set(table());
    }

    @AfterEach
    void restore() {
        Porosity.clear();
        CompositionStore.clear();
        compositionsBefore.forEach(CompositionStore::put);
        ElementTableHolder.set(tableBefore);
        BindingSolver.resetSources();
    }

    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "X", "x", 2, 5, 5, 5, 5, List.of(), false),
                new Element(1, 1, 2, "Y", "y", 3, 4, 6, 4, 4, List.of(), false),
                new Element(2, 2, 3, "Z", "z", 4, 3, 7, 3, 3, List.of(), false)));
    }

    private static List<ElementCount> counts() {
        return List.of(new ElementCount(0, 0, 2), new ElementCount(1, 0, 1));
    }

    private static List<ElementCount> otherCounts() {
        return List.of(new ElementCount(1, 0, 2), new ElementCount(2, 0, 1));
    }

    private static int solveCount() {
        return BindingSolver.sources().values().stream().mapToInt(Integer::intValue).sum();
    }

    private static String read(String relative) throws IOException {
        return Files.readString(SOURCE_ROOT.resolve(relative), StandardCharsets.UTF_8);
    }

    @Test
    void queryPathDoesNotIncreaseSolveCount() throws IOException {
        CompositionStore.put(STONE, counts());
        BindingView view = BindingView.capture();

        List<ElementCount> first = view.identity(STONE).orElseThrow();
        int afterFirst = solveCount();
        for (int i = 0; i < 8; i++) {
            assertEquals(first, view.identity(STONE).orElseThrow());
        }
        assertEquals(0, afterFirst, "first view query must not call the solver");
        assertEquals(afterFirst, solveCount(), "repeated view queries must not call the solver");

        String porosity = read(BASE + "binding/query/Porosity.java");
        assertFalse(porosity.contains("BindingSolver.resolve("), "query path must not solve");
        assertFalse(porosity.contains("CompositionSolver.solve("), "query path must not solve");
        assertTrue(porosity.contains("BindingView"), "query path must read through BindingView");
        assertTrue(porosity.contains("view.identity("), "identity must come from the view");
    }

    @Test
    void versionChangeInvalidatesCachedQuery() throws IOException {
        CompositionStore.put(STONE, counts());
        BindingView before = BindingView.capture();
        long versionBefore = before.version();
        assertEquals(counts(), before.identity(STONE).orElseThrow());

        CompositionStore.clear();
        CompositionStore.put(STONE, otherCounts());
        BindingView after = BindingView.capture();

        assertTrue(after.version() > versionBefore, "reload must advance the view version");
        assertFalse(after.matches(versionBefore), "old version must no longer match");
        assertEquals(counts(), before.identity(STONE).orElseThrow(), "old snapshot stays immutable");
        assertEquals(otherCounts(), after.identity(STONE).orElseThrow(), "new snapshot reflects reload");
        assertEquals(0, solveCount(), "reload query path must not solve");

        String porosity = read(BASE + "binding/query/Porosity.java");
        assertTrue(porosity.contains("\":view=\" + view.version()"),
                "porosity cache key must be partitioned by the view version");
    }

    @Test
    void viewSnapshotIsVersionedReadOnlyQuery() {
        CompositionStore.put(STONE, counts());
        BindingView view = BindingView.capture();

        assertTrue(view.matches(CompositionStore.revision()));
        assertEquals(counts(), view.identity(STONE).orElseThrow());
        assertTrue(view.identity(ResourceLocation.parse("minecraft:dirt")).isEmpty());
        assertEquals(CompositionStore.get(STONE), view.identity(STONE).orElseThrow());
        assertThrows(UnsupportedOperationException.class,
                () -> view.identity(STONE).orElseThrow().add(new ElementCount(2, 0, 1)));
        assertEquals(CompositionStore.get(STONE), counts(), "query must not write back to the store");
    }

    @Test
    void offlineSolveAndOnlineQueryAreDistinct() throws IOException {
        String audit = read(BASE + "binding/BindingAudit.java");
        String dump = read(BASE + "binding/BindingDump.java");
        assertTrue(audit.contains("BindingSolver.resolve("), "audit stays an offline solve path");
        assertTrue(dump.contains("BindingSolver.resolve("), "dump stays an offline solve path");
        assertTrue(audit.contains("BindingView"), "R28 switched audit to the read-only summary");
        assertTrue(dump.contains("BindingView"), "R28 switched dump to the read-only summary");

        String porosity = read(BASE + "binding/query/Porosity.java");
        assertFalse(porosity.contains("BindingSolver.resolve("), "online query must not solve");
        assertTrue(porosity.contains("view.identity("), "online query reads the view");
    }
}
