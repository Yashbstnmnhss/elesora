package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.CraftingWitness;
import com.agsl.elesora.binding.trait.TraitSet;
import com.agsl.elesora.content.ElesoraComponents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import java.util.*;

/**
 * Actual consumed dye item receipts. Counts are source evidence, never
 * recoverable mol.
 */
public final class DyeAcquisition {
    private DyeAcquisition() {
    }

    private static final String NEW = "native_dye_input_count";
    private static final String PRIOR = "historical_dye_input_count";
    private static final String WASH = "native_dye_wash";
    private static final String TRUNCATED = "dye_history_incomplete";

    public static boolean applies(CraftingInput input, ItemStack output, List<ItemStack> remainders) {
        if (output.getCount() != 1 || !(output.is(ItemTags.WOOL) || output.has(DataComponents.DYED_COLOR))
                || remainders.stream().anyMatch(s -> !s.isEmpty()))
            return false;
        return input.items().stream().filter(s -> !s.isEmpty() && !(s.getItem() instanceof DyeItem)).count() == 1
                && input.items().stream().anyMatch(s -> s.getItem() instanceof DyeItem);
    }

    private static void collect(Map<ResourceLocation, Long> target, String value) {
        int split = value.lastIndexOf('|');
        if (split < 1)
            throw new IllegalArgumentException("invalid dye receipt");
        var id = ResourceLocation.parse(value.substring(0, split));
        var count = Long.parseLong(value.substring(split + 1));
        if (count < 1)
            throw new IllegalArgumentException("invalid dye count");
        target.merge(id, count, Math::addExact);
    }

    public static List<CraftingWitness.Observation> observations(CraftingInput input, ItemStack output,
            List<ItemStack> remainders) {
        if (!applies(input, output, remainders))
            return List.of();
        var current = new TreeMap<ResourceLocation, Long>();
        var historical = new TreeMap<ResourceLocation, Long>();
        boolean incomplete = false;
        for (var stack : input.items()) {
            if (stack.getItem() instanceof DyeItem)
                current.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()), 1L, Long::sum);
            else if (!stack.isEmpty()) {
                var witness = stack.get(ElesoraComponents.CRAFTING_WITNESS.get());
                if (witness == null)
                    continue;
                if (witness.outputCount() != 1
                        || !witness.output().equals(BuiltInRegistries.ITEM.getKey(stack.getItem()))) {
                    incomplete = true;
                    continue;
                }
                for (var o : witness.outputObservations()) {
                    if (o.key().equals(TRUNCATED))
                        incomplete = true;
                    if (o.key().equals(NEW) || o.key().equals(PRIOR)) {
                        try {
                            collect(historical, o.value());
                        } catch (RuntimeException invalid) {
                            incomplete = true;
                        }
                    }
                }
            }
        }
        var rows = new ArrayList<CraftingWitness.Observation>();
        // There are 16 native dye colors. Bound custom dye histories rather than
        // silently losing receipts.
        for (var entry : current.entrySet())
            rows.add(new CraftingWitness.Observation(NEW, entry.getKey() + "|" + entry.getValue()));
        for (var entry : historical.entrySet()) {
            if (rows.size() >= 45) {
                incomplete = true;
                break;
            }
            rows.add(new CraftingWitness.Observation(PRIOR, entry.getKey() + "|" + entry.getValue()));
        }
        rows.add(new CraftingWitness.Observation("dye_retained_quantity", "UNMEASURED"));
        if (incomplete)
            rows.add(new CraftingWitness.Observation(TRUNCATED, "true"));
        return List.copyOf(rows);
    }

    /**
     * Executed only after a real native wash removes DYED_COLOR, never grants
     * residue.
     */
    public static void washed(ItemStack stack) {
        var old = stack.get(ElesoraComponents.CRAFTING_WITNESS.get());
        if (old == null || stack.has(DataComponents.DYED_COLOR)
                || !old.output().equals(BuiltInRegistries.ITEM.getKey(stack.getItem())))
            return;
        var obs = new ArrayList<CraftingWitness.Observation>();
        for (var o : old.outputObservations()) {
            if (o.key().equals(WASH))
                continue;
            obs.add(o.key().equals("dyed_rgb") ? new CraftingWitness.Observation("historical_dyed_rgb", o.value()) : o);
        }
        if (obs.size() >= 64)
            obs.removeLast();
        obs.add(new CraftingWitness.Observation(WASH, "COLOR_REMOVED_MASS_UNMEASURED_NO_RECOVERY"));
        var traits = new TreeMap<>(old.inferredTraits().values());
        traits.remove(ResourceLocation.parse("elesora:color"));
        stack.set(ElesoraComponents.CRAFTING_WITNESS.get(), new CraftingWitness(old.worldIdentity(), old.recipe(),
                old.output(), old.outputCount(), old.inputs(), old.returns(), new TraitSet(traits), obs));
    }
}
