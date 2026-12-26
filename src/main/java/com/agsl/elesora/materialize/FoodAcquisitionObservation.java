package com.agsl.elesora.materialize;

import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.binding.query.BindingSavedData;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import java.util.*;

/**
 * Bounded record of real native consumption of an observed food source, not
 * chemical uptake.
 */
public final class FoodAcquisitionObservation {
    private FoodAcquisitionObservation() {
    }

    private static final String KEY = "elesora_food_acquisition";

    public static List<String> sources(ItemStack stack, long fingerprint) {
        var result = new TreeSet<String>();
        var direct = stack.get(ElesoraComponents.BIOLOGICAL_ACQUISITION.get());
        if (direct != null)
            result.add((direct.worldIdentity() == fingerprint ? "current:" : "historical:") + direct.observation());
        var witness = stack.get(ElesoraComponents.CRAFTING_WITNESS.get());
        if (witness != null && witness.output().equals(BuiltInRegistries.ITEM.getKey(stack.getItem()))) {
            for (var ref : witness.inputs())
                for (var entry : ref.observations())
                    if (entry.key().equals("biological_acquisition")
                            || entry.key().equals("upstream_biological_acquisition")
                            || entry.key().equals("historical_biological_acquisition"))
                        result.add((witness.worldIdentity() == fingerprint
                                && !entry.key().equals("historical_biological_acquisition") ? "current:"
                                        : "historical:")
                                + entry.value());
        }
        if (result.size() > 32) {
            var limited = new ArrayList<>(result.stream().limit(31).toList());
            limited.add("source_list_truncated:true");
            return List.copyOf(limited);
        }
        return List.copyOf(result);
    }

    public static void record(ServerPlayer player, ItemStack consumed) {
        var saved = BindingSavedData.get(player.serverLevel().getServer().overworld());
        if (!saved.hasSnapshot())
            return;
        var sources = sources(consumed, saved.witnessFingerprint());
        if (sources.isEmpty())
            return;
        var persistent = player.getPersistentData();
        if (persistent.contains(Player.PERSISTED_NBT_TAG)
                && !persistent.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND))
            return;
        var owner = persistent.getCompound(Player.PERSISTED_NBT_TAG);
        if (owner.contains(KEY) && !owner.contains(KEY, Tag.TAG_LIST))
            return;
        var records = owner.getList(KEY, Tag.TAG_COMPOUND).copy();
        var row = new CompoundTag();
        row.putString("item", BuiltInRegistries.ITEM.getKey(consumed.getItem()).toString());
        row.putInt("count", 1);
        row.putString("quantity", "UNMEASURED");
        row.putLong("binding", saved.witnessFingerprint());
        var list = new ListTag();
        sources.forEach(source -> list.add(StringTag.valueOf(source)));
        row.put("sources", list);
        if (records.size() >= 64)
            records.remove(0);
        records.add(row);
        owner.put(KEY, records);
        persistent.put(Player.PERSISTED_NBT_TAG, owner);
    }

    public static Optional<CompoundTag> latest(Player player) {
        var records = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getList(KEY, Tag.TAG_COMPOUND);
        return records.isEmpty() ? Optional.empty() : Optional.of(records.getCompound(records.size() - 1).copy());
    }
}
