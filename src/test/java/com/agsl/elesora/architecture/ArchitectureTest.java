package com.agsl.elesora.architecture;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ArchitectureTest {
    private static final Path SOURCE_ROOT = Path.of("src/main/java");
    private static final String CLIENT_PACKAGE = "com.agsl.elesora.presentation.client";
    private static final String CLIENT_DIR = "/presentation/client/";
    private static final String CONTENT_DIR = "/content/";
    private static final String BINDING_DIR = "/binding/";
    private static final String MATERIALIZE_IMPORT = "com.agsl.elesora.materialize";
    private static final String REACTION_DIR = "/reaction/";
    private static final String REACTION_CONTAINER_CONTRACT =
            "com.agsl.elesora.container.ReactionEnvironment";

    @Test
    void serverSourcesDoNotReferenceTheClientPackage() throws IOException {
        List<String> violations = new ArrayList<>();
        for (SourceFile file : sources()) {
            if (file.relative().contains(CLIENT_DIR)) {
                continue;
            }
            for (String line : file.lines()) {
                String trimmed = line.trim();
                if (trimmed.startsWith("import ")) {
                    if (trimmed.contains(CLIENT_PACKAGE) || trimmed.contains("net.minecraft.client")) {
                        violations.add(file.relative() + " -> " + trimmed);
                    }
                } else if (!trimmed.startsWith("package ") && trimmed.contains(CLIENT_PACKAGE)) {
                    violations.add(file.relative() + " -> " + trimmed);
                }
            }
        }
        assertTrue(violations.isEmpty(),
                "server sources must not reference " + CLIENT_PACKAGE + ": " + violations);
    }

    @Test
    void deferredRegisterOnlyLivesInContent() throws IOException {
        List<String> violations = new ArrayList<>();
        for (SourceFile file : sources()) {
            if (file.relative().contains(CONTENT_DIR)) {
                continue;
            }
            for (String line : file.lines()) {
                if (line.contains("DeferredRegister")) {
                    violations.add(file.relative() + " -> " + line.trim());
                }
            }
        }
        assertTrue(violations.isEmpty(),
                "DeferredRegister must stay inside com.agsl.elesora.content: " + violations);
    }

    @Test
    void bindingDoesNotDependOnMaterialize() throws IOException {
        List<String> violations = new ArrayList<>();
        for (SourceFile file : sources()) {
            if (!file.relative().contains(BINDING_DIR)) {
                continue;
            }
            for (String line : file.lines()) {
                if (line.contains(MATERIALIZE_IMPORT)) {
                    violations.add(file.relative() + " -> " + line.trim());
                }
            }
        }
        assertTrue(violations.isEmpty(),
                "L3 binding must not depend on L4 materialize: " + violations);
    }

    @Test
    void reactionOnlyDependsOnContainerThroughReactionEnvironment() throws IOException {
        List<String> violations = new ArrayList<>();
        for (SourceFile file : sources()) {
            if (!file.relative().contains(REACTION_DIR)) {
                continue;
            }
            for (String line : file.lines()) {
                if (line.contains("com.agsl.elesora.container")
                        && !line.contains(REACTION_CONTAINER_CONTRACT)) {
                    violations.add(file.relative() + " -> " + line.trim());
                }
            }
        }
        assertTrue(violations.isEmpty(),
                "reaction may only depend on container via ReactionEnvironment: " + violations);
    }

    private static List<SourceFile> sources() throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(SOURCE_ROOT),
                "source tree not available from " + Path.of(".").toAbsolutePath());
        List<SourceFile> files = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(SOURCE_ROOT)) {
            List<Path> paths = walk.filter(path -> path.toString().endsWith(".java")).sorted().toList();
            for (Path path : paths) {
                files.add(new SourceFile(SOURCE_ROOT.relativize(path).toString()
                        .replace('\\', '/'), Files.readString(path, StandardCharsets.UTF_8).lines().toList()));
            }
        }
        assertTrue(files.size() > 100, "architecture scan must see the source tree, saw " + files.size());
        return files;
    }

    private record SourceFile(String relative, List<String> lines) {
    }
}
