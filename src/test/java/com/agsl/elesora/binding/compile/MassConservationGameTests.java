package com.agsl.elesora.binding.compile;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.query.Binding;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class MassConservationGameTests {
    private MassConservationGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void compositionsConserveInputSupport(GameTestHelper helper) {
        Conservation.enforceSupport();
        Conservation.pruneParts();
        MassAudit.Conservation report = MassAudit.conservation();
        if (report.checked() <= 0) {
            helper.fail("no compositions checked");
            return;
        }
        if (report.partViolations() > 0) {
            helper.fail("parts outside formula: " + report.partSamples());
            return;
        }
        if (report.elementViolations() > 0) {
            helper.fail("compositions use elements absent from recipe inputs: "
                    + report.elementSamples());
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void massResolvesThroughTheSingleEntry(GameTestHelper helper) {
        int checked = 0;
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            if (BindingSolver.ignored(id)) {
                continue;
            }
            Binding binding = BindingSolver.resolve(id);
            if (binding.opaque()) {
                continue;
            }
            checked++;
            if (MassAudit.volumeMassOf(id) <= 0.0) {
                helper.fail("no volume mass recorded for " + id);
                return;
            }
            Double ledger = MassLedger.massOf(id);
            if (ledger != null && Math.abs(binding.mass() - ledger) > 0.005) {
                helper.fail("binding mass differs from ledger for " + id + ": "
                        + binding.mass() + " vs " + ledger);
                return;
            }
            if (ledger == null
                    && Math.abs(binding.mass() - MassAudit.volumeMassOf(id)) > 0.005) {
                helper.fail("binding mass differs from volume mass for " + id + ": "
                        + binding.mass() + " vs " + MassAudit.volumeMassOf(id));
                return;
            }
            if (!MassAudit.massPathsAgree(id, binding)) {
                helper.fail("mass paths disagree for " + id);
                return;
            }
        }
        if (checked == 0) {
            helper.fail("no bindings checked");
            return;
        }
        helper.succeed();
    }
}
