package com.agsl.elesora.binding.biology;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class BreedingPreflightTest {
    private static final UUID EVENT = new UUID(0, 1);
    private static final UUID FIRST = new UUID(0, 2);
    private static final UUID SECOND = new UUID(0, 3);

    private static BreedingPreflight.Parent parent(UUID id, long generation, long revision, String allele) {
        return new BreedingPreflight.Parent(id, generation, revision,
                new TreeMap<>(Map.of("x", new HeredityPlan.Alleles(allele, allele))));
    }

    private static BreedingPreflight.Ticket ticket(BreedingPreflight.Parent first, BreedingPreflight.Parent second) {
        var context = new BreedingEventPlan.Context(1, 41, 5, EVENT, first.id(), second.id(), 0);
        var candidate = BreedingEventPlan.plan(context, first.loci(), second.loci(), 2, 32).orElseThrow();
        return BreedingPreflight.prepare(candidate, first, second, 2, 32).orElseThrow();
    }

    @Test
    void onlyUnchangedParentsWithNoReceiptAreReady() {
        var first = parent(FIRST, 1, 2, "a");
        var second = parent(SECOND, 3, 4, "b");
        var ticket = ticket(first, second);
        assertEquals(BreedingPreflight.Decision.READY, BreedingPreflight.evaluate(ticket, first, second, null, 2, 32));
        assertEquals(BreedingPreflight.Decision.CONFLICT,
                BreedingPreflight.evaluate(ticket, parent(FIRST, 2, 2, "a"), second, null, 2, 32));
        assertEquals(BreedingPreflight.Decision.CONFLICT,
                BreedingPreflight.evaluate(ticket, first, parent(SECOND, 3, 5, "b"), null, 2, 32));
        assertEquals(BreedingPreflight.Decision.CONFLICT,
                BreedingPreflight.evaluate(ticket, first, parent(SECOND, 3, 4, "c"), null, 2, 32));
        assertEquals(BreedingPreflight.Decision.CONFLICT,
                BreedingPreflight.evaluate(ticket, first, null, null, 2, 32));
    }

    @Test
    void replayRequiresTheEntireReceiptToMatch() {
        var first = parent(FIRST, 1, 2, "a");
        var second = parent(SECOND, 3, 4, "b");
        var original = ticket(first, second);
        assertEquals(BreedingPreflight.Decision.REPLAY,
                BreedingPreflight.evaluate(original, null, null, original, 2, 32));
        var different = ticket(first, parent(SECOND, 3, 5, "b"));
        assertEquals(BreedingPreflight.Decision.CONFLICT,
                BreedingPreflight.evaluate(different, first, different.second(), original, 2, 32));
        assertEquals(original.candidate().context().event(), different.candidate().context().event());
    }

    @Test
    void rejectsForgedCandidateAndInconsistentSelfing() {
        var first = parent(FIRST, 1, 2, "a");
        var second = parent(SECOND, 3, 4, "b");
        var original = ticket(first, second);
        var candidate = original.candidate();
        var changed = new TreeMap<>(candidate.choices());
        var current = changed.get("x");
        changed.put("x", new HeredityPlan.Selection(1 - current.firstParent(), current.secondParent()));
        var forged = new BreedingEventPlan.Candidate(candidate.context(), candidate.firstSnapshot(),
                candidate.secondSnapshot(), changed, candidate.offspring());
        assertTrue(BreedingPreflight.prepare(forged, first, second, 2, 32).isEmpty());
        assertEquals(BreedingPreflight.Decision.CONFLICT,
                BreedingPreflight.evaluate(new BreedingPreflight.Ticket(forged, first, second), first, second, null, 2, 32));
        var selfCandidate = BreedingEventPlan.plan(new BreedingEventPlan.Context(1, 41, 5, EVENT, FIRST, FIRST, 0),
                first.loci(), first.loci(), 2, 32).orElseThrow();
        assertTrue(BreedingPreflight.prepare(selfCandidate, first, parent(FIRST, 2, 2, "a"), 2, 32).isEmpty());
        assertTrue(BreedingPreflight.prepare(selfCandidate, first, first, 2, 32).isPresent());
    }
}
