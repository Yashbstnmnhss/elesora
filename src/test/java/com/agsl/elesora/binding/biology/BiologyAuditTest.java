package com.agsl.elesora.binding.biology;

import com.agsl.elesora.binding.BiologyRules;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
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
    void datapackDeclaresAnimalPlantAndFungalOrgansWithoutOverlap() throws Exception {
        assertTrue(OrganHolder.size() >= 20);
        assertEquals(6, EnvironmentHolder.size());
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
        assertTrue(ids.containsAll(Set.of("fibrous", "hide", "skeletal", "flesh", "fish", "decay", "venom_organ",
                "gel_tissue", "pigment", "wood", "root", "stem", "seed", "fruit", "leaf", "flower", "fungus")));
        assertTrue(ids.stream().noneMatch(modifiers::contains),
                "modifiers must not become new organs");
        assertTrue(OrganHolder.matches(BiologyFixtures.id("minecraft:redstone"), Set.of())
                .isEmpty());
    }

    @Test
    void vanillaBiomassDropsHitExactlyOneOrganThroughTags() {
        assertSingleOrgan("minecraft:white_wool", "minecraft:wool");
        assertSingleOrgan("minecraft:black_wool", "minecraft:wool");
        assertSingleOrgan("minecraft:feather", "c:feathers");
        assertSingleOrgan("minecraft:string", "c:strings");
        assertSingleOrgan("minecraft:phantom_membrane");
        assertSingleOrgan("minecraft:elytra");

        assertSingleOrgan("minecraft:leather", "c:leathers");
        assertSingleOrgan("minecraft:rabbit_hide");

        assertSingleOrgan("minecraft:bone", "c:bones");
        assertSingleOrgan("minecraft:bone_block");
        assertSingleOrgan("minecraft:bone_meal");
        assertSingleOrgan("minecraft:shulker_shell");
        assertSingleOrgan("minecraft:turtle_scute");
        assertSingleOrgan("minecraft:skeleton_skull", "minecraft:skulls");

        assertSingleOrgan("minecraft:beef", "minecraft:meat", "c:foods/raw_meat");
        assertNoOrgan("minecraft:cooked_beef", "minecraft:meat", "c:foods/cooked_meat");
        assertSingleOrgan("minecraft:rabbit", "minecraft:meat", "c:foods/raw_meat");
        assertSingleOrgan("minecraft:cod", "minecraft:fishes", "c:foods/raw_fish");
        assertNoOrgan("minecraft:cooked_salmon", "minecraft:fishes", "c:foods/cooked_fish");
        assertSingleOrgan("minecraft:spider_eye");
        assertSingleOrgan("minecraft:slime_ball", "c:slime_balls");
    }

    @Test
    void inorganicDropsStayOutWhileDeclaredPlantAndEntitySourcesAreCovered() {
        assertNoOrgan("minecraft:redstone", "c:dusts/redstone");
        assertNoOrgan("minecraft:glowstone_dust", "c:dusts/glowstone");
        assertNoOrgan("minecraft:potion", "c:potions", "c:potions/bottle");
        assertNoOrgan("minecraft:gunpowder", "c:gunpowders");
        assertSingleOrgan("minecraft:ender_pearl", "c:ender_pearls");
        assertNoOrgan("minecraft:nether_star", "c:nether_stars");
        assertSingleOrgan("minecraft:blaze_rod", "c:rods/blaze");

        assertSingleOrgan("minecraft:egg", "c:eggs");
        assertSingleOrgan("minecraft:wheat", "c:crops/wheat");
        assertSingleOrgan("minecraft:apple", "c:foods/fruit");
        assertSingleOrgan("minecraft:oak_log", "minecraft:logs", "minecraft:logs_that_burn");
    }

    @Test
    void organsDoNotShareIdsOrTags() {
        Map<String, String> owners = new HashMap<>();
        for (OrganSpec organ : OrganHolder.all()) {
            for (var item : organ.ids()) {
                String previous = owners.put(item.toString(), organ.id().toString());
                assertTrue(previous == null || previous.equals(organ.id().toString()),
                        () -> item + " is claimed by " + previous + " and " + organ.id());
            }
            for (String tag : organ.tags()) {
                String previous = owners.put(tag, organ.id().toString());
                assertTrue(previous == null || previous.equals(organ.id().toString()),
                        () -> tag + " is claimed by " + previous + " and " + organ.id());
            }
        }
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
    void auditReportsDuplicateAndMalformedOrganSpecs() {
        List<OrganSpec> specs = new ArrayList<>(OrganHolder.all());
        specs.add(new OrganSpec(BiologyFixtures.id("elesora:flesh"), "catalytic",
                List.of(), List.of(), List.of()));
        specs.add(new OrganSpec(BiologyFixtures.id("elesora:blank"), "",
                List.of(BiologyFixtures.id("minecraft:unlisted_a")), List.of(), List.of()));
        specs.add(new OrganSpec(BiologyFixtures.id("elesora:bad_modifier"), "hard",
                List.of(BiologyFixtures.id("minecraft:unlisted_b")), List.of(), List.of("unknown")));
        OrganHolder.set(specs);

        List<String> errors = BiologyAudit.audit(rules);
        assertTrue(errors.stream().anyMatch(error -> error.contains("duplicate organ id")
                && error.contains("elesora:flesh")), () -> "errors: " + errors);
        assertTrue(errors.stream().anyMatch(error -> error.contains("organ without element tag")
                && error.contains("elesora:blank")), () -> "errors: " + errors);
        assertTrue(errors.stream().anyMatch(error -> error.contains("unknown modifier")
                && error.contains("elesora:bad_modifier")), () -> "errors: " + errors);
    }

    @Test
    void duplicateOrganTagCreatesAmbiguousMatches() {
        OrganSpec duplicateTag = new OrganSpec(BiologyFixtures.id("elesora:duplicate_tag"),
                "insulating", List.of(), List.of("minecraft:wool"), List.of());
        List<OrganSpec> specs = new ArrayList<>(OrganHolder.all());
        specs.add(duplicateTag);
        OrganHolder.set(specs);

        assertEquals(2, OrganHolder.matches(BiologyFixtures.id("minecraft:white_wool"),
                Set.of("minecraft:wool")).size());
        assertTrue(BiologyAudit.audit(rules).stream().anyMatch(error ->
                error.contains("biomass tag minecraft:wool") && error.contains("elesora:duplicate_tag")));
    }

    @Test
    void environmentIsDerivedFromCategoryAndDimension() {
        assertEquals(BiologyFixtures.id("elesora:aquatic"),
                EnvironmentHolder.derive("water_creature", BiologyFixtures.id("minecraft:overworld"), rules.defaultEnvironment()).id());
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
        assertEquals(BiologyFixtures.id("elesora:nether"),
                EnvironmentHolder.derive("UNKNOWN",
                        BiologyFixtures.id("minecraft:the_nether"), rules.defaultEnvironment()).id());
        assertTrue(BiologyAudit.audit(rules).isEmpty(), () -> "audit: " + BiologyAudit.audit(rules));
    }

    private void assertSingleOrgan(String item, String... tags) {
        List<OrganSpec> hits = OrganHolder.matches(BiologyFixtures.id(item), Set.of(tags));
        assertEquals(1, hits.size(),
                () -> item + " with tags " + Arrays.toString(tags) + " must hit exactly one organ, got "
                        + hits);
    }

    private void assertNoOrgan(String item, String... tags) {
        List<OrganSpec> hits = OrganHolder.matches(BiologyFixtures.id(item), Set.of(tags));
        assertTrue(hits.isEmpty(),
                () -> item + " with tags " + Arrays.toString(tags) + " must not hit an organ, got "
                        + hits);
    }
}
