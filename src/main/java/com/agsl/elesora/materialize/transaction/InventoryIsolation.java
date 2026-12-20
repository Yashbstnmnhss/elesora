package com.agsl.elesora.materialize.transaction;

import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class InventoryIsolation {
    private static final int MAX_CHANGES = 128;

    private record Key(InventoryRecovery.Kind kind, ResourceLocation dimension, UUID entity, long position) {
        private static Key of(InventoryRecovery.Owner owner) {
            return owner.kind() == InventoryRecovery.Kind.BLOCK
                    ? new Key(owner.kind(), owner.dimension(), null, owner.position())
                    : new Key(owner.kind(), null, owner.id(), 0);
        }
    }

    private final Map<Key, UUID> owners = new HashMap<>();
    private final Map<UUID, Set<Key>> transactions = new HashMap<>();

    public synchronized boolean acquire(UUID transaction, List<InventoryRecovery.Change> changes) {
        if (transaction == null || !InventoryRecovery.validChanges(changes) || changes.size() > MAX_CHANGES
                || transactions.containsKey(transaction)) {
            return false;
        }
        Set<Key> keys = new HashSet<>();
        for (var change : changes) {
            if (change == null) {
                return false;
            }
            keys.add(Key.of(change.slot().owner()));
        }
        if (keys.stream().anyMatch(owners::containsKey)) {
            return false;
        }
        Set<Key> held = Set.copyOf(keys);
        held.forEach(key -> owners.put(key, transaction));
        transactions.put(transaction, held);
        return true;
    }

    public synchronized boolean locked(InventoryRecovery.Owner owner) {
        return owner != null && owners.containsKey(Key.of(owner));
    }

    public synchronized boolean release(UUID transaction) {
        Set<Key> held = transactions.get(transaction);
        if (held == null || held.stream().anyMatch(key -> !transaction.equals(owners.get(key)))) {
            return false;
        }
        held.forEach(owners::remove);
        transactions.remove(transaction);
        return true;
    }
}
