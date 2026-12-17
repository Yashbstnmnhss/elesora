package com.agsl.elesora.rules;

import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.function.Consumer;

public final class RulePublication {
    public record Generation(RulesSnapshot snapshot, ViewSpecs views, RuleSlices slices,
                              List<ResourceLocation> lootWorldTags, List<ResourceLocation> lootEntityTags,
                              List<RuleValidation.Diagnostic> diagnostics,
                              long contentHash, long baseHash) {
    }

    public interface Writer {
        void write(Generation generation);
    }

    private final Object lock = new Object();
    private final Consumer<Generation> onPublished;
    private volatile Generation current;

    public RulePublication(Consumer<Generation> onPublished) {
        this.onPublished = onPublished;
    }

    public Generation current() {
        return current;
    }

    public long contentHash() {
        Generation published = current;
        return published == null ? 0L : published.contentHash();
    }

    public boolean publish(Generation candidate, Writer writer) {
        synchronized (lock) {
            Generation previous = current;
            if (previous != null && previous.contentHash() != candidate.baseHash()) {
                return false;
            }
            try {
                writer.write(candidate);
            } catch (RuntimeException | Error failure) {
                if (previous != null) {
                    writer.write(previous);
                }
                throw failure;
            }
            current = candidate;
            onPublished.accept(candidate);
            return true;
        }
    }
}
