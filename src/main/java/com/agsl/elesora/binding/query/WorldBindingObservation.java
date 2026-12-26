package com.agsl.elesora.binding.query;

import com.agsl.elesora.binding.BindingIdentity;
import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.MaterialEvidenceAudit;
import com.agsl.elesora.binding.compile.IngredientAllocation.Amount;
import com.agsl.elesora.binding.compile.MassReferenceAudit;
import com.agsl.elesora.binding.compile.UnitCalibration;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import com.agsl.elesora.platform.FinishInteractions;
import com.agsl.elesora.materialize.form.StackMaterialObservation;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;

import java.util.*;

public final class WorldBindingObservation {
    private WorldBindingObservation() {}

    public record Readout(long worldSeed,long elementSeed,long bindingFingerprint,BlockPos position,
                          ResourceLocation block,String state,ResourceLocation item,int adjacentWaterFaces,boolean waterlogged,
                          Optional<BindingIdentity> identity,String formula,MaterialEvidenceAudit.Support evidence,
                          Optional<Amount> formulaUnitMolarMass,Optional<MassReferenceAudit.Reference> referenceMass,
                          Optional<StackMaterialObservation.Readout> ownedInventory) {}

    public static Optional<Readout> observe(ServerLevel level,BlockPos pos) {
        if(level==null || pos==null || !level.hasChunkAt(pos)) return Optional.empty();
        var saved=BindingSavedData.get(level.getServer().overworld());
        var table=ElementTableHolder.get();
        if(table==null || !saved.hasSnapshot()) return Optional.empty();
        var state=level.getBlockState(pos);
        if(state.isAir()) return Optional.empty();
        var item=BuiltInRegistries.ITEM.getKey(state.getBlock().asItem());
        var block=BuiltInRegistries.BLOCK.getKey(state.getBlock());
        var material=MaterialEvidenceAudit.snapshot(level.getServer()).get(item);
        var evidence=material==null?MaterialEvidenceAudit.Support.UNRESOLVED:material.support();
        var identity=CompositionStore.identityOf(item).filter(value->!value.species().counts().isEmpty()
                && MaterialEvidenceAudit.hasConstrainedReference(evidence));
        var massBasis=WorldMassBasisSavedData.get(level.getServer().overworld()).compatible(table).orElse(null);
        Optional<Amount> molarMass=massBasis==null?Optional.empty():identity.flatMap(value->
                UnitCalibration.fromMoles(value.species(),Amount.of(1,1),massBasis.basis()).map(UnitCalibration.Quantity::molarMass));
        int water=0;
        for(var direction:Direction.values()) {
            var neighbor=pos.relative(direction);
            if(!level.hasChunkAt(neighbor)) return Optional.empty();
            if(level.getFluidState(neighbor).is(FluidTags.WATER)) water++;
        }
        return Optional.of(new Readout(level.getSeed(),table.seed(),saved.witnessFingerprint(),pos.immutable(),block,state.toString(),item,water,
                level.getFluidState(pos).is(FluidTags.WATER),identity,
                identity.map(value->CompositionSolver.formula(table,value.species().counts())).orElse("?"),evidence,molarMass,
                identity.isPresent()?BindingView.capture().massReference(item):Optional.empty(),
                FinishInteractions.placedOwnedStack(level,pos).flatMap(stack->StackMaterialObservation.observe(level,stack))));
    }

    public static Map<ElementVariantKey,Integer> referenceDelta(Readout before,Readout after) {
        if(before==null || after==null || before.elementSeed()!=after.elementSeed() || before.bindingFingerprint()!=after.bindingFingerprint()
                || before.identity().isEmpty() || after.identity().isEmpty()) return Map.of();
        var counts=new TreeMap<ElementVariantKey,Integer>();
        before.identity().orElseThrow().species().counts().forEach(atom->counts.merge(ElementVariantKey.of(atom),atom.count(),Integer::sum));
        after.identity().orElseThrow().species().counts().forEach(atom->counts.merge(ElementVariantKey.of(atom),-atom.count(),Integer::sum));
        counts.values().removeIf(n->n==0);
        return Collections.unmodifiableMap(counts);
    }

    public static List<String> lines(Readout value,boolean revealSeeds) {
        var lines=new ArrayList<String>();
        lines.add("binding observation: "+value.block()+" @ "+value.position().toShortString()+" state="+value.state());
        lines.add("water: adjacent_faces="+value.adjacentWaterFaces()+" internal="+value.waterlogged());
        lines.add("binding_revision="+value.bindingFingerprint()+(revealSeeds?" world_seed="+value.worldSeed()+" element_seed="+value.elementSeed():""));
        lines.add("reference_formula="+value.formula()+" evidence="+value.evidence());
        value.identity().ifPresent(identity-> {
            lines.add("reference_identity="+identity.species().key());
            lines.add("reference_traits="+identity.traits().key());
        });
        value.formulaUnitMolarMass().ifPresent(mass->lines.add("model_molar_mass="+mass.numerator()+"/"+mass.denominator()+" (world mass units per mol)"));
        value.referenceMass().ifPresent(mass->lines.add("static_unit_mass="+mass.unitMass()+" status="+mass.status()));
        if (value.ownedInventory().isPresent()) {
            lines.add("Actual placed quantity: recorded owner inventory");
            lines.addAll(StackMaterialObservation.lines(value.ownedInventory().orElseThrow()));
        } else lines.add("Actual placed quantity: UNMEASURED; formula and mass above are model references, not owned inventory.");
        return List.copyOf(lines);
    }
}
