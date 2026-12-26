package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.compile.IngredientAllocation.Amount;
import com.agsl.elesora.binding.compile.UnitCalibration;
import com.agsl.elesora.binding.query.BindingSavedData;
import com.agsl.elesora.binding.query.WorldMassBasisSavedData;
import com.agsl.elesora.binding.query.NativeStorageContents;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

import java.util.*;

public final class StackMaterialObservation {
    private StackMaterialObservation() {}
    public enum Status { OWNED_INVENTORY, OWNED_LEDGER_ONLY, MATERIALIZED_FORM, REFERENCE_FORM_MODEL, UNMEASURED, INCOMPATIBLE_BASIS }
    public record Readout(ResourceLocation item,int count,long bindingFingerprint,Status status,Optional<Amount> mass,
                          String basisFingerprint,List<String> sourceQuantities) {}

    public static Optional<Readout> observe(ServerLevel level,ItemStack stack) {
        if(level==null || stack==null || stack.isEmpty()) return Optional.empty();
        var saved=BindingSavedData.get(level.getServer().overworld());
        if(!saved.hasSnapshot()) return Optional.empty();
        var table=ElementTableHolder.get();
        var id=BuiltInRegistries.ITEM.getKey(stack.getItem());
        var basis=table==null?null:WorldMassBasisSavedData.get(level.getServer().overworld()).compatible(table).orElse(null);
        long fingerprint=saved.witnessFingerprint();
        var inventory=stack.get(ElesoraComponents.INGREDIENT_INVENTORY.get());
        if(inventory!=null) {
            var mass=basis==null?Optional.<UnitCalibration.InventoryMass>empty():UnitCalibration.inventoryMass(inventory,stack.getCount(),basis.basis());
            if(mass.isEmpty()) return Optional.of(new Readout(id,stack.getCount(),fingerprint,Status.INCOMPATIBLE_BASIS,
                    Optional.empty(),inventory.basisFingerprint(),List.of()));
            var rows=new ArrayList<String>();
            for(var part:inventory.parts()) for(var entry:part.entries()) rows.add(part.source()+" "+entry.identity().key()+" mol="+format(entry.amount().multiply(stack.getCount())));
            for(var pool:inventory.pools()) rows.add("uncharacterized:"+pool.source()+" mass="+format(pool.mass().multiply(stack.getCount())));
            var coating=stack.get(ElesoraComponents.OWNED_COATING.get());
            var acquiredCoating=stack.get(ElesoraComponents.COATING_ACQUISITION.get());
            if(acquiredCoating!=null)rows.add("coating_acquisition:"+acquiredCoating.observation());
            if(coating!=null)rows.add("unmeasured_coating:"+coating+" count="+stack.getCount()+" mass=UNMEASURED");
            boolean separated=coating!=null || stack.has(ElesoraComponents.CONTENT_CELL.get()) || stack.has(ElesoraComponents.FINISH_ASSEMBLY.get())
                    || !NativeStorageContents.of(stack).isEmpty();
            return Optional.of(new Readout(id,stack.getCount(),fingerprint,separated?Status.OWNED_LEDGER_ONLY:Status.OWNED_INVENTORY,
                    Optional.of(mass.orElseThrow().total()),basis.basis().fingerprint(),List.copyOf(rows)));
        }
        if(basis!=null) {
            var units=WorldFormUnits.get(level);
            var actual=FormUnitCalibration.one(stack,table,basis,units);
            if(actual.isPresent()) {
                var value=actual.orElseThrow();
                return Optional.of(new Readout(id,stack.getCount(),fingerprint,Status.MATERIALIZED_FORM,
                        Optional.of(value.unitMass().multiply(stack.getCount())),value.basisFingerprint(),List.of(value.identity().key()
                        +" mol="+format(value.unitMoles().multiply(stack.getCount())))));
            }
            var reference=BindingFormCalibration.one(stack,table,basis,units);
            if(reference.isPresent()) {
                var quantity=reference.orElseThrow().quantity();
                return Optional.of(new Readout(id,stack.getCount(),fingerprint,Status.REFERENCE_FORM_MODEL,
                        Optional.of(quantity.unitMass().multiply(stack.getCount())),quantity.basisFingerprint(),List.of(quantity.identity().key()
                        +" reference_mol="+format(quantity.unitMoles().multiply(stack.getCount())))));
            }
        }
        var sources=com.agsl.elesora.materialize.FoodAcquisitionObservation.sources(stack,fingerprint).stream().map(source->"biological_acquisition:"+source).toList();
        return Optional.of(new Readout(id,stack.getCount(),fingerprint,Status.UNMEASURED,Optional.empty(),"",sources));
    }

    private static String format(Amount amount) { return amount.numerator()+"/"+amount.denominator(); }

    public static List<String> lines(Readout value) {
        var lines=new ArrayList<String>();
        lines.add("stack measurement: "+value.item()+" x"+value.count()+" status="+value.status()+" binding_revision="+value.bindingFingerprint());
        value.mass().ifPresent(mass->lines.add("ledger_or_model_mass="+format(mass)+" (world mass units) basis="+value.basisFingerprint()));
        value.sourceQuantities().stream().limit(12).forEach(lines::add);
        if(value.sourceQuantities().size()>12) lines.add("additional entries="+(value.sourceQuantities().size()-12));
        if(value.status()==Status.REFERENCE_FORM_MODEL) lines.add("Independent reference model only; no owned inventory asserted.");
        if(value.status()==Status.OWNED_LEDGER_ONLY) lines.add("Ledger mass excludes separate native or material content.");
        return List.copyOf(lines);
    }
}
