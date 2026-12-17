package com.agsl.elesora.binding.compile;

import java.util.function.Consumer;

public final class BindingCompile {
    private static int depth;

    private BindingCompile() {
    }

    public static void begin() {
        depth++;
    }

    public static void end() {
        if (depth > 0) {
            depth--;
        }
    }

    public static boolean active() {
        return depth > 0;
    }

    public static void scoped(Consumer<Scope> action) {
        try (Scope scope = new Scope()) {
            action.accept(scope);
        }
    }

    public static final class Scope implements AutoCloseable {
        private boolean closed;

        private Scope() {
            begin();
        }

        @Override
        public void close() {
            if (!closed) {
                closed = true;
                end();
            }
        }
    }
}
