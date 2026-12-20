package com.agsl.elesora.materialize.transaction;

import net.minecraft.nbt.CompoundTag;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

public final class InventoryTransactionCoordinator {
    private final InventoryTransactionJournal journal;
    private final InventoryIsolation isolation = new InventoryIsolation();
    private boolean failed;

    public InventoryTransactionCoordinator(Path file) {
        journal = new InventoryTransactionJournal(file);
        if (!journal.available()) {
            failed = true;
            return;
        }
        journal.pending().ifPresent(pending -> {
            if (!isolation.acquire(pending.id(), pending.changes())) {
                failed = true;
            }
        });
    }

    public synchronized boolean available() {
        return !failed && journal.available();
    }

    public synchronized boolean hasPending() {
        return !available() || journal.pending().isPresent();
    }

    public synchronized boolean locked(InventoryRecovery.Owner owner) {
        return owner == null || !available() || isolation.locked(owner);
    }

    public synchronized boolean prepare(UUID id, List<InventoryRecovery.Change> changes) {
        if (!available() || journal.pending().isPresent() || !isolation.acquire(id, changes)) {
            return false;
        }
        if (!journal.prepare(id, changes)) {
            failed = true;
            return false;
        }
        return true;
    }

    public synchronized boolean decide(UUID id, InventoryRecovery.Decision decision) {
        if (!available() || !journal.decide(id, decision)) {
            if (!journal.available()) {
                failed = true;
            }
            return false;
        }
        return true;
    }

    public synchronized Optional<InventoryRecovery.Plan> recovery(
            Function<InventoryRecovery.Slot, Optional<CompoundTag>> read) {
        if (!available()) {
            return Optional.empty();
        }
        var pending = journal.pending();
        if (pending.isEmpty() || pending.get().decision().isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(InventoryRecovery.plan(pending.get().changes(), pending.get().decision().get(), read));
    }
}
