package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.RootHolder;
import com.agsl.elesora.binding.query.BindingView;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RefactorBindingViewTest {
    private static final ResourceLocation TARGET = id("target");
    private static final ResourceLocation MISSING = id("missing");
    private static final ResourceLocation ROOT = ResourceLocation.parse("minecraft:iron_ingot");
    private static final ResourceLocation GOLD = ResourceLocation.parse("minecraft:gold_ingot");
    private static final ResourceLocation STICK = ResourceLocation.parse("minecraft:stick");

    private Map<ResourceLocation, List<ElementCount>> compositionsBefore;
    private Map<ResourceLocation, List<ResourceLocation>> partsBefore;
    private Map<ResourceLocation, ResourceLocation> rootsBefore;

    @BeforeEach
    void snapshot() {
        compositionsBefore = CompositionStore.all();
        partsBefore = PartLedger.slotsAll();
        rootsBefore = RootHolder.all();
    }

    @AfterEach
    void restore() {
        CompositionStore.clear();
        compositionsBefore.forEach(CompositionStore::put);
        PartLedger.clear();
        partsBefore.forEach(PartLedger::put);
        RootHolder.set(rootsBefore);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("elesora", "refactor_r26_" + path);
    }

    @Test
    void defaultAndNonDefaultVariantIdentity() {
        List<ElementCount> candidate = List.of(
                new ElementCount(3, 0, 2), new ElementCount(3, 1, 2));
        CompositionStore.put(TARGET, candidate);
        PartLedger.put(TARGET, List.of(ROOT, STICK));
        Map<ResourceLocation, ResourceLocation> roots = new LinkedHashMap<>(rootsBefore);
        roots.put(TARGET, ROOT);
        RootHolder.set(roots);

        BindingView view = BindingView.capture(101L);

        assertEquals(101L, view.version());
        assertTrue(view.known(TARGET));
        List<ElementCount> identity = view.identity(TARGET).orElseThrow();
        assertEquals(candidate, identity);
        assertEquals(2, identity.size());
        assertEquals(0, identity.get(0).variantId());
        assertEquals(2, identity.get(0).count());
        assertEquals(1, identity.get(1).variantId());
        assertEquals(2, identity.get(1).count());
        assertEquals(List.of(ROOT, STICK), view.parts(TARGET).orElseThrow());
        assertEquals(ROOT, view.source(TARGET).orElseThrow());
        assertEquals(1, view.size());
    }

    @Test
    void missReturnsUnknownWithoutWritingEmptyComposition() {
        Map<ResourceLocation, List<ElementCount>> before = CompositionStore.all();
        long revision = CompositionStore.revision();

        BindingView view = BindingView.capture(202L);

        assertTrue(view.identity(MISSING).isEmpty());
        assertTrue(view.parts(MISSING).isEmpty());
        assertTrue(view.source(MISSING).isEmpty());
        assertFalse(view.known(MISSING));
        assertFalse(view.allIdentities().containsKey(MISSING));
        assertFalse(view.allParts().containsKey(MISSING));
        assertFalse(view.allSources().containsKey(MISSING));
        assertEquals(before, CompositionStore.all());
        assertFalse(CompositionStore.all().containsKey(MISSING));
        assertTrue(CompositionStore.get(MISSING).isEmpty());
        assertEquals(revision, CompositionStore.revision());
    }

    @Test
    void switchingWorldAndVersionDoesNotMixValues() {
        List<ElementCount> first = List.of(new ElementCount(3, 0, 2));
        CompositionStore.clear();
        CompositionStore.put(TARGET, first);
        PartLedger.clear();
        PartLedger.put(TARGET, List.of(ROOT));
        RootHolder.set(Map.of(TARGET, ROOT));
        BindingView firstView = BindingView.capture(11L);

        List<ElementCount> second = List.of(new ElementCount(3, 1, 2));
        CompositionStore.clear();
        CompositionStore.put(TARGET, second);
        PartLedger.clear();
        PartLedger.put(TARGET, List.of(STICK));
        RootHolder.set(Map.of(TARGET, GOLD));
        BindingView secondView = BindingView.capture(22L);

        assertEquals(first, firstView.identity(TARGET).orElseThrow());
        assertEquals(second, secondView.identity(TARGET).orElseThrow());
        assertEquals(List.of(ROOT), firstView.parts(TARGET).orElseThrow());
        assertEquals(List.of(STICK), secondView.parts(TARGET).orElseThrow());
        assertEquals(ROOT, firstView.source(TARGET).orElseThrow());
        assertEquals(GOLD, secondView.source(TARGET).orElseThrow());
        assertEquals(11L, firstView.version());
        assertEquals(22L, secondView.version());
        assertTrue(firstView.matches(11L));
        assertFalse(firstView.matches(22L));
        assertFalse(secondView.matches(11L));
        assertTrue(secondView.matches(22L));
    }

    @Test
    void nestedCollectionsAreImmutable() {
        CompositionStore.put(TARGET, List.of(
                new ElementCount(3, 0, 2), new ElementCount(3, 1, 2)));
        PartLedger.put(TARGET, List.of(ROOT, STICK));
        Map<ResourceLocation, ResourceLocation> roots = new LinkedHashMap<>(rootsBefore);
        roots.put(TARGET, ROOT);
        RootHolder.set(roots);

        BindingView view = BindingView.capture(303L);

        assertThrows(UnsupportedOperationException.class,
                () -> view.identity(TARGET).orElseThrow().add(new ElementCount(4, 0, 1)));
        assertThrows(UnsupportedOperationException.class,
                () -> view.parts(TARGET).orElseThrow().add(GOLD));
        assertThrows(UnsupportedOperationException.class,
                () -> view.allIdentities().put(MISSING, List.of(new ElementCount(9, 0, 1))));
        assertThrows(UnsupportedOperationException.class,
                () -> view.allParts().put(MISSING, List.of(STICK)));
        assertThrows(UnsupportedOperationException.class,
                () -> view.allSources().put(MISSING, ROOT));
        List<ElementCount> nested = view.allIdentities().get(TARGET);
        assertThrows(UnsupportedOperationException.class, nested::clear);
    }

    @Test
    void compiledInputIsCopiedBeforePublication() {
        List<ElementCount> mutable = new ArrayList<>(List.of(new ElementCount(3, 0, 2)));
        Map<ResourceLocation, List<ElementCount>> input = new LinkedHashMap<>();
        input.put(TARGET, mutable);

        BindingView view = BindingView.of(404L, input, Map.of(), Map.of());

        mutable.add(new ElementCount(5, 0, 1));
        input.put(MISSING, List.of(new ElementCount(7, 0, 1)));
        assertEquals(List.of(new ElementCount(3, 0, 2)), view.identity(TARGET).orElseThrow());
        assertFalse(view.known(MISSING));
        assertThrows(UnsupportedOperationException.class, () -> view.identity(TARGET).orElseThrow().clear());
    }
}
