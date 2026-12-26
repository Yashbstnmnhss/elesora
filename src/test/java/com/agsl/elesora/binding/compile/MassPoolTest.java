package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.IngredientInventory;
import com.agsl.elesora.binding.compile.IngredientAllocation.Amount;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class MassPoolTest {
    private static final ResourceLocation SOURCE = ResourceLocation.parse("elesora:actual_input");
    private static final ResourceLocation BOUNDARY = ResourceLocation.parse("elesora:open_process");
    private static final SpeciesIdentity ID = new SpeciesIdentity(List.of(new ElementCount(0, 1, 2)), Optional.empty());
    private static final UnitCalibration.MassBasis BASIS = new UnitCalibration.MassBasis("basis-a", Map.of(
            new ElementVariantKey(0, 1), Amount.of(3, 1)));

    @Test
    void independentMolesExposeDeficitAndUnrepresentedMassWithoutInventingSpecies() {
        var pure = MassPool.fromMoles(ID, Amount.of(2,1), Amount.of(12,1), BASIS, Optional.empty());
        assertEquals(MassPool.Status.CLOSED, pure.status());
        assertEquals(Amount.of(12,1), pure.represented().orElseThrow());
        var extra = MassPool.fromMoles(ID, Amount.of(2,1), Amount.of(14,1), BASIS, Optional.empty());
        assertEquals(MassPool.Status.UNREPRESENTED_MASS, extra.status());
        assertEquals(Amount.of(2,1), extra.difference().orElseThrow());
        assertTrue(extra.pool().isEmpty());
        var deficit = MassPool.fromMoles(ID, Amount.of(2,1), Amount.of(11,1), BASIS, Optional.empty());
        assertEquals(MassPool.Status.DEFICIT, deficit.status());
        assertEquals(Amount.of(1,1), deficit.difference().orElseThrow());
    }

    @Test
    void explicitlyDeclaredPoolMustMatchIndependentTotalAndBasis() {
        var pool = new MassPool.Pool("basis-a", SOURCE, Amount.of(2,1));
        var account = MassPool.fromMoles(ID, Amount.of(2,1), Amount.of(14,1), BASIS, Optional.of(pool));
        assertEquals(MassPool.Status.ACCOUNTED_POOL, account.status());
        assertEquals(MassPool.Status.POOL_MISMATCH, MassPool.fromMoles(ID, Amount.of(2,1), Amount.of(15,1), BASIS, Optional.of(pool)).status());
        var other = new MassPool.Pool("other", SOURCE, Amount.of(2,1));
        assertEquals(MassPool.Status.POOL_MISMATCH, MassPool.fromMoles(ID, Amount.of(2,1), Amount.of(14,1), BASIS, Optional.of(other)).status());
        assertEquals(pool, MassPool.CODEC.parse(JsonOps.INSTANCE, MassPool.CODEC.encodeStart(JsonOps.INSTANCE,pool).getOrThrow()).getOrThrow());
        var inventory = new IngredientInventory("basis-a", List.of(new IngredientInventory.Part(SOURCE,List.of(new IngredientInventory.Entry(ID,Amount.of(1,1))))));
        assertEquals(MassPool.Status.ACCOUNTED_POOL, MassPool.fromInventory(inventory,2,Amount.of(14,1),BASIS,Optional.of(pool)).status());
        assertEquals(MassPool.Status.UNVERIFIED, MassPool.fromInventory(inventory,2,null,BASIS,Optional.of(pool)).status());
    }

    @Test
    void releaseRequiresOpenBoundaryAndAccountsForEveryRationalUnit() {
        var pool = new MassPool.Pool("basis-a", SOURCE, Amount.of(7,3));
        assertTrue(MassPool.planRelease(pool,Amount.of(1,3),BOUNDARY,false,BASIS).isEmpty());
        assertTrue(MassPool.planRelease(pool,Amount.of(8,3),BOUNDARY,true,BASIS).isEmpty());
        var release = MassPool.planRelease(pool,Amount.of(1,3),BOUNDARY,true,BASIS).orElseThrow();
        assertEquals(pool.mass(),release.released().add(release.remaining().orElseThrow().mass()));
        assertTrue(MassPool.planRelease(pool,pool.mass(),BOUNDARY,true,BASIS).orElseThrow().remaining().isEmpty());
    }
}
