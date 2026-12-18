package com.agsl.elesora.thermo;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.BundleHolder;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class MixingEntropyGameTests {
    private MixingEntropyGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void mixturesLowerFreeEnergyWithTheDatapackTerm(GameTestHelper helper) {
        ThermoRules rules = ThermoHolder.get();
        int mixtures = 0;
        int positiveEntropy = 0;
        for (var entry : BundleHolder.all().entrySet()) {
            if (entry.getValue().fractions().size() < 2) {
                continue;
            }
            double entropy = FreeEnergy.mixingEntropy(entry.getValue().fractions(), rules);
            double gibbs = FreeEnergy.mixingGibbs(entry.getValue().fractions(),
                    rules.standardTemperature(), rules);
            if (entropy > 0.0) {
                positiveEntropy++;
            }
            if (gibbs > 0.0) {
                helper.fail("mixing raised free energy for " + entry.getKey()
                        + ": dG=" + gibbs);
                return;
            }
            mixtures++;
        }
        if (mixtures == 0) {
            helper.fail("no multi-component bundles in the datapack");
            return;
        }
        if (positiveEntropy == 0) {
            helper.fail("mixing entropy is zero for every mixture: datapack 'mix' term missing?");
            return;
        }
        helper.succeed();
    }
}
