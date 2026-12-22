package com.agsl.elesora.materialize.device;

import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.content.ModBlockEntities;
import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.materialize.gas.engine.GasParcel;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Locale;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.HashMap;

public class PressureGaugeBlockEntity extends GaugeBlockEntity {
    private record Part(String label, double pressure) {}
    private boolean available;
    private boolean present;
    private double gasTemperature;
    private List<Part> parts = List.of();
    private double otherPressure;
    public PressureGaugeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PRESSURE_GAUGE.get(), pos, state);
    }

    @Override
    protected double read(Level level, BlockPos pos) {
        if (level instanceof ServerLevel serverLevel) {
            BlockPos sample = pos.relative(level.getBlockState(pos).getValue(GaugeBlock.FACING));
            available = level.hasChunkAt(sample);
            present = false;
            parts = List.of();
            otherPressure = 0.0;
            if (!available) {
                return 0.0;
            }
            GasGrid grid = FieldManager.state(serverLevel).gasGrid();
            GasGrid.Node node = grid.nodeAt(sample.getX(), sample.getY(), sample.getZ());
            if (node == null) {
                return 0.0;
            }
            present = true;
            gasTemperature = node.temperature();
            var entries = new ArrayList<>(node.parts().entrySet());
            entries.sort(Comparator.<Map.Entry<GasSubstance, GasParcel>>
                    comparingDouble(entry -> -entry.getValue().moles())
                    .thenComparing(entry -> entry.getKey().identity().key())
                    .thenComparing(entry -> entry.getKey().formula())
                    .thenComparingInt(entry -> entry.getKey().color()));
            Map<String, Integer> labelCounts = new HashMap<>();
            for (var entry : entries) {
                GasSubstance species = entry.getKey();
                labelCounts.merge(species.synthetic() ? "" : species.formula(), 1, Integer::sum);
            }
            Map<String, Integer> ordinals = new HashMap<>();
            List<Part> displayed = new ArrayList<>();
            for (var entry : entries) {
                GasSubstance species = entry.getKey();
                double pressure = grid.partialPressureAt(sample.getX(), sample.getY(), sample.getZ(), species);
                if (displayed.size() >= 3) {
                    otherPressure += pressure;
                    continue;
                }
                String formula = species.synthetic() ? "" : species.formula();
                String label = formula.isBlank() ? "?" : formula;
                if (labelCounts.getOrDefault(formula, 0) > 1) {
                    label += " · " + ordinals.merge(formula, 1, Integer::sum);
                }
                displayed.add(new Part(label, pressure));
            }
            parts = List.copyOf(displayed);
            return grid.pressureOf(node);
        }
        return 0.0;
    }

    @Override
    protected double min() {
        return 0.0;
    }

    @Override
    protected double max() {
        return 0.1;
    }

    @Override
    public Component describe() {
        return Component.translatable("elesora.gauge.describe.pressure",
                String.format(Locale.ROOT, "%.2f", reading), tierText());
    }

    @Override
    public Component label() {
        return Component.translatable("elesora.gauge.pressure");
    }

    @Override
    public Component value() {
        return available ? Component.translatable("elesora.gauge.value",
                String.format(Locale.ROOT, "%.4g", reading))
                : Component.translatable("elesora.gauge.unavailable");
    }

    @Override
    public List<Component> details() {
        if (!available) {
            return List.of();
        }
        if (!present) {
            return List.of(Component.translatable("elesora.gauge.gas.empty"));
        }
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("elesora.gauge.gas.temperature",
                String.format(Locale.ROOT, "%.1f", gasTemperature)));
        for (Part part : parts) {
            lines.add(Component.translatable("elesora.gauge.gas.part", part.label(),
                    String.format(Locale.ROOT, "%.4g", part.pressure())));
        }
        if (otherPressure > 0.0) {
            lines.add(Component.translatable("elesora.gauge.gas.other",
                    String.format(Locale.ROOT, "%.4g", otherPressure)));
        }
        return List.copyOf(lines);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putBoolean("gas_available", available);
        tag.putBoolean("gas_present", present);
        tag.putDouble("gas_temperature", gasTemperature);
        tag.putDouble("gas_other", otherPressure);
        ListTag list = new ListTag();
        for (Part part : parts) {
            CompoundTag entry = new CompoundTag();
            entry.putString("label", part.label());
            entry.putDouble("pressure", part.pressure());
            list.add(entry);
        }
        tag.put("gas_parts", list);
        return tag;
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        available = tag.getBoolean("gas_available");
        present = tag.getBoolean("gas_present");
        gasTemperature = tag.getDouble("gas_temperature");
        otherPressure = tag.getDouble("gas_other");
        ListTag list = tag.getList("gas_parts", Tag.TAG_COMPOUND);
        List<Part> values = new ArrayList<>();
        for (int i = 0; i < Math.min(3, list.size()); i++) {
            CompoundTag entry = list.getCompound(i);
            values.add(new Part(entry.getString("label"), entry.getDouble("pressure")));
        }
        parts = List.copyOf(values);
    }

    @Override
    public String icon() {
        return "pressure";
    }
}
