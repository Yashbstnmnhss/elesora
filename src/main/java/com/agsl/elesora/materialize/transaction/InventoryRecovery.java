package com.agsl.elesora.materialize.transaction;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;

public final class InventoryRecovery {
    private static final int MAX_MEMBERS = 128;
    private static final int MAX_SLOT = 4095;

    public enum Kind {
        PLAYER, BLOCK, ENTITY
    }

    public enum Decision {
        COMMIT, ABORT
    }

    public enum Status {
        READY, INVALID, MISSING, CONFLICT, BUDGET
    }

    public record Owner(Kind kind, ResourceLocation dimension, UUID id, long position)
            implements Comparable<Owner> {
        public Owner {
            if (kind == null || id == null || kind == Kind.PLAYER && (dimension != null || position != 0)
                    || kind == Kind.ENTITY && (dimension == null || position != 0)
                    || kind == Kind.BLOCK && dimension == null) {
                throw new IllegalArgumentException("Invalid transaction owner");
            }
        }

        @Override
        public int compareTo(Owner other) {
            int order = kind.compareTo(other.kind);
            if (order == 0 && dimension != null) {
                order = dimension.compareTo(other.dimension);
            }
            if (order == 0) {
                order = id.compareTo(other.id);
            }
            return order != 0 ? order : Long.compare(position, other.position);
        }
    }

    public record Slot(Owner owner, int index) implements Comparable<Slot> {
        public Slot {
            if (owner == null || index < 0 || index > MAX_SLOT) {
                throw new IllegalArgumentException("Invalid transaction slot");
            }
        }

        @Override
        public int compareTo(Slot other) {
            int order = owner.compareTo(other.owner);
            return order != 0 ? order : Integer.compare(index, other.index);
        }
    }

    public record Change(Slot slot, CompoundTag before, CompoundTag after) {
        public Change {
            if (slot == null || before == null || after == null || before.equals(after)) {
                throw new IllegalArgumentException("Invalid transaction change");
            }
            before = before.copy();
            after = after.copy();
        }

        @Override
        public CompoundTag before() {
            return before.copy();
        }

        @Override
        public CompoundTag after() {
            return after.copy();
        }
    }

    public record Plan(Status status, Map<Slot, CompoundTag> updates, List<Slot> unavailable) {
        public Plan {
            Map<Slot, CompoundTag> copy = new LinkedHashMap<>();
            updates.forEach((slot, tag) -> copy.put(slot, tag.copy()));
            updates = Collections.unmodifiableMap(copy);
            unavailable = List.copyOf(unavailable);
        }

        @Override
        public Map<Slot, CompoundTag> updates() {
            Map<Slot, CompoundTag> copy = new LinkedHashMap<>();
            updates.forEach((slot, tag) -> copy.put(slot, tag.copy()));
            return Collections.unmodifiableMap(copy);
        }
    }

    private InventoryRecovery() {
    }

    private record PhysicalOwner(Kind kind, ResourceLocation dimension, UUID id, long position) {
        private static PhysicalOwner of(Owner owner) {
            return owner.kind() == Kind.BLOCK
                    ? new PhysicalOwner(owner.kind(), owner.dimension(), null, owner.position())
                    : new PhysicalOwner(owner.kind(), null, owner.id(), 0);
        }
    }

    public static boolean validChanges(List<Change> changes) {
        if (changes == null || changes.isEmpty() || changes.size() > MAX_MEMBERS) {
            return false;
        }
        Map<Slot, Change> slots = new TreeMap<>();
        Map<PhysicalOwner, Owner> physical = new HashMap<>();
        for (Change change : changes) {
            if (change == null || slots.put(change.slot(), change) != null) {
                return false;
            }
            Owner owner = change.slot().owner();
            Owner previous = physical.putIfAbsent(PhysicalOwner.of(owner), owner);
            if (previous != null && !previous.equals(owner)) {
                return false;
            }
        }
        return true;
    }

    public static Plan plan(List<Change> changes, Decision decision,
                            Function<Slot, Optional<CompoundTag>> read) {
        if (changes == null || changes.isEmpty() || decision == null || read == null) {
            return failed(Status.INVALID, List.of());
        }
        if (changes.size() > MAX_MEMBERS) {
            return failed(Status.BUDGET, List.of());
        }
        if (!validChanges(changes)) {
            return failed(Status.INVALID, List.of());
        }
        TreeMap<Slot, Change> ordered = new TreeMap<>();
        for (Change change : changes) {
            if (change == null || ordered.put(change.slot(), change) != null) {
                return failed(Status.INVALID, List.of());
            }
        }
        Map<Slot, CompoundTag> updates = new LinkedHashMap<>();
        List<Slot> missing = new ArrayList<>();
        List<Slot> conflicts = new ArrayList<>();
        for (var entry : ordered.entrySet()) {
            Optional<CompoundTag> current = read.apply(entry.getKey());
            if (current == null || current.isEmpty()) {
                missing.add(entry.getKey());
                continue;
            }
            Change change = entry.getValue();
            CompoundTag target = decision == Decision.COMMIT ? change.after : change.before;
            CompoundTag alternative = decision == Decision.COMMIT ? change.before : change.after;
            if (target.equals(current.get())) {
                continue;
            }
            if (!alternative.equals(current.get())) {
                conflicts.add(entry.getKey());
                continue;
            }
            updates.put(entry.getKey(), target);
        }
        if (!conflicts.isEmpty()) {
            return failed(Status.CONFLICT, conflicts);
        }
        if (!missing.isEmpty()) {
            return failed(Status.MISSING, missing);
        }
        return new Plan(Status.READY, updates, List.of());
    }

    private static Plan failed(Status status, List<Slot> slots) {
        return new Plan(status, Map.of(), slots);
    }
}
