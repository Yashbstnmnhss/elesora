package com.agsl.elesora.materialize.form;

import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.materialize.liquid.HeatCapacity;
import com.agsl.elesora.materialize.liquid.HeatRules;
import com.agsl.elesora.materialize.liquid.HeatLedger;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

import java.util.List;

public final class FormHeat {
    private static final double EPSILON = 1.0e-2;

    private FormHeat() {
    }

    public static double ambient() {
        return HeatRules.Holder.get().standard();
    }

    public static double clamp(double temperature) {
        return HeatRules.Holder.get().clamp(temperature);
    }

    public static double quantization() {
        return 0.1;
    }

    public static boolean active(double temperature, double ambient) {
        return temperature > ambient + EPSILON;
    }

    public static Double temperatureOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        HeatData data = stack.get(ElesoraComponents.HEAT.get());
        return data == null ? null : data.temperature();
    }

    public static void apply(ItemStack stack, double temperature, double ambient) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        if (!active(temperature, ambient)) {
            stack.remove(ElesoraComponents.HEAT.get());
            return;
        }
        double step = quantization();
        double units = 1.0 / step;
        double quantized = clamp(Math.round(temperature * units) / units);
        if (!active(quantized, ambient)) {
            stack.remove(ElesoraComponents.HEAT.get());
            return;
        }
        stack.set(ElesoraComponents.HEAT.get(), new HeatData(quantized));
    }

    public static void clear(ItemStack stack) {
        if (stack != null && !stack.isEmpty()) {
            stack.remove(ElesoraComponents.HEAT.get());
        }
    }

    public static HeatData merge(List<HeatData> samples, List<Integer> weights) {
        if (samples == null || weights == null || samples.size() != weights.size()) {
            return null;
        }
        double ambient = ambient();
        boolean heated = false;
        double weighted = 0.0;
        double total = 0.0;
        for (int index = 0; index < samples.size(); index++) {
            int weight = weights.get(index);
            if (weight <= 0) {
                continue;
            }
            HeatData sample = samples.get(index);
            if (sample != null) {
                heated = true;
            }
            weighted += (sample == null ? ambient : sample.temperature()) * weight;
            total += weight;
        }
        if (!heated || total <= 0.0) {
            return null;
        }
        return new HeatData(clamp(weighted / total));
    }

    public static double capacity(ElementTable table, FormBlockEntity entity) {
        if (table == null || entity == null || entity.composition().empty()) {
            return 0.0;
        }
        return HeatCapacity.of(table, entity.composition().counts(), "solid");
    }

    public static double exchange(ServerLevel level, ElementTable table,
                                  FormBlockEntity entity, double newTemperature) {
        if (level == null || entity == null) {
            return 0.0;
        }
        double capacity = capacity(table, entity);
        double before = capacity * entity.temperature();
        entity.setTemperature(newTemperature);
        double after = capacity * entity.temperature();
        double delta = after - before;
        HeatLedger.addEnvironment(level, -delta);
        return delta;
    }
}
