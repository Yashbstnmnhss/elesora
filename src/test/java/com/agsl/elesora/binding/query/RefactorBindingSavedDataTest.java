package com.agsl.elesora.binding.query;

import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.RootHolder;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RefactorBindingSavedDataTest {
    private static final long SEED = 4242L;
    private static final long FINGERPRINT = 9999L;

    private Map<ResourceLocation, List<ElementCount>> compositionsBefore;
    private Map<ResourceLocation, List<ResourceLocation>> partsBefore;
    private Map<ResourceLocation, ResourceLocation> rootsBefore;

    @BeforeEach
    void snapshot() {
        compositionsBefore = CompositionStore.all();
        partsBefore = PartLedger.slotsAll();
        rootsBefore = RootHolder.all();
    }

    @AfterEach
    void restore() {
        CompositionStore.clear();
        compositionsBefore.forEach(CompositionStore::put);
        PartLedger.clear();
        partsBefore.forEach(PartLedger::put);
        RootHolder.set(rootsBefore);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("elesora", "refactor_r05_" + path);
    }

    private static CompoundTag entry(ListTag list, ResourceLocation id) {
        for (int i = 0; i < list.size(); i++) {
            CompoundTag item = list.getCompound(i);
            if (id.toString().equals(item.getString("id"))) {
                return item;
            }
        }
        throw new AssertionError("missing entry for " + id);
    }

    private static List<ElementCount> counts(CompoundTag item) {
        ListTag list = item.getList("counts", Tag.TAG_COMPOUND);
        List<ElementCount> result = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag one = list.getCompound(i);
            result.add(new ElementCount(one.getInt("element"), one.getInt("variant"), one.getInt("count")));
        }
        return List.copyOf(result);
    }

    private static List<ResourceLocation> slots(CompoundTag item) {
        ListTag list = item.getList("slots", Tag.TAG_STRING);
        List<ResourceLocation> result = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            result.add(ResourceLocation.parse(list.getString(i)));
        }
        return List.copyOf(result);
    }

    private static BindingSavedData captured() {
        BindingSavedData data = new BindingSavedData();
        data.capture(SEED, FINGERPRINT);
        return data;
    }

    @Test
    void compositionsDefaultVariantRoundTrips() {
        ResourceLocation target = id("default_variant");
        List<ElementCount> original = List.of(new ElementCount(3, 0, 2), new ElementCount(7, 0, 1));
        CompositionStore.put(target, original);

        BindingSavedData data = captured();
        CompoundTag first = data.save(new CompoundTag(), null);
        BindingSavedData restored = BindingSavedData.load(first, null);
        CompoundTag second = restored.save(new CompoundTag(), null);

        assertEquals(first, second);
        assertTrue(restored.matches(SEED, FINGERPRINT));
        assertFalse(restored.stale(SEED, FINGERPRINT));
        assertEquals(SEED, restored.seed());
        assertEquals(FINGERPRINT, restored.fingerprint());
        assertEquals(data.recipes(), restored.recipes());
        assertTrue(restored.ids().contains(target));

        CompoundTag item = entry(first.getList("compositions", Tag.TAG_COMPOUND), target);
        List<ElementCount> read = counts(item);
        assertEquals(original, read);
        assertEquals(2, read.size());
        assertEquals(3, read.get(0).elementIndex());
        assertEquals(0, read.get(0).variantId());
        assertEquals(2, read.get(0).count());
        assertEquals(7, read.get(1).elementIndex());
        assertEquals(0, read.get(1).variantId());
        assertEquals(1, read.get(1).count());
        assertEquals(new ElementCount(3, 0, 2), counts(entry(second.getList("compositions", Tag.TAG_COMPOUND), target)).get(0));
    }

    @Test
    void partsAndRootsRoundTrip() {
        ResourceLocation target = id("parts_roots");
        ResourceLocation ingot = ResourceLocation.parse("minecraft:iron_ingot");
        ResourceLocation stick = ResourceLocation.parse("minecraft:stick");
        List<ResourceLocation> originalSlots = List.of(ingot, ingot, ingot, stick);
        PartLedger.put(target, originalSlots);
        Map<ResourceLocation, ResourceLocation> combined = new LinkedHashMap<>(rootsBefore);
        combined.put(target, ingot);
        RootHolder.set(combined);

        BindingSavedData data = captured();
        CompoundTag first = data.save(new CompoundTag(), null);
        BindingSavedData restored = BindingSavedData.load(first, null);
        CompoundTag second = restored.save(new CompoundTag(), null);

        assertEquals(first, second);
        assertEquals(data.recipes(), restored.recipes());
        assertTrue(restored.parts() >= 1);
        assertTrue(restored.roots() >= 1);

        CompoundTag partItem = entry(first.getList("parts", Tag.TAG_COMPOUND), target);
        assertEquals(originalSlots, slots(partItem));
        assertEquals(List.of(ingot, ingot, ingot, stick), slots(entry(second.getList("parts", Tag.TAG_COMPOUND), target)));

        CompoundTag rootItem = entry(first.getList("roots", Tag.TAG_COMPOUND), target);
        assertEquals(target.toString(), rootItem.getString("id"));
        assertEquals(ingot.toString(), rootItem.getString("root"));
        assertEquals(ingot.toString(), entry(second.getList("roots", Tag.TAG_COMPOUND), target).getString("root"));
    }

    @Test
    void compositionsSameElementDifferentVariantRoundTrip() {
        ResourceLocation target = id("variant_pair");
        List<ElementCount> original = List.of(new ElementCount(3, 0, 2), new ElementCount(3, 1, 2));
        CompositionStore.put(target, original);

        BindingSavedData data = captured();
        CompoundTag first = data.save(new CompoundTag(), null);
        BindingSavedData restored = BindingSavedData.load(first, null);
        CompoundTag second = restored.save(new CompoundTag(), null);

        assertTrue(restored.ids().contains(target));
        assertEquals(first, second);

        CompoundTag firstItem = entry(first.getList("compositions", Tag.TAG_COMPOUND), target);
        List<ElementCount> before = counts(firstItem);
        List<ElementCount> after = counts(entry(second.getList("compositions", Tag.TAG_COMPOUND), target));
        assertEquals(before, after);
        assertEquals(2, before.size());
        assertEquals(3, before.get(0).elementIndex());
        assertEquals(2, before.get(0).count());
        assertEquals(3, before.get(1).elementIndex());
        assertEquals(2, before.get(1).count());
        assertEquals(1, original.get(1).variantId());
        assertNotEquals(original.get(0), original.get(1));
        assertEquals(0, before.get(0).variantId());
        assertEquals(original, before);
        assertEquals(original, after);
        ListTag stored = firstItem.getList("counts", Tag.TAG_COMPOUND);
        assertFalse(stored.getCompound(0).contains("variant"));
        assertEquals(1, stored.getCompound(1).getInt("variant"));
        assertTrue(restored.matches(SEED, FINGERPRINT));
        stored.getCompound(1).putInt("variant", -1);
        assertThrows(IllegalArgumentException.class, () -> BindingSavedData.load(first, null));
        stored.getCompound(1).putString("variant", "1");
        assertThrows(IllegalArgumentException.class, () -> BindingSavedData.load(first, null));
    }

    @Test
    void oldSchemaRoundTripsWithoutFabricatingVariants() {
        ResourceLocation target = id("old_schema");
        CompoundTag old = new CompoundTag();
        old.putLong("seed", 77L);
        old.putLong("fingerprint", 88L);
        old.putInt("schema", 29);
        old.putInt("recipes", 4);

        ListTag compositionList = new ListTag();
        CompoundTag composition = new CompoundTag();
        composition.putString("id", target.toString());
        ListTag countList = new ListTag();
        CompoundTag one = new CompoundTag();
        one.putInt("element", 5);
        one.putInt("count", 3);
        countList.add(one);
        composition.put("counts", countList);
        compositionList.add(composition);
        old.put("compositions", compositionList);

        ListTag partList = new ListTag();
        CompoundTag part = new CompoundTag();
        part.putString("id", target.toString());
        ListTag slotList = new ListTag();
        slotList.add(StringTag.valueOf("minecraft:stick"));
        part.put("slots", slotList);
        partList.add(part);
        old.put("parts", partList);

        ListTag rootList = new ListTag();
        CompoundTag root = new CompoundTag();
        root.putString("id", target.toString());
        root.putString("root", "minecraft:iron_ingot");
        rootList.add(root);
        old.put("roots", rootList);

        BindingSavedData restored = BindingSavedData.load(old, null);
        CompoundTag resaved = restored.save(new CompoundTag(), null);

        assertEquals(old, resaved);
        assertEquals(29, restored.schema());
        assertEquals(77L, restored.seed());
        assertEquals(88L, restored.fingerprint());
        assertEquals(4, restored.recipes());
        assertFalse(restored.matches(77L, 88L));
        assertTrue(restored.stale(77L, 88L));
        assertTrue(restored.ids().contains(target));
        assertEquals(List.of(new ElementCount(5, 0, 3)), counts(entry(old.getList("compositions", Tag.TAG_COMPOUND), target)));
        assertFalse(entry(old.getList("compositions", Tag.TAG_COMPOUND), target).contains("variant"));
        assertEquals(List.of(ResourceLocation.parse("minecraft:stick")), slots(entry(old.getList("parts", Tag.TAG_COMPOUND), target)));
    }
}
