package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.StorageSpec;
import com.agsl.elesora.rules.RuleValidation;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorGenerationRejectTest {

    private static RuleValidation.Diagnostic diagnostic(RuleValidation.Kind kind, String message) {
        return new RuleValidation.Diagnostic(kind, "elesora:binding/probe", "field", "target",
                List.of("elesora:binding/probe", "field=target"), message);
    }

    @Test
    void necessaryRuleErrorsRejectWhileUnreferencedPresentationOnlyWarns() {
        assertTrue(RuleValidation.fatal(diagnostic(RuleValidation.Kind.MISSING_REFERENCE, "unknown type")));
        assertTrue(RuleValidation.fatal(diagnostic(RuleValidation.Kind.CYCLE, "storage relation forms a cycle")));
        assertTrue(RuleValidation.fatal(diagnostic(RuleValidation.Kind.DUPLICATE_KEY, "duplicate storage block")));
        assertTrue(RuleValidation.fatal(diagnostic(RuleValidation.Kind.NON_FINITE, "must be finite")));
        assertTrue(RuleValidation.fatal(diagnostic(RuleValidation.Kind.ILLEGAL_UNIT, "illegal unit")));

        assertFalse(RuleValidation.fatal(diagnostic(RuleValidation.Kind.TAG_NOT_READY, "tag is required")));
        assertFalse(RuleValidation.fatal(diagnostic(RuleValidation.Kind.EMPTY_MATCH, "has no generated or override")));
        assertFalse(RuleValidation.fatal(diagnostic(RuleValidation.Kind.OTHER, "deviates from vanilla effects")));

        assertTrue(RuleValidation.fatal(diagnostic(RuleValidation.Kind.OTHER,
                "container probe: conductance must be >= 0")));
        assertTrue(RuleValidation.fatal(diagnostic(RuleValidation.Kind.OTHER,
                "contribution probe: needs tag, blocks or state")));
    }

    @Test
    void partitionKeepsOrderAndSeparatesFatalFromWarnings() {
        RuleValidation.Diagnostic fatalA = diagnostic(RuleValidation.Kind.CYCLE, "cycle a");
        RuleValidation.Diagnostic warnA = diagnostic(RuleValidation.Kind.TAG_NOT_READY, "tag a");
        RuleValidation.Diagnostic fatalB = diagnostic(RuleValidation.Kind.MISSING_REFERENCE, "missing b");
        RuleValidation.Diagnostic warnB = diagnostic(RuleValidation.Kind.EMPTY_MATCH, "empty b");

        RuleValidation.Partition partition = RuleValidation.partition(
                List.of(fatalA, warnA, fatalB, warnB));

        assertEquals(List.of(fatalA, fatalB), partition.fatal());
        assertEquals(List.of(warnA, warnB), partition.warnings());
    }

    @Test
    void realBadStorageGenerationIsFatalAndFoodCoverageIsOnlyWarn() {
        ResourceLocation a = ResourceLocation.parse("elesora:a");
        ResourceLocation b = ResourceLocation.parse("elesora:b");
        List<RuleValidation.Diagnostic> storage = RuleValidation.storage(
                "elesora:binding/storage",
                List.of(new StorageSpec(a, b, 9), new StorageSpec(b, a, 9)));
        assertFalse(storage.isEmpty(), "cycle storage rules must produce a diagnostic");
        assertTrue(storage.stream().allMatch(RuleValidation::fatal),
                "storage cycle/duplicate are necessary rule errors");

        RuleValidation.Diagnostic food = diagnostic(RuleValidation.Kind.EMPTY_MATCH,
                "minecraft:apple has no generated or override");
        assertFalse(RuleValidation.fatal(food), "unreferenced presentation item is a WARN");
    }

    @Test
    void threeStatesDecideFirstStartFailureRuntimeKeepOldAndRecovery() {
        List<RuleValidation.Diagnostic> fatal = List.of(diagnostic(RuleValidation.Kind.CYCLE, "cycle"));
        assertEquals(RuleValidation.Decision.REJECT_FAIL_FIRST, RuleValidation.decision(false, fatal));
        assertEquals(RuleValidation.Decision.REJECT_KEEP_OLD, RuleValidation.decision(true, fatal));

        assertEquals(RuleValidation.Decision.PUBLISH, RuleValidation.decision(false, List.of()));
        assertEquals(RuleValidation.Decision.PUBLISH, RuleValidation.decision(true, List.of()));

        List<RuleValidation.Diagnostic> optional =
                List.of(diagnostic(RuleValidation.Kind.EMPTY_MATCH, "no generated or override"));
        assertEquals(RuleValidation.Decision.PUBLISH, RuleValidation.decision(true, optional),
                "after removing the bad pack the candidate has no fatal error and publishes again");
    }

    @Test
    void rejectionMessageCarriesResourceFieldTargetAndChain() {
        String message = RuleValidation.rejectionMessage(
                List.of(diagnostic(RuleValidation.Kind.CYCLE, "storage relation forms a cycle")));
        assertTrue(message.contains("elesora:binding/probe"));
        assertTrue(message.contains("field=target"));
        assertTrue(message.contains("storage relation forms a cycle"));
    }

    @Test
    void listenerDecidesRejectionBeforeSinglePublishPoint() throws IOException {
        String source = Files.readString(
                Path.of("src/main/java/com/agsl/elesora/rules/RulesReloadListener.java"),
                StandardCharsets.UTF_8);
        int decision = source.indexOf("RuleValidation.decision(");
        int firstPublish = source.indexOf("PUBLICATION.publish(");
        assertTrue(decision > 0 && firstPublish > decision,
                "rejection decision must run before any holder is published");
        assertTrue(source.contains("keeping previous generation"));
        assertTrue(source.contains("rules generation rejected on first load"));
        assertEquals(1, source.split("thenRunAsync\\(", -1).length - 1,
                "reload must keep a single publish point");
    }
}
