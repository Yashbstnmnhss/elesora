package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.StructureKind;
import com.agsl.elesora.container.ReactionEnvironment;
import com.agsl.elesora.materialize.liquid.HeatRules;
import com.agsl.elesora.reaction.ReactionChannel;
import com.agsl.elesora.reaction.StoichEntry;
import net.minecraft.core.BlockPos;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.serialization.RuleDefaults;
import com.agsl.elesora.thermo.ThermoHolder;
import com.agsl.elesora.thermo.ThermoRules;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FormThermalTest {
    @BeforeEach
    void loadRules() {
        ThermoHolder.set(RuleDefaults.load("data/elesora/rules/thermodynamics.json", ThermoRules.CODEC));
    }

    @AfterEach
    void clearRules() {
        ThermoHolder.set(null);
    }

    @Test
    void phaseComesFromTemperatureAndPressure() {
        ElementTable table = table();
        CompositionData material = new CompositionData("A2", List.of(new ElementCount(0, 2)));
        FormThermal.State cold = FormThermal.state(table, material, 250.0, 1.0);
        assertTrue(cold.meltingPoint() > 0.0);
        assertTrue(cold.boilingPoint() > cold.meltingPoint());
        double middle = (cold.meltingPoint() + cold.boilingPoint()) * 0.5;
        FormThermal.State hot = FormThermal.state(table, material, middle, 1.0);
        assertEquals(com.agsl.elesora.thermo.Phase.LIQUID, hot.phase());
        assertEquals(com.agsl.elesora.thermo.Phase.GAS,
                FormThermal.state(table, material, cold.boilingPoint() + 1.0, 1.0).phase());
    }

    @Test
    void reactionChannelsAreSpontaneousAndConserved() {
        ElementTable table = table();
        CompositionData first = new CompositionData("A", List.of(new ElementCount(0, 1)));
        CompositionData second = new CompositionData("B", List.of(new ElementCount(1, 1)));
        List<ReactionChannel> channels = FormReaction.evaluate(table, first, second,
                ReactionEnvironment.fixed(500.0, 1.0));
        assertFalse(channels.isEmpty());
        FormReaction.Candidate candidate = FormReaction.find(table, first, second,
                ReactionEnvironment.fixed(500.0, 1.0)).orElse(null);
        assertTrue(candidate != null, () -> channels.stream()
                .map(c -> c.kind() + ":dG=" + c.deltaG() + ":sp=" + c.spontaneous()
                        + ":rate=" + c.rate() + ":ra=" + c.reactantAtoms()
                        + ":pa=" + c.productAtoms())
                .toList().toString());
        assertEquals(atoms(candidate.channel().reactantAtoms()),
                atoms(candidate.channel().productAtoms()));
        CompositionData product = FormReaction.productComposition(table, candidate.channel()).orElse(null);
        assertTrue(product != null && !product.empty());
        assertEquals(atoms(first.counts()) + atoms(second.counts()), atoms(product.counts()));
        assertTrue(product.counts().size() > first.counts().size());
    }

    @Test
    void heatMergeWeightsTemperaturesByFormUnits() {
        HeatData hot = new HeatData(450.0);
        HeatData merged = FormHeat.merge(Arrays.asList(hot, null), List.of(9, 9));
        assertEquals(375.0, merged.temperature(), 1.0e-9);
        HeatData weighted = FormHeat.merge(Arrays.asList(hot, null), List.of(9, 27));
        assertEquals(337.5, weighted.temperature(), 1.0e-9);
        assertEquals(null, FormHeat.merge(Arrays.asList(null, null), List.of(9, 9)));
        assertEquals(null, FormHeat.merge(List.of(hot), List.of(0)));
        assertEquals(null, FormHeat.merge(List.of(hot), List.of()));
    }

    @Test
    void coolingDaClassifiesProcessingStructure() {
        HeatRules previous = HeatRules.Holder.get();
        HeatRules.Holder.set(HeatRules.DEFAULT);
        try {
            assertEquals(StructureKind.AMORPHOUS, FormThermal.classifyStructure(2.0));
            assertEquals(StructureKind.POLYCRYSTAL, FormThermal.classifyStructure(0.5));
            assertEquals(StructureKind.SINGLE_CRYSTAL, FormThermal.classifyStructure(0.01));
        } finally {
            HeatRules.Holder.set(previous);
        }
    }

    @Test
    void reactionProgressUsesPorosityDiffusionAndEquilibrium() {
        ReactionChannel channel = new ReactionChannel("formation", List.of(), List.of(),
                List.of(new ElementCount(0, 1)), List.of(new ElementCount(0, 1)),
                List.of(), -12.0, 1.0, 100.0, 1.0, true, List.of());
        double low = FormReaction.specificSurface(0.2);
        double high = FormReaction.specificSurface(0.6);
        assertTrue(high > low);
        assertTrue(FormReaction.diffusionFactor(0.6) < FormReaction.diffusionFactor(0.2));
        assertEquals(0.5, FormReaction.equilibriumFactor(channel), 1.0e-9);
        double step = FormReaction.progressStep(channel, 0.4);
        assertTrue(step > 0.0 && step <= 1.0);
        ReactionChannel blocked = new ReactionChannel("formation", List.of(), List.of(),
                List.of(new ElementCount(0, 1)), List.of(new ElementCount(0, 1)),
                List.of(), -12.0, 1.0, 100.0, 0.0, true, List.of());
        assertEquals(0.0, FormReaction.progressStep(blocked, 0.4), 1.0e-9);
    }

    @Test
    void catalystOccupancyAndDiffusionBudgetLimitActivity() {
        assertEquals(1.0, FormReaction.catalystActivity(0.0, 1.0), 1.0e-9);
        assertTrue(FormReaction.catalystActivity(0.7, 1.0) < 0.35);
        assertTrue(FormReaction.catalystActivity(0.0, 0.2) < 0.25);
        assertEquals(1.0, FormReaction.diffusionGradientFactor(0.0, 8), 1.0e-9);
        assertTrue(FormReaction.diffusionGradientFactor(4.0, 8)
                < FormReaction.diffusionGradientFactor(1.0, 8));
        assertEquals(0.1, FormReaction.diffusionGradientFactor(100.0, 8), 1.0e-9);
        assertEquals(1.0, FormReaction.diffusionGradientFactor(5.0, 0), 1.0e-9);
    }

    @Test
    void catalystRecoversOccupancyAndIntegrity() {
        assertEquals(0.3, FormReaction.catalystRecoveredOccupancy(0.4, 0.1), 1.0e-9);
        assertEquals(1.0, FormReaction.catalystRecoveredIntegrity(0.95, 0.1), 1.0e-9);
        assertTrue(FormReaction.catalystActivity(
                FormReaction.catalystRecoveredOccupancy(0.8, 0.1),
                FormReaction.catalystRecoveredIntegrity(0.5, 0.1))
                > FormReaction.catalystActivity(0.8, 0.5));
    }

    @Test
    void reversePartnerUsesChannelStoichiometryAndDiffusionTargets() {
        ReactionChannel channel = new ReactionChannel("formation",
                List.of(new StoichEntry("A", 1), new StoichEntry("B", 2)), List.of(),
                List.of(new ElementCount(0, 1)), List.of(new ElementCount(0, 1)),
                List.of(), -12.0, 1.0, 100.0, 1.0, true, List.of());
        CompositionData partner = new CompositionData("B", List.of(new ElementCount(1, 1)));
        assertEquals(2.0 * FormKineticsRules.Holder.get().reactionMoles(),
                FormReaction.reversePartnerMoles(channel, partner), 1.0e-9);
        List<BlockPos> targets = FormReaction.diffusionTargets(BlockPos.ZERO, 2);
        assertEquals(2, targets.size());
        assertEquals(new BlockPos(0, -1, 0), targets.get(0));
        assertEquals(new BlockPos(0, 1, 0), targets.get(1));
        assertTrue(FormReaction.diffusionTargets(BlockPos.ZERO, 0).isEmpty());
    }

    private static int atoms(List<ElementCount> counts) {
        return counts.stream().mapToInt(ElementCount::count).sum();
    }

    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 5, 2.0, 4, 3.0,
                        List.of(), false),
                new Element(1, 1, 2, "B", "b", 2, 7, 6.0, 6, 5.0,
                        List.of(), false)));
    }
}
