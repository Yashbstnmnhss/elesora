package com.agsl.elesora.materialize.gas;

import com.agsl.elesora.materialize.gas.engine.GasCompartmentGraph;
import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.ThermoRulesExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(ThermoRulesExtension.class)
class GasCompartmentTest {
    private static GasCompartmentGraph.Cells wallAt(int doorY) {
        return new GasCompartmentGraph.Cells() {
            @Override
            public boolean blocked(int x, int y, int z) {
                return x == 3 && y != doorY;
            }

            @Override
            public double conductance(int fromX, int fromY, int fromZ, int toX, int toY, int toZ) {
                return blocked(toX, toY, toZ) || blocked(fromX, fromY, fromZ) ? 0.0 : 1.0;
            }

            @Override
            public String material(int x, int y, int z) {
                return blocked(x, y, z) ? "stone" : "air";
            }
        };
    }

    private static GasCompartmentGraph.Cells nestedRooms() {
        return new GasCompartmentGraph.Cells() {
            @Override
            public boolean blocked(int x, int y, int z) {
                return (x == 3 || x == 5 || y == 3 || y == 5 || z == 3 || z == 5)
                        && x >= 3 && x <= 5 && y >= 3 && y <= 5 && z >= 3 && z <= 5;
            }

            @Override
            public double conductance(int fromX, int fromY, int fromZ, int toX, int toY, int toZ) {
                return blocked(toX, toY, toZ) || blocked(fromX, fromY, fromZ) ? 0.0 : 1.0;
            }

            @Override
            public String material(int x, int y, int z) {
                return blocked(x, y, z) ? "stone" : "air";
            }
        };
    }

    @Test
    void sharedWallCreatesTwoCompartmentsAndWallEdge() {
        GasCompartmentGraph.Graph graph = GasCompartmentGraph.build(wallAt(Integer.MIN_VALUE),
                0, 0, 0, 6, 6, 6);
        assertEquals(2, graph.compartments().size());
        assertEquals(1, graph.walls().size());
        assertTrue(graph.walls().getFirst().area() > 0.0);
        assertEquals("stone", graph.walls().getFirst().material());
    }

    @Test
    void openDoorMergesCompartments() {
        GasCompartmentGraph.Graph graph = GasCompartmentGraph.build(wallAt(3),
                0, 0, 0, 6, 6, 6);
        assertEquals(1, graph.compartments().size());
        assertTrue(graph.walls().isEmpty());
    }

    @Test
    void nestedRoomsAreSeparateCompartments() {
        GasCompartmentGraph.Graph graph = GasCompartmentGraph.build(nestedRooms(),
                0, 0, 0, 8, 8, 8);
        assertEquals(2, graph.compartments().size());
        assertFalse(graph.walls().isEmpty());
        assertTrue(graph.compartments().stream().anyMatch(GasCompartmentGraph.Compartment::touchesBorder));
        assertTrue(graph.compartments().stream().anyMatch(compartment -> !compartment.touchesBorder()));
    }

    @Test
    void thermostatPressureUsesCompartmentVolume() {
        GasCompartmentGraph.Graph graph = GasCompartmentGraph.build(wallAt(Integer.MIN_VALUE),
                0, 0, 0, 6, 6, 6);
        List<GasGrid.Node> nodes = List.of(
                new GasGrid.Node(1, 1, 1, 4.0, 300.0, 0xFF0000, 0.5),
                new GasGrid.Node(5, 5, 5, 4.0, 300.0, 0x0000FF, 0.5));
        List<GasCompartmentGraph.Thermo> thermos = GasCompartmentGraph.thermos(graph, nodes);
        assertEquals(2, thermos.size());
        for (GasCompartmentGraph.Thermo thermo : thermos) {
            assertTrue(thermo.system().volume() > 0);
            assertTrue(thermo.system().pressure() > 0);
            assertTrue(thermo.amount() > 0);
        }
    }

    @Test
    void contactsExposeWallAreaAndMaterial() {
        GasCompartmentGraph.Cells cells = wallAt(Integer.MIN_VALUE);
        GasGrid.Node node = new GasGrid.Node(2, 3, 3, 2.0, 300.0, 0xFF0000, 0.5);
        List<GasCompartmentGraph.Contact> contacts = GasCompartmentGraph.contacts(List.of(node), cells);
        assertFalse(contacts.isEmpty());
        assertEquals("stone", contacts.getFirst().surface());
        assertTrue(contacts.getFirst().area() > 0.0);
        assertTrue(contacts.getFirst().pressure() > 0.0);
    }
}
