package com.agsl.elesora.refactor;

import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PackageDependencyBaselineTest {
    static final Path ROOT = Path.of("src/main/java/com/agsl/elesora");
    static final Path TEST_ROOT = Path.of("src/test/java/com/agsl/elesora");
    static final String PREFIX = "com.agsl.elesora.";
    static final List<String> KNOWN = List.of(
            "thermo", "substance", "reaction", "container", "binding",
            "materialize", "discovery", "notation", "platform",
            "presentation", "content", "rules");
    static final Map<String, Integer> RANK = Map.ofEntries(
            Map.entry("thermo", 0), Map.entry("substance", 1), Map.entry("reaction", 2),
            Map.entry("container", 3), Map.entry("binding", 4), Map.entry("materialize", 5),
            Map.entry("discovery", 6), Map.entry("notation", 7), Map.entry("platform", 7),
            Map.entry("rules", 7), Map.entry("content", 7), Map.entry("presentation", 8));
    static final Pattern PACKAGE = Pattern.compile("(?m)^package\\s+([\\w.]+);");
    static final Pattern IMPORT = Pattern.compile(
            "(?m)^import\\s+(?:static\\s+)?" + Pattern.quote(PREFIX) + "([\\w.]+);");
    static final Pattern FQN = Pattern.compile(Pattern.quote(PREFIX) + "([a-z]+)\\.([A-Z][\\w.]*)");

    @Test
    void productionReverseEdgesAreARecordedSubset() throws IOException {
        Set<String> baseline = baseline();
        Set<String> current = new TreeSet<>();
        for (Edge edge : reverseEdges(sources())) {
            if (!edge.testFile()) {
                current.add(edge.key());
            }
        }
        assertFalse(baseline.isEmpty(), "baseline must be populated");
        assertFalse(current.isEmpty(), "dependency scan must see reverse edges");

        Set<String> added = new TreeSet<>(current);
        added.removeAll(baseline);
        assertTrue(added.isEmpty(), "new reverse edges are not allowed: " + added);
        assertTrue(current.size() <= baseline.size(),
                "existing reverse edges may only decrease: current=" + current.size()
                        + " baseline=" + baseline.size());
    }

    @Test
    void testFilesAreListedSeparately() throws IOException {
        Set<String> production = new TreeSet<>();
        Set<String> tests = new TreeSet<>();
        for (Edge edge : reverseEdges(sources())) {
            (edge.testFile() ? tests : production).add(edge.key());
        }
        for (Edge edge : reverseEdges(gameTestSources())) {
            tests.add(edge.key());
        }
        assertFalse(tests.isEmpty(), "GameTests must be reported separately");
        Set<String> overlap = new TreeSet<>(tests);
        overlap.retainAll(production);
        assertTrue(overlap.isEmpty(), "test edges must not be mixed into production edges: " + overlap);
    }

    @Test
    void aSyntheticReverseEdgeIsDetected() {
        Source fake = new Source(
                "thermo/Fake.java", "thermo", "Fake",
                List.of("import com.agsl.elesora.binding.Binding;"));
        Set<String> detected = new TreeSet<>();
        for (Edge edge : reverseEdges(List.of(fake))) {
            detected.add(edge.key());
        }
        assertTrue(detected.contains("thermo/Fake -> binding"),
                "an injected lower-to-higher import must be detectable, got " + detected);
    }

    @Test
    void clientBoundaryIsCheckedSeparately() throws IOException {
        List<String> violations = new ArrayList<>();
        for (Source source : sources()) {
            if (source.file().startsWith("presentation/client/")) {
                continue;
            }
            for (String line : source.lines()) {
                if (line.contains("com.agsl.elesora.presentation.client")
                        || line.contains("net.minecraft.client")) {
                    violations.add(source.file() + " -> " + line.trim());
                }
            }
        }
        assertTrue(violations.isEmpty(), "server sources must not reference the client: " + violations);
    }

    @Test
    void registrationBoundaryIsCheckedSeparately() throws IOException {
        List<String> violations = new ArrayList<>();
        for (Source source : sources()) {
            if (source.file().startsWith("content/")) {
                continue;
            }
            for (String line : source.lines()) {
                if (line.contains("DeferredRegister")) {
                    violations.add(source.file() + " -> " + line.trim());
                }
            }
        }
        assertTrue(violations.isEmpty(), "DeferredRegister must stay in content: " + violations);
    }

    static Set<String> baseline() throws IOException {
        Set<String> result = new LinkedHashSet<>();
        try (InputStream in = PackageDependencyBaselineTest.class.getResourceAsStream(
                "/refactor/package-dependency-baseline.txt")) {
            assertTrue(in != null, "baseline resource must be on the test classpath");
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8))) {
                for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                    String trimmed = line.trim();
                    if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
                        result.add(trimmed);
                    }
                }
            }
        }
        return result;
    }

    static List<Edge> reverseEdges(List<Source> sources) {
        Set<Edge> edges = new TreeSet<>(Comparator.comparing(Edge::key));
        for (Source source : sources) {
            String from = top(source.packageName());
            if (from == null || !KNOWN.contains(from)) {
                continue;
            }
            for (String line : source.lines()) {
                Matcher imported = IMPORT.matcher(line);
                if (imported.find()) {
                    String to = imported.group(1).split("\\.")[0];
                    addIfReverse(edges, source, from, to);
                }
                Matcher qualified = FQN.matcher(line);
                while (qualified.find()) {
                    addIfReverse(edges, source, from, qualified.group(1));
                }
            }
        }
        return List.copyOf(edges);
    }

    static void addIfReverse(Set<Edge> edges, Source source, String from, String to) {
        if (!KNOWN.contains(to) || to.equals(from)) {
            return;
        }
        Integer fromRank = RANK.get(from);
        Integer toRank = RANK.get(to);
        if (fromRank != null && toRank != null && toRank > fromRank) {
            edges.add(new Edge(from + "/" + source.className() + " -> " + to, source.testFile()));
        }
    }

    static String top(String packageName) {
        if (packageName == null || packageName.isEmpty()) {
            return null;
        }
        return packageName.split("\\.")[0];
    }

    static List<Source> sources() throws IOException {
        assertTrue(Files.isDirectory(ROOT), "source tree not available from " + Path.of(".").toAbsolutePath());
        List<Source> result = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(ROOT)) {
            for (Path path : walk.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
                String relative = ROOT.relativize(path).toString().replace('\\', '/');
                String text = Files.readString(path, StandardCharsets.UTF_8);
                Matcher matcher = PACKAGE.matcher(text);
                assertTrue(matcher.find(), "missing package declaration: " + relative);
                String declared = matcher.group(1);
                assertTrue(declared.equals("com.agsl.elesora") || declared.startsWith(PREFIX),
                        "unexpected package " + declared + " in " + relative);
                String remainder = declared.equals("com.agsl.elesora") ? "" : declared.substring(PREFIX.length());
                String className = path.getFileName().toString().replace(".java", "");
                result.add(new Source(relative, remainder, className, text.lines().toList()));
            }
        }
        assertTrue(result.size() > 100, "architecture scan must see the source tree, saw " + result.size());
        return result;
    }

    static List<Source> gameTestSources() throws IOException {
        assertTrue(Files.isDirectory(TEST_ROOT), "test source tree not available from " + Path.of(".").toAbsolutePath());
        List<Source> result = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(TEST_ROOT)) {
            for (Path path : walk.filter(p -> p.toString().endsWith("GameTests.java")).sorted().toList()) {
                String relative = TEST_ROOT.relativize(path).toString().replace('\\', '/');
                String text = Files.readString(path, StandardCharsets.UTF_8);
                Matcher matcher = PACKAGE.matcher(text);
                assertTrue(matcher.find(), "missing package declaration: " + relative);
                String declared = matcher.group(1);
                assertTrue(declared.equals("com.agsl.elesora") || declared.startsWith(PREFIX),
                        "unexpected package " + declared + " in " + relative);
                String remainder = declared.equals("com.agsl.elesora") ? "" : declared.substring(PREFIX.length());
                String className = path.getFileName().toString().replace(".java", "");
                result.add(new Source(relative, remainder, className, text.lines().toList()));
            }
        }
        return result;
    }

    record Source(String file, String packageName, String className, List<String> lines) {
        boolean testFile() {
            return className.endsWith("GameTests");
        }
    }

    record Edge(String key, boolean testFile) {
    }
}
