package com.agsl.elesora.container;

import java.util.function.Supplier;

public final class CarrierTransferPhases {
    private static final double EPS = 1.0e-9;

    public enum Gate {
        PASS, DEPOSIT, WITHDRAW, REFUSE_NOT_EMPTY
    }

    public record DepositPlan(String refusal, double amount) {
        public boolean accepted() {
            return refusal == null;
        }
    }

    public record WithdrawPlan(String refusal, double amount) {
        public boolean accepted() {
            return refusal == null;
        }
    }

    private CarrierTransferPhases() {
    }

    public static final class Guard {
        private boolean active;

        public boolean active() {
            return active;
        }

        public <T> T run(Supplier<T> operation, T refused) {
            if (active) {
                return refused;
            }
            active = true;
            try {
                return operation.get();
            } finally {
                active = false;
            }
        }
    }

    public static Gate gate(boolean stackEmpty, boolean carried, boolean compatible,
                            boolean hasContent) {
        if (stackEmpty) {
            return Gate.PASS;
        }
        if (carried) {
            return Gate.DEPOSIT;
        }
        if (!compatible) {
            return Gate.PASS;
        }
        if (hasContent) {
            return Gate.REFUSE_NOT_EMPTY;
        }
        return Gate.WITHDRAW;
    }

    public static DepositPlan planDeposit(boolean containerEmpty, double capacity,
                                          double offered) {
        if (!containerEmpty) {
            return new DepositPlan("container not empty", offered);
        }
        if (capacity <= 0.0) {
            return new DepositPlan("container has no capacity", offered);
        }
        if (offered > capacity + EPS) {
            return new DepositPlan("cell exceeds container capacity", offered);
        }
        return new DepositPlan(null, offered);
    }

    public static WithdrawPlan planWithdraw(double capacity, boolean storedEmpty,
                                            double available) {
        if (capacity <= 0.0) {
            return new WithdrawPlan("container has no capacity", 0.0);
        }
        if (storedEmpty) {
            return new WithdrawPlan("container is empty", 0.0);
        }
        return new WithdrawPlan(null, available);
    }
}
