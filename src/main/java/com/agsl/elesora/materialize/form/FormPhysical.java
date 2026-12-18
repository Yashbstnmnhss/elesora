package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.VolumeModel;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.substance.compound.CompoundMetrics;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

public final class FormPhysical {
    private FormPhysical() {
    }

    public static ResourceLocation itemId(ResourceLocation form) {
        if (form == null) {
            return null;
        }
        return ResourceLocation.fromNamespaceAndPath(form.getNamespace(), "form_" + form.getPath());
    }

    public static double volume(ResourceLocation form) {
        ResourceLocation id = itemId(form);
        return id == null ? 0.0 : VolumeModel.volumeOf(id);
    }

    public static double volume(ItemStack stack) {
        FormMaterializer.Materialized materialized = FormMaterializer.extract(stack).orElse(null);
        if (materialized == null) {
            return 0.0;
        }
        return volume(materialized.form()) * stack.getCount();
    }

    public static double mass(ElementTable table, CompositionData material, ResourceLocation form) {
        return quantity(table, material, form, 1).map(Quantity::mass).orElse(0.0);
    }

    public record Quantity(double moles, double mass) {
    }

    public static Optional<Quantity> quantity(ElementTable table, CompositionData material,
                                               ResourceLocation form, int count) {
        if (table == null || material == null || material.empty() || form == null || count <= 0) {
            return Optional.empty();
        }
        int units = FormConversion.units(form);
        if (units <= 0 || material.counts().stream().anyMatch(atom -> atom.elementIndex() < 0
                || atom.elementIndex() >= table.elements().size() || atom.count() <= 0)) {
            return Optional.empty();
        }
        double moles = (double) units * count;
        double mass = CompoundMetrics.of(table, material.counts()).mass() * moles;
        if (!Double.isFinite(moles) || !Double.isFinite(mass) || mass <= 0.0) {
            return Optional.empty();
        }
        return Optional.of(new Quantity(moles, mass));
    }

    public static Optional<Quantity> quantity(ItemStack stack, ElementTable table) {
        FormMaterializer.Materialized materialized = FormMaterializer.extract(stack).orElse(null);
        if (materialized == null || stack.has(ElesoraComponents.CONTENT_CELL.get())
                || stack.has(ElesoraComponents.FINISH_ASSEMBLY.get())) {
            return Optional.empty();
        }
        return quantity(table, materialized.material(), materialized.form(), stack.getCount());
    }

    public static double mass(ItemStack stack, ElementTable table) {
        FormMaterializer.Materialized materialized = FormMaterializer.extract(stack).orElse(null);
        if (materialized == null) {
            return 0.0;
        }
        return mass(table, materialized.material(), materialized.form()) * stack.getCount();
    }

    public static double density(ElementTable table, CompositionData material, ResourceLocation form) {
        double volume = volume(form);
        return volume <= 1.0e-9 ? 0.0 : mass(table, material, form) / volume;
    }

    public static double volumeOfUnits(ResourceLocation form, int units) {
        int perItem = FormConversion.units(form);
        if (perItem <= 0 || units <= 0) {
            return 0.0;
        }
        return volume(form) * units / perItem;
    }

    public static boolean conservesMass(int inputUnits, int outputUnits, double tolerance) {
        if (inputUnits < 0 || outputUnits < 0) {
            return false;
        }
        return Math.abs(inputUnits - outputUnits) <= Math.max(0.0, tolerance);
    }

    public static boolean conservesVolume(ResourceLocation inputForm, int inputCount,
                                          ResourceLocation outputForm, int outputCount,
                                          double tolerance) {
        double input = volume(inputForm) * Math.max(0, inputCount);
        double output = volume(outputForm) * Math.max(0, outputCount);
        double scale = Math.max(Math.max(input, output), 1.0e-9);
        return Math.abs(input - output) / scale <= Math.max(0.0, tolerance);
    }
}
