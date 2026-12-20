package com.agsl.elesora.materialize;

import com.agsl.elesora.binding.IngredientInventory;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import com.agsl.elesora.content.ElesoraComponents;

import java.util.Optional;

public final class PlayerIngestion {
    private static final String KEY = "elesora_ingestion";
    private static final int MAX_ENTRIES = 1024;

    private PlayerIngestion() {
    }

    public static Optional<IngredientInventory> consumed(IngredientInventory food, ItemStack remainder) {
        if (food == null || remainder == null) {
            return Optional.empty();
        }
        if (remainder.isEmpty()) {
            return Optional.of(food);
        }
        IngredientInventory returned = remainder.get(ElesoraComponents.INGREDIENT_INVENTORY.get());
        if (returned == null || remainder.has(ElesoraComponents.COMPOSITION.get())
                || remainder.has(ElesoraComponents.CONTENT_CELL.get())
                || remainder.has(ElesoraComponents.FINISH_ASSEMBLY.get())
                || remainder.has(ElesoraComponents.HEAT.get())
                || remainder.has(ElesoraComponents.STRUCTURE.get())) {
            return Optional.empty();
        }
        try {
            var parts = IngredientInventory.partition(food, returned, remainder.getCount(), 1);
            return parts.isEmpty() ? Optional.empty()
                    : Optional.of(new IngredientInventory(food.basisFingerprint(), parts));
        } catch (ArithmeticException | IllegalArgumentException error) {
            return Optional.empty();
        }
    }

    public static Optional<Plan> prepare(ServerPlayer player, IngredientInventory inventory) {
        if (player == null || inventory == null) {
            return Optional.empty();
        }
        var encoded = IngredientInventory.CODEC.encodeStart(NbtOps.INSTANCE, inventory).result().orElse(null);
        if (!(encoded instanceof CompoundTag item)) {
            return Optional.empty();
        }
        CompoundTag persistent = player.getPersistentData();
        if (persistent.contains(Player.PERSISTED_NBT_TAG)
                && !persistent.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND)) {
            return Optional.empty();
        }
        CompoundTag owner = persistent.getCompound(Player.PERSISTED_NBT_TAG);
        if (owner.contains(KEY) && !owner.contains(KEY, Tag.TAG_COMPOUND)) {
            return Optional.empty();
        }
        CompoundTag before = owner.contains(KEY) ? owner.getCompound(KEY).copy() : null;
        CompoundTag after = before == null ? new CompoundTag() : before.copy();
        ListTag entries;
        if (before == null) {
            after.putInt("version", 1);
            entries = new ListTag();
        } else if (after.contains("version", Tag.TAG_INT) && after.getInt("version") == 1
                && after.get("entries") instanceof ListTag list
                && (list.isEmpty() || list.getElementType() == Tag.TAG_COMPOUND) && list.size() <= MAX_ENTRIES) {
            entries = list;
        } else {
            return Optional.empty();
        }
        CompoundTag matched = null;
        for (int i = 0; i < entries.size(); i++) {
            CompoundTag entry = entries.getCompound(i);
            if (!entry.contains("inventory", Tag.TAG_COMPOUND) || !entry.contains("count", Tag.TAG_LONG)
                    || entry.getLong("count") <= 0) {
                return Optional.empty();
            }
            if (entry.getCompound("inventory").equals(item)) {
                matched = entry;
            }
        }
        if (matched == null) {
            if (entries.size() >= MAX_ENTRIES) {
                return Optional.empty();
            }
            matched = new CompoundTag();
            matched.put("inventory", item.copy());
            matched.putLong("count", 1);
            entries.add(matched);
        } else {
            long count = matched.getLong("count");
            if (count == Long.MAX_VALUE) {
                return Optional.empty();
            }
            matched.putLong("count", count + 1);
        }
        after.put("entries", entries);
        return Optional.of(new Plan(player, before, after));
    }

    public record Plan(ServerPlayer player, CompoundTag before, CompoundTag after) {
        public Plan {
            before = before == null ? null : before.copy();
            after = after.copy();
        }

        public boolean commit() {
            CompoundTag persistent = player.getPersistentData();
            if (persistent.contains(Player.PERSISTED_NBT_TAG)
                    && !persistent.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND)) {
                return false;
            }
            CompoundTag owner = persistent.getCompound(Player.PERSISTED_NBT_TAG);
            if (before == null ? owner.contains(KEY) : !owner.contains(KEY, Tag.TAG_COMPOUND)
                    || !before.equals(owner.getCompound(KEY))) {
                return false;
            }
            if (!persistent.contains(Player.PERSISTED_NBT_TAG)) {
                persistent.put(Player.PERSISTED_NBT_TAG, owner);
            }
            owner.put(KEY, after.copy());
            return true;
        }
    }
}
