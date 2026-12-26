package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.IngredientInventory;
import com.agsl.elesora.binding.compile.IngredientAllocation.Amount;
import com.agsl.elesora.binding.trait.*;
import com.agsl.elesora.substance.compound.*;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class InventoryTraitProjectionTest {
    private static ResourceLocation id(String name) { return ResourceLocation.parse("elesora:"+name); }
    private static final ResourceLocation SOURCE=id("source");
    private static final ResourceLocation MASS=id("mass_weighted");
    private static final ResourceLocation MOLES=id("mole_weighted");
    private static final ResourceLocation COUNT=id("count_weighted");
    private static final ResourceLocation EQUAL=id("equal");
    private static final UnitCalibration.MassBasis BASIS=new UnitCalibration.MassBasis("basis",Map.of(
            new ElementVariantKey(0,0),Amount.of(1,1),new ElementVariantKey(1,0),Amount.of(3,1)));
    private static TraitRuleSpec rule(ResourceLocation id,TraitRuleSpec.WeightBasis basis) {
        return new TraitRuleSpec(id,TraitRuleSpec.Kind.SCALAR,0,TraitMath.Operation.WEIGHTED_MEAN,basis,List.of());
    }
    private static final Map<ResourceLocation,TraitRuleSpec> RULES=Map.of(
            MASS,rule(MASS,TraitRuleSpec.WeightBasis.MASS),MOLES,rule(MOLES,TraitRuleSpec.WeightBasis.MOLES),
            COUNT,rule(COUNT,TraitRuleSpec.WeightBasis.COUNT),EQUAL,new TraitRuleSpec(EQUAL,TraitRuleSpec.Kind.SYMBOL,
                    0,TraitMath.Operation.EQUAL,TraitRuleSpec.WeightBasis.NONE,List.of()));
    private static IngredientInventory.Entry entry(int e,long moles,double value) {
        var species=new SpeciesIdentity(List.of(new ElementCount(e,0,1)),Optional.empty());
        var scalar=new TraitValue.Scalar(value);
        var traits=new TraitSet(Map.of(MASS,scalar,MOLES,scalar,COUNT,scalar,EQUAL,new TraitValue.Symbol(id("common"))));
        return new IngredientInventory.Entry(species,Amount.of(moles,1),traits);
    }
    private static IngredientInventory inventory(List<MassPool.Pool> pools) {
        return new IngredientInventory("basis",List.of(new IngredientInventory.Part(SOURCE,
                List.of(entry(0,3,0),entry(1,1,100)))),pools);
    }
    @Test
    void massAndMolesGiveDifferentResultsAndCountIsNotInvented() {
        var result=UnitCalibration.inventoryTraits(inventory(List.of()),BASIS,RULES).orElseThrow();
        assertEquals(50.0,((TraitValue.Scalar)result.traits().values().get(MASS)).value(),1e-10);
        assertEquals(25.0,((TraitValue.Scalar)result.traits().values().get(MOLES)).value(),1e-10);
        assertEquals(new TraitValue.Symbol(id("common")),result.traits().values().get(EQUAL));
        assertEquals(TraitMath.Issue.MISSING_WEIGHT,result.issues().get(COUNT));
        assertFalse(result.traits().values().containsKey(COUNT));
    }
    @Test
    void uncharacterizedPoolDoesNotAcquireOtherComponentsTraits() {
        var result=UnitCalibration.inventoryTraits(inventory(List.of(new MassPool.Pool("basis",SOURCE,Amount.of(1,1)))),
                BASIS,RULES).orElseThrow();
        assertTrue(result.traits().values().isEmpty());
        assertEquals(TraitMath.Issue.MISSING_INPUT,result.issues().get(MASS));
        assertEquals(TraitMath.Issue.MISSING_INPUT,result.issues().get(EQUAL));
    }
    @Test
    void missingVariantMassAndWrongBasisNeverInventAWeight() {
        var partial=new UnitCalibration.MassBasis("basis",Map.of(new ElementVariantKey(0,0),Amount.of(1,1)));
        var result=UnitCalibration.inventoryTraits(inventory(List.of()),partial,RULES).orElseThrow();
        assertEquals(TraitMath.Issue.MISSING_WEIGHT,result.issues().get(MASS));
        assertEquals(25.0,((TraitValue.Scalar)result.traits().values().get(MOLES)).value(),1e-10);
        var different=new UnitCalibration.MassBasis("different",BASIS.atomMasses());
        assertTrue(UnitCalibration.inventoryTraits(inventory(List.of()),different,RULES).isEmpty());
    }
}
