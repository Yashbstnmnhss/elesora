package com.agsl.elesora.binding.query;

import com.agsl.elesora.binding.CraftingWitness;
import com.agsl.elesora.binding.BindingIdentity;
import com.agsl.elesora.binding.trait.*;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class CraftingWitnessTest {
    private static ResourceLocation id(String value) { return ResourceLocation.parse("elesora:"+value); }
    private static final ResourceLocation TRAIT=id("wood_species");
    private static final TraitRuleSpec RULE=new TraitRuleSpec(TRAIT,TraitRuleSpec.Kind.SYMBOL,0,
            TraitMath.Operation.EQUAL,TraitRuleSpec.WeightBasis.NONE,List.of(),null,null,Set.of("minecraft:crafting"));

    private static CraftingWitness.Reference ref(String item,String wood,int count) {
        var identity=new BindingIdentity(new SpeciesIdentity(List.of(new ElementCount(2,1)),Optional.empty()),
                new TraitSet(Map.of(TRAIT,new TraitValue.Symbol(id(wood)))));
        return new CraftingWitness.Reference(id(item),count,CraftingWitness.Evidence.REFERENCE,Optional.of(identity));
    }

    @Test
    void actualAlternativesRetainTheirOwnIdentityAndDoNotInventMoles() {
        var a=ref("oak", "oak",1);
        var b=ref("birch","birch",1);
        var oakOnly=CraftingWitness.unanimousTraits("minecraft:crafting",List.of(a,a),List.of(),Map.of(TRAIT,RULE));
        assertEquals(new TraitValue.Symbol(id("oak")),oakOnly.values().get(TRAIT));
        assertTrue(CraftingWitness.unanimousTraits("minecraft:crafting",List.of(a,b),List.of(),Map.of(TRAIT,RULE)).values().isEmpty());
        var witness=new CraftingWitness(42,id("recipe"),id("out"),4,List.of(a,b,a),List.of(),TraitSet.EMPTY);
        assertEquals(2,witness.inputs().size());
        assertEquals(3,witness.inputs().stream().mapToInt(CraftingWitness.Reference::count).sum());
        assertTrue(witness.referenceParts().stream().allMatch(p -> p.witness() && p.denominator()==4));
        var json=CraftingWitness.CODEC.encodeStart(JsonOps.INSTANCE,witness).getOrThrow();
        assertEquals(witness,CraftingWitness.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow());
    }

    @Test
    void returnedAndUnknownInputCannotAuthorizeDerivedTrait() {
        var a=ref("oak","oak",1);
        var unknown=new CraftingWitness.Reference(id("unproven"),1,CraftingWitness.Evidence.UNKNOWN,Optional.empty());
        assertTrue(CraftingWitness.unanimousTraits("minecraft:crafting",List.of(a,unknown),List.of(),Map.of(TRAIT,RULE)).values().isEmpty());
        assertTrue(CraftingWitness.unanimousTraits("minecraft:crafting",List.of(a),List.of(a),Map.of(TRAIT,RULE)).values().isEmpty());
        assertThrows(IllegalArgumentException.class,()->new CraftingWitness.Reference(id("bad"),1,CraftingWitness.Evidence.INSTANCE,Optional.empty()));
    }
    @Test
    void sameUnknownItemWithDistinctObservedStateDoesNotMergeAndRoundTrips() {
        var a=new CraftingWitness.Reference(id("potion"),1,CraftingWitness.Evidence.UNKNOWN,Optional.empty(),
                List.of(new CraftingWitness.Observation("potion","test:one")));
        var b=new CraftingWitness.Reference(id("potion"),1,CraftingWitness.Evidence.UNKNOWN,Optional.empty(),
                List.of(new CraftingWitness.Observation("potion","test:two")));
        var witness=new CraftingWitness(42,id("recipe"),id("out"),1,List.of(a,b),List.of(),TraitSet.EMPTY,
                List.of(new CraftingWitness.Observation("dyed_rgb","#33AAFF")));
        assertEquals(2,witness.inputs().size());
        assertTrue(witness.inputs().stream().allMatch(r->r.identity().isEmpty()));
        var saved=CraftingWitness.CODEC.encodeStart(JsonOps.INSTANCE,witness).getOrThrow();
        assertEquals(witness,CraftingWitness.CODEC.parse(JsonOps.INSTANCE,saved).getOrThrow());
    }
}
