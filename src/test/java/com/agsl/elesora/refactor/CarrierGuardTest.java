package com.agsl.elesora.refactor;

import com.agsl.elesora.container.CarrierTransferPhases;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CarrierGuardTest {
    @Test
    void nestedTransferCannotChangeSameContainerButOtherContainersRemainIndependent() {
        var guard = new CarrierTransferPhases.Guard();
        var other = new CarrierTransferPhases.Guard();
        assertTrue(guard.run(() -> {
            assertTrue(guard.active());
            assertFalse(guard.run(() -> fail("nested transfer"), false));
            assertTrue(other.run(() -> true, false));
            return true;
        }, false));
        assertFalse(guard.active());
    }

    @Test
    void exceptionReleasesGuard() {
        var guard = new CarrierTransferPhases.Guard();
        assertThrows(IllegalStateException.class, () -> guard.run(() -> {
            throw new IllegalStateException();
        }, false));
        assertTrue(guard.run(() -> true, false));
    }
}
