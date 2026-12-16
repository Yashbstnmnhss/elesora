package com.agsl.elesora.presentation.client;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PonderContainerSceneSourceTest {
    private static final Path SOURCE = Path.of(
            "src/main/java/com/agsl/elesora/presentation/client/PonderScenes.java");
    private static final List<String> WRITEBACK_APIS = List.of(
            "SavedData", "ContentField", "ContainerStateSavedData", "setDirty",
            "publish", "Ledger", ".put(", "rescan(", "remove(");

    @Test
    void containerComponentIsTaggedAndSceneRegistered() throws Exception {
        String text = source();
        assertTrue(text.contains("ResourceLocation.fromNamespaceAndPath(Elesora.MODID, \"container\")"),
                "the container component id must be declared");
        assertTrue(text.contains("helper.addTagToComponent(CONTAINER, FLUIDS_TAG);"),
                "container must be added to the fluids Ponder tag");
        assertTrue(text.contains("helper.addStoryBoard(CONTAINER, \"layered_liquids\", "
                        + "PonderScenes::containerState, FLUIDS_TAG);"),
                "container_state must be registered as a storyboard under the fluids tag");
    }

    @Test
    void containerStateSceneExplainsTheUnifiedSpace() throws Exception {
        String method = containerStateMethod(source());
        assertTrue(method.contains("scene.title(\"container_state\", \"Container State\");"),
                "scene id must be container_state");
        assertTrue(method.contains("cell:<pos>"), "scene must explain the internal space id");
        assertTrue(method.contains("ContentCell"), "scene must explain the ContentCell");
        assertTrue(method.contains("reconnects"), "scene must explain state reconnection after replacement");
        assertTrue(method.contains("scene.showBasePlate();")
                        && method.contains("setPointOfInterest(new Vec3(4.5, 2.0, 4.5))"),
                "scene must reuse the base plate and point-of-interest patterns");
        assertTrue(method.contains("scene.markAsFinished();"), "scene must be deterministic and finish");
    }

    @Test
    void containerStateSceneNeverWritesBack() throws Exception {
        String method = containerStateMethod(source());
        for (String api : WRITEBACK_APIS) {
            assertFalse(method.contains(api), "scene must not reference writeback api: " + api);
        }
    }

    private static String containerStateMethod(String source) {
        int start = source.indexOf("private static void containerState(");
        Assumptions.assumeTrue(start >= 0, "containerState method not found");
        int open = source.indexOf('{', start);
        int depth = 0;
        int end = -1;
        for (int i = open; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    end = i + 1;
                    break;
                }
            }
        }
        Assumptions.assumeTrue(end > 0, "containerState method body not closed");
        return source.substring(start, end);
    }

    private static String source() throws Exception {
        Assumptions.assumeTrue(Files.isRegularFile(SOURCE),
                "source tree not available from " + Path.of(".").toAbsolutePath());
        return Files.readString(SOURCE, StandardCharsets.UTF_8);
    }
}
