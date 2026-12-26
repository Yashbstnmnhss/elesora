package com.agsl.elesora.binding;

import com.agsl.elesora.binding.compile.MassAudit;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BindingAuditPolicyTest {
    @Test
    void complexityAppliesOnlyToBasicNonOreTypes() {
        for (var kind : new Primitive.Kind[]{Primitive.Kind.FORM, Primitive.Kind.EXTRACT, Primitive.Kind.SUBSTANCE}) {
            assertTrue(BindingAudit.exceedsElementLimit(kind, 4, 3, false));
            assertFalse(BindingAudit.exceedsElementLimit(kind, 3, 3, false));
            assertFalse(BindingAudit.exceedsElementLimit(kind, 4, 3, true));
        }
        for (var kind : new Primitive.Kind[]{Primitive.Kind.COMPOSITE, Primitive.Kind.CONTENT,
                Primitive.Kind.VARIANT, Primitive.Kind.STATE}) {
            assertFalse(BindingAudit.exceedsElementLimit(kind, 12, 3, false));
        }
    }

    @Test
    void explicitIgnoreIsDifferentFromMissingEvidence() {
        assertEquals(BindingAudit.Status.OPAQUE, BindingAudit.statusOf(true, true, false));
        assertEquals(BindingAudit.Status.UNKNOWN, BindingAudit.statusOf(false, true, true));
        assertEquals(BindingAudit.Status.UNKNOWN, BindingAudit.statusOf(false, false, false));
        assertEquals(BindingAudit.Status.RESOLVED, BindingAudit.statusOf(false, false, true));
    }

    @Test
    void unresolvedRowsRetainStatusAndReasonAndAreNotSanityErrors() {
        var id = ResourceLocation.parse("elesora:test");
        for (var status : new BindingAudit.Status[]{BindingAudit.Status.OPAQUE, BindingAudit.Status.UNKNOWN}) {
            var row = BindingDump.unresolvedRow("test", id, status, "reason").split("\\t", -1);
            assertEquals(23, row.length);
            assertEquals(status.name(), row[6]);
            assertEquals("reason", row[19]);
            assertEquals("{}", row[20]);
            assertEquals("", row[21]);
            assertEquals("[]", row[22]);
            assertFalse(BindingSanity.resolvedRow(row));
        }
    }

    @Test
    void validMassHasNoAbsoluteUpperLimit() {
        assertTrue(BindingSanity.positiveFinite(81 * 1000.0));
        assertFalse(BindingSanity.positiveFinite(0));
        assertFalse(BindingSanity.positiveFinite(-1));
        assertFalse(BindingSanity.positiveFinite(Double.NaN));
        assertFalse(BindingSanity.positiveFinite(Double.POSITIVE_INFINITY));
    }

    @Test
    void yieldsDistinguishDefiniteGainLossAndUncertainInput() {
        double band = 0.125;
        var gain = new MassAudit.Yield(null, 80, 100, 120);
        var loss = new MassAudit.Yield(null, 80, 100, 65);
        var mixed = new MassAudit.Yield(null, 80, 100, 96);
        assertTrue(gain.gain(band));
        assertTrue(loss.loss(band));
        assertFalse(mixed.gain(band));
        assertFalse(mixed.loss(band));
        assertTrue(mixed.maxRatio() > 1 + band);
        assertFalse(new MassAudit.Yield(null, 80, 80, 90).gain(band));
        assertFalse(new MassAudit.Yield(null, 80, 80, 70).loss(band));
    }
}
