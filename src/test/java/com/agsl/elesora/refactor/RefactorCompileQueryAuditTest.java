package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.compile.BindingCompile;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorCompileQueryAuditTest {
    private static final Path SOURCE_ROOT = Path.of("src/main/java");
    private static final Path TEST_ROOT = Path.of("src/test/java");
    private static final String BASE = "com/agsl/elesora/";
    private static final String ELESORA = BASE + "Elesora.java";

    private static final List<String> MEMBERS = List.of(
            "BindingCompile.begin(",
            "BindingCompile.end(",
            "BindingCompile.active(",
            "BindingSolver.resolve(",
            "CompositionSolver.solve(",
            "CompositionSolver.clear(",
            "CompositionSolver.invalidate(",
            "CompositionSolver.refine(",
            "CompositionSolver.force(",
            "CompositionSolver.forced(",
            "CompositionSolver.record(",
            "CompositionSolver.demand(",
            "CompositionSolver.stampRules(",
            "CompositionSolver.solvedCompositions(",
            "CompositionStore.put(",
            "CompositionStore.clear(",
            "CompositionStore.get(",
            "view.identity(",
            "CompositionStore.all(",
            "CompositionStore.revision(");

    @Test
    void sourceTreeHoldsCoreClassesAndCallerGroups() throws IOException {
        List<SourceFile> files = sources();
        List<String> paths = files.stream().map(SourceFile::relative).toList();
        assertTrue(paths.contains(BASE + "binding/compile/BindingCompile.java"));
        assertTrue(paths.contains(BASE + "binding/compile/BindingSolver.java"));
        assertTrue(paths.contains(BASE + "binding/CompositionSolver.java"));
        assertTrue(paths.contains(BASE + "binding/query/CompositionStore.java"));

        List<Call> calls = scan(files);
        assertTrue(has(calls, "/binding/compile/", "BindingCompile.begin("));
        assertTrue(has(calls, "/binding/compile/", "CompositionSolver.solve("));
        assertTrue(has(calls, "/binding/query/", "CompositionStore.get(")
                        || has(calls, "/binding/query/", "view.identity("),
                "R27 migrated Porosity's runtime read to BindingView.identity");
        assertTrue(has(calls, "/binding/", "BindingSolver.resolve("));
        assertTrue(has(calls, "/platform/network/", "BindingSolver.resolve("));
        assertTrue(has(calls, "/platform/command/", "CompositionStore.get("));
        assertTrue(has(calls, "/materialize/liquid/", "CompositionStore.get("));
        assertTrue(has(calls, "/container/", "CompositionStore.get("));
    }

    @Test
    void queryPathsDoNotSolveOrBeginCompile() throws IOException {
        List<String> violations = new ArrayList<>();
        for (SourceFile file : sources()) {
            String path = file.relative();
            boolean scoped = path.contains("/binding/query/")
                    || path.contains("/presentation/")
                    || path.contains("/platform/command/");
            if (!scoped) {
                continue;
            }
            for (int i = 0; i < file.lines().size(); i++) {
                String line = file.lines().get(i);
                if (line.contains("CompositionSolver.solve(") || line.contains("BindingCompile.begin(")) {
                    violations.add(path + ":" + (i + 1) + " -> " + line.trim());
                }
            }
        }
        assertTrue(violations.isEmpty(),
                "query / presentation / command read-only paths must not solve or begin compile: " + violations);
    }

    @Test
    void solveAndBeginCallersStayInCompileAndViewPaths() throws IOException {
        List<Call> calls = scan(sources());
        List<String> solveFiles = calls.stream()
                .filter(call -> call.member().equals("CompositionSolver.solve("))
                .map(Call::file)
                .distinct()
                .sorted()
                .toList();
        assertTrue(solveFiles.contains(BASE + "binding/compile/BindingSolver.java"));
        assertTrue(solveFiles.contains(BASE + "binding/view/ContainerContentSpec.java"));
        assertTrue(solveFiles.stream().noneMatch(file ->
                file.contains("/binding/query/")
                        || file.contains("/presentation/")
                        || file.contains("/platform/command/")));
        assertTrue(has(calls, "BindingAudit.java", "BindingSolver.resolve("));
        assertTrue(has(calls, "BindingDump.java", "BindingSolver.resolve("));
        assertTrue(has(calls, "MassAudit.java", "BindingSolver.resolve("));
    }

    @Test
    void beginAndEndArePairedWithinEachFile() throws IOException {
        Map<String, int[]> pairs = new LinkedHashMap<>();
        for (Call call : scan(sources())) {
            int[] counts = pairs.computeIfAbsent(call.file(), ignored -> new int[2]);
            if (call.member().equals("BindingCompile.begin(")) {
                counts[0]++;
            } else if (call.member().equals("BindingCompile.end(")) {
                counts[1]++;
            }
        }
        assertTrue(pairs.containsKey(ELESORA));
        for (Map.Entry<String, int[]> entry : pairs.entrySet()) {
            assertTrue(entry.getValue()[1] >= entry.getValue()[0],
                    "end must not be rarer than begin in " + entry.getKey()
                            + " (begin=" + entry.getValue()[0] + ", end=" + entry.getValue()[1] + ")");
        }
    }

    @Test
    void reloadCompileWrapsBeginInTryFinally() throws IOException {
        String text = read(ELESORA);
        int start = text.indexOf("private static Conservation.Report rebuildBindings(");
        int stop = text.indexOf("private static double round4", start);
        assertTrue(start >= 0 && stop > start);
        String body = text.substring(start, stop);
        int begin = body.indexOf("BindingCompile.begin();");
        assertTrue(begin >= 0);
        int attempt = body.indexOf("try {", begin);
        int rescue = body.indexOf("finally {", begin);
        assertTrue(attempt > begin);
        assertTrue(rescue > attempt);
        assertTrue(body.substring(rescue).contains("BindingCompile.end();"));
    }

    @Test
    void worldCreationCompileUsesScopedCleanup() throws IOException {
        String text = read(ELESORA);
        int start = text.indexOf("(ServerStartedEvent event) ->");
        int stop = text.indexOf("private static void calibrateDetail", start);
        assertTrue(start >= 0 && stop > start);
        String body = text.substring(start, stop);
        assertTrue(body.contains("BindingCompile.scoped("));
        assertTrue(body.contains("scope.close();"));
        assertFalse(body.contains("BindingCompile.end();"));
    }

    @Test
    void activeRestoredAfterFailureAndEarlyClose() {
        normalize();
        BindingCompile.begin();
        assertTrue(BindingCompile.active());
        BindingCompile.end();
        assertFalse(BindingCompile.active());

        BindingCompile.scoped(outer -> {
            try {
                BindingCompile.scoped(inner -> {
                    throw new IllegalStateException("simulated compile failure");
                });
            } catch (IllegalStateException expected) {
                assertTrue(BindingCompile.active());
            }
            BindingCompile.scoped(inner -> inner.close());
            assertTrue(BindingCompile.active());
        });
        assertFalse(BindingCompile.active());
    }

    private static boolean has(List<Call> calls, String filePart, String member) {
        return calls.stream().anyMatch(call -> call.file().contains(filePart)
                && call.member().equals(member));
    }

    private static void normalize() {
        while (BindingCompile.active()) {
            BindingCompile.end();
        }
    }

    private static List<Call> scan(List<SourceFile> files) {
        List<Call> calls = new ArrayList<>();
        for (SourceFile file : files) {
            for (int i = 0; i < file.lines().size(); i++) {
                String line = file.lines().get(i);
                for (String member : MEMBERS) {
                    if (line.contains(member)) {
                        calls.add(new Call(file.relative(), i + 1, member));
                    }
                }
            }
        }
        calls.sort(Comparator.comparing(Call::file)
                .thenComparingInt(Call::line)
                .thenComparing(Call::member));
        return calls;
    }

    private static String read(String relative) throws IOException {
        return Files.readString(SOURCE_ROOT.resolve(relative), StandardCharsets.UTF_8);
    }

    private static List<SourceFile> sources() throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(SOURCE_ROOT),
                "source tree not available from " + Path.of(".").toAbsolutePath());
        List<SourceFile> files = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(SOURCE_ROOT)) {
            List<Path> paths = walk.filter(path -> path.toString().endsWith(".java")).sorted().toList();
            for (Path path : paths) {
                String relative = SOURCE_ROOT.relativize(path).toString().replace('\\', '/');
                files.add(new SourceFile(relative,
                        Files.readString(path, StandardCharsets.UTF_8).lines().toList()));
            }
        }
        if (Files.isDirectory(TEST_ROOT)) {
            try (Stream<Path> walk = Files.walk(TEST_ROOT)) {
                List<Path> paths = walk.filter(path -> path.toString().endsWith("GameTests.java"))
                        .sorted().toList();
                for (Path path : paths) {
                    String relative = TEST_ROOT.relativize(path).toString().replace('\\', '/');
                    files.add(new SourceFile(relative,
                            Files.readString(path, StandardCharsets.UTF_8).lines().toList()));
                }
            }
        }
        return files;
    }

    private record SourceFile(String relative, List<String> lines) {
    }

    private record Call(String file, int line, String member) {
    }
}
