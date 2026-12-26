package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.IngredientInventory;
import com.agsl.elesora.binding.compile.IngredientAllocation.Amount;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class OwnedMassPoolTest {
    private static final ResourceLocation SOURCE=ResourceLocation.parse("elesora:owned_material");
    private static final ResourceLocation OTHER=ResourceLocation.parse("elesora:other_material");
    private static final SpeciesIdentity ID=new SpeciesIdentity(List.of(new ElementCount(0,2,1)), Optional.empty());
    private static final UnitCalibration.MassBasis BASIS=new UnitCalibration.MassBasis("verified-basis",
            Map.of(new ElementVariantKey(0,2),Amount.of(3,1)));
    private static IngredientInventory inventory(Amount moles, Amount pool) {
        return new IngredientInventory(BASIS.fingerprint(),List.of(new IngredientInventory.Part(SOURCE,
                List.of(new IngredientInventory.Entry(ID,moles)))),pool.positive()
                ? List.of(new MassPool.Pool(BASIS.fingerprint(),SOURCE,pool)) : List.of());
    }

    @Test
    void storageAndStreamPreservePoolAndReadLegacyWithoutInventingMass() {
        var original=inventory(Amount.of(4,3),Amount.of(7,3));
        var saved=IngredientInventory.CODEC.encodeStart(JsonOps.INSTANCE,original).getOrThrow();
        assertEquals(original,IngredientInventory.CODEC.parse(JsonOps.INSTANCE,saved).getOrThrow());
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            IngredientInventory.STREAM_CODEC.encode(buf,original);
            assertEquals(original,IngredientInventory.STREAM_CODEC.decode(buf));
            assertEquals(0,buf.readableBytes());
        } finally {
            buf.release();
        }
        var unpooled=inventory(Amount.of(4,3),Amount.of(0,1));
        var legacy=IngredientInventory.CODEC.encodeStart(JsonOps.INSTANCE,unpooled).getOrThrow().getAsJsonObject();
        legacy.addProperty("version",1);
        legacy.remove("pools");
        assertEquals(unpooled,IngredientInventory.CODEC.parse(JsonOps.INSTANCE,legacy).getOrThrow());
        legacy.add("pools",saved.getAsJsonObject().get("pools"));
        assertTrue(IngredientInventory.CODEC.parse(JsonOps.INSTANCE,legacy).error().isPresent());
    }

    @Test
    void splitAndRemainderConservePoolByOriginAndPerItemFraction() {
        var input=inventory(Amount.of(6,1),Amount.of(7,3));
        var returned=inventory(Amount.of(1,1),Amount.of(1,3));
        var partition=IngredientInventory.partitionOwned(input,returned,2,4).inventory(BASIS.fingerprint()).orElseThrow();
        assertEquals(Amount.of(1,1),partition.parts().getFirst().entries().getFirst().amount());
        assertEquals(Amount.of(5,12),partition.poolMassPerItem());
        assertEquals(input.poolMassPerItem(),partition.poolMassPerItem().multiply(4).add(returned.poolMassPerItem().multiply(2)));
        var beforeMass=UnitCalibration.inventoryMass(input,1,BASIS).orElseThrow().total();
        var afterMass=UnitCalibration.inventoryMass(partition,4,BASIS).orElseThrow().total()
                .add(UnitCalibration.inventoryMass(returned,2,BASIS).orElseThrow().total());
        assertEquals(beforeMass,afterMass);
        assertThrows(IllegalArgumentException.class,()->IngredientInventory.partition(input,returned,2,4));
        assertThrows(IllegalArgumentException.class,()->IngredientInventory.partitionOwned(input,
                inventory(Amount.of(1,1),Amount.of(9,1)),1,1));
        var foreign=new IngredientInventory(BASIS.fingerprint(),returned.parts(),
                List.of(new MassPool.Pool(BASIS.fingerprint(),OTHER,Amount.of(1,3))));
        assertThrows(IllegalArgumentException.class,()->IngredientInventory.partitionOwned(input,foreign,1,1));
    }

    @Test
    void planPreservesPoolAndRejectsUncalibratedOrMismatchedReconciliation() {
        var input=inventory(Amount.of(3,1),Amount.of(2,3));
        var plan=IngredientAllocation.plan(List.of(new IngredientAllocation.Source(0,true,Map.of(ID,Amount.of(3,1)),
                Map.of(),Amount.of(2,3))),2).orElseThrow();
        var result=IngredientInventory.fromPlan(plan, slot->SOURCE,slot->input,BASIS.fingerprint());
        assertEquals(Amount.of(1,3),result.poolMassPerItem());
        assertEquals(UnitCalibration.inventoryMass(input,1,BASIS).orElseThrow().total(),
                UnitCalibration.inventoryMass(result,2,BASIS).orElseThrow().total());
        var pure=inventory(Amount.of(2,1),Amount.of(0,1));
        var declared=new MassPool.Pool(BASIS.fingerprint(),SOURCE,Amount.of(2,1));
        assertTrue(MassPool.reconcile(pure,null,BASIS,declared).isEmpty());
        assertTrue(MassPool.reconcile(pure,Amount.of(9,1),BASIS,declared).isEmpty());
        var reconciled=MassPool.reconcile(pure,Amount.of(8,1),BASIS,declared).orElseThrow();
        assertEquals(Amount.of(6,1),UnitCalibration.representedInventoryMass(reconciled,1,BASIS).orElseThrow().total());
        assertEquals(Amount.of(8,1),UnitCalibration.inventoryMass(reconciled,1,BASIS).orElseThrow().total());
        assertTrue(MassPool.reconcile(reconciled,Amount.of(10,1),BASIS,declared).isEmpty());
    }

    @Test
    void poolOnlyRemainderHasNoInventedSpecies() {
        var input=inventory(Amount.of(1,1),Amount.of(1,1));
        var returned=inventory(Amount.of(1,1),Amount.of(0,1));
        var remainder=IngredientInventory.partitionOwned(input,returned,1,1).inventory(BASIS.fingerprint()).orElseThrow();
        assertTrue(remainder.parts().isEmpty());
        assertEquals(Amount.of(1,1),remainder.poolMassPerItem());
        assertEquals(Amount.of(1,1),UnitCalibration.inventoryMass(remainder,1,BASIS).orElseThrow().total());
        assertFalse(UnitCalibration.representedInventoryMass(remainder,1,BASIS).orElseThrow().total().positive());
    }
    @Test
    void poolOnlyAllocationRequiresExactOwnedMassEvidence() {
        var input=new IngredientInventory(BASIS.fingerprint(),List.of(),List.of(
                new MassPool.Pool(BASIS.fingerprint(),SOURCE,Amount.of(6,1))));
        var plan=IngredientAllocation.plan(List.of(new IngredientAllocation.Source(0,true,Map.of(),
                Map.of(),Amount.of(6,1))),3).orElseThrow();
        var result=IngredientInventory.fromPlan(plan,slot->SOURCE,slot->input,BASIS.fingerprint());
        assertTrue(result.parts().isEmpty());
        assertEquals(Amount.of(2,1),result.poolMassPerItem());
        assertThrows(IllegalArgumentException.class,()->IngredientInventory.fromPlan(plan,slot->SOURCE,BASIS.fingerprint()));
        var falsePlan=IngredientAllocation.plan(List.of(new IngredientAllocation.Source(0,true,Map.of(),
                Map.of(),Amount.of(8,1))),3).orElseThrow();
        assertThrows(IllegalArgumentException.class,()->IngredientInventory.fromPlan(falsePlan,slot->SOURCE,slot->input,BASIS.fingerprint()));
        assertTrue(IngredientAllocation.plan(List.of(new IngredientAllocation.Source(0,true,Map.of(),Map.of())),3).isEmpty());
    }
}
