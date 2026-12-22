package com.agsl.elesora.materialize.liquid;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LedgerPersistenceTest {
    @Test
    void heatLedgerRoundTripsSignedLatentAndEnvironment() {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("latent", -12.5);
        tag.putDouble("environment", -33.5);
        HeatLedger loaded = HeatLedger.load(tag, null);
        CompoundTag saved = loaded.save(new CompoundTag(), null);
        assertEquals(-12.5, saved.getDouble("latent"), 0.0);
        assertEquals(-33.5, saved.getDouble("environment"), 0.0);
        CompoundTag empty = HeatLedger.load(new CompoundTag(), null).save(new CompoundTag(), null);
        assertEquals(0.0, empty.getDouble("latent"), 0.0);
        assertEquals(0.0, empty.getDouble("environment"), 0.0);
    }

    @Test
    void contentLedgerRoundTripsSignedEnvironmentAndAuditTotals() {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("environment_moles", -2.5);
        tag.putDouble("environment_volume", -0.75);
        ContentLedger loaded = ContentLedger.load(tag, null);
        CompoundTag saved = loaded.save(new CompoundTag(), null);
        assertEquals(-2.5, saved.getDouble("environment_moles"), 0.0);
        assertEquals(-0.75, saved.getDouble("environment_volume"), 0.0);
        CompoundTag empty = ContentLedger.load(new CompoundTag(), null).save(new CompoundTag(), null);
        assertEquals(0.0, empty.getDouble("environment_moles"), 0.0);
        assertEquals(0.0, empty.getDouble("environment_volume"), 0.0);

        ContentLedger.Audit audit = new ContentLedger.Audit(1.0, 2.0, 3.0, -4.0, -0.5, 2, 3);
        assertEquals(3.0, audit.liquidMoles(), 0.0);
        assertEquals(2.0, audit.totalMoles(), 0.0);
        assertTrue(audit.balanced(2.0, 0.0));
        assertFalse(audit.balanced(2.1, 0.05));
        assertFalse(audit.balanced(2.0, -1.0));
    }
}
