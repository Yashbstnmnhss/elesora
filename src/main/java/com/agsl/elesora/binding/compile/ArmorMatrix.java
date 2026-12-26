package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.*;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.source.SourceHolder;
import com.agsl.elesora.binding.trait.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import java.util.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;

public final class ArmorMatrix {
    private static final ResourceLocation MATERIAL=ResourceLocation.parse("elesora:armor_material");
    private static final ResourceLocation SLOT=ResourceLocation.parse("elesora:armor_slot");
    private ArmorMatrix() {}

    public record Evidence(ResourceLocation target,ResourceLocation material,ResourceLocation slot,ResourceLocation repairSource) {}

    public static Optional<Evidence> evidence(ResourceLocation id) {
        if (id==null || !BuiltInRegistries.ITEM.containsKey(id)
                || !(BuiltInRegistries.ITEM.get(id) instanceof ArmorItem armor)) return Optional.empty();
        if (RecipeGraph.derived(id) || !(LootSourceHolder.isWorldObtainable(id) || LootSourceHolder.isEntityDrop(id) || SourceHolder.has(id))) {
            return Optional.empty();
        }
        var material=armor.getMaterial().unwrapKey().map(key->key.location()).orElse(null);
        if (material==null) return Optional.empty();
        var candidates=armor.getMaterial().value().repairIngredient().get().getItems();
        var sources=new TreeSet<ResourceLocation>();
        for (ItemStack stack:candidates) {
            if (stack.isEmpty()) continue;
            sources.add(BuiltInRegistries.ITEM.getKey(stack.getItem()));
        }
        if (sources.size()!=1 || sources.contains(id)) return Optional.empty();
        var source=sources.first();
        return Optional.of(new Evidence(id,material,ResourceLocation.fromNamespaceAndPath("minecraft",armor.getType().getSerializedName()),source));
    }

    public static int freeze() {
        if (!BindingCompile.active()) throw new IllegalStateException("Outside binding compilation");
        int applied=0;
        for (var id:BuiltInRegistries.ITEM.keySet().stream().sorted().toList()) {
            var e=evidence(id).orElse(null);
            if (e==null || BindingSolver.ignored(id)) continue;
            var current=CompositionStore.identityOf(id).orElse(null);
            var source=CompositionStore.identityOf(e.repairSource()).orElse(null);
            if (current==null || source==null || source.species().counts().isEmpty()) continue;
            var traits=new TreeMap<>(source.traits().values());
            traits.putAll(current.traits().values());
            var material=new TraitValue.Symbol(e.material());
            var slot=new TraitValue.Symbol(e.slot());
            var materialRule=TraitRules.all().get(MATERIAL);
            var slotRule=TraitRules.all().get(SLOT);
            if (materialRule==null || slotRule==null || !materialRule.accepts(material) || !slotRule.accepts(slot)) continue;
            traits.put(MATERIAL,material);
            traits.put(SLOT,slot);
            CompositionSolver.force(id,source.species().counts());
            CompositionStore.putIdentity(id,new BindingIdentity(source.species(),new TraitSet(traits)));
            PartLedger.put(id,List.of(e.repairSource()));
            applied++;
        }
        return applied;
    }

    public static Optional<Evidence> frozen(ResourceLocation target) {
        var evidence=evidence(target);
        return evidence.filter(e -> PartLedger.slotsOf(target).equals(List.of(e.repairSource()))
                && CompositionStore.identityOf(target).flatMap(armor -> CompositionStore.identityOf(e.repairSource())
                    .map(source -> armor.species().equals(source.species())
                        && new TraitValue.Symbol(e.material()).equals(armor.traits().values().get(MATERIAL))
                        && new TraitValue.Symbol(e.slot()).equals(armor.traits().values().get(SLOT)))).orElse(false));
    }

    public static void writeAudit(Path directory) throws IOException {
        var rows=new ArrayList<String>();
        rows.add("id\tstatus\tarmor_material\tarmor_slot\trepair_matrix_reference");
        for (var id:BuiltInRegistries.ITEM.keySet().stream().sorted().toList()) {
            evidence(id).ifPresent(e->rows.add(String.join("\t",id.toString(),
                    frozen(id).isPresent()?"REPAIR_MATRIX_REFERENCE":"REPAIR_MATRIX_UNVERIFIED",
                    e.material().toString(),e.slot().toString(),e.repairSource().toString())));
        }
        Files.write(directory.resolve("bind_armor_matrix.tsv"),rows);
    }
}
