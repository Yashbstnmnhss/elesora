package com.agsl.elesora.binding.biology;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

class BiologyArchitectureTest {
    private static final Path SOURCE = Path.of("src/main/java");
    private static final Path BIOLOGY = SOURCE.resolve("com/agsl/elesora/binding/biology");
    private static final Path TOOLTIP = SOURCE.resolve("com/agsl/elesora/presentation/text/BiologyTooltip.java");

    @Test
    void derivationUsesOnlySourceMetadataAndNoConcreteIds() throws IOException {
        List<String> violations = new ArrayList<>();
        for (Path file : biologySources()) {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            if (text.contains("net.minecraft.world.entity")) {
                violations.add(file + " -> entity dependency");
            }
            if (text.contains("SpawnEgg") || text.contains("spawn_egg")) {
                violations.add(file + " -> spawn egg");
            }
            if (text.contains("minecraft:")) {
                violations.add(file + " -> concrete id");
            }
        }
        assertTrue(violations.isEmpty(), () -> "violations: " + violations);
    }

    @Test
    void noLivingEntityStoresAnElementComposition() throws IOException {
        List<String> violations = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(SOURCE)) {
            for (Path file : walk.filter(path -> path.toString().endsWith(".java")).toList()) {
                String text = Files.readString(file, StandardCharsets.UTF_8);
                if (text.contains("extends BlockEntity")) {
                    continue;
                }
                boolean living = text.contains("extends Mob") || text.contains("extends LivingEntity")
                        || text.contains("extends AgeableMob") || text.contains("extends PathfinderMob")
                        || text.contains("extends Entity ");
                if (living && (text.contains("ElementCount") || text.contains("List<ElementCount>"))) {
                    violations.add(file.toString());
                }
            }
        }
        assertTrue(violations.isEmpty(), () -> "living entities with composition: " + violations);
    }

    private static List<Path> biologySources() throws IOException {
        List<Path> files = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(BIOLOGY)) {
            walk.filter(path -> path.toString().endsWith(".java")).forEach(files::add);
        }
        files.add(TOOLTIP);
        assertTrue(files.size() >= 5, "biology source scan must see the new classes, saw " + files.size());
        return files;
    }
}
