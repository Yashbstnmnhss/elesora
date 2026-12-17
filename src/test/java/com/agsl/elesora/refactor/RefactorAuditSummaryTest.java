package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.query.BindingView;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.platform.network.BindingSnapshotPayload;
import com.agsl.elesora.substance.compound.ElementCount;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class RefactorAuditSummaryTest {
    private static final Path SOURCE_ROOT = Path.of("src/main/java");
    private static final Path BINDING_ROOT = SOURCE_ROOT.resolve("com/agsl/elesora/binding");

    @AfterEach
    void reset() {
        PartLedger.clear();
        CompositionStore.clear();
    }

    @Test
    void bindingProductionSourcesDoNotImportNetworkPayload() throws IOException {
        List<Path> files = bindingSources();
        List<String> paths = files.stream().map(path -> path.toString().replace('\\', '/')).toList();
        assertTrue(paths.stream().anyMatch(path -> path.endsWith("/BindingAudit.java")));
        assertTrue(paths.stream().anyMatch(path -> path.endsWith("/BindingDump.java")));
        assertTrue(paths.stream().anyMatch(path -> path.endsWith("/query/BindingView.java")));

        List<String> violations = new ArrayList<>();
        for (Path path : files) {
            for (String line : Files.readString(path, StandardCharsets.UTF_8).lines().toList()) {
                if (line.contains("com.agsl.elesora.platform.network")) {
                    violations.add(path + " -> " + line.trim());
                }
            }
        }
        assertTrue(violations.isEmpty(),
                "production binding must not reference platform.network: " + violations);
    }

    @Test
    void auditAndDumpReadPartsFromTheSummary() throws IOException {
        for (String name : List.of("BindingAudit.java", "BindingDump.java")) {
            String text = Files.readString(BINDING_ROOT.resolve(name), StandardCharsets.UTF_8);
            assertTrue(text.contains("import com.agsl.elesora.binding.query.BindingView;"));
            assertFalse(text.contains("BindingSnapshotPayload"), name + " still reads the payload");
            assertTrue(text.contains("BindingView.partsElements(id)"), name + " parts elements not migrated");
            assertTrue(text.contains("BindingView.partsOf(id,"), name + " parts not migrated");
            assertTrue(text.contains("BindingSolver.resolve(part).formula()"),
                    name + " must keep the offline solve");
        }
    }

    @Test
    void payloadCodecRoundTripRetainsFieldsOrderAndNumbers() {
        BindingSnapshotPayload payload = new BindingSnapshotPayload(List.of(
                new BindingSnapshotPayload.Entry(ResourceLocation.parse("minecraft:iron_ingot"),
                        "Fe2", 0xA12722, "piglin", "music_disc_13", "elesora:ingot", 1, 12.5F, 0.111F,
                        1811.0F, 3134.0F, true, true,
                        List.of("head Fe2", "handle C6"),
                        List.of(new ElementCount(3, 0, 2), new ElementCount(7, 1, 1)))));

        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        BindingSnapshotPayload.CODEC.encode(buffer, payload);
        BindingSnapshotPayload decoded = BindingSnapshotPayload.CODEC.decode(buffer);

        assertEquals(1, decoded.entries().size());
        BindingSnapshotPayload.Entry entry = decoded.entries().getFirst();
        assertEquals(ResourceLocation.parse("minecraft:iron_ingot"), entry.id());
        assertEquals("Fe2", entry.formula());
        assertEquals(0xA12722, entry.color());
        assertEquals("piglin", entry.pattern());
        assertEquals("music_disc_13", entry.sound());
        assertEquals("elesora:ingot", entry.form());
        assertEquals(1, entry.phase());
        assertEquals(12.5F, entry.mass(), 0.0001F);
        assertEquals(0.111F, entry.volume(), 0.0001F);
        assertEquals(1811.0F, entry.melting(), 0.001F);
        assertEquals(3134.0F, entry.boiling(), 0.001F);
        assertEquals(List.of("head Fe2", "handle C6"), entry.parts());
        assertEquals(List.of(new ElementCount(3, 0, 2), new ElementCount(7, 1, 1)), entry.counts());
        assertTrue(entry.artifact());
        assertTrue(entry.massUnstable());
    }

    @Test
    void partsElementsMatchesBetweenSummaryAndPayload() {
        ResourceLocation target = ResourceLocation.parse("elesora:r28_target");
        ResourceLocation left = ResourceLocation.parse("elesora:r28_left");
        ResourceLocation right = ResourceLocation.parse("elesora:r28_right");
        PartLedger.clear();
        CompositionStore.clear();
        PartLedger.put(target, List.of(left, right));
        CompositionStore.put(left, List.of(new ElementCount(1, 0, 2)));
        CompositionStore.put(right, List.of(new ElementCount(5, 1, 3)));

        assertEquals(Set.of(1, 5), BindingView.partsElements(target));
        assertEquals(BindingSnapshotPayload.partsElements(target), BindingView.partsElements(target));
    }

    @Test
    void partsMethodsShareTheSameLogic() throws IOException {
        String payload = Files.readString(SOURCE_ROOT.resolve(
                "com/agsl/elesora/platform/network/BindingSnapshotPayload.java"), StandardCharsets.UTF_8);
        String view = Files.readString(BINDING_ROOT.resolve("query/BindingView.java"), StandardCharsets.UTF_8);

        String payloadElements = body(payload, "public static Set<Integer> partsElements(ResourceLocation id)");
        String viewElements = body(view, "public static Set<Integer> partsElements(ResourceLocation id)");
        assertEquals(normalize(payloadElements), normalize(viewElements));

        String payloadParts = body(payload, "public static List<String> partsOf(ResourceLocation id)");
        String viewParts = body(view, "public static List<String> partsOf(ResourceLocation id");
        String adapted = payloadParts.replace("BindingSolver.resolve(", "formulaOf.apply(")
                .replace(".formula()", "");
        assertEquals(normalize(adapted), normalize(viewParts));
    }

    private static List<Path> bindingSources() throws IOException {
        assertTrue(Files.isDirectory(BINDING_ROOT), "binding source tree not available");
        try (Stream<Path> walk = Files.walk(BINDING_ROOT)) {
            return walk.filter(path -> path.toString().endsWith(".java")
                            && !path.getFileName().toString().endsWith("GameTests.java"))
                    .sorted().toList();
        }
    }

    private static String body(String source, String signature) {
        int start = source.indexOf(signature);
        assertTrue(start >= 0, "missing signature: " + signature);
        int brace = source.indexOf('{', start);
        assertTrue(brace >= 0, "missing body: " + signature);
        int depth = 0;
        for (int i = brace; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    return source.substring(brace + 1, i);
                }
            }
        }
        fail("unbalanced body: " + signature);
        return "";
    }

    private static String normalize(String text) {
        return text.replaceAll("\\s+", " ").trim();
    }
}
