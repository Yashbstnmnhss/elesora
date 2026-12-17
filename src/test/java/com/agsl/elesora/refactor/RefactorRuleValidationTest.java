package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.BiologyRules;
import com.agsl.elesora.binding.MotifSpec;
import com.agsl.elesora.binding.StorageSpec;
import com.agsl.elesora.binding.biology.BiologyFixtures;
import com.agsl.elesora.binding.biology.OrganHolder;
import com.agsl.elesora.binding.biology.OrganSpec;
import com.agsl.elesora.binding.domain.food.FoodAudit;
import com.agsl.elesora.materialize.form.FormConversionRules;
import com.agsl.elesora.rules.RuleValidation;
import com.agsl.elesora.rules.RuleValidation.Diagnostic;
import com.agsl.elesora.rules.RuleValidation.Kind;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorRuleValidationTest {
    private static final String STORAGE_RESOURCE = "elesora:binding/storage/cycle.json";
    private static final String ORGAN_RESOURCE = "elesora:binding/organ/bad_ref.json";

    @BeforeEach
    void setUp() throws Exception {
        BiologyFixtures.loadHolders();
    }

    @Test
    void missingReferenceCarriesResourceFieldTargetAndChain() throws Exception {
        BiologyRules rules = BiologyFixtures.rules();
        List<OrganSpec> specs = new ArrayList<>(OrganHolder.all());
        specs.add(new OrganSpec(id("elesora:bad_ref"), "hard",
                List.of(id("minecraft:unlisted_ref")), List.of(), List.of("unknown_modifier")));
        OrganHolder.set(specs);

        List<Diagnostic> diagnostics = RuleValidation.biology(ORGAN_RESOURCE, rules);
        Diagnostic missing = diagnostics.stream()
                .filter(d -> d.kind() == Kind.MISSING_REFERENCE && "modifiers".equals(d.field()))
                .findFirst().orElseThrow();

        assertEquals(Kind.MISSING_REFERENCE, missing.kind());
        assertEquals(ORGAN_RESOURCE, missing.resource());
        assertEquals("modifiers", missing.field());
        assertEquals("unknown_modifier", missing.target());
        assertTrue(missing.chain().contains("organ elesora:bad_ref"));
        assertTrue(missing.chain().contains("modifiers=unknown_modifier"));
        assertTrue(missing.line().contains(ORGAN_RESOURCE));
        assertTrue(missing.line().contains("modifiers"));
        assertTrue(missing.line().contains("unknown_modifier"));
    }

    @Test
    void foodCoverageWithoutAnyBindingIsAnEmptyMatch() {
        ResourceLocation item = ResourceLocation.parse("minecraft:unlisted_food");
        FoodAudit.Report report = FoodAudit.audit(Map.of(), Map.of(), List.of(item));
        Diagnostic empty = RuleValidation.food("elesora:binding/food", report).get(0);

        assertEquals(Kind.EMPTY_MATCH, empty.kind());
        assertEquals("food", empty.field());
        assertEquals(item.toString(), empty.target());
        assertTrue(empty.chain().contains("food=" + item));
        assertTrue(empty.line().contains(item.toString()));
    }

    @Test
    void cycleReportsItsFullReferenceChain() {
        List<StorageSpec> specs = List.of(storage("a:block", "b:ingot"), storage("b:ingot", "a:block"));
        Diagnostic cycle = RuleValidation.storage(STORAGE_RESOURCE, specs).stream()
                .filter(d -> d.kind() == Kind.CYCLE).findFirst().orElseThrow();

        assertEquals(Kind.CYCLE, cycle.kind());
        assertEquals(STORAGE_RESOURCE, cycle.resource());
        assertEquals("ingot", cycle.field());
        assertEquals("a:block", cycle.target());
        assertTrue(cycle.chain().contains("a:block -> b:ingot"));
        assertTrue(cycle.chain().contains("b:ingot -> a:block"));
        assertTrue(cycle.line().contains(STORAGE_RESOURCE));
        assertTrue(cycle.line().contains("storage relation forms a cycle"));
    }

    @Test
    void duplicateBusinessKeyTargetsTheOffendingKey() {
        List<StorageSpec> specs = List.of(storage("a:block", "a:ingot"), storage("a:block", "b:ingot"));
        Diagnostic duplicate = RuleValidation.storage(STORAGE_RESOURCE, specs).stream()
                .filter(d -> d.kind() == Kind.DUPLICATE_KEY).findFirst().orElseThrow();

        assertEquals(Kind.DUPLICATE_KEY, duplicate.kind());
        assertEquals(STORAGE_RESOURCE, duplicate.resource());
        assertEquals("block", duplicate.field());
        assertEquals("a:block", duplicate.target());
        assertTrue(duplicate.chain().contains("block=a:block"));
        assertTrue(duplicate.line().contains("a:block"));
    }

    @Test
    void nonFiniteNumberFromDecodeIsCollected() {
        DataResult<MotifSpec> decoded = MotifSpec.decode(JsonParser.parseString("""
                {"id":"elesora:bad_order","kind":"bond_pair","order":1e999}
                """));
        assertTrue(decoded.error().isPresent());

        Diagnostic nonFinite = RuleValidation.decode("elesora:binding/motif/bad_order.json", decoded);
        assertTrue(nonFinite.kind() == Kind.NON_FINITE || nonFinite.kind() == Kind.DECODE,
                "R14 reclassified decode failures as DECODE");
        assertEquals("order", nonFinite.field());
        assertEquals("order", nonFinite.target());
        assertTrue(nonFinite.chain().contains("order=order"));
        assertTrue(nonFinite.line().contains("elesora:binding/motif/bad_order.json"));
        assertTrue(nonFinite.line().contains("must be finite"));
    }

    @Test
    void tagNotReadyAndEmptyMatchAreSeparated() throws Exception {
        BiologyRules rules = BiologyFixtures.rules();
        List<OrganSpec> specs = new ArrayList<>(OrganHolder.all());
        specs.add(new OrganSpec(id("elesora:blank"), "",
                List.of(id("minecraft:unlisted_a")), List.of(), List.of()));
        OrganHolder.set(specs);

        List<Diagnostic> tagDiagnostics = RuleValidation.biology(ORGAN_RESOURCE, rules);
        Diagnostic tag = tagDiagnostics.stream()
                .filter(d -> d.kind() == Kind.TAG_NOT_READY).findFirst().orElseThrow();
        ResourceLocation item = id("minecraft:unlisted_a");
        Diagnostic empty = RuleValidation.food("elesora:binding/food",
                FoodAudit.audit(Map.of(), Map.of(), List.of(item))).get(0);
        assertNotEquals(tag.kind(), empty.kind());

        assertEquals(Kind.TAG_NOT_READY, tag.kind());
        assertEquals("element_tag", tag.field());
        assertEquals("elesora:blank", tag.target());
        assertEquals(ORGAN_RESOURCE, tag.resource());
        assertTrue(tag.line().contains("element_tag=elesora:blank"));

        assertEquals(Kind.EMPTY_MATCH, empty.kind());
        assertEquals("food", empty.field());
        assertEquals("minecraft:unlisted_a", empty.target());
        assertTrue(empty.line().contains("minecraft:unlisted_a"));
    }

    @Test
    void illegalUnitHasNoExistingValidation() throws Exception {
        FormConversionRules rules = new FormConversionRules(
                Map.of(ResourceLocation.parse("elesora:block"), -9), List.of());
        assertTrue(rules.units().containsValue(-9));

        String source = Files.readString(Path.of(
                "src/main/java/com/agsl/elesora/materialize/form/FormConversionRules.java"));
        assertFalse(source.contains("validate("), "无现成校验：units 没有校验入口");
        assertTrue(RuleValidation.warnings("elesora:rules/form_conversions.json", List.of()).isEmpty());
    }

    @Test
    void listenerKeepsWarningPublishingAndDoesNotThrowOnValidation() throws Exception {
        String source = Files.readString(Path.of(
                "src/main/java/com/agsl/elesora/rules/RulesReloadListener.java"));
        assertTrue(source.contains("RuleValidation.storage("));
        assertTrue(source.contains("Elesora.LOGGER.warn(\"storage rules: {}\""));
        assertTrue(source.contains("Elesora.LOGGER.warn(\"binding rules: {}\""));
        assertTrue(source.contains("Elesora.LOGGER.warn(\"container rules: {}\""));
        assertFalse(source.contains("throw new IllegalStateException(\"invalid rules"));
    }

    private static StorageSpec storage(String block, String ingot) {
        return StorageSpec.decode(JsonParser.parseString("""
                {"block":"%s","ingot":"%s","count":9}
                """.formatted(block, ingot))).getOrThrow();
    }

    private static ResourceLocation id(String value) {
        return ResourceLocation.parse(value);
    }
}
