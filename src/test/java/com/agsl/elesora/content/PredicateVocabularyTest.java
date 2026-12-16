package com.agsl.elesora.content;

import com.agsl.elesora.binding.BindingPrimitives;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PredicateVocabularyTest {
    @Test
    void documentedExtensionsAreInTheConstraintVocabulary() {
        for (String type : BindingPrimitives.PREDICATE_EXTENSIONS) {
            assertTrue(BindingPrimitives.CONSTRAINT_TYPES.contains(type), type);
        }
        assertTrue(BindingPrimitives.CONSTRAINT_TYPES.contains("minecraft:reference"));
    }

    @Test
    void unsupportedVocabularyIsNotInTheConstraintVocabulary() {
        for (String type : new String[]{
                "elesora:has_tag", "elesora:ratio", "elesora:range", "elesora:phase_is",
                "elesora:item", "elesora:tag", "elesora:is_container", "elesora:is_anchor"}) {
            assertFalse(BindingPrimitives.CONSTRAINT_TYPES.contains(type), type);
            assertFalse(BindingPrimitives.isSupportedCondition(type), type);
        }
    }

    @Test
    void vanillaAndDocumentedConditionsAreSupported() {
        for (String type : new String[]{
                "minecraft:all_of", "minecraft:any_of", "minecraft:inverted", "minecraft:reference",
                "elesora:item_id", "elesora:target_tag", "elesora:lacks_tag",
                "elesora:block_item", "elesora:match_block", "elesora:material_property"}) {
            assertTrue(BindingPrimitives.isSupportedCondition(type), type);
        }
    }
}
