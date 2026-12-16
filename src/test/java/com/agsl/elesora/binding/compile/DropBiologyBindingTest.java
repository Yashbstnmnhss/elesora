package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.BiologyRules;
import com.agsl.elesora.binding.BiologyRulesHolder;
import com.agsl.elesora.binding.LootSourceHolder;
import com.agsl.elesora.binding.VolumeHolder;
import com.agsl.elesora.binding.biology.Biomass;
import com.agsl.elesora.binding.biology.BiologyFixtures;
import com.agsl.elesora.binding.biology.OrganHolder;
import com.agsl.elesora.binding.biology.OrganSpec;
import com.agsl.elesora.binding.medium.RoleHolder;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DropBiologyBindingTest {
    private static final ResourceLocation BEEF = BiologyFixtures.id("minecraft:beef");
    private static final ResourceLocation REDSTONE = BiologyFixtures.id("minecraft:redstone");

    private ElementTable previousTable;
    private ElementTable table;
    private BiologyRules rules;

    @BeforeEach
    void setUp() throws Exception {
        BiologyFixtures.loadHolders();
        previousTable = ElementTableHolder.get();
        table = BiologyFixtures.table();
        rules = BiologyFixtures.rules();
        ElementTableHolder.set(table);
        BiologyRulesHolder.set(rules);
        LootSourceHolder.set(Set.of(BEEF, REDSTONE), Set.of(BEEF, REDSTONE));
    }

    @AfterEach
    void tearDown() {
        ElementTableHolder.set(previousTable);
        BiologyRulesHolder.set(BiologyRules.DEFAULT);
        LootSourceHolder.set(Set.of(), Set.of());
        try {
            BiologyFixtures.loadHolders();
        } catch (Exception ignored) {
        }
    }

    @Test
    void organicDropDerivesCountsFromOrganBackboneAndEnvironment() {
        Biomass.Composition expected = Biomass.of(table, BEEF, Set.of(), null, null,
                VolumeHolder.get().fallback(), rules);
        assertTrue(expected.resolved());
        assertEquals(BiologyFixtures.id("elesora:flesh"), expected.organ());
        assertEquals(BiologyFixtures.id("elesora:arid"), expected.environment());
        assertTrue(expected.backbone() > 0);
        assertEquals(3, expected.counts().size());

        List<ElementCount> derived = DropBiologySource.composition(BEEF);
        assertEquals(expected.counts(), derived);
        assertTrue(derived.stream().anyMatch(count -> count.elementIndex()
                == RoleHolder.select(table, rules.backboneRole())));
    }

    @Test
    void inorganicDropUsesTraceWithoutFabricatingAnOrgan() {
        assertTrue(OrganHolder.matches(REDSTONE, Set.of()).isEmpty());

        List<ElementCount> derived = DropBiologySource.composition(REDSTONE);
        assertEquals(Biomass.trace(table, rules), derived);
        assertEquals(1, derived.size());
        assertFalse(derived.isEmpty());
    }

    @Test
    void missingBiologyDataFallsBackToGenericProfile() {
        OrganHolder.set(List.of());
        assertNull(DropBiologySource.composition(BEEF));
    }

    @Test
    void malformedAmbiguousOrganFallsBackToGenericProfile() {
        OrganSpec duplicate = new OrganSpec(BiologyFixtures.id("elesora:duplicate"), "hard",
                List.of(BEEF), List.of(), List.of());
        List<OrganSpec> specs = new ArrayList<>(OrganHolder.all());
        specs.add(duplicate);
        OrganHolder.set(specs);

        assertNull(DropBiologySource.composition(BEEF));
    }

    @Test
    void derivationIsDeterministic() {
        List<ElementCount> first = DropBiologySource.composition(BEEF);
        List<ElementCount> second = DropBiologySource.composition(BEEF);
        assertEquals(first, second);
        assertEquals(first, Biomass.of(table, BEEF, Set.of(), null, null,
                VolumeHolder.get().fallback(), rules).counts());
    }
}
