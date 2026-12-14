package com.agsl.elesora.materialize.liquid;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SectionUnionFindTest {
    @Test
    void unionsThousandsOfSectionsWithoutTruncation() {
        SectionUnionFind union = new SectionUnionFind();
        for (int index = 0; index < 5000; index++) {
            union.union(index, index + 1L);
        }
        assertEquals(5001, union.size());
        long root = union.find(0L);
        for (int index = 0; index <= 5000; index++) {
            assertEquals(root, union.find(index));
        }
        assertEquals(1, union.roots().length);
    }

    @Test
    void keepsIndependentChainsSeparate() {
        SectionUnionFind union = new SectionUnionFind();
        union.union(1L, 2L);
        union.union(2L, 3L);
        union.union(10L, 11L);
        assertEquals(union.find(1L), union.find(3L));
        assertEquals(union.find(10L), union.find(11L));
        assertEquals(2, union.roots().length);
    }
}
