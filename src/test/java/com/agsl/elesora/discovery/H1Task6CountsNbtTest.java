package com.agsl.elesora.discovery;

import com.agsl.elesora.binding.query.BindingSavedData;
import com.agsl.elesora.substance.compound.Atom;
import com.agsl.elesora.substance.compound.Bond;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.MoleculeGraph;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.compound.StructureHash;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H1Task6CountsNbtTest {
    private static final long HASH = 77L;

    private static Compound compound() {
        List<Atom> atoms = List.of(
                new Atom(0, 0, 0.0F, 0.0F, 0.0F),
                new Atom(1, 1, 1.0F, 0.0F, 0.0F));
        MoleculeGraph graph = new MoleculeGraph(atoms, List.of(new Bond(0, 1, 1.0)));
        List<ElementCount> counts = List.of(
                new ElementCount(3, 0, 2), new ElementCount(3, 4, 1));
        return new Compound("probe@" + HASH, "X3", counts, graph, HASH,
                0.0, 1.0, 1.0, 0.0, 1.0, 1.0, 0.0);
    }

    @Test
    void discoverySavedDataKeepsStructureHashAndVariant() {
        Compound source = compound();
        Observation observation = Observation.of(source);
        Identification identification = new Identification(List.of(
                new MotifLabel("elesora:probe", "annotation")));
        DiscoverySavedData data = new DiscoverySavedData();
        data.record(observation, identification);

        CompoundTag tag = data.save(new CompoundTag(), null);
        ListTag entries = tag.getList("entries", Tag.TAG_COMPOUND);
        assertEquals(1, entries.size());
        CompoundTag id = entries.getCompound(0).getCompound("id");
        assertEquals(HASH, id.getLong("hash"));
        ListTag countsTag = id.getList("counts", Tag.TAG_COMPOUND);
        assertEquals(2, countsTag.size());
        assertEquals(4, countsTag.getCompound(1).getInt("variant"));

        DiscoverySavedData loaded = DiscoverySavedData.load(tag, null);
        assertTrue(loaded.ledger().knows(observation.identity()));
        CompoundIdentity restored = null;
        for (CompoundIdentity candidate : loaded.ledger().entries().keySet()) {
            if (candidate.structureHash() == HASH) {
                restored = candidate;
            }
        }
        assertNotNull(restored);
        assertEquals(HASH, restored.structureHash());
        assertEquals(source.composition(), restored.composition());
        assertTrue(restored.composition().stream().anyMatch(count -> count.variantId() == 4));
    }

    @Test
    void speciesIdentityNbtKeepsStructureHashAndVariant() {
        SpeciesIdentity identity = new SpeciesIdentity(
                List.of(new ElementCount(0, 0, 2), new ElementCount(1, 5, 1)),
                Optional.of(99L));
        CompoundTag tag = new CompoundTag();
        identity.write(tag);
        assertEquals(99L, tag.getLong("structure_hash"));
        ListTag counts = tag.getList("counts", Tag.TAG_COMPOUND);
        assertEquals(2, counts.size());
        assertEquals(5, counts.getCompound(1).getInt("variant"));
        assertEquals(identity, SpeciesIdentity.read(tag));
    }

    @Test
    void bindingSnapshotCountsNbtKeepsVariantWithoutStructure() {
        CompoundTag source = new CompoundTag();
        ListTag compositions = new ListTag();
        CompoundTag item = new CompoundTag();
        item.putString("id", "elesora:probe");
        ListTag counts = new ListTag();
        CompoundTag main = new CompoundTag();
        main.putInt("element", 0);
        main.putInt("count", 2);
        counts.add(main);
        CompoundTag variant = new CompoundTag();
        variant.putInt("element", 0);
        variant.putInt("variant", 6);
        variant.putInt("count", 1);
        counts.add(variant);
        item.put("counts", counts);
        compositions.add(item);
        source.put("compositions", compositions);

        BindingSavedData data = BindingSavedData.load(source, null);
        CompoundTag saved = data.save(new CompoundTag(), null);
        ListTag out = saved.getList("compositions", Tag.TAG_COMPOUND);
        assertEquals(1, out.size());
        ListTag outCounts = out.getCompound(0).getList("counts", Tag.TAG_COMPOUND);
        assertEquals(2, outCounts.size());
        assertEquals(6, outCounts.getCompound(1).getInt("variant"));
        assertFalse(out.getCompound(0).contains("structure_hash"));
    }
}
