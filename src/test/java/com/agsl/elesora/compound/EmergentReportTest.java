package com.agsl.elesora.substance.compound;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;

class EmergentReportTest {
    @Test
    void reportGraphDerivedProperties() {
        ElementTable table = ElementTableGenerator.generate(2024L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        List<Compound> compounds = CompoundGenerator.sample(table, 30);

        System.out.println("key | atoms | bonds | rings | deloc | branch | strain | crowd | stability | crystalline");
        List<Double> stabilities = new ArrayList<>();
        int chains = 0;
        int rings = 0;
        for (Compound compound : compounds) {
            List<Double> radius = new ArrayList<>();
            for (Atom atom : compound.graph().atoms()) {
                radius.add(MoleculeGraphBuilder.radiusOf(table.at(atom.elementIndex())));
            }
            GraphDescriptors shape = GraphDescriptors.of(compound.graph(), radius);
            stabilities.add(compound.stability());
            if (shape.ringCount() > 0) {
                rings++;
            } else if (shape.branchAtoms() == 0) {
                chains++;
            }
            System.out.println(String.format("%-18s | %2d | %2d | %d | %d | %d | %.2f | %.2f | %.2f | %s",
                    compound.key(), compound.graph().size(), compound.graph().bonds().size(),
                    shape.ringCount(), shape.delocalizedRings(), shape.branchAtoms(),
                    shape.ringStrain(), shape.crowding(), compound.stability(),
                    compound.crystalline()));
        }

        double min = stabilities.stream().mapToDouble(Double::doubleValue).min().orElse(0);
        double max = stabilities.stream().mapToDouble(Double::doubleValue).max().orElse(0);
        System.out.println("chains=" + chains + " rings=" + rings + " of " + compounds.size());
        System.out.println("stability range: " + min + " .. " + max);
        assertTrue(max - min > 1.0, () -> "stability must vary across structures, got " + min + ".." + max);
        int finalChains = chains;
        int finalRings = rings;
        assertTrue(finalChains >= finalRings, () -> "chains should dominate, chains=" + finalChains + " rings=" + finalRings);
    }
}
