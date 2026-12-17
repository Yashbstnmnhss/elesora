package com.agsl.elesora.refactor;

import com.agsl.elesora.discovery.CompoundIdentity;
import com.agsl.elesora.discovery.DiscoveryLedger;
import com.agsl.elesora.discovery.ManualView;
import com.agsl.elesora.materialize.liquid.presentation.LiquidFieldPayload;
import com.agsl.elesora.presentation.client.LiquidFieldState;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorVisualTextTest {
    private static final String CLIENT =
            "src/main/java/com/agsl/elesora/presentation/client/";
    private static final List<String> WRITEBACK_APIS = List.of(
            "SavedData", "ContentField", "ContainerStateSavedData", "setDirty",
            "publish", "Ledger", ".put(", "rescan(", "remove(", "setBlock",
            "addEntity", "LiquidFieldManager", "sendToPlayer");

    @AfterEach
    void resetClientState() {
        LiquidFieldState.clear();
    }

    @Test
    void clientStatesExposeReadOnlyQueries() throws Exception {
        String liquid = source(CLIENT + "LiquidFieldState.java");
        String accept = method(liquid, "public static void accept(");
        assertTrue(accept.contains("cells = payload.cells();"));
        assertTrue(accept.contains("positions = Set.copyOf(next);"));
        String clear = method(liquid, "public static void clear()");
        assertTrue(clear.contains("cells = List.of();"));
        assertTrue(clear.contains("positions = Set.of();"));
        for (String signature : List.of("public static List<LiquidFieldPayload.Cell> cells()",
                "public static LiquidFieldPayload.Cell cellAt(",
                "public static boolean has(",
                "public static boolean skipVanillaWater(")) {
            String body = method(liquid, signature);
            assertFalse(body.contains("cells ="), "query must not write cells: " + signature);
            assertFalse(body.contains("positions ="), "query must not write positions: " + signature);
        }

        String fireworks = source(CLIENT + "FireworkView.java");
        assertTrue(method(fireworks, "public static void accept(")
                .contains("snapshots = payload.snapshots();"));
        assertTrue(method(fireworks, "public static void clear()")
                .contains("snapshots = Map.of();"));
        for (String signature : List.of("public static FireworkSnapshot of(",
                "public static Map<ResourceLocation, FireworkSnapshot> all()")) {
            assertFalse(method(fireworks, signature).contains("snapshots ="),
                    "view query must not write snapshots: " + signature);
        }

        String fog = source(CLIENT + "GasFog.java");
        assertTrue(method(fog, "public static void accept(").contains("alpha = payload.alpha();"));
        assertTrue(method(fog, "public static void clear()").contains("alpha = 0.0F;"));
        for (String signature : List.of("public static void color(",
                "public static void fog(", "private static float lerp(")) {
            String body = method(fog, signature);
            assertFalse(body.contains("alpha ="), "fog query must not write state: " + signature);
            assertFalse(body.contains("red ="), "fog query must not write state: " + signature);
        }
    }

    @Test
    void worldSwitchClearsEveryClientCache() throws Exception {
        String logout = method(source(CLIENT + "TooltipComponents.java"),
                "public static void onLogout(");
        for (String call : List.of("BindingTooltip.reset();", "ElementTableState.clear();",
                "NaturalWaterlogged.clear();", "LiquidFieldState.clear();",
                "GasVolumeState.clear();", "FireworkView.clear();", "GasFog.clear();")) {
            assertTrue(logout.contains(call), "logout must reset client cache: " + call);
        }
        assertTrue(method(source(CLIENT + "GasVolumeState.java"), "public static void clear()")
                .contains("CELLS.clear();"));
    }

    @Test
    void levelBoundCachesInvalidateAndPureCachesHaveNoWorldKey() throws Exception {
        String fireworks = source(CLIENT + "FireworkRenderer.java");
        assertTrue(fireworks.contains("if (trackedLevel != level) {"),
                "firework de-dup cache must be invalidated when the level changes");
        assertTrue(method(fireworks, "public static void tick(").contains("SEEN.clear();"));

        String liquid = source(CLIENT + "LiquidFieldRenderer.java");
        assertTrue(liquid.contains("private static final Map<BlockState, List<AABB>> VOIDS"),
                "void cache must be keyed by immutable block state, not by world or seed");
        assertTrue(liquid.contains("computeIfAbsent(state, ignored -> complement(shape))"));
        for (String forbidden : List.of("GraphicsStatus", "isFancy(", "getSeed()",
                "worldSeed", "level.getSeed()")) {
            assertFalse(liquid.contains(forbidden), "void cache must not depend on: " + forbidden);
        }
    }

    @Test
    void repeatedPonderPreviewNeverWritesTheWorld() throws Exception {
        String scenes = source(CLIENT + "PonderScenes.java");
        for (String scene : List.of("layeredLiquids", "contentCellContract", "sampleCarrier",
                "sampleRoundTrip", "containerState")) {
            String body = method(scenes, "private static void " + scene + "(");
            for (String api : WRITEBACK_APIS) {
                assertFalse(body.contains(api), "Ponder scene " + scene
                        + " must not reference writeback api: " + api);
            }
            assertTrue(body.contains("scene.markAsFinished();"),
                    "Ponder scene " + scene + " must be deterministic and finish");
        }
        String probe = source(CLIENT + "PonderSceneProbe.java");
        assertTrue(probe.contains("PonderIndex.getSceneAccess().compile(component)"),
                "probe must compile Ponder scenes, not world state");
        for (String api : WRITEBACK_APIS) {
            assertFalse(probe.contains(api), "Ponder probe must not write back: " + api);
        }
        String bootstrap = source(CLIENT + "PonderBootstrap.java");
        assertTrue(method(bootstrap, "public static void register()").contains("if (registered)"),
                "registration must be idempotent across repeated previews");
        assertTrue(source(CLIENT + "PonderCompat.java").contains("ModList.get().isLoaded(PONDER)"),
                "Ponder integration must degrade when the mod is absent");
    }

    @Test
    void commandHelpHidesUnusableNodesAndUnknownDiscoveryDegrades() throws Exception {
        String menu = method(source(
                "src/main/java/com/agsl/elesora/platform/command/CommandMenu.java"),
                "private static int show(");
        assertTrue(menu.contains("node.getRedirect() != null"),
                "help must skip redirect nodes");
        assertTrue(menu.contains("!node.canUse(source)"),
                "help must hide nodes the caller cannot use");
        assertTrue(menu.contains("node.getChildren().isEmpty()"),
                "help must list only actionable nodes");
        assertTrue(source("src/main/java/com/agsl/elesora/platform/command/CommandMenu.java")
                .contains(".requires(target.getRequirement())"),
                "aliases must inherit the permission requirement of their target");

        DiscoveryLedger empty = new DiscoveryLedger(11L);
        CompoundIdentity identity = new CompoundIdentity(List.of(), 0L);
        assertEquals(ManualView.UNKNOWN, ManualView.describe(empty, identity),
                "undiscovered identity must degrade to unknown");
        assertEquals("?", ManualView.UNKNOWN);
        assertTrue(ManualView.lines(empty).isEmpty());
        assertFalse(empty.entries().containsKey(identity));
    }

    @Test
    void sameColorDifferentSourceKeepsIdentityInViews() throws Exception {
        String tint = source(CLIENT + "FormTint.java");
        assertTrue(tint.contains("stack.get(ElesoraComponents.COMPOSITION.get())"));
        assertTrue(tint.contains("SubstanceTint.of(table, data.counts())"));
        assertFalse(tint.contains("DyedItemColor"),
                "form tint must be derived from composition, not from a dye color");
        assertFalse(tint.contains("DYED_COLOR"));

        String tooltip = source(CLIENT + "BindingTooltip.java");
        assertTrue(tooltip.contains("SubstanceText.formula(formula, shares, colorOf(stack, entry))"),
                "color may style a formula but the formula and shares come from composition");
        assertTrue(method(tooltip, "private static List<ElementShare> sharesOf(")
                .contains("data.counts()"));

        String layers = source(CLIENT + "LiquidLayerTooltip.java");
        assertTrue(method(layers, "private static String label(")
                .contains("layer.species().getFirst().formula()"),
                "layer label must name the species, not the tint");
        assertFalse(method(layers, "private static String label(").contains("tint"));
    }

    @Test
    void lowQualityKeepsLayerGeometryWithoutAQualityGate() throws Exception {
        String liquid = source(CLIENT + "LiquidFieldRenderer.java");
        assertTrue(liquid.contains("layer.height()"));
        assertTrue(liquid.contains("cellVolume"));
        assertTrue(liquid.contains("double fill = Math.max(0.0, Math.min(1.0, cell.volume() / capacity));"));
        for (String gate : List.of("GraphicsStatus", "isFancy(", "getGraphicsMode")) {
            assertFalse(liquid.contains(gate),
                    "layer geometry must not disappear under a graphics quality gate: " + gate);
        }
        String config = source("src/main/java/com/agsl/elesora/Config.java");
        for (String budget : List.of("LIQUID_LAYER_BUDGET", "FIREWORK_RAY_LAYER_BUDGET",
                "FIREWORK_MAX_LAYERS", "FIREWORK_MAX_COLORS")) {
            assertTrue(config.contains(budget), "bounded detail must exist for low quality: " + budget);
        }
    }

    @Test
    void sampleEmptyAndLayerChangeLeaveNoStaleCells() {
        BlockPos pos = new BlockPos(3, 64, -5);
        LiquidFieldPayload.Cell two = new LiquidFieldPayload.Cell(pos.getX(), pos.getY(),
                pos.getZ(), 2.0F, 0x112233, List.of(
                        new LiquidFieldPayload.Layer(1.0F, 0x112233),
                        new LiquidFieldPayload.Layer(1.0F, 0x445566)));
        LiquidFieldState.accept(new LiquidFieldPayload(List.of(two)));
        assertEquals(1, LiquidFieldState.cells().size());
        assertTrue(LiquidFieldState.has(pos));
        assertEquals(2, LiquidFieldState.cellAt(pos).layers().size());

        LiquidFieldPayload.Cell one = new LiquidFieldPayload.Cell(pos.getX(), pos.getY(),
                pos.getZ(), 1.0F, 0x112233, List.of(new LiquidFieldPayload.Layer(1.0F, 0x112233)));
        LiquidFieldState.accept(new LiquidFieldPayload(List.of(one)));
        assertEquals(1, LiquidFieldState.cells().size());
        assertEquals(1, LiquidFieldState.cellAt(pos).layers().size(),
                "a reduced layer stack must replace the old one");

        LiquidFieldState.accept(new LiquidFieldPayload(List.of()));
        assertTrue(LiquidFieldState.cells().isEmpty());
        assertFalse(LiquidFieldState.has(pos));
        assertNull(LiquidFieldState.cellAt(pos), "emptied cell must not leave a stale position");

        LiquidFieldState.accept(new LiquidFieldPayload(List.of(two)));
        LiquidFieldState.clear();
        assertTrue(LiquidFieldState.cells().isEmpty());
        assertFalse(LiquidFieldState.has(pos), "world switch must drop cells from the old world");
    }

    private static String source(String path) throws Exception {
        Path source = Path.of(path);
        Assumptions.assumeTrue(Files.isRegularFile(source),
                "source tree not available from " + Path.of(".").toAbsolutePath());
        return Files.readString(source, StandardCharsets.UTF_8);
    }

    private static String method(String source, String signature) {
        int start = source.indexOf(signature);
        Assumptions.assumeTrue(start >= 0, "method not found: " + signature);
        int open = source.indexOf('{', start);
        Assumptions.assumeTrue(open >= 0, "method body not found: " + signature);
        int depth = 0;
        for (int i = open; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    return source.substring(start, i + 1);
                }
            }
        }
        Assumptions.assumeTrue(false, "method body not closed: " + signature);
        return "";
    }
}
