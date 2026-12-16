package com.agsl.elesora.binding.biology;

import com.agsl.elesora.binding.BiologyRules;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BiologyAuditTest {
    private BiologyRules rules;

    @BeforeEach
    void setUp() throws Exception {
        BiologyFixtures.loadHolders();
        rules = BiologyFixtures.rules();
    }

    @Test
    void datapackDeclaresTheFourOrgansAndOneOrganPerBiomassItem() throws Exception {
        assertEquals(4, OrganHolder.size());
        assertEquals(4, EnvironmentHolder.size());
        assertTrue(BiologyAudit.audit(rules).isEmpty(), () -> "audit: " + BiologyAudit.audit(rules));

        Set<String> ids = new HashSet<>();
        Set<String> modifiers = new HashSet<>();
        for (OrganSpec organ : OrganHolder.all()) {
            ids.add(organ.id().getPath());
            modifiers.addAll(organ.modifiers());
            for (var item : organ.ids()) {
                assertEquals(1, OrganHolder.matches(item, Set.of()).size(),
                        () -> item + " must hit exactly one organ");
            }
        }
        assertEquals(Set.of("fibrous", "hide", "skeletal", "flesh"), ids);
        assertTrue(ids.stream().noneMatch(modifiers::contains),
                "modifiers must not become new organs");
        assertTrue(OrganHolder.matches(BiologyFixtures.id("minecraft:redstone"), Set.of())
                .isEmpty());
    }

    @Test
    void auditReportsBiomassItemsThatHitTwoOrgans() {
        OrganSpec duplicate = new OrganSpec(BiologyFixtures.id("elesora:duplicate"), "hard",
                List.of(BiologyFixtures.id("minecraft:beef")), List.of(), List.of());
        List<OrganSpec> specs = new ArrayList<>(OrganHolder.all());
        specs.add(duplicate);
        OrganHolder.set(specs);

        List<String> errors = BiologyAudit.audit(rules);
        assertTrue(errors.stream().anyMatch(error -> error.contains("biomass item hits 2 organs")
                && error.contains("minecraft:beef")), () -> "errors: " + errors);
    }

    @Test
    void environmentIsDerivedFromCategoryAndDimension() {
        assertEquals(BiologyFixtures.id("elesora:aquatic"),
                EnvironmentHolder.derive("WATER_CREATURE",
                        BiologyFixtures.id("minecraft:overworld"), rules.defaultEnvironment()).id());
        assertEquals(BiologyFixtures.id("elesora:nether"),
                EnvironmentHolder.derive("MONSTER",
                        BiologyFixtures.id("minecraft:the_nether"), rules.defaultEnvironment()).id());
        assertEquals(BiologyFixtures.id("elesora:end"),
                EnvironmentHolder.derive("CREATURE",
                        BiologyFixtures.id("minecraft:the_end"), rules.defaultEnvironment()).id());
        assertEquals(BiologyFixtures.id("elesora:arid"),
                EnvironmentHolder.derive("CREATURE",
                        BiologyFixtures.id("minecraft:overworld"), rules.defaultEnvironment()).id());
        assertEquals(BiologyFixtures.id("elesora:arid"),
                EnvironmentHolder.derive("UNKNOWN",
                        BiologyFixtures.id("minecraft:overworld"), rules.defaultEnvironment()).id());
    }
}
