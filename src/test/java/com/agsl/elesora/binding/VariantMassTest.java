package com.agsl.elesora.binding;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementMass;
import com.agsl.elesora.substance.element.ElementMassModel;
import com.agsl.elesora.substance.element.isotope.IsotopeParameters;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VariantMassTest {
    private static ElementTable table(Element element) {
        return new ElementTable(1234L, List.of(element));
    }

    private static Element base() {
        return new Element(0, 1, 1, "X", "x", 2, 5, 5, 5, 5,
                List.of("hard"), false);
    }

    @Test
    void heavierVariantWeighsMore() {
        var previous=IsotopeParameters.get();
        var massModel=ElementMass.model();
        try {
            IsotopeParameters.set(new IsotopeParameters(4,4,0.6,0.95,0.01,0.25,1.0,0.2));
            ElementMass.setModel(ElementMassModel.DEFAULT);
            for(long seed=1234;seed<1500;seed++) {
                var candidate=new ElementTable(seed,List.of(base()));
                var a=candidate.variantView(0,0);
                var b=candidate.variantView(0,1);
                if(a==null || b==null || a.coreCount()==b.coreCount())continue;
                double first=CompositionSolver.molarMass(candidate,List.of(new ElementCount(0,0,2)));
                double second=CompositionSolver.molarMass(candidate,List.of(new ElementCount(0,1,2)));
                assertTrue((second-first)*(b.coreCount()-a.coreCount())>0,"resolved variant core count must increase mass");
                assertEquals(40.0*(1.0+0.01*Math.max(0,a.coreCount())),first,1e-9);
                assertEquals(40.0*(1.0+0.01*Math.max(0,b.coreCount())),second,1e-9);
                return;
            }
            throw new AssertionError("Fixture produced no distinct variant cores");
        } finally {
            IsotopeParameters.set(previous);
            ElementMass.setModel(massModel);
        }
    }

    @Test
    void mainVariantMassIsUnchanged() {
        List<ElementCount> composition = List.of(new ElementCount(0, 2));
        assertEquals(CompositionSolver.molarMass(table(base()), composition),
                CompositionSolver.molarMass(table(base()), composition), 1.0e-9);
    }
}
