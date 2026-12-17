package com.agsl.elesora.refactor;

import com.agsl.elesora.ThermoRulesExtension;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.CarrierTransferPhases;
import com.agsl.elesora.container.ContainerCarrierTransfer;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.substance.compound.ElementCount;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ThermoRulesExtension.class)
class RefactorCommitPointTest {
    private static final CompositionData SPECIES =
            new CompositionData("AB", List.of(ElementCount.of(3, 2)));

    private static ContentCell cell(double volume) {
        return ContentCell.of(SPECIES, volume, volume, 300.0);
    }

    private static final class Flow {
        private final double capacity;
        private ContentCell container;
        private ContentCell carrier;
        private int commits;

        Flow(ContentCell container, ContentCell carrier, double capacity) {
            this.container = container;
            this.carrier = carrier;
            this.capacity = capacity;
        }

        String bucketDeposit() {
            if (carrier == null || carrier.empty()) {
                return "PASS";
            }
            assertEquals(CarrierTransferPhases.Gate.DEPOSIT, CarrierTransferPhases.gate(
                    false, true, true, true));
            CarrierTransferPhases.DepositPlan plan = CarrierTransferPhases.planDeposit(
                    container.empty(), capacity, carrier.volume());
            if (!plan.accepted()) {
                return plan.refusal();
            }
            if (!ContainerCarrierTransfer.commitSafe(carrier, carrier, container, container,
                    capacity, capacity)) {
                return "target changed";
            }
            container = carrier;
            carrier = null;
            commits++;
            return "SUCCESS";
        }

        String hopperDeposit() {
            if (carrier == null || carrier.empty()) {
                return "PASS";
            }
            CarrierTransferPhases.DepositPlan plan = CarrierTransferPhases.planDeposit(
                    container.empty(), capacity, carrier.volume());
            if (!plan.accepted()) {
                return plan.refusal();
            }
            if (!ContainerCarrierTransfer.commitSafe(carrier, carrier, container, container,
                    capacity, capacity)) {
                return "target changed";
            }
            container = carrier;
            carrier = null;
            commits++;
            return "SUCCESS";
        }

        String manualWithdraw() {
            if (carrier != null && !carrier.empty()) {
                return "REFUSE_NOT_EMPTY";
            }
            assertEquals(CarrierTransferPhases.Gate.WITHDRAW, CarrierTransferPhases.gate(
                    false, false, true, false));
            CarrierTransferPhases.WithdrawPlan plan = CarrierTransferPhases.planWithdraw(
                    capacity, container.empty(), container.volume());
            if (!plan.accepted()) {
                return plan.refusal();
            }
            if (!ContainerCarrierTransfer.commitSafe(container, container, null, null,
                    capacity, capacity)) {
                return "target changed";
            }
            carrier = container;
            container = ContentCell.EMPTY;
            commits++;
            return "SUCCESS";
        }
    }

    @Test
    void bucketDepositRefusesFullContainerNoCapacityAndOverCapacity() {
        assertEquals("container not empty",
                CarrierTransferPhases.planDeposit(false, 1.0, 0.5).refusal());
        assertEquals("container has no capacity",
                CarrierTransferPhases.planDeposit(true, 0.0, 0.5).refusal());
        assertEquals("cell exceeds container capacity",
                CarrierTransferPhases.planDeposit(true, 1.0, 1.5).refusal());
        assertTrue(CarrierTransferPhases.planDeposit(true, 1.0, 0.5).accepted());
    }

    @Test
    void bucketRepeatedTriggerOnlyFirstDeducts() {
        Flow flow = new Flow(ContentCell.EMPTY, cell(0.5), 1.0);
        assertEquals("SUCCESS", flow.bucketDeposit());
        assertEquals("PASS", flow.bucketDeposit());
        assertEquals(1, flow.commits);
        assertEquals(0.5, flow.container.volume(), 1.0e-9);
        assertNull(flow.carrier);
    }

    @Test
    void twoBucketsRaceForTheLastPortionOnlyOneWins() {
        ContentCell last = cell(1.0);
        Flow first = new Flow(ContentCell.EMPTY, last, 1.0);
        assertEquals("SUCCESS", first.bucketDeposit());
        assertEquals("container not empty", CarrierTransferPhases.planDeposit(
                false, 1.0, last.volume()).refusal());
        assertEquals(1, first.commits);
        assertEquals(last, first.container);
    }

    @Test
    void manualWithdrawRefusesEmptyContainerAndNoCapacity() {
        CarrierTransferPhases.WithdrawPlan empty = CarrierTransferPhases.planWithdraw(
                1.0, true, 0.0);
        CarrierTransferPhases.WithdrawPlan noCapacity = CarrierTransferPhases.planWithdraw(
                0.0, false, 0.5);
        assertFalse(empty.accepted());
        assertFalse(noCapacity.accepted());
        assertEquals("container is empty", empty.refusal());
        assertEquals("container has no capacity", noCapacity.refusal());
        assertEquals(0.0, empty.amount(), 1.0e-9);
        assertEquals(0.0, noCapacity.amount(), 1.0e-9);
    }

    @Test
    void manualRefusesWhenCarrierIsNotAValidEmptyCarrier() {
        assertEquals(CarrierTransferPhases.Gate.REFUSE_NOT_EMPTY,
                CarrierTransferPhases.gate(false, false, true, true));
        assertEquals(CarrierTransferPhases.Gate.PASS,
                CarrierTransferPhases.gate(false, false, false, true));
        assertEquals(CarrierTransferPhases.Gate.PASS,
                CarrierTransferPhases.gate(true, false, true, false));
    }

    @Test
    void manualRepeatedTriggerOnlyFirstWithdraws() {
        Flow flow = new Flow(cell(0.5), null, 1.0);
        assertEquals("SUCCESS", flow.manualWithdraw());
        assertEquals("REFUSE_NOT_EMPTY", flow.manualWithdraw());
        assertEquals(1, flow.commits);
        assertEquals(ContentCell.EMPTY, flow.container);
        assertEquals(0.5, flow.carrier.volume(), 1.0e-9);
    }

    @Test
    void hopperDepositRefusesFullTargetAndRepeatedTriggerOnlyOnce() {
        Flow flow = new Flow(ContentCell.EMPTY, cell(0.5), 1.0);
        assertEquals("SUCCESS", flow.hopperDeposit());
        assertEquals("PASS", flow.hopperDeposit());
        assertEquals(1, flow.commits);

        Flow full = new Flow(cell(0.5), cell(0.5), 1.0);
        assertEquals("container not empty", full.hopperDeposit());
        assertEquals(0, full.commits);
    }

    @Test
    void commitPointRefusesWhenSourceTargetOrRulesChanged() {
        ContentCell stable = cell(0.5);
        assertTrue(ContainerCarrierTransfer.commitSafe(
                stable, stable, ContentCell.EMPTY, ContentCell.EMPTY, 1.0, 1.0));
        assertFalse(ContainerCarrierTransfer.commitSafe(
                stable, cell(0.25), ContentCell.EMPTY, ContentCell.EMPTY, 1.0, 1.0));
        assertFalse(ContainerCarrierTransfer.commitSafe(
                stable, stable, ContentCell.EMPTY, cell(0.25), 1.0, 1.0));
        assertFalse(ContainerCarrierTransfer.commitSafe(
                stable, stable, ContentCell.EMPTY, ContentCell.EMPTY, 1.0, 2.0));
    }

    @Test
    void refusalLeavesZeroMutation() {
        Flow full = new Flow(cell(0.5), cell(0.5), 1.0);
        assertEquals("container not empty", full.hopperDeposit());
        assertEquals(0, full.commits);
        assertEquals(0.5, full.container.volume(), 1.0e-9);
        assertEquals(0.5, full.carrier.volume(), 1.0e-9);

        Flow empty = new Flow(ContentCell.EMPTY, null, 1.0);
        assertEquals("container is empty", empty.manualWithdraw());
        assertEquals(0, empty.commits);
        assertNull(empty.carrier);
    }
}
