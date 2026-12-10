package com.agsl.elesora.binding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import net.minecraft.resources.ResourceLocation;

class FamilyUnionTest {
    private static ResourceLocation id(String value) {
        return ResourceLocation.parse(value);
    }

    @Test
    void unionMakesSameRoot() {
        FamilyUnion union = new FamilyUnion();
        assertTrue(union.union(id("minecraft:oak_log"), id("minecraft:oak_planks")));
        assertEquals(union.find(id("minecraft:oak_log")), union.find(id("minecraft:oak_planks")));
    }

    @Test
    void unionIsTransitive() {
        FamilyUnion union = new FamilyUnion();
        union.union(id("minecraft:oak_planks"), id("minecraft:stick"));
        union.union(id("minecraft:stick"), id("minecraft:crafting_table"));
        assertEquals(union.find(id("minecraft:oak_planks")), union.find(id("minecraft:crafting_table")));
    }

    @Test
    void rootIsDeterministic() {
        FamilyUnion first = new FamilyUnion();
        FamilyUnion second = new FamilyUnion();
        first.union(id("minecraft:stick"), id("minecraft:oak_planks"));
        second.union(id("minecraft:oak_planks"), id("minecraft:stick"));
        assertEquals(first.find(id("minecraft:stick")), second.find(id("minecraft:stick")));
    }

    @Test
    void unrelatedItemsStayApart() {
        FamilyUnion union = new FamilyUnion();
        union.union(id("minecraft:oak_planks"), id("minecraft:stick"));
        union.find(id("minecraft:stone"));
        assertFalse(union.find(id("minecraft:oak_planks")).equals(union.find(id("minecraft:stone"))));
    }

    @Test
    void snapshotGroupsCounts() {
        FamilyUnion union = new FamilyUnion();
        union.union(id("a:a"), id("a:b"));
        union.union(id("a:b"), id("a:c"));
        union.find(id("a:d"));
        assertEquals(4, union.memberCount());
        assertEquals(2, union.groups().size());
    }
}
