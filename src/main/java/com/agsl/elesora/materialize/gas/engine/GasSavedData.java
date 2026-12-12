package com.agsl.elesora.materialize.gas.engine;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import com.agsl.elesora.substance.compound.ElementCount;
import org.jetbrains.annotations.NotNull;

public final class GasSavedData extends SavedData {
    private static final String NAME = "elesora_gas";
    private static final String NODES = "nodes";

    private List<GasGrid.Node> nodes = List.of();

    public GasSavedData() {
    }

    public static GasSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(GasSavedData::new, GasSavedData::load),
                NAME);
    }

    public static GasSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        GasSavedData data = new GasSavedData();
        ListTag list = tag.getList(NODES, Tag.TAG_COMPOUND);
        List<GasGrid.Node> nodes = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            Map<GasSubstance, GasParcel> parts = new LinkedHashMap<>();
            ListTag partList = entry.getList("parts", Tag.TAG_COMPOUND);
            for (int p = 0; p < partList.size(); p++) {
                CompoundTag part = partList.getCompound(p);
                List<ElementCount> counts = new ArrayList<>();
                ListTag countList = part.getList("counts", Tag.TAG_COMPOUND);
                for (int c = 0; c < countList.size(); c++) {
                    CompoundTag count = countList.getCompound(c);
                    counts.add(new ElementCount(count.getInt("element"), count.getInt("count")));
                }
                GasSubstance substance = new GasSubstance(List.copyOf(counts),
                        part.getString("formula"), part.getInt("color"),
                        part.getDouble("density"));
                parts.put(substance, new GasParcel(part.getDouble("moles"),
                        part.getDouble("volume")));
            }
            if (parts.isEmpty()) {
                GasSubstance substance = GasSubstance.synthetic(entry.getInt("color"),
                        entry.getDouble("density"));
                parts.put(substance, new GasParcel(entry.getDouble("amount"), 1.0));
            }
            nodes.add(new GasGrid.Node(entry.getInt("x"), entry.getInt("y"), entry.getInt("z"),
                    entry.getDouble("amount"), entry.getDouble("temperature"),
                    entry.getInt("color"), entry.getDouble("density"), Map.copyOf(parts)));
        }
        data.nodes = List.copyOf(nodes);
        return data;
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        ListTag list = new ListTag();
        for (GasGrid.Node node : nodes) {
            CompoundTag entry = new CompoundTag();
            entry.putInt("x", node.x());
            entry.putInt("y", node.y());
            entry.putInt("z", node.z());
            entry.putDouble("amount", node.amount());
            entry.putDouble("temperature", node.temperature());
            entry.putInt("color", node.color());
            entry.putDouble("density", node.density());
            ListTag parts = new ListTag();
            for (Map.Entry<GasSubstance, GasParcel> part : node.parts().entrySet()) {
                CompoundTag partTag = new CompoundTag();
                partTag.putDouble("moles", part.getValue().moles());
                partTag.putDouble("volume", part.getValue().volume());
                GasSubstance substance = part.getKey();
                partTag.putString("formula", substance.formula());
                partTag.putInt("color", substance.color());
                partTag.putDouble("density", substance.density());
                ListTag counts = new ListTag();
                for (ElementCount count : substance.counts()) {
                    CompoundTag countTag = new CompoundTag();
                    countTag.putInt("element", count.elementIndex());
                    countTag.putInt("count", count.count());
                    counts.add(countTag);
                }
                partTag.put("counts", counts);
                parts.add(partTag);
            }
            entry.put("parts", parts);
            list.add(entry);
        }
        tag.put(NODES, list);
        return tag;
    }

    public void applyTo(GasGrid grid) {
        grid.load(nodes);
    }

    public void capture(GasGrid grid) {
        nodes = grid.nodes();
        setDirty();
    }

    public int size() {
        return nodes.size();
    }
}
