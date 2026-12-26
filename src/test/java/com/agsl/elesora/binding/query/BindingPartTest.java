package com.agsl.elesora.binding.query;

import com.agsl.elesora.binding.BindingIdentity;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.trait.TraitSet;
import com.agsl.elesora.binding.trait.TraitValue;
import com.agsl.elesora.binding.view.ContainerView;
import com.agsl.elesora.binding.view.ContainerContentSpec;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class BindingPartTest {
    private static ResourceLocation id(String name) {
        return ResourceLocation.parse("elesora:" + name);
    }

    private static BindingIdentity wood(String species) {
        return new BindingIdentity(new SpeciesIdentity(List.of(new ElementCount(0, 1)), Optional.empty()),
                new TraitSet(Map.of(id("wood"), new TraitValue.Symbol(id(species)))));
    }

    @Test
    void capturedPartsKeepIndependentIdentityAndMultiplicity() {
        var before = CompositionStore.allIdentities();
        var ledger = PartLedger.slotsAll();
        try {
            var target = id("assembly_probe");
            var a = id("head_probe");
            var b = id("handle_probe");
            var oak = wood("oak");
            var birch = wood("birch");
            CompositionStore.putIdentity(a, oak);
            CompositionStore.putIdentity(b, birch);
            PartLedger.put(target, List.of(a,a,a,b,b));
            var view = BindingView.capture();
            CompositionStore.putIdentity(b, oak);
            var parts = view.partIdentities(target, ContainerView.NONE, true);
            assertEquals(List.of(new BindingPart("head", a.toString(), 3, Optional.of(oak), true),
                    new BindingPart("handle", b.toString(), 2, Optional.of(birch), true)), parts);
            assertNotEquals(parts.getFirst().identity(), parts.getLast().identity());
        } finally {
            CompositionStore.clear();
            before.forEach(CompositionStore::putIdentity);
            PartLedger.clear();
            ledger.forEach(PartLedger::put);
        }
    }

    @Test
    void additiveContentProjectionPartitionsRatherThanRepeatingTheAggregate() {
        var shell=id("test_shell");
        var base=id("test_base");
        var additive=id("test_additive");
        var target=id("test_product");
        var spec=new ContainerContentSpec(id("content/partition_probe"), Map.of(), null, base);
        var shellCounts=List.of(new ElementCount(0, 1));
        var baseCounts=List.of(new ElementCount(1, 2));
        var additiveCounts=List.of(new ElementCount(2, 1));
        var total=ContainerContentSpec.combine(shellCounts, ContainerContentSpec.combine(baseCounts, additiveCounts));
        ContainerContentSpec.Holder.set(List.of(spec));
        try {
            var view=BindingView.of(1L, Map.of(shell,shellCounts,base,baseCounts,additive,additiveCounts,target,total),
                    Map.of(target,List.of(shell,base,additive)), Map.of());
            var content=new ContainerView.Content("shell",shell,"partition_probe",List.of(additive),java.util.Set.of(),1);
            var parts=view.partIdentities(target,content,false);
            assertEquals(3,parts.size());
            assertEquals(baseCounts,parts.get(1).identity().orElseThrow().species().counts());
            assertEquals(additiveCounts,parts.get(2).identity().orElseThrow().species().counts());
            assertEquals(ContainerContentSpec.combine(baseCounts,additiveCounts),
                    ContainerContentSpec.frozenIdentity(target,content,view).orElseThrow().species().counts());
        } finally {
            ContainerContentSpec.Holder.set(List.of());
        }
    }

    @Test
    void containerShellAndUnknownContentStaySeparateWithoutGuessing() {
        var target = id("container_probe");
        var shell = id("shell_probe");
        var ingredient = id("ingredient_probe");
        var counts = List.of(new ElementCount(0, 1));
        var view = BindingView.of(1L, Map.of(shell, counts, ingredient, counts),
                Map.of(target, List.of(shell, ingredient, ingredient)), Map.of());
        var result = view.partIdentities(target, new ContainerView.Content("shell", shell, "synthetic_content"), false);
        assertEquals(List.of("shell", "content", "ingredient"), result.stream().map(BindingPart::role).toList());
        assertTrue(result.get(0).identity().isPresent());
        assertTrue(result.get(1).identity().isEmpty());
        assertEquals(2, result.get(2).count());
        assertTrue(result.get(2).witness());
        assertFalse(result.get(0).witness());
    }
    @Test
    void explicitlyUncharacterizedPayloadNeverReceivesAFormula() {
        var shell=id("partial_shell");
        var target=id("partial_bottle");
        var json=com.google.gson.JsonParser.parseString("{\"id\":\"elesora:content/partial_probe\",\"uncharacterized\":true}");
        var spec=ContainerContentSpec.decode(json).getOrThrow();
        var previous=ContainerContentSpec.Holder.all();
        try {
            ContainerContentSpec.Holder.set(List.of(spec));
            var counts=List.of(new ElementCount(0,1));
            var view=BindingView.of(1L,Map.of(shell,counts),Map.of(),Map.of());
            var content=new ContainerView.Content("shell",shell,"partial_probe");
            assertTrue(ContainerContentSpec.uncharacterized(content));
            assertTrue(ContainerContentSpec.resolve(null,target,content,k->List.of()).isEmpty());
            var parts=view.partIdentities(target,content,false);
            assertTrue(parts.getFirst().identity().isPresent());
            assertTrue(parts.getLast().identity().isEmpty());
            assertTrue(ContainerContentSpec.decode(com.google.gson.JsonParser.parseString(
                    "{\"id\":\"elesora:content/invalid\",\"uncharacterized\":true,\"profile\":{\"energy\":1}}")).error().isPresent());
        } finally { ContainerContentSpec.Holder.set(previous); }
    }
}
