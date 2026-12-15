package com.agsl.elesora.content;

import com.agsl.elesora.binding.BindingPrimitives;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PredicateVocabularyTest {
    @Test
    void constraintVocabularyHasNoUnregisteredHasTag() {
        assertTrue(BindingPrimitives.CONSTRAINT_TYPES.contains("elesora:match_block"));
        assertFalse(BindingPrimitives.CONSTRAINT_TYPES.contains("elesora:has_tag"));
    }
}
