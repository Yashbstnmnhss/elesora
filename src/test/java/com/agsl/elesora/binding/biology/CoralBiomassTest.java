package com.agsl.elesora.binding.biology;

import com.agsl.elesora.substance.compound.ElementCount;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class CoralBiomassTest {
    @Test
    void liveColonyRetainsDeadSkeletonPlusLabileContentAcrossEverySize() throws Exception {
        var previousOrgans=OrganHolder.all();
        var previousEnvironment=EnvironmentHolder.all();
        try {
            BiologyFixtures.loadHolders();
            var table=BiologyFixtures.table();
            var rules=BiologyFixtures.rules();
            for (double bulk : List.of(0.01,0.5,2.0,20.0)) {
                var live=Biomass.of(table,BiologyFixtures.id("minecraft:brain_coral"),Set.of(),null,null,bulk,rules);
                var dead=Biomass.of(table,BiologyFixtures.id("minecraft:dead_brain_coral"),Set.of(),null,null,bulk,rules);
                assertTrue(live.resolved() && dead.resolved());
                var counts=new TreeMap<Integer,Integer>();
                live.counts().forEach(c->counts.put(c.elementIndex(),c.count()));
                for (ElementCount atom:dead.counts()) {
                    assertTrue(counts.getOrDefault(atom.elementIndex(),0)>=atom.count(),"dead skeleton cannot acquire atoms");
                }
                assertTrue(live.counts().stream().mapToInt(ElementCount::count).sum()
                        >dead.counts().stream().mapToInt(ElementCount::count).sum(),"live colony lacks labile material");
            }
        } finally {
            OrganHolder.set(previousOrgans);
            EnvironmentHolder.set(previousEnvironment);
            com.agsl.elesora.binding.medium.RoleHolder.clear();
        }
    }
    @Test
    void aquaticMineralCrystalRetainsEnvironmentTraitWithoutInventingSolventInDrySolid() throws Exception {
        var previousOrgans=OrganHolder.all();
        var previousEnvironment=EnvironmentHolder.all();
        try {
            BiologyFixtures.loadHolders();
            var crystal=Biomass.of(BiologyFixtures.table(),BiologyFixtures.id("minecraft:prismarine_crystals"),
                    Set.of(),null,null,0.1,BiologyFixtures.rules());
            assertTrue(crystal.resolved());
            assertEquals(BiologyFixtures.id("elesora:aquatic"),crystal.environment());
            assertTrue(crystal.counts().size()<=2);
            assertFalse(OrganHolder.matches(BiologyFixtures.id("minecraft:prismarine_crystals"),Set.of()).getFirst().retainEnvironmentMaterial());
        } finally {
            OrganHolder.set(previousOrgans);
            EnvironmentHolder.set(previousEnvironment);
            com.agsl.elesora.binding.medium.RoleHolder.clear();
        }
    }
}
