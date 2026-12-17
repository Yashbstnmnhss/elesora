package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.form.FormBlockBehavior;
import com.agsl.elesora.materialize.form.FormLabel;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.LiquidProperties;
import com.agsl.elesora.materialize.liquid.LiquidTint;
import com.agsl.elesora.presentation.SubstanceTint;
import com.agsl.elesora.presentation.text.FormNames;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.google.gson.JsonElement;
import net.minecraft.util.GsonHelper;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorPresentationIsolationTest {
    private static final ResourceLocation FORM = ResourceLocation.parse("elesora:ingot");
    private static final List<String> TARGETS = List.of(
            "materialize/liquid/LiquidProperties.java",
            "materialize/liquid/LiquidTint.java",
            "materialize/form/FormItem.java",
            "materialize/form/FormBlockItem.java",
            "materialize/form/FormBlockBehavior.java",
            "materialize/form/FormLabel.java");

    @Test
    void isolatedClassesHaveNoPresentationReference() throws Exception {
        for (String target : TARGETS) {
            String source = Files.readString(source(target), StandardCharsets.UTF_8);
            assertFalse(source.contains("com.agsl.elesora.presentation"), target + " imports presentation");
            assertFalse(source.contains("SubstanceTint") || source.contains("FormNames"),
                    target + " still calls a presentation view");

            String resource = "/com/agsl/elesora/" + target.replace(".java", ".class");
            byte[] bytes;
            try (InputStream in = getClass().getResourceAsStream(resource)) {
                assertNotNull(in, "compiled class missing: " + resource);
                bytes = in.readAllBytes();
            }
            String pool = new String(bytes, StandardCharsets.ISO_8859_1);
            assertFalse(pool.contains("com/agsl/elesora/presentation"),
                    target + " bytecode still references presentation");
        }
    }

    @Test
    void namedDependenciesRouteThroughInjectedInterfaces() throws Exception {
        String liquid = Files.readString(source("materialize/liquid/LiquidProperties.java"));
        assertTrue(liquid.contains("tintResolver.tint(table, counts)"));
        assertTrue(liquid.contains("LiquidTint.DEFAULT"));
        assertTrue(liquid.contains("LiquidTint.NEUTRAL"));

        for (String item : List.of("materialize/form/FormItem.java",
                "materialize/form/FormBlockItem.java")) {
            String source = Files.readString(source(item));
            assertTrue(source.contains("FormLabel.Resolver naming"), item + " must hold a resolver");
            assertTrue(source.contains("naming.key(formId)"), item + " must route key through resolver");
            assertTrue(source.contains("naming.name(formId,"), item + " must route name through resolver");
            assertTrue(source.contains("FormLabel.DEFAULT"), item + " must default to the local view");
        }

        String behavior = Files.readString(source("materialize/form/FormBlockBehavior.java"));
        assertTrue(behavior.contains("naming.form(formId)"));
        assertTrue(behavior.contains("FormLabel.DEFAULT"));
    }

    @Test
    void injectedTintResolverDrivesTheWholeRecord() {
        ElementTable table = table();
        List<ElementCount> counts = List.of(new ElementCount(0, 2), new ElementCount(1, 1));

        LiquidProperties viaPresentation = LiquidProperties.of(table, counts, 300.0, SubstanceTint::of);
        LiquidProperties viaDefault = LiquidProperties.of(table, counts, 300.0);
        LiquidProperties viaConvenience = LiquidProperties.of(table, counts);
        assertEquals(viaPresentation, viaDefault, "default resolver must equal presentation tint");
        assertEquals(viaPresentation, viaConvenience, "convenience overload must equal presentation tint");

        assertEquals(SubstanceTint.NEUTRAL, LiquidTint.NEUTRAL);
        assertEquals(SubstanceTint.of(table, counts),
                LiquidTint.DEFAULT.tint(table, counts), "tint view must match presentation view");
        assertEquals(LiquidTint.NEUTRAL, LiquidTint.DEFAULT.tint(table, List.of()));
        assertEquals(LiquidTint.NEUTRAL, LiquidTint.DEFAULT.tint(null, counts));

        int sentinel = 0x123456;
        LiquidProperties injected = LiquidProperties.of(table, counts, 300.0,
                (ignoredTable, ignoredCounts) -> sentinel);
        assertEquals(sentinel, injected.tint(), "an injected read-only resolver must be honored");
        System.out.println("tint: sample=" + viaDefault.tint()
                + " presentation=" + SubstanceTint.of(table, counts)
                + " injected=" + injected.tint());
    }

    @Test
    void tintIsIdenticalThroughTheHotBranch() {
        ElementTable table = table();
        List<ElementCount> counts = List.of(new ElementCount(0, 2), new ElementCount(1, 1));
        LiquidProperties presentation = LiquidProperties.of(table, counts, 9000.0, SubstanceTint::of);
        LiquidProperties current = LiquidProperties.of(table, counts, 9000.0);
        assertEquals(presentation, current, "hot-branch neutral fallback must stay identical");
        assertTrue(current.hot());
    }

    @Test
    void propertySolvingRunsWithoutClientOrRenderContext() {
        ElementTable table = table();
        List<ElementCount> counts = List.of(new ElementCount(0, 2), new ElementCount(1, 1));
        LiquidProperties properties = LiquidProperties.of(table, counts);
        assertEquals(SubstanceTint.of(table, counts), properties.tint());
        assertTrue(properties.density() > 0);
        assertTrue(properties.viscosity() > 0);
        System.out.println("standalone: density=" + properties.density()
                + " viscosity=" + properties.viscosity() + " tint=" + properties.tint());
    }

    @Test
    void legacyPayloadStillRoundTrips() {
        LiquidProperties sample = new LiquidProperties(1050, 700, 320, 5, 0.02F, 0.7, true, 0x123456);
        JsonElement encoded = LiquidProperties.CODEC.encodeStart(JsonOps.INSTANCE, sample).getOrThrow();
        assertEquals(sample, LiquidProperties.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow());

        LiquidProperties legacy = LiquidProperties.CODEC.parse(JsonOps.INSTANCE,
                GsonHelper.parse("{\"density\":1000,\"viscosity\":600}")).getOrThrow();
        assertEquals(LiquidProperties.DEFAULT, legacy, "a payload without tint must still decode");
        assertEquals(LiquidTint.NEUTRAL, legacy.tint());

        int oldTint = 1926637;
        LiquidProperties legacyTint = LiquidProperties.CODEC.parse(JsonOps.INSTANCE,
                GsonHelper.parse("{\"tint\":" + oldTint + "}")).getOrThrow();
        assertEquals(oldTint, legacyTint.tint(), "an old explicit tint must still decode");
    }

    @Test
    void dynamicStateHasNoColorWriteBack() throws Exception {
        ElementTable table = table();
        CompositionData species = new CompositionData("A2", List.of(new ElementCount(0, 2)));
        ContentCell cell = ContentCell.of(species, 2.0, 0.5, 420.0);
        Map<CompositionData, Double> moles = Map.copyOf(cell.moles());
        double volume = cell.volume();
        double temperature = cell.temperature();

        LiquidProperties.of(table, cell.mixture(), cell.temperature());
        LiquidTint.DEFAULT.tint(table, cell.mixture());
        FormLabel.name(FORM, species);

        assertEquals(moles, cell.moles(), "moles must not change when tint is derived");
        assertEquals(volume, cell.volume(), "volume must not change when tint is derived");
        assertEquals(temperature, cell.temperature(), "temperature must not change when tint is derived");
        for (Field field : ContentCell.class.getDeclaredFields()) {
            String name = field.getName().toLowerCase();
            assertFalse(name.contains("tint") || name.contains("color"),
                    "dynamic state must not carry a color field: " + name);
        }
        assertEquals("A2", species.formula());
        assertEquals(List.of(new ElementCount(0, 2)), species.counts());
        System.out.println("writeback: moles=" + cell.moles() + " volume=" + cell.volume()
                + " tint=" + LiquidProperties.of(table, cell.mixture()).tint());
    }

    @Test
    void namingIsInjectableAndMirrorsPresentation() {
        CompositionData material = new CompositionData("AB", List.of(new ElementCount(0, 1),
                new ElementCount(1, 1)));
        assertEquals(FormNames.key(FORM), FormLabel.key(FORM));
        assertEquals(FormNames.form(FORM), FormLabel.form(FORM));
        assertEquals(FormNames.name(FORM, material), FormLabel.name(FORM, material));
        assertEquals(FormNames.form(FORM), FormBlockBehavior.name(FORM));

        FormLabel.Resolver custom = new FormLabel.Resolver() {
            @Override
            public String key(ResourceLocation formId) {
                return "custom.key";
            }

            @Override
            public net.minecraft.network.chat.MutableComponent form(ResourceLocation formId) {
                return net.minecraft.network.chat.Component.literal("custom.form");
            }

            @Override
            public net.minecraft.network.chat.Component name(ResourceLocation formId,
                                                              CompositionData unused) {
                return net.minecraft.network.chat.Component.literal("custom.name");
            }
        };
        assertEquals(net.minecraft.network.chat.Component.literal("custom.form"),
                FormBlockBehavior.name(FORM, custom));
        assertEquals("custom.key", custom.key(FORM));
        assertEquals(net.minecraft.network.chat.Component.literal("custom.name"),
                custom.name(FORM, material));
        System.out.println("naming: key=" + FormLabel.key(FORM)
                + " form=" + FormLabel.form(FORM));
    }

    private static Path source(String relative) throws Exception {
        Path path = Path.of("src/main/java/com/agsl/elesora", relative);
        assertTrue(Files.isRegularFile(path), "source missing: " + path);
        return path;
    }

    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 0.1, 2.0, 0.4, 1.5, List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, 0.6, 5.0, 0.8, 3.0, List.of(), false)));
    }
}
