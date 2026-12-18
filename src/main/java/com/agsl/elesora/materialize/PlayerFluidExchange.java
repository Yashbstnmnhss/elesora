package com.agsl.elesora.materialize;

import com.mojang.logging.LogUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.Map;
import java.util.HashSet;
import java.util.TreeMap;
import java.util.function.IntFunction;
import java.util.function.Supplier;

public final class PlayerFluidExchange {
    private static final int WINDOW = 32;
    private static final String PREFIX = "elesora_fluid_";

    private PlayerFluidExchange() {}

    private static String key(ServerLevel level) {
        return PREFIX + level.dimension().location();
    }

    private static String key(ServerLevel level, LevelChunk chunk) {
        return key(level) + "@" + chunk.getPos().toLong();
    }

    public record ChunkReceipt(ServerLevel level, LevelChunk chunk, Player player, AttachmentType<CompoundTag> type,
                               int index, ItemStack before) {
        public boolean aligned() {
            if (!persistedValid(player)) {
                return false;
            }
            var book = chunk.getData(type);
            var personal = persisted(player);
            if (!historySlotValid(book, player.getStringUUID())
                    || !historySlotValid(personal, key(level, chunk))) {
                return false;
            }
            var world = book.getCompound(player.getStringUUID());
            var local = personal.getCompound(key(level, chunk));
            return writableBoundary(world) && validBoundary(local) && last(world).equals(last(local));
        }

        public void commit(ItemStack after) {
            var changes = new ListTag();
            recordSlot(level, changes, index, before, after);
            if (changes.isEmpty()) {
                return;
            }
            var book = chunk.getData(type);
            var id = player.getStringUUID();
            var next = append(book.getCompound(id), changes);
            book.put(id, next);
            chunk.setUnsaved(true);
            persisted(player).put(key(level, chunk), next.copy());
        }
    }

    public static ChunkReceipt prepare(ServerLevel level, LevelChunk chunk, Player player,
                                       AttachmentType<CompoundTag> type, ItemStack held) {
        int index;
        if (player.getMainHandItem() == held) {
            index = player.getInventory().selected;
        } else if (player.getOffhandItem() == held) {
            index = Inventory.SLOT_OFFHAND;
        } else {
            return null;
        }
        return new ChunkReceipt(level, chunk, player, type, index, held.copy());
    }

    public static InteractionResult fromBlock(ServerLevel level, LevelChunk chunk, Player player,
                                              AttachmentType<CompoundTag> type, ItemStack held,
                                              Supplier<InteractionResult> operation) {
        if (player == null || player.hasInfiniteMaterials()) {
            return operation.get();
        }
        var receipt = prepare(level, chunk, player, type, held);
        var checkpoint = FluidCheckpoint.get(level);
        if (receipt == null || !receipt.aligned() || !checkpoint.begin()) {
            return InteractionResult.FAIL;
        }
        try {
            var result = operation.get();
            receipt.commit(held);
            return result;
        } finally {
            checkpoint.finish();
        }
    }

    public static boolean reconcileChunk(ServerLevel level, LevelChunk chunk, Player player,
                                         AttachmentType<CompoundTag> type) {
        if (!persistedValid(player)) {
            return false;
        }
        if (!chunk.hasData(type) && !player.getPersistentData().contains(Player.PERSISTED_NBT_TAG)) {
            return true;
        }
        var owner = key(level, chunk);
        if (!chunk.hasData(type) && !player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).contains(owner)) {
            return true;
        }
        if (chunk.hasData(type) && !historySlotValid(chunk.getData(type), player.getStringUUID())) {
            return false;
        }
        var world = chunk.hasData(type) ? chunk.getData(type).getCompound(player.getStringUUID()) : new CompoundTag();
        return reconcile(level, player, owner, world);
    }

    private static CompoundTag persisted(Player player) {
        var data = player.getPersistentData();
        if (!data.contains(Player.PERSISTED_NBT_TAG)) {
            data.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        }
        return data.getCompound(Player.PERSISTED_NBT_TAG);
    }

    private static boolean persistedValid(Player player) {
        var data = player.getPersistentData();
        return !data.contains(Player.PERSISTED_NBT_TAG)
                || data.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND);
    }

    private static CompoundTag slot(ItemStack stack, ServerLevel level) {
        return (CompoundTag) stack.saveOptional(level.registryAccess());
    }

    private static CompoundTag last(CompoundTag history) {
        var entries = history.getList("entries", Tag.TAG_COMPOUND);
        return entries.isEmpty() ? new CompoundTag() : entries.getCompound(entries.size() - 1);
    }

    static boolean historySlotValid(CompoundTag owner, String key) {
        return !owner.contains(key) || owner.contains(key, Tag.TAG_COMPOUND);
    }

    private static boolean validBoundary(CompoundTag history) {
        if (!history.contains("entries")) {
            return history.isEmpty();
        }
        if (!(history.get("entries") instanceof ListTag entries)
                || !entries.isEmpty() && entries.getElementType() != Tag.TAG_COMPOUND) {
            return false;
        }
        if (entries.isEmpty()) {
            return true;
        }
        var boundary = entries.getCompound(entries.size() - 1);
        return boundary.contains("id", Tag.TAG_LONG) && boundary.getLong("id") > 0;
    }

    private static boolean writableBoundary(CompoundTag history) {
        return validBoundary(history) && last(history).getLong("id") < Long.MAX_VALUE;
    }

    static CompoundTag append(CompoundTag history, ListTag changes) {
        if (!validBoundary(history)) {
            throw new IllegalArgumentException("Invalid fluid exchange history");
        }
        var entries = history.getList("entries", Tag.TAG_COMPOUND).copy();
        var row = new CompoundTag();
        row.putLong("id", Math.incrementExact(last(history).getLong("id")));
        row.put("slots", changes);
        if (entries.size() >= WINDOW) {
            entries.remove(0);
        }
        entries.add(row);
        var next = new CompoundTag();
        next.put("entries", entries);
        return next;
    }

    public static InteractionResult execute(ServerLevel level, Player player, InteractionHand hand,
                                            Supplier<InteractionResult> operation) {
        if (player == null || player.hasInfiniteMaterials()) {
            return operation.get();
        }
        if (!persistedValid(player)) {
            return InteractionResult.FAIL;
        }
        var inventory = player.getInventory();
        int held = hand == InteractionHand.MAIN_HAND ? inventory.selected : Inventory.SLOT_OFFHAND;
        int free = inventory.getItem(held).getCount() > 1 ? inventory.getFreeSlot() : -1;
        if (free < 0 && inventory.getItem(held).getCount() > 1) {
            return InteractionResult.FAIL;
        }
        var checkpoint = FluidCheckpoint.get(level);
        String id = player.getStringUUID();
        var history = checkpoint.history(id);
        var personal = persisted(player);
        var local = personal.getCompound(key(level));
        if (!checkpoint.historyValid(id) || !historySlotValid(personal, key(level))
                || !writableBoundary(history) || !validBoundary(local)
                || !last(history).equals(last(local)) || !checkpoint.begin()) {
            return InteractionResult.FAIL;
        }
        try {
            var original = inventory.getItem(held).copy();
            var result = operation.get();
            var changes = new ListTag();
            recordSlot(level, changes, held, original, inventory.getItem(held));
            if (free >= 0) {
                recordSlot(level, changes, free, ItemStack.EMPTY, inventory.getItem(free));
            }
            if (!changes.isEmpty()) {
                var next = append(history, changes);
                checkpoint.record(id, next);
                personal.put(key(level), next.copy());
            }
            return result;
        } finally {
            checkpoint.finish();
        }
    }

    private static void recordSlot(ServerLevel level, ListTag changes, int index, ItemStack before, ItemStack after) {
        if (ItemStack.matches(before, after)) {
            return;
        }
        var change = new CompoundTag();
        change.putInt("slot", index);
        change.put("before", slot(before, level));
        change.put("after", slot(after, level));
        changes.add(change);
    }

    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        for (var level : player.server.getAllLevels()) {
            if (!reconcile(level, player)) {
                LogUtils.getLogger().warn("Fluid inventory mismatch for {} in {}, exchanges suspended",
                        player.getUUID(), level.dimension().location());
            }
        }
    }

    public static boolean reconcile(ServerLevel level, Player player) {
        var checkpoint = FluidCheckpoint.get(level);
        return checkpoint.historyValid(player.getStringUUID())
                && reconcile(level, player, key(level), checkpoint.history(player.getStringUUID()));
    }

    private static boolean reconcile(ServerLevel level, Player player, String owner, CompoundTag world) {
        if (!persistedValid(player)) {
            return false;
        }
        var personal = persisted(player);
        if (!historySlotValid(personal, owner)) {
            return false;
        }
        var local = personal.getCompound(owner);
        if (!validBoundary(world) || !validBoundary(local)) {
            return false;
        }
        if (last(world).equals(last(local))) {
            return true;
        }
        var inventory = player.getInventory();
        var staged = new TreeMap<Integer, CompoundTag>();
        if (!plan(world, local, staged, index -> index == Inventory.SLOT_OFFHAND
                || index >= 0 && index < inventory.items.size() ? slot(inventory.getItem(index), level) : null)) {
            return false;
        }
        Map<Integer, ItemStack> updates = new TreeMap<>();
        for (var entry : staged.entrySet()) {
            var stack = ItemStack.parseOptional(level.registryAccess(), entry.getValue());
            if (!slot(stack, level).equals(entry.getValue())) {
                return false;
            }
            updates.put(entry.getKey(), stack);
        }
        updates.forEach(inventory::setItem);
        inventory.setChanged();
        personal.put(owner, world.copy());
        player.inventoryMenu.broadcastChanges();
        return true;
    }

    static boolean plan(CompoundTag world, CompoundTag local, Map<Integer, CompoundTag> staged,
                        IntFunction<CompoundTag> read) {
        if (!validBoundary(world) || !validBoundary(local)) {
            return false;
        }
        long target = last(world).getLong("id");
        long current = last(local).getLong("id");
        boolean forward = target > current;
        var journal = (forward ? world : local).getList("entries", Tag.TAG_COMPOUND);
        long count = Math.abs(target - current);
        if (target < 0 || current < 0 || count == 0 || count > journal.size()) {
            return false;
        }
        int start = journal.size() - (int) count;
        if (Math.min(current, target) != 0 && (start == 0
                || !journal.getCompound(start - 1).equals(last(forward ? local : world)))) {
            return false;
        }
        var candidate = new TreeMap<>(staged);
        for (int i = 0; i < count; i++) {
            var row = journal.getCompound(forward ? start + i : journal.size() - 1 - i);
            if (!row.contains("id", Tag.TAG_LONG)
                    || row.getLong("id") != (forward ? current + i + 1 : current - i)) {
                return false;
            }
            var slots = row.getList("slots", Tag.TAG_COMPOUND);
            if (slots.isEmpty() || slots.size() > 2) {
                return false;
            }
            var seen = new HashSet<Integer>();
            for (int j = 0; j < slots.size(); j++) {
                var change = slots.getCompound(j);
                int index = change.getInt("slot");
                if (!change.contains("slot", Tag.TAG_INT) || !change.contains("before", Tag.TAG_COMPOUND)
                        || !change.contains("after", Tag.TAG_COMPOUND) || !seen.add(index)) {
                    return false;
                }
                var expected = change.getCompound(forward ? "before" : "after");
                var actual = candidate.containsKey(index) ? candidate.get(index) : read.apply(index);
                if (!expected.equals(actual)) {
                    return false;
                }
                candidate.put(index, change.getCompound(forward ? "after" : "before"));
            }
        }
        staged.clear();
        staged.putAll(candidate);
        return true;
    }
}
