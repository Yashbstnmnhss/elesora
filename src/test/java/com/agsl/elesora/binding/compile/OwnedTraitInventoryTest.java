package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.IngredientInventory;
import com.agsl.elesora.binding.compile.IngredientAllocation.Amount;
import com.agsl.elesora.binding.trait.TraitSet;
import com.agsl.elesora.binding.trait.TraitValue;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class OwnedTraitInventoryTest {
    private static ResourceLocation id(String name) { return ResourceLocation.parse("elesora:"+name); }
    private static final ResourceLocation SOURCE=id("material");
    private static final ResourceLocation KEY=id("species_trait");
    private static final SpeciesIdentity SPECIES=new SpeciesIdentity(List.of(new ElementCount(0,0,2)),Optional.empty());
    private static final UnitCalibration.MassBasis BASIS=new UnitCalibration.MassBasis("basis",
            Map.of(new ElementVariantKey(0,0),Amount.of(2,1)));
    private static TraitSet trait(String name) {
        return new TraitSet(Map.of(KEY,new TraitValue.Symbol(id(name))));
    }
    private static IngredientInventory inventory(TraitSet traits, Amount moles) {
        return new IngredientInventory("basis",List.of(new IngredientInventory.Part(SOURCE,
                List.of(new IngredientInventory.Entry(SPECIES,moles,traits)))));
    }

    @Test
    void equalChemicalSpeciesWithDistinctTraitsCannotPayEachOthersReturn() {
        var a=inventory(trait("a"),Amount.of(2,1));
        var b=inventory(trait("b"),Amount.of(1,1));
        assertThrows(IllegalArgumentException.class,()->IngredientInventory.partitionOwned(a,b,1,1));
        var returned=inventory(trait("a"),Amount.of(1,2));
        var result=IngredientInventory.partitionOwned(a,returned,1,3).inventory("basis").orElseThrow();
        var entry=result.parts().getFirst().entries().getFirst();
        assertEquals(trait("a"),entry.traits());
        assertEquals(Amount.of(1,2),entry.amount());
        assertEquals(UnitCalibration.inventoryMass(a,1,BASIS).orElseThrow().total(),
                UnitCalibration.inventoryMass(result,3,BASIS).orElseThrow().total()
                        .add(UnitCalibration.inventoryMass(returned,1,BASIS).orElseThrow().total()));
    }

    @Test
    void nestedAllocationRetainsRealTraitIdentityAndRoundTrips() {
        var a=inventory(trait("a"),Amount.of(1,1));
        var b=inventory(trait("b"),Amount.of(2,1));
        var plan=IngredientAllocation.plan(List.of(new IngredientAllocation.Source(0,true,Map.of(SPECIES,Amount.of(1,1)),Map.of()),
                new IngredientAllocation.Source(1,true,Map.of(SPECIES,Amount.of(2,1)),Map.of())),2).orElseThrow();
        var result=IngredientInventory.fromPlan(plan,slot->SOURCE,slot->slot==0?a:b,"basis");
        assertEquals(Set.of(trait("a"),trait("b")),new HashSet<>(result.parts().stream()
                .flatMap(part->part.entries().stream()).map(IngredientInventory.Entry::traits).toList()));
        var encoded=IngredientInventory.CODEC.encodeStart(JsonOps.INSTANCE,result).getOrThrow();
        assertEquals(result,IngredientInventory.CODEC.parse(JsonOps.INSTANCE,encoded).getOrThrow());
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            IngredientInventory.STREAM_CODEC.encode(buf,result);
            assertEquals(result,IngredientInventory.STREAM_CODEC.decode(buf));
            assertEquals(0,buf.readableBytes());
        } finally { buf.release(); }
        var old=encoded.getAsJsonObject().deepCopy();
        old.addProperty("version",2);
        assertTrue(IngredientInventory.CODEC.parse(JsonOps.INSTANCE,old).error().isPresent());
        var oldWithoutTraits=IngredientInventory.CODEC.encodeStart(JsonOps.INSTANCE,inventory(TraitSet.EMPTY,Amount.of(1,1)))
                .getOrThrow().getAsJsonObject();
        oldWithoutTraits.addProperty("version",2);
        assertEquals(TraitSet.EMPTY,IngredientInventory.CODEC.parse(JsonOps.INSTANCE,oldWithoutTraits)
                .getOrThrow().parts().getFirst().entries().getFirst().traits());
    }

    @Test
    void newlyCalibratedInputKeepsExplicitTraitsNotAnInferredUnknownMass() {
        var plan=IngredientAllocation.plan(List.of(new IngredientAllocation.Source(0,true,Map.of(SPECIES,Amount.of(2,1)),Map.of())),2).orElseThrow();
        var result=IngredientInventory.fromPlan(plan,slot->SOURCE,slot->null,slot->null,slot->0,
                slot->trait("measured"),"basis");
        assertEquals(trait("measured"),result.parts().getFirst().entries().getFirst().traits());
        assertTrue(result.pools().isEmpty());
        assertEquals(Amount.of(4,1),UnitCalibration.inventoryMass(result,1,BASIS).orElseThrow().perItem());
    }
}
