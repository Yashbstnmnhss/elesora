package com.agsl.elesora.binding;

import java.util.concurrent.atomic.AtomicLong;

public final class ContinuityHolder {
    private static volatile ContinuityRules rules = ContinuityRules.DEFAULT;
    private static final AtomicLong REVISION = new AtomicLong();

    private ContinuityHolder() {
    }

    public static ContinuityRules get() {
        return rules;
    }

    public static void set(ContinuityRules value) {
        rules = value == null ? ContinuityRules.DEFAULT : value;
        REVISION.incrementAndGet();
    }

    public static long revision() {
        return REVISION.get();
    }
}
