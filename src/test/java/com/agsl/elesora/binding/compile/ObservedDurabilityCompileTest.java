package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.AxisMap;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class ObservedDurabilityCompileTest {
    @Test
    void peerRankUsesOnlyObservedPositivePopulationAndTies() {
        var peers=List.of(10,20,20,100,150);
        assertEquals(0.375,ObservedDurabilityCompile.peerRank(peers,20).orElseThrow());
        assertEquals(0.0,ObservedDurabilityCompile.peerRank(peers,10).orElseThrow());
        assertEquals(1.0,ObservedDurabilityCompile.peerRank(peers,150).orElseThrow());
        assertTrue(ObservedDurabilityCompile.peerRank(peers,0).isEmpty());
        assertTrue(ObservedDurabilityCompile.peerRank(peers,21).isEmpty());
    }

    @Test
    void sparseProjectionDoesNotTreatMissingObservationsAsZeroProperties() {
        var low=new Element(0,1,1,"A","a",1,1,1,1,1,List.of(),false);
        var high=new Element(1,1,2,"B","b",3,5,5,5,5,List.of(),false);
        var table=new ElementTable(1,List.of(low,high));
        var map=new AxisMap(Map.of("cohesion",Map.of("durability",1.0,"hardness",3.0),
                "affinity",Map.of("roughness",1.0)),0.12);
        assertEquals(Map.of("cohesion",3.0),map.projectObserved(Map.of("durability",0.5),table));
        assertTrue(map.projectObserved(Map.of(),table).isEmpty());
        assertEquals(1.5,map.project(Map.of("durability",0.5),table).get("cohesion"));
    }
}
