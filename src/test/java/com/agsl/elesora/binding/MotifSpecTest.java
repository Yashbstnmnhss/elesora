package com.agsl.elesora.binding;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MotifSpecTest {
    private static MotifSpec load(String name) throws Exception {
        try (InputStream stream = MotifSpecTest.class
                .getResourceAsStream("/data/elesora/binding/motif/" + name + ".json")) {
            assertNotNull(stream, name + " motif must ship");
            var json = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            return MotifSpec.decode(json).result().orElseThrow();
        }
    }

    private static MotifSpec spec(String json) {
        return MotifSpec.decode(JsonParser.parseString(json)).result().orElseThrow();
    }

    private static void rejected(String json) {
        assertTrue(MotifSpec.decode(JsonParser.parseString(json)).error().isPresent(), json);
    }

    @AfterEach
    void reset() {
        MotifSpec.Holder.set(List.of());
    }

    @Test
    void shippedMotifsDecode() throws Exception {
        MotifSpec bond = load("m1_bond_pair");
        assertEquals("elesora:m1_bond_pair", bond.id());
        assertEquals("bond_pair", bond.kind());
        assertEquals(1.0, bond.order(), 1.0e-9);
        assertFalse(bond.induced());
        assertEquals(0, bond.centerMinDegree());
        assertTrue(bond.atoms().isEmpty());
        assertTrue(bond.bonds().isEmpty());

        MotifSpec angle = load("m2_angle");
        assertEquals("angle", angle.kind());
        assertEquals(2, angle.centerMinDegree());
        assertNull(angle.order());

        MotifSpec ring = load("m3_ring4");
        assertEquals("ring4", ring.kind());
        assertTrue(ring.induced());
        assertEquals(1.0, ring.order(), 1.0e-9);

        MotifSpec composite = load("m4_composite");
        assertEquals("composite", composite.kind());
        assertEquals(5, composite.atoms().size());
        assertEquals(5, composite.bonds().size());
        assertEquals(Integer.valueOf(3), composite.atoms().get(0).minDegree());
        assertEquals(Integer.valueOf(3), composite.atoms().get(0).maxDegree());
        assertEquals(Integer.valueOf(1), composite.atoms().get(4).maxDegree());
        assertTrue(composite.bonds().stream().allMatch(bondEdge -> bondEdge.order() == 1.0));
    }

    @Test
    void defaultsAreApplied() {
        MotifSpec plain = spec("{\"id\":\"elesora:plain\",\"kind\":\"bond_pair\"}");
        assertFalse(plain.induced());
        assertNull(plain.order());
        assertEquals(0, plain.centerMinDegree());

        MotifSpec ring = spec("{\"id\":\"elesora:ring\",\"kind\":\"ring4\"}");
        assertTrue(ring.induced());
    }

    @Test
    void invalidFieldsAreRejected() {
        rejected("{\"kind\":\"bond_pair\"}");
        rejected("{\"id\":\"  \",\"kind\":\"bond_pair\"}");
        rejected("{\"id\":\"a\",\"kind\":\"other\"}");
        rejected("{\"id\":\"a\",\"kind\":\"bond_pair\",\"order\":-1}");
        rejected("{\"id\":\"a\",\"kind\":\"bond_pair\",\"induced\":\"yes\"}");
        rejected("{\"id\":\"a\",\"kind\":\"angle\",\"center_min_degree\":1.5}");
        rejected("{\"id\":\"a\",\"kind\":\"composite\",\"order\":1.0}");
    }

    @Test
    void invalidCompositeGraphsAreRejected() {
        rejected("""
                {"id":"a","kind":"composite","atoms":[{"id":0},{"id":0}],"bonds":[]}
                """);
        rejected("""
                {"id":"a","kind":"composite","atoms":[{"id":0},{"id":1}],
                 "bonds":[{"a":1,"b":0}]}
                """);
        rejected("""
                {"id":"a","kind":"composite","atoms":[{"id":0},{"id":1}],
                 "bonds":[{"a":0,"b":1},{"a":0,"b":1}]}
                """);
        rejected("""
                {"id":"a","kind":"composite","atoms":[{"id":0},{"id":1}],
                 "bonds":[{"a":0,"b":2}]}
                """);
        rejected("""
                {"id":"a","kind":"composite","atoms":[{"id":0},{"id":1},{"id":2},{"id":3}],
                 "bonds":[{"a":0,"b":1},{"a":2,"b":3}]}
                """);
        rejected("""
                {"id":"a","kind":"composite","atoms":[],"bonds":[]}
                """);
        rejected("""
                {"id":"a","kind":"composite","atoms":[{"id":-1}],"bonds":[]}
                """);
        rejected("""
                {"id":"a","kind":"composite","atoms":[{"id":0},{"id":1}],
                 "bonds":[{"a":0,"b":1,"order":-1}]}
                """);
        rejected("{\"id\":\"a\",\"kind\":\"composite\"}");
    }

    @Test
    void holderStoresImmutableSnapshot() {
        MotifSpec first = spec("{\"id\":\"a\",\"kind\":\"bond_pair\"}");
        MotifSpec second = spec("{\"id\":\"b\",\"kind\":\"angle\"}");
        MotifSpec.Holder.set(List.of(first, second));
        assertEquals(2, MotifSpec.Holder.size());
        assertEquals(List.of(first, second), MotifSpec.Holder.all());
        assertThrows(UnsupportedOperationException.class, () -> MotifSpec.Holder.all().add(first));
        MotifSpec.Holder.set(null);
        assertTrue(MotifSpec.Holder.all().isEmpty());
    }
}
