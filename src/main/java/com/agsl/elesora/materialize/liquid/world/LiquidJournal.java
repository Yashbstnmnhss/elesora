package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.materialize.liquid.core.FluidContent;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class LiquidJournal {
    private LiquidJournal() {
    }

    public record Change(BlockPos pos, FluidContent before, FluidContent after) {
        public Change {
            if (pos == null) {
                throw new IllegalArgumentException("Journal change position is required");
            }
            before = before == null ? FluidContent.EMPTY : before;
            after = after == null ? FluidContent.EMPTY : after;
        }
    }

    public record Transaction(long id, List<Change> changes) {
        public Transaction {
            if (id <= 0L) {
                throw new IllegalArgumentException("Journal transaction id must be positive");
            }
            changes = List.copyOf(changes == null ? List.of() : changes);
        }
    }

    public static Transaction capture(long id, Map<BlockPos, FluidContent> before,
                                      Map<BlockPos, FluidContent> after) {
        TreeMap<BlockPos, FluidContent> oldValues = new TreeMap<>();
        TreeMap<BlockPos, FluidContent> newValues = new TreeMap<>();
        if (before != null) {
            oldValues.putAll(before);
        }
        if (after != null) {
            newValues.putAll(after);
        }
        TreeMap<BlockPos, Change> changes = new TreeMap<>();
        for (Map.Entry<BlockPos, FluidContent> entry : oldValues.entrySet()) {
            FluidContent next = newValues.getOrDefault(entry.getKey(), FluidContent.EMPTY);
            if (!entry.getValue().equals(next)) {
                changes.put(entry.getKey(), new Change(entry.getKey(), entry.getValue(), next));
            }
        }
        for (Map.Entry<BlockPos, FluidContent> entry : newValues.entrySet()) {
            if (!oldValues.containsKey(entry.getKey())) {
                changes.put(entry.getKey(), new Change(entry.getKey(), FluidContent.EMPTY, entry.getValue()));
            }
        }
        return new Transaction(id, List.copyOf(changes.values()));
    }

    public static CompoundTag write(Transaction transaction) {
        CompoundTag tag = new CompoundTag();
        tag.putLong("id", transaction.id());
        ListTag list = new ListTag();
        for (Change change : sorted(transaction.changes())) {
            CompoundTag entry = new CompoundTag();
            entry.putLong("pos", change.pos().asLong());
            entry.put("before", FluidContentTag.write(change.before()));
            entry.put("after", FluidContentTag.write(change.after()));
            list.add(entry);
        }
        tag.put("changes", list);
        return tag;
    }

    public static Transaction read(CompoundTag tag) {
        if (tag == null) {
            throw new IllegalArgumentException("Journal tag is required");
        }
        long id = tag.getLong("id");
        List<Change> changes = new ArrayList<>();
        ListTag list = tag.getList("changes", Tag.TAG_COMPOUND);
        for (int index = 0; index < list.size(); index++) {
            CompoundTag entry = list.getCompound(index);
            changes.add(new Change(BlockPos.of(entry.getLong("pos")),
                    FluidContentTag.read(entry.getCompound("before")),
                    FluidContentTag.read(entry.getCompound("after"))));
        }
        return new Transaction(id, changes);
    }

    static List<Change> sorted(List<Change> changes) {
        List<Change> sorted = new ArrayList<>(changes == null ? List.of() : changes);
        sorted.sort(Comparator.comparing(Change::pos));
        return List.copyOf(sorted);
    }
}
