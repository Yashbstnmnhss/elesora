package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.*;
import com.agsl.elesora.binding.compile.IngredientAllocation.Amount;
import com.agsl.elesora.binding.compile.UnitCalibration;
import com.agsl.elesora.binding.medium.MediumHolder;
import com.agsl.elesora.binding.domain.Domains;
import com.agsl.elesora.binding.medium.RoleHolder;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.query.WorldMassBasis;
import com.agsl.elesora.binding.query.WorldMassBasisSavedData;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.substance.compound.*;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.WeatheringCopperFullBlock;
import net.minecraft.world.level.block.state.BlockState;
import java.util.*;

/** Exact open-system inventory transfer for the native full-block copper chain.
 * The declared atmosphere is an open source, not a measured finite gas reservoir. */
public final class OwnedCopperReaction {
    private OwnedCopperReaction() {}
    private static final ResourceLocation ROOT=ResourceLocation.parse("minecraft:copper_block");
    private static final ResourceLocation WAX=ResourceLocation.parse("minecraft:honeycomb");
    public record Transition(ItemStack product,IngredientInventory exchanged) {}
    private record Model(ElementTable table,WorldMassBasis basis,BindingFormCalibration.Reference base) {}

    public static boolean isFullCopper(BlockState state) {
        return state.getBlock().getClass()==WeatheringCopperFullBlock.class && state.getValues().isEmpty() && !state.hasBlockEntity();
    }
    private static ResourceLocation id(ItemStack stack) { return BuiltInRegistries.ITEM.getKey(stack.getItem()); }
    private static ResourceLocation id(BlockState state) { return BuiltInRegistries.ITEM.getKey(state.getBlock().asItem()); }
    private static Model model(ServerLevel level) {
        var table=ElementTableHolder.get();
        var basis=table==null?null:WorldMassBasisSavedData.get(level).compatible(table).orElse(null);
        var base=basis==null?null:BindingFormCalibration.one(new ItemStack(Items.COPPER_BLOCK),table,basis,WorldFormUnits.get(level)).orElse(null);
        return base==null?null:new Model(table,basis,base);
    }
    private record Chain(ResourceLocation root,List<ReactionSpec> steps) {}

    private static Chain path(Model model,ResourceLocation target) {
        var chain=new ArrayList<ReactionSpec>();
        var cursor=target;
        var seen=new HashSet<ResourceLocation>();
        while(true) {
            if(!seen.add(cursor))return null;
            var reaction=ReactionHolder.byProduct(cursor);
            if(reaction==null)break;
            if(chain.size()==3 || !"oxidation".equals(reaction.kind()) || reaction.add().isEmpty()
                    || reaction.releaseContent()!=null)return null;
            chain.add(reaction);cursor=reaction.base();
        }
        var item=BuiltInRegistries.ITEM.get(cursor);
        if(!(item instanceof net.minecraft.world.item.BlockItem block)
                || !(block.getBlock() instanceof net.minecraft.world.level.block.WeatheringCopper)
                || !CompositionStore.identityOf(cursor).filter(model.base().proof().identity()::equals).isPresent())return null;
        Collections.reverse(chain);
        return new Chain(cursor,List.copyOf(chain));
    }
    private static Map<ElementVariantKey,Amount> atoms(IngredientInventory inventory) {
        var result=new TreeMap<ElementVariantKey,Amount>();
        for(var part:inventory.parts()) for(var entry:part.entries()) for(var atom:entry.identity().counts())
            result.merge(ElementVariantKey.of(atom),entry.amount().multiply(atom.count()),Amount::add);
        return result;
    }
    private static Optional<Amount> formulaUnits(IngredientInventory inventory,ResourceLocation material) {
        var counts=CompositionStore.get(material);if(counts.isEmpty())return Optional.empty();
        var actual=atoms(inventory);if(actual.size()!=counts.size())return Optional.empty();
        Amount scale=null;
        for(var atom:counts) {
            var quantity=actual.get(ElementVariantKey.of(atom));if(quantity==null)return Optional.empty();
            var next=quantity.divide(atom.count());if(!next.positive() || scale!=null && !next.equals(scale))return Optional.empty();scale=next;
        }
        return Optional.ofNullable(scale);
    }
    private static ResourceLocation source(ReactionSpec reaction,String medium) {
        return ResourceLocation.fromNamespaceAndPath("elesora","atmosphere/"+reaction.id().getNamespace()+"/"+reaction.id().getPath()+"/"+medium);
    }
    private static Optional<IngredientInventory> intake(Model model,ReactionSpec reaction,Amount units) {
        var parts=new ArrayList<IngredientInventory.Part>();
        for(var medium:new TreeMap<>(reaction.add()).entrySet()) {
            if(!Double.isFinite(medium.getValue()) || medium.getValue()<=0 || medium.getValue()>64)return Optional.empty();
            // Use the same integral stoichiometry as ReactionDelta BEFORE gcd reduction.
            int n=Math.max(1,(int)Math.round(medium.getValue()));
            var name=MediumHolder.itemOf(medium.getKey());var location=name==null?null:ResourceLocation.tryParse(name);
            var counts=location==null?List.<ElementCount>of():CompositionStore.get(location);
            if(counts.isEmpty()) {
                int role=RoleHolder.select(model.table(),MediumHolder.roleOf(medium.getKey()));
                if(role<0)return Optional.empty();counts=List.of(new ElementCount(role,0,1));
            }
            var species=new SpeciesIdentity(counts,Optional.empty());
            parts.add(new IngredientInventory.Part(source(reaction,medium.getKey()),List.of(new IngredientInventory.Entry(species,units.multiply(n)))));
        }
        if(parts.isEmpty())return Optional.empty();
        return Optional.of(new IngredientInventory(model.basis().basis().fingerprint(),parts));
    }
    private static IngredientInventory combine(IngredientInventory a,IngredientInventory b) {
        var parts=new ArrayList<>(a.parts());parts.addAll(b.parts());return new IngredientInventory(a.basisFingerprint(),parts);
    }
    private static boolean atmospheric(IngredientInventory.Part part) {
        return part.source().getNamespace().equals("elesora") && part.source().getPath().startsWith("atmosphere/");
    }

    private static Optional<IngredientInventory> core(Model model,ResourceLocation target,IngredientInventory actual) {
        var chain=path(model,target);
        if(chain==null || actual==null || !actual.pools().isEmpty()
                || !actual.basisFingerprint().equals(model.basis().basis().fingerprint()))return Optional.empty();
        var coreParts=actual.parts().stream().filter(p->!atmospheric(p)).toList();
        if(coreParts.isEmpty())return Optional.empty();
        var core=new IngredientInventory(actual.basisFingerprint(),coreParts);
        if(core.parts().stream().flatMap(p->p.entries().stream())
                .anyMatch(e->!e.bindingIdentity().equals(model.base().proof().identity())))return Optional.empty();
        var amount=formulaUnits(core,chain.root()).orElse(null);
        if(amount==null || ROOT.equals(chain.root()) && !amount.equals(model.base().quantity().unitMoles()))return Optional.empty();
        return Optional.of(core);
    }

    private static Optional<IngredientInventory> expected(Model model,ResourceLocation target,IngredientInventory actual) {
        var chain=path(model,target);
        var result=core(model,target,actual).orElse(null);
        if(chain==null || result==null)return Optional.empty();
        for(var reaction:chain.steps()) {
            var units=formulaUnits(result,reaction.base()).orElse(null);if(units==null)return Optional.empty();
            var incoming=intake(model,reaction,units).orElse(null);if(incoming==null)return Optional.empty();
            result=combine(result,incoming);if(formulaUnits(result,reaction.product()).isEmpty())return Optional.empty();
        }
        return Optional.of(result);
    }

    private static ResourceLocation equivalentAtmosphere(Model model,IngredientInventory.Part part,Chain target) {
        for(var original:ReactionHolder.reactions()) {
            for(var medium:original.add().keySet()) {
                if(!source(original,medium).equals(part.source()))continue;
                var originalChain=path(model,original.product());
                if(originalChain==null || originalChain.steps().isEmpty()
                        || originalChain.steps().size()>target.steps().size())return null;
                var equivalent=target.steps().get(originalChain.steps().size()-1);
                if(!equivalent.add().equals(original.add()) || !Objects.equals(equivalent.atmosphere(),original.atmosphere()))return null;
                return source(equivalent,medium);
            }
        }
        return null;
    }

    private static Optional<List<IngredientInventory.Part>> normalizeAtmosphere(Model model,ResourceLocation target,IngredientInventory actual) {
        var chain=path(model,target);
        if(chain==null)return Optional.empty();
        var parts=new ArrayList<IngredientInventory.Part>();
        for(var part:actual.parts()) {
            if(!atmospheric(part))continue;
            var equivalent=equivalentAtmosphere(model,part,chain);
            if(equivalent==null)return Optional.empty();
            parts.add(new IngredientInventory.Part(equivalent,part.entries()));
        }
        return Optional.of(parts.isEmpty()?List.of():new IngredientInventory(actual.basisFingerprint(),parts).parts());
    }

    private static boolean matches(Model model,ItemStack stack,IngredientInventory inventory) {
        var expected=expected(model,id(stack),inventory).orElse(null);
        if(expected==null || !atoms(expected).equals(atoms(inventory)))return false;
        var actualIntake=normalizeAtmosphere(model,id(stack),inventory).orElse(null);
        var expectedIntake=expected.parts().stream().filter(OwnedCopperReaction::atmospheric).toList();
        return expectedIntake.equals(actualIntake) && UnitCalibration.inventoryMass(inventory,1,model.basis().basis()).isPresent();
    }

    public static boolean validates(ServerLevel level,ItemStack stack) {
        try {
            var model=model(level);if(model==null)return false;
            var base=stack;
            if (stack.has(ElesoraComponents.OWNED_COATING.get())) {
                var slots=Domains.assemblySlots(id(stack));
                if(slots.size()!=2 || !WAX.equals(slots.getLast()) || !WAX.equals(stack.get(ElesoraComponents.OWNED_COATING.get())))return false;
                base=new ItemStack(BuiltInRegistries.ITEM.get(slots.getFirst()));
            }
            var plain=stack.copyWithCount(1);plain.remove(ElesoraComponents.INGREDIENT_INVENTORY.get());plain.remove(ElesoraComponents.OWNED_COATING.get());plain.remove(ElesoraComponents.COATING_ACQUISITION.get());
            if(stack.has(ElesoraComponents.COATING_ACQUISITION.get()) && (!stack.has(ElesoraComponents.OWNED_COATING.get()) || !"hive_comb".equals(stack.get(ElesoraComponents.COATING_ACQUISITION.get()).action())))return false;
            return ItemStack.isSameItemSameComponents(plain,stack.getItem().getDefaultInstance()) && matches(model,base,stack.get(ElesoraComponents.INGREDIENT_INVENTORY.get()));
        } catch(RuntimeException ex){return false;}
    }
    public static Optional<Transition> scrape(ServerLevel level,ItemStack before,BlockState target) {
        try {
            var model=model(level);var ledger=before.get(ElesoraComponents.INGREDIENT_INVENTORY.get());
            var reaction=ReactionHolder.byProduct(id(before));
            if(model==null || !isFullCopper(target) || reaction==null || !id(target).equals(reaction.base()) || !"oxidation".equals(reaction.kind())
                    || before.has(ElesoraComponents.OWNED_COATING.get()) || !matches(model,before,ledger))return Optional.empty();
            var chain=path(model,id(before));
            var equivalentSources=reaction.add().keySet().stream().map(key->source(reaction,key)).collect(java.util.stream.Collectors.toSet());
            var removedParts=ledger.parts().stream().filter(p->atmospheric(p)
                    && equivalentSources.contains(equivalentAtmosphere(model,p,chain))).toList();
            var kept=new IngredientInventory(ledger.basisFingerprint(),ledger.parts().stream().filter(p->!removedParts.contains(p)).toList());
            var actualRemoved=new IngredientInventory(ledger.basisFingerprint(),removedParts);
            var units=formulaUnits(kept,id(target)).orElseThrow();
            var removed=intake(model,reaction,units).orElseThrow();
            if(!normalizeAtmosphere(model,id(before),actualRemoved).filter(removed.parts()::equals).isPresent())return Optional.empty();
            var result=new ItemStack(target.getBlock());result.set(ElesoraComponents.INGREDIENT_INVENTORY.get(),kept);
            return matches(model,result,kept)?Optional.of(new Transition(result,actualRemoved)):Optional.empty();
        } catch(RuntimeException ex){return Optional.empty();}
    }

    /** Plain honeycomb has no absolute mole calibration; preserve its actual count separately. */
    public static Optional<ItemStack> wax(ServerLevel level,ItemStack before,ItemStack coating,BlockState target) {
        var slots=Domains.assemblySlots(id(target));
        var unmarked=coating.copyWithCount(1);var acquisition=unmarked.remove(ElesoraComponents.BIOLOGICAL_ACQUISITION.get());
        if(acquisition!=null && !"hive_comb".equals(acquisition.action()))return Optional.empty();
        if(!validates(level,before) || before.has(ElesoraComponents.OWNED_COATING.get()) || !coating.is(Items.HONEYCOMB)
                || !ItemStack.isSameItemSameComponents(unmarked,Items.HONEYCOMB.getDefaultInstance()) || slots.size()!=2
                || !slots.getFirst().equals(id(before)) || !slots.getLast().equals(WAX) || target.hasBlockEntity() || !target.getValues().isEmpty())return Optional.empty();
        var result=new ItemStack(target.getBlock());result.set(ElesoraComponents.INGREDIENT_INVENTORY.get(),before.get(ElesoraComponents.INGREDIENT_INVENTORY.get()));
        result.set(ElesoraComponents.OWNED_COATING.get(),WAX);if(acquisition!=null)result.set(ElesoraComponents.COATING_ACQUISITION.get(),acquisition);return validates(level,result)?Optional.of(result):Optional.empty();
    }
    public static Optional<ItemStack> unwax(ServerLevel level,ItemStack before,BlockState target) {
        var slots=Domains.assemblySlots(id(before));
        if(!validates(level,before) || !before.has(ElesoraComponents.OWNED_COATING.get()) || !isFullCopper(target)
                || slots.size()!=2 || !slots.getFirst().equals(id(target)) || !slots.getLast().equals(WAX))return Optional.empty();
        var result=new ItemStack(target.getBlock());result.set(ElesoraComponents.INGREDIENT_INVENTORY.get(),before.get(ElesoraComponents.INGREDIENT_INVENTORY.get()));
        return validates(level,result)?Optional.of(result):Optional.empty();
    }

    public static Optional<Transition> oxidize(ServerLevel level,BlockPos pos,ItemStack before,BlockState target) {
        try {
            var model=model(level);var ledger=before.get(ElesoraComponents.INGREDIENT_INVENTORY.get());
            var reaction=ReactionHolder.byProduct(id(target));
            if(model==null || !isFullCopper(target) || reaction==null || !id(before).equals(reaction.base()) || !"oxidation".equals(reaction.kind()) || !matches(model,before,ledger))return Optional.empty();
            var atmosphere=AtmosphereHolder.of(level.dimension().location());
            if(atmosphere==null || !level.dimension().location().equals(reaction.atmosphere()) || reaction.add().keySet().stream().anyMatch(key->!Double.isFinite(atmosphere.media().getOrDefault(key,0.0)) || atmosphere.media().getOrDefault(key,0.0)<=0))return Optional.empty();
            boolean exposed=false;
            for(var face:Direction.values()) {var neighbor=pos.relative(face);if(level.hasChunkAt(neighbor) && level.getBlockState(neighbor).isAir())exposed=true;}
            if(!exposed)return Optional.empty();
            var units=formulaUnits(ledger,reaction.base()).orElseThrow();var incoming=intake(model,reaction,units).orElseThrow();
            var result=new ItemStack(target.getBlock());var next=combine(ledger,incoming);result.set(ElesoraComponents.INGREDIENT_INVENTORY.get(),next);
            return matches(model,result,next)?Optional.of(new Transition(result,incoming)):Optional.empty();
        } catch(RuntimeException ex){return Optional.empty();}
    }
}
