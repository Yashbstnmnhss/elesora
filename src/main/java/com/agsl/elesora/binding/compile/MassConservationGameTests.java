package com.agsl.elesora.binding.compile;

import com.agsl.elesora.Elesora;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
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
}
