package com.agsl.elesora.materialize.gas;

import com.agsl.elesora.materialize.gas.engine.GasCompartmentGraph;
import com.agsl.elesora.materialize.gas.engine.GasGrid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class GasCompartmentTest {
    private static GasCompartmentGraph.Cells wallAt(int wallX, int doorY) {
        return new GasCompartmentGraph.Cells() {
            @Override
            public boolean blocked(int x, int y, int z) {
                return x == wallX && y != doorY;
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
                boolean inner = (x == 3 || x == 5 || y == 3 || y == 5 || z == 3 || z == 5)
                        && x >= 3 && x <= 5 && y >= 3 && y <= 5 && z >= 3 && z <= 5;
                return inner;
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
        GasCompartmentGraph.Graph graph = GasCompartmentGraph.build(wallAt(3, Integer.MIN_VALUE),
                0, 0, 0, 6, 6, 6);
        assertEquals(2, graph.compartments().size());
        assertEquals(1, graph.walls().size());
        assertTrue(graph.walls().get(0).area() > 0.0);
        assertEquals("stone", graph.walls().get(0).material());
    }

    @Test
    void openDoorMergesCompartments() {
        GasCompartmentGraph.Graph graph = GasCompartmentGraph.build(wallAt(3, 3),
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
        GasCompartmentGraph.Graph graph = GasCompartmentGraph.build(wallAt(3, Integer.MIN_VALUE),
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
        GasCompartmentGraph.Cells cells = wallAt(3, Integer.MIN_VALUE);
        GasGrid.Node node = new GasGrid.Node(2, 3, 3, 2.0, 300.0, 0xFF0000, 0.5);
        List<GasCompartmentGraph.Contact> contacts = GasCompartmentGraph.contacts(List.of(node), cells);
        assertFalse(contacts.isEmpty());
        assertEquals("stone", contacts.get(0).surface());
        assertTrue(contacts.get(0).area() > 0.0);
        assertTrue(contacts.get(0).pressure() > 0.0);
    }
}
