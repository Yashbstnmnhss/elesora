package com.agsl.elesora.binding.compile;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class H1Task5RealSolveGameTests {
    private H1Task5RealSolveGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 400, batch = "serial_h1_task5_real_solve")
    public static void realSolveCompositeAlloyKeepsVariants(GameTestHelper helper) {
        Map<ResourceLocation, List<ElementCount>> compositions = CompositionStore.all();
        Map<ResourceLocation, List<ResourceLocation>> slots = PartLedger.slotsAll();
        List<String> lines = new ArrayList<>();
        int composites = 0;
        int nonPrimaryAlloys = 0;
        int preserved = 0;
        int dropped = 0;
        for (Map.Entry<ResourceLocation, List<ResourceLocation>> entry : slots.entrySet()) {
            List<ResourceLocation> parts = entry.getValue();
            if (parts.size() < 2) {
                continue;
            }
            Map<ElementVariantKey, Integer> before = new TreeMap<>();
            for (ResourceLocation part : parts) {
                for (ElementCount count : compositions.getOrDefault(part, List.of())) {
                    before.merge(ElementVariantKey.of(count), count.count(), Integer::sum);
                }
            }
            if (before.isEmpty()) {
                continue;
            }
            Map<ElementVariantKey, Integer> after = new TreeMap<>();
            for (ElementCount count : compositions.getOrDefault(entry.getKey(), List.of())) {
                after.merge(ElementVariantKey.of(count), count.count(), Integer::sum);
            }
            if (after.isEmpty()) {
                continue;
            }
            composites++;
            for (ElementVariantKey key : after.keySet()) {
                if (!before.containsKey(key)) {
                    helper.fail("real solve invented variant in " + entry.getKey()
                            + " parts=" + before + " product=" + after);
                    return;
                }
            }
            for (ElementVariantKey key : before.keySet()) {
                if (key.variantId() != ElementCount.MAIN_VARIANT) {
                    nonPrimaryAlloys++;
                    if (after.containsKey(key)) {
                        preserved++;
                    } else {
                        dropped++;
                    }
                }
            }
            lines.add(entry.getKey() + " parts=" + before + " product=" + after);
        }
        for (Map.Entry<ResourceLocation, List<ElementCount>> entry : compositions.entrySet()) {
            for (ElementCount count : entry.getValue()) {
                if (count.variantId() != ElementCount.MAIN_VARIANT) {
                    lines.add(entry.getKey() + " alloyAtom=" + count);
                    break;
                }
            }
        }
        lines.add("composites=" + composites + " nonPrimaryVariantKeys=" + nonPrimaryAlloys
                + " preserved=" + preserved + " dropped=" + dropped);
        write(helper, lines);
        helper.succeed();
    }

    private static void write(GameTestHelper helper, List<String> lines) {
        try {
            Path dir = Path.of("run/elesora/h1-task5");
            Files.createDirectories(dir);
            Files.write(dir.resolve("real-solve-evidence-" + helper.getLevel().getSeed() + ".txt"),
                    lines, StandardCharsets.UTF_8);
        } catch (IOException error) {
            helper.fail("could not write real solve evidence: " + error);
        }
    }
}
