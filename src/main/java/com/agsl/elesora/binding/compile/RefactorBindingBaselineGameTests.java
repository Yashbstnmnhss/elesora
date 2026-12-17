package com.agsl.elesora.binding.compile;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.Bundle;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.query.Binding;
import com.agsl.elesora.binding.query.BindingSavedData;
import com.agsl.elesora.binding.query.CompositionStore;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class RefactorBindingBaselineGameTests {
    private static final List<ResourceLocation> SAMPLES = List.of(
            ResourceLocation.parse("minecraft:raw_iron"),
            ResourceLocation.parse("minecraft:raw_gold"),
            ResourceLocation.parse("minecraft:raw_copper"),
            ResourceLocation.parse("minecraft:iron_ingot"),
            ResourceLocation.parse("minecraft:gold_ingot"),
            ResourceLocation.parse("minecraft:netherite_ingot"),
            ResourceLocation.parse("minecraft:bucket"),
            ResourceLocation.parse("minecraft:water_bucket"));

    private RefactorBindingBaselineGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 400,
            batch = "serial_refactor_binding_baseline")
    public static void seededBindingBaselineIsReproducible(GameTestHelper helper) {
        Map<ResourceLocation, List<com.agsl.elesora.substance.compound.ElementCount>> compositions = CompositionStore.all();
        Map<ResourceLocation, List<ResourceLocation>> parts = PartLedger.slotsAll();
        String first = render(helper, compositions, parts);
        String second = render(helper, compositions, parts);
        if (!first.equals(second)) {
            helper.fail("same world seed produced different binding snapshots");
            return;
        }
        try {
            Path dir = Path.of("run/elesora/refactor");
            Files.createDirectories(dir);
            Files.writeString(dir.resolve("binding-baseline-" + helper.getLevel().getSeed() + ".txt"),
                    first, StandardCharsets.UTF_8);
        } catch (IOException e) {
            helper.fail("could not write binding baseline: " + e);
        }
        helper.succeed();
    }

    private static String render(GameTestHelper helper,
                                 Map<ResourceLocation, List<com.agsl.elesora.substance.compound.ElementCount>> compositions,
                                 Map<ResourceLocation, List<ResourceLocation>> parts) {
        StringBuilder out = new StringBuilder();
        out.append("seed=").append(helper.getLevel().getSeed()).append('\n');
        out.append("bindings=").append(BindingSavedData.get(helper.getLevel()).compositions()).append('\n');
        for (ResourceLocation id : SAMPLES) {
            Binding binding = BindingSolver.resolve(id);
            out.append(id)
                    .append(" stage=").append(binding.opaque() ? "unknown" : "direct")
                    .append(" family=").append(binding.family())
                    .append(" formula=").append(binding.formula())
                    .append(" mass=").append(String.format("%.6f", binding.mass()))
                    .append(" unknown=").append(binding.opaque())
                    .append(" parts=").append(parts.getOrDefault(id, List.of()))
                    .append(" composition=").append(compositions.getOrDefault(id, List.of()))
                    .append(" text=").append(compositionText(binding.composition()))
                    .append('\n');
        }
        return out.toString();
    }

    private static String compositionText(Bundle bundle) {
        if (bundle.fractions().isEmpty()) {
            return "(none)";
        }
        return bundle.fractions().entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .map(entry -> String.format("%.1f%% %s", entry.getValue() * 100.0, entry.getKey()))
                .reduce((left, right) -> left + " | " + right).orElse("(none)");
    }
}
