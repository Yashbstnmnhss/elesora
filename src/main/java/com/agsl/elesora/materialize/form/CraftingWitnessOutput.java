package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.BindingIdentity;
import com.agsl.elesora.binding.CraftingWitness;
import com.agsl.elesora.binding.MaterialEvidenceAudit;
import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.query.BindingSavedData;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.query.NativeStorageContents;
import com.agsl.elesora.binding.trait.TraitRules;
import com.agsl.elesora.binding.trait.TraitSet;
import com.agsl.elesora.binding.trait.TraitValue;
import com.agsl.elesora.content.ElesoraComponents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.*;

public final class CraftingWitnessOutput {
    private CraftingWitnessOutput() {}

    public static ItemStack attach(ServerLevel level, RecipeHolder<?> recipe, CraftingRecipe crafting,
                                   CraftingInput input, List<ItemStack> remainders, ItemStack output) {
        if (output == null || output.isEmpty() || input == null || remainders == null || input.size() != remainders.size()
                || input.items().stream().anyMatch(stack -> stack.has(ElesoraComponents.INGREDIENT_INVENTORY.get()))
                || output.has(ElesoraComponents.INGREDIENT_INVENTORY.get())) {
            return output;
        }
        var frozen = BindingSavedData.get(level.getServer().overworld());
        if (!frozen.hasSnapshot()) return output;
        var materialEvidence=MaterialEvidenceAudit.snapshot(level.getServer());
        var id = BuiltInRegistries.ITEM.getKey(output.getItem());
        var edges = RecipeGraph.edgesOf(id);
        boolean uncertain=uncertain(materialEvidence,id) || input.items().stream().filter(stack->!stack.isEmpty())
                .anyMatch(stack->uncertain(materialEvidence,BuiltInRegistries.ITEM.getKey(stack.getItem())));
        boolean modeled=modeled(materialEvidence,id) || input.items().stream().filter(stack->!stack.isEmpty())
                .anyMatch(stack->modeled(materialEvidence,BuiltInRegistries.ITEM.getKey(stack.getItem())));
        if (!uncertain && !modeled && !DyeAcquisition.applies(input,output,remainders) && !crafting.isSpecial() && !RecipeGraph.replicas().containsKey(id) && edges.size() <= 1
                && edges.stream().flatMap(edge -> edge.slots().stream()).noneMatch(slot -> slot.candidates().size() > 1)
                && input.items().stream().noneMatch(stack -> stack.has(ElesoraComponents.CRAFTING_WITNESS.get()) || stack.has(ElesoraComponents.BIOLOGICAL_ACQUISITION.get()))) {
            return output;
        }
        var sources = new ArrayList<CraftingWitness.Reference>();
        var returned = new ArrayList<CraftingWitness.Reference>();
        long fingerprint = frozen.witnessFingerprint();
        try {
            for (int slot = 0; slot < input.size(); slot++) {
                var item = input.getItem(slot);
                var remainder = remainders.get(slot);
                if (item.isEmpty()) {
                    if (!remainder.isEmpty()) {
                        return output;
                    }
                    continue;
                }
                sources.add(reference(item, 1, fingerprint,materialEvidence));
                if (!remainder.isEmpty()) {
                    returned.add(reference(remainder, remainder.getCount(), fingerprint,materialEvidence));
                }
            }
            var recipeType = BuiltInRegistries.RECIPE_TYPE.getKey(crafting.getType());
            var inferred = CraftingWitness.unanimousTraits(recipeType == null ? "" : recipeType.toString(),
                    sources, returned, TraitRules.all());
            var observed=new ArrayList<>(observations(output));
            observed.addAll(DyeAcquisition.observations(input,output,remainders));
            if(uncertain(materialEvidence,id) || modeled(materialEvidence,id)) observed.add(new CraftingWitness.Observation("material_support",supportName(materialEvidence,id)));
            var witness = new CraftingWitness(fingerprint, recipe.id(), id, output.getCount(), sources, returned, inferred, observed);
            var result = output.copy();
            result.set(ElesoraComponents.CRAFTING_WITNESS.get(), witness);
            return result;
        } catch (ArithmeticException | IllegalArgumentException error) {
            return output;
        }
    }

    static TraitSet calibratedTraits(ItemStack stack, long fingerprint) {
        if (stack == null || stack.isEmpty()) {
            return TraitSet.EMPTY;
        }
        if (!stack.has(ElesoraComponents.COMPOSITION.get())) return TraitSet.EMPTY;
        try {
            var reference = reference(stack, 1, fingerprint,Map.of());
            return reference.evidence() == CraftingWitness.Evidence.INSTANCE
                    ? reference.identity().orElseThrow().traits() : TraitSet.EMPTY;
        } catch (IllegalArgumentException invalidObservation) {
            return TraitSet.EMPTY;
        }
    }

    private static boolean uncertain(Map<ResourceLocation,MaterialEvidenceAudit.Evidence> evidence,ResourceLocation id) {
        var item=evidence.get(id);
        return item==null || !MaterialEvidenceAudit.hasConstrainedReference(item.support());
    }

    private static boolean modeled(Map<ResourceLocation,MaterialEvidenceAudit.Evidence> evidence,ResourceLocation id) {
        var value=evidence.get(id);
        return value!=null && MaterialEvidenceAudit.functionalModel(value.support());
    }

    private static String supportName(Map<ResourceLocation,MaterialEvidenceAudit.Evidence> evidence,ResourceLocation id) {
        var item=evidence.get(id);
        return item==null?"UNAVAILABLE":item.support().name();
    }

    private static CraftingWitness.Reference reference(ItemStack stack, int count, long fingerprint,
                                                         Map<ResourceLocation,MaterialEvidenceAudit.Evidence> materialEvidence) {
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        var observations = new ArrayList<>(observations(stack));
        var acquisition=stack.get(ElesoraComponents.BIOLOGICAL_ACQUISITION.get());
        if(acquisition!=null)observations.add(new CraftingWitness.Observation(acquisition.worldIdentity()==fingerprint?"biological_acquisition":"historical_biological_acquisition",acquisition.observation()));
        var prior=stack.get(ElesoraComponents.CRAFTING_WITNESS.get());
        if(prior!=null && prior.output().equals(id)) {
            var earlierDye=prior.outputObservations().stream().filter(o->o.key().equals("native_dye_input_count") || o.key().equals("historical_dye_input_count") || o.key().equals("native_dye_wash") || o.key().equals("dye_history_incomplete")).limit(16).toList();
            for(var o:earlierDye)if(observations.size()<47)observations.add(new CraftingWitness.Observation("upstream_"+o.key(),o.value()));
            var inherited=prior.inputs().stream().flatMap(ref->ref.observations().stream()).filter(o->o.key().equals("biological_acquisition") || o.key().equals("upstream_biological_acquisition") || o.key().equals("historical_biological_acquisition")).distinct().limit(17).toList();
            int allowance=Math.min(16,Math.max(0,63-observations.size()));
            inherited.stream().limit(allowance).map(o->new CraftingWitness.Observation(prior.worldIdentity()==fingerprint && !o.key().equals("historical_biological_acquisition")?"upstream_biological_acquisition":"historical_biological_acquisition",o.value())).distinct().forEach(observations::add);
            if(inherited.size()>allowance && observations.size()<64)observations.add(new CraftingWitness.Observation("upstream_acquisition_truncated","true"));
        }
        var composition = stack.get(ElesoraComponents.COMPOSITION.get());
        if ((composition==null || composition.empty()) && uncertain(materialEvidence,id)) {
            observations.add(new CraftingWitness.Observation("material_support",supportName(materialEvidence,id)));
            return new CraftingWitness.Reference(id,count,CraftingWitness.Evidence.UNKNOWN,Optional.empty(),observations);
        }
        if (stack.has(ElesoraComponents.CONTENT_CELL.get())
                || stack.has(ElesoraComponents.INGREDIENT_INVENTORY.get())
                || stack.has(DataComponents.POTION_CONTENTS) || stack.has(DataComponents.SUSPICIOUS_STEW_EFFECTS) || stack.has(DataComponents.FIREWORKS)
                || stack.has(DataComponents.FIREWORK_EXPLOSION) || hasChangingMaterialState(stack)) {
            return new CraftingWitness.Reference(id, count, CraftingWitness.Evidence.UNKNOWN, Optional.empty(), observations);
        }
        if ((composition==null || composition.empty()) && modeled(materialEvidence,id))
            observations.add(new CraftingWitness.Observation("material_support",supportName(materialEvidence,id)));
        var identity = composition != null && !composition.empty()
                ? Optional.of(new BindingIdentity(composition.identity())) : CompositionStore.identityOf(id);
        if (identity.isEmpty()) {
            return new CraftingWitness.Reference(id, count, CraftingWitness.Evidence.UNKNOWN, Optional.empty(), observations);
        }
        var old = identity.orElseThrow();
        var traits = new TreeMap<>(old.traits().values());
        var witness = stack.get(ElesoraComponents.CRAFTING_WITNESS.get());
        if (witness != null && witness.worldIdentity() == fingerprint && witness.output().equals(id)) {
            witness.inferredTraits().values().forEach((key,value)->{
                if(key.equals(ResourceLocation.parse("elesora:color")) && stack.is(net.minecraft.tags.ItemTags.DYEABLE) && !stack.has(DataComponents.DYED_COLOR))return;
                traits.putIfAbsent(key,value);
            });
        }
        var color = stack.get(DataComponents.DYED_COLOR);
        if (color != null) {
            int rgb = color.rgb();
            var key = ResourceLocation.parse("elesora:color");
            var rule = TraitRules.all().get(key);
            var value = new TraitValue.Vector(List.of((double)((rgb >>> 16) & 255), (double)((rgb >>> 8) & 255), (double)(rgb & 255)));
            if (rule != null && rule.accepts(value)) {
                traits.put(key, value);
            }
        }
        var evidence = composition != null && !composition.empty() ? CraftingWitness.Evidence.INSTANCE : CraftingWitness.Evidence.REFERENCE;
        return new CraftingWitness.Reference(id, count, evidence, Optional.of(new BindingIdentity(old.species(), new TraitSet(traits))), observations);
    }
    private static boolean hasChangingMaterialState(ItemStack stack) {
        var patterns = stack.get(DataComponents.BANNER_PATTERNS);
        var decorations = stack.get(DataComponents.POT_DECORATIONS);
        return stack.has(DataComponents.BASE_COLOR) || (patterns != null && !patterns.layers().isEmpty())
                || (decorations != null && !decorations.equals(net.minecraft.world.level.block.entity.PotDecorations.EMPTY))
                || !NativeStorageContents.of(stack).isEmpty();
    }

    private static List<CraftingWitness.Observation> observations(ItemStack stack) {
        var result = new ArrayList<CraftingWitness.Observation>();
        var potion = stack.get(DataComponents.POTION_CONTENTS);
        if (potion != null) {
            potion.potion().flatMap(holder -> holder.unwrapKey()).ifPresent(key ->
                    result.add(new CraftingWitness.Observation("potion",key.location().toString())));
            for (var effect : potion.getAllEffects()) {
                effect.getEffect().unwrapKey().ifPresent(key -> result.add(new CraftingWitness.Observation(
                        "potion_effect", key.location() + "|amplifier=" + effect.getAmplifier() + "|duration=" + effect.getDuration())));
            }
        }
        var stew=stack.get(DataComponents.SUSPICIOUS_STEW_EFFECTS);
        if (stew!=null) {
            for (var effect:stew.effects()) {
                effect.effect().unwrapKey().ifPresent(key->result.add(new CraftingWitness.Observation(
                        "stew_effect",key.location()+"|duration="+effect.duration())));
            }
        }
        var color = stack.get(DataComponents.DYED_COLOR);
        if (color != null) {
            result.add(new CraftingWitness.Observation("dyed_rgb",String.format(Locale.ROOT,"#%06X",color.rgb() & 0xFFFFFF)));
        }
        var patterns = stack.get(DataComponents.BANNER_PATTERNS);
        if (patterns != null) {
            for (int i = 0; i < patterns.layers().size(); i++) {
                var layer = patterns.layers().get(i);
                var pattern = layer.pattern().unwrapKey().map(key -> key.location().toString()).orElse("unregistered");
                result.add(new CraftingWitness.Observation("banner_layer", i + "|" + pattern + "|" + layer.color().getName()));
            }
        }
        var base = stack.get(DataComponents.BASE_COLOR);
        if (base != null) result.add(new CraftingWitness.Observation("base_color", base.getName()));
        var decorations = stack.get(DataComponents.POT_DECORATIONS);
        if (decorations != null) {
            var sides = decorations.ordered();
            for (int i = 0; i < sides.size(); i++) {
                result.add(new CraftingWitness.Observation("pot_side", i + "|" + BuiltInRegistries.ITEM.getKey(sides.get(i))));
            }
        }
        for (var held:NativeStorageContents.of(stack)) {
            result.add(new CraftingWitness.Observation(held.kind().equals("bundle")?"bundle_stack":"contained_stack",held.slot()+"|"
                    +held.item()+"|count="+held.count()));
        }
        var explosion = stack.get(DataComponents.FIREWORK_EXPLOSION);
        if (explosion != null) observeExplosion(result, "star", explosion);
        var fireworks = stack.get(DataComponents.FIREWORKS);
        if (fireworks != null) {
            result.add(new CraftingWitness.Observation("firework_flight",Integer.toString(fireworks.flightDuration())));
            for (int i = 0; i < fireworks.explosions().size(); i++) {
                observeExplosion(result, Integer.toString(i), fireworks.explosions().get(i));
            }
        }
        var mapProcessing = stack.get(DataComponents.MAP_POST_PROCESSING);
        if (mapProcessing != null) result.add(new CraftingWitness.Observation("map_processing", mapProcessing.name()));
        var map = stack.get(DataComponents.MAP_ID);
        if (map != null) result.add(new CraftingWitness.Observation("map_id", Integer.toString(map.id())));
        var book = stack.get(DataComponents.WRITTEN_BOOK_CONTENT);
        if (book != null) {
            result.add(new CraftingWitness.Observation("book_generation", Integer.toString(book.generation())));
            result.add(new CraftingWitness.Observation("book_pages", Integer.toString(book.pages().size())));
        }
        if (stack.isDamageableItem()) result.add(new CraftingWitness.Observation("durability", stack.getDamageValue() + "/" + stack.getMaxDamage()));
        if (result.size() > 64) throw new IllegalArgumentException("Oversized component observation");
        return List.copyOf(result);
    }

    private static void observeExplosion(List<CraftingWitness.Observation> result,String slot,
                                         net.minecraft.world.item.component.FireworkExplosion value) {
        result.add(new CraftingWitness.Observation("firework_visual",slot+"|"+value.shape().name()
                +"|trail="+value.hasTrail()+"|twinkle="+value.hasTwinkle()));
        for (int i=0;i<value.colors().size();i++) {
            result.add(new CraftingWitness.Observation("firework_color",slot+"|"+i+"|"
                    +String.format(Locale.ROOT,"#%06X",value.colors().getInt(i)&0xFFFFFF)));
        }
        for (int i=0;i<value.fadeColors().size();i++) {
            result.add(new CraftingWitness.Observation("firework_fade",slot+"|"+i+"|"
                    +String.format(Locale.ROOT,"#%06X",value.fadeColors().getInt(i)&0xFFFFFF)));
        }
    }
}
