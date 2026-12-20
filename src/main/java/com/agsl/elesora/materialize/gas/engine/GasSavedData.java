package com.agsl.elesora.materialize.gas.engine;

import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.materialize.FluidCheckpoint;
import com.agsl.elesora.materialize.FluidPart;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class GasSavedData extends FluidPart {

    private static final String NODES = "nodes";

    private List<GasGrid.Node> nodes = List.of();
    private GasGrid live;

    public void bind(GasGrid grid) {
        applyTo(grid);
        live = grid;
    }

    public boolean needsSnapshot() {
        return live != null && (live.inventorySize() != 0 || !nodes.isEmpty());
    }

    public GasSavedData() {
    }

    public static GasSavedData get(ServerLevel level) {
        return FluidCheckpoint.get(level).gas();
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
                GasSubstance substance = new GasSubstance(SpeciesIdentity.read(part),
                        part.getString("formula"), part.getInt("color"),
                        part.getDouble("density"));
                double moles = part.getDouble("moles");
                if (part.contains("ionized") && !part.contains("ionized", Tag.TAG_DOUBLE)
                        || part.contains("ionization_energy") && !part.contains("ionization_energy", Tag.TAG_DOUBLE)
                        || part.contains("ionized") != part.contains("ionization_energy")) {
                    throw new IllegalArgumentException("Invalid gas ionization fields");
                }
                double ionized = part.contains("ionized", Tag.TAG_DOUBLE) ? part.getDouble("ionized") : 0.0;
                double energy = part.contains("ionization_energy", Tag.TAG_DOUBLE)
                        ? part.getDouble("ionization_energy") : 0.0;
                if (!Double.isFinite(ionized) || !Double.isFinite(energy) || ionized < 0.0
                        || ionized > moles || energy < 0.0 || (ionized == 0.0) != (energy == 0.0)) {
                    throw new IllegalArgumentException("Invalid gas ionization state");
                }
                parts.merge(substance, new GasParcel(moles, part.getDouble("volume"), ionized, energy), GasParcel::merge);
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
        if (live != null) {
            nodes = live.inventory();
        }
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
                partTag.putDouble("ionized", part.getValue().ionizedMoles());
                partTag.putDouble("ionization_energy", part.getValue().ionizationEnergy());
                GasSubstance substance = part.getKey();
                partTag.putString("formula", substance.formula());
                partTag.putInt("color", substance.color());
                partTag.putDouble("density", substance.density());
                substance.identity().write(partTag);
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
        nodes = grid.inventory();
        setDirty();
    }

    public int size() {
        return nodes.size();
    }
}
