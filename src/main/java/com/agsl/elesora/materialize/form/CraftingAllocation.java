package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.compile.IngredientAllocation;
import com.agsl.elesora.binding.compile.UnitCalibration;
import com.agsl.elesora.binding.query.WorldMassBasis;
import com.agsl.elesora.binding.IngredientInventory;
import com.agsl.elesora.binding.trait.TraitSet;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;

import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

public final class CraftingAllocation {
    private static final int MAX_SLOTS = 81;

    public enum Status {
        READY, INVALID_INPUT, UNSUPPORTED_OUTPUT, UNKNOWN_SOURCE_OR_REMAINDER, UNBALANCED, UNREPRESENTABLE
    }

    public record Result(Status status, int slot, Candidate candidate) {
    }

    private CraftingAllocation() {
    }

    private static boolean independentlyCalibratedPacking(CraftingInput input,ItemStack output,List<ItemStack> remainders,
                                                           Function<ItemStack,Optional<BindingFormCalibration.Reference>> referenceOf) {
        if(!OwnedBlockPolicy.permitsAutomaticOwnership(output) || remainders.stream().anyMatch(stack->!stack.isEmpty())) return false;
        var result=referenceOf.apply(output.copyWithCount(1)).orElse(null);
        if(result==null) return false;
        var packed=com.agsl.elesora.binding.RecipeGraph.reversiblePacking();
        var outputId=result.proof().item();
        var total=com.agsl.elesora.binding.compile.IngredientAllocation.Amount.of(0,1);
        int sourceCount=0;
        for(var stack:input.items()) {
            if(stack.isEmpty()) continue;
            var source=referenceOf.apply(stack.copyWithCount(1)).orElse(null);
            if(source==null || !source.proof().identity().equals(result.proof().identity())) return false;
            var inputId=source.proof().item();
            if(!inputId.equals(packed.get(outputId)) && !outputId.equals(packed.get(inputId))) return false;
            total=total.add(source.quantity().unitMoles());
            sourceCount++;
        }
        return sourceCount>0 && total.equals(result.quantity().unitMoles().multiply(output.getCount()));
    }


    public static Result capture(ResourceLocation recipeId, CraftingInput.Positioned positioned,
                                 ItemStack output, List<ItemStack> remainders, ElementTable table,
                                 String basisFingerprint) {
        return capture(recipeId, positioned, output, remainders, table, basisFingerprint, null, null);
    }

    public static Result capture(ResourceLocation recipeId, CraftingInput.Positioned positioned,
                                 ItemStack output, List<ItemStack> remainders, ElementTable table,
                                 WorldMassBasis worldBasis, WorldFormUnits formUnits) {
        return capture(recipeId, positioned, output, remainders, table, worldBasis, formUnits, stack -> TraitSet.EMPTY);
    }

    public static Result capture(ResourceLocation recipeId, CraftingInput.Positioned positioned,
                                 ItemStack output, List<ItemStack> remainders, ElementTable table,
                                 WorldMassBasis worldBasis, WorldFormUnits formUnits,
                                 Function<ItemStack, TraitSet> traitOf) {
        if (worldBasis == null || formUnits == null) {
            return new Result(Status.INVALID_INPUT, -1, null);
        }
        return capture(recipeId, positioned, output, remainders, table, worldBasis.basis().fingerprint(),
                worldBasis, stack -> FormUnitCalibration.one(stack, table, worldBasis, formUnits), traitOf,
                stack -> BindingFormCalibration.one(stack, table, worldBasis, formUnits));
    }

    public static Result capture(ResourceLocation recipeId, CraftingInput.Positioned positioned,
                                 ItemStack output, List<ItemStack> remainders, ElementTable table,
                                 String basisFingerprint,
                                 WorldMassBasis worldBasis,
                                 Function<ItemStack, Optional<UnitCalibration.Quantity>> calibration) {
        return capture(recipeId, positioned, output, remainders, table, basisFingerprint, worldBasis, calibration, stack -> TraitSet.EMPTY);
    }

    public static Result capture(ResourceLocation recipeId, CraftingInput.Positioned positioned,
                                 ItemStack output, List<ItemStack> remainders, ElementTable table,
                                 String basisFingerprint, WorldMassBasis worldBasis,
                                 Function<ItemStack, Optional<UnitCalibration.Quantity>> calibration,
                                 Function<ItemStack, TraitSet> traitOf) {
        return capture(recipeId, positioned, output, remainders, table, basisFingerprint, worldBasis, calibration,
                traitOf, stack -> Optional.empty());
    }

    private static Result capture(ResourceLocation recipeId, CraftingInput.Positioned positioned,
                                 ItemStack output, List<ItemStack> remainders, ElementTable table,
                                 String basisFingerprint, WorldMassBasis worldBasis,
                                 Function<ItemStack, Optional<UnitCalibration.Quantity>> calibration,
                                 Function<ItemStack, TraitSet> traitOf,
                                 Function<ItemStack, Optional<BindingFormCalibration.Reference>> referenceOf) {
        if (traitOf == null) {
            return new Result(Status.INVALID_INPUT, -1, null);
        }
        if (worldBasis != null && (!worldBasis.compatible(table)
                || !worldBasis.basis().fingerprint().equals(basisFingerprint))) {
            return new Result(Status.INVALID_INPUT, -1, null);
        }
        if (recipeId == null || positioned == null || positioned.input() == null
                || positioned.left() < 0 || positioned.top() < 0) {
            return new Result(Status.INVALID_INPUT, -1, null);
        }
        CraftingInput input = positioned.input();
        if (output == null || output.isEmpty() || remainders == null
                || input.size() <= 0 || input.size() > MAX_SLOTS || remainders.size() != input.size()) {
            return new Result(Status.INVALID_INPUT, -1, null);
        }
        if (output.has(ElesoraComponents.COMPOSITION.get())
                || output.has(ElesoraComponents.CONTENT_CELL.get())
                || output.has(ElesoraComponents.FINISH_ASSEMBLY.get())
                || output.has(ElesoraComponents.INGREDIENT_INVENTORY.get())
                || output.has(ElesoraComponents.HEAT.get())
                || output.has(ElesoraComponents.STRUCTURE.get())) {
            return new Result(Status.UNSUPPORTED_OUTPUT, -1, null);
        }
        List<ItemStack> before = new ArrayList<>(input.size());
        List<ItemStack> returned = new ArrayList<>(input.size());
        List<IngredientAllocation.Source> sources = new ArrayList<>();
        var referenceTraits = new HashMap<Integer,TraitSet>();
        boolean ownedContext = input.items().stream().anyMatch(stack -> stack.has(ElesoraComponents.INGREDIENT_INVENTORY.get())
                || FormMaterializer.extract(stack).isPresent())
                || independentlyCalibratedPacking(input,output,remainders,referenceOf);
        for (int slot = 0; slot < input.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            ItemStack remainder = remainders.get(slot);
            if (stack == null || remainder == null || stack.isEmpty() && !remainder.isEmpty()) {
                return new Result(Status.INVALID_INPUT, slot, null);
            }
            before.add(stack.copy());
            returned.add(remainder.copy());
            if (stack.isEmpty()) {
                continue;
            }
            IngredientInventory nested = stack.get(ElesoraComponents.INGREDIENT_INVENTORY.get());
            if (nested != null) {
                var source = nestedSource(slot, stack, remainder, nested, basisFingerprint);
                if (source.isEmpty()) {
                    return new Result(Status.UNKNOWN_SOURCE_OR_REMAINDER, slot, null);
                }
                sources.add(source.get());
            } else {
                var source = FormIngredientSource.captureOne(slot, stack, remainder, table,
                        worldBasis == null ? null : worldBasis.basis(), calibration);
                if (source.isEmpty() && ownedContext && worldBasis!=null) {
                    source=FormIngredientSource.captureReference(slot,stack,remainder,worldBasis.basis(),referenceOf);
                    if (source.isPresent()) {
                        var modeled=referenceOf.apply(stack.copyWithCount(1)).orElseThrow();
                        referenceTraits.put(slot,modeled.proof().identity().traits());
                    }
                }
                if (source.isEmpty() || !referenceTraits.containsKey(slot) && !remainder.isEmpty()
                        && !traitOf.apply(stack).equals(traitOf.apply(remainder))) {
                    return new Result(Status.UNKNOWN_SOURCE_OR_REMAINDER, slot, null);
                }
                sources.add(source.get().source());
            }
        }
        var allocation = IngredientAllocation.plan(sources, output.getCount());
        if (allocation.isEmpty()) {
            return new Result(Status.UNBALANCED, -1, null);
        }
        IngredientInventory inventory;
        try {
            inventory = IngredientInventory.fromPlan(allocation.get(),
                    slot -> BuiltInRegistries.ITEM.getKey(before.get(slot).getItem()),
                    slot -> before.get(slot).get(ElesoraComponents.INGREDIENT_INVENTORY.get()),
                    slot -> before.get(slot).has(ElesoraComponents.INGREDIENT_INVENTORY.get())
                            ? returned.get(slot).get(ElesoraComponents.INGREDIENT_INVENTORY.get()) : null,
                    slot -> before.get(slot).has(ElesoraComponents.INGREDIENT_INVENTORY.get())
                            && !returned.get(slot).isEmpty() ? returned.get(slot).getCount() : 0,
                    slot -> referenceTraits.getOrDefault(slot, traitOf.apply(before.get(slot))), basisFingerprint);
        } catch (RuntimeException error) {
            return new Result(Status.UNREPRESENTABLE, -1, null);
        }
        if (before.stream().filter(stack -> !stack.isEmpty())
                .allMatch(stack -> stack.has(ElesoraComponents.INGREDIENT_INVENTORY.get()))) {
            List<ItemStack> consumed = before.stream().filter(stack -> !stack.isEmpty())
                    .map(stack -> stack.copyWithCount(1)).toList();
            List<ItemStack> produced = new ArrayList<>(returned);
            ItemStack staged = output.copy();
            staged.set(ElesoraComponents.INGREDIENT_INVENTORY.get(), inventory);
            produced.add(staged);
            if (IngredientInventoryBalance.check(consumed, produced, basisFingerprint)
                    != IngredientInventoryBalance.Status.BALANCED) {
                return new Result(Status.UNBALANCED, -1, null);
            }
        }
        Candidate candidate = new Candidate(recipeId, positioned.left(), positioned.top(), input.width(),
                input.height(), before, returned, output, allocation.get(), inventory);
        return new Result(Status.READY, -1, candidate);
    }

    private static Optional<IngredientAllocation.Source> nestedSource(int slot, ItemStack stack,
                                                                      ItemStack remainder,
                                                                      IngredientInventory inventory,
                                                                      String basisFingerprint) {
        if (!inventory.basisFingerprint().equals(basisFingerprint)
                || stack.has(ElesoraComponents.OWNED_COATING.get())
                || stack.has(ElesoraComponents.COMPOSITION.get())
                || stack.has(ElesoraComponents.CONTENT_CELL.get())
                || stack.has(ElesoraComponents.FINISH_ASSEMBLY.get())
                || stack.has(ElesoraComponents.HEAT.get())
                || stack.has(ElesoraComponents.STRUCTURE.get())) {
            return Optional.empty();
        }
        try {
            IngredientInventory returned = remainder.isEmpty() ? null
                    : remainder.get(ElesoraComponents.INGREDIENT_INVENTORY.get());
            if (!remainder.isEmpty() && (returned == null
                    || remainder.has(ElesoraComponents.OWNED_COATING.get()) || remainder.has(ElesoraComponents.COMPOSITION.get())
                    || remainder.has(ElesoraComponents.CONTENT_CELL.get())
                    || remainder.has(ElesoraComponents.FINISH_ASSEMBLY.get())
                    || remainder.has(ElesoraComponents.HEAT.get())
                    || remainder.has(ElesoraComponents.STRUCTURE.get()))) {
                return Optional.empty();
            }
            int returnedCount = remainder.isEmpty() ? 0 : remainder.getCount();
            IngredientInventory.partitionOwned(inventory, returned, returnedCount, 1);
            Map<SpeciesIdentity, IngredientAllocation.Amount> amounts = new HashMap<>();
            for (var part : inventory.parts()) {
                for (var entry : part.entries()) {
                    amounts.merge(entry.identity(), entry.amount(), IngredientAllocation.Amount::add);
                }
            }
            Map<SpeciesIdentity, IngredientAllocation.Amount> returnedAmounts = new HashMap<>();
            if (returned != null) {
                for (var part : returned.parts()) {
                    for (var entry : part.entries()) {
                        returnedAmounts.merge(entry.identity(), entry.amount().multiply(returnedCount),
                                IngredientAllocation.Amount::add);
                    }
                }
            }
            var consumedPool = inventory.poolMassPerItem().subtract(returned == null
                    ? IngredientAllocation.Amount.of(0, 1) : returned.poolMassPerItem().multiply(returnedCount));
            return Optional.of(new IngredientAllocation.Source(slot, true, amounts, returnedAmounts, consumedPool));
        } catch (ArithmeticException | IllegalArgumentException error) {
            return Optional.empty();
        }
    }

    public static final class Candidate {
        private final ResourceLocation recipeId;
        private final int left;
        private final int top;
        private final int width;
        private final int height;
        private final List<ItemStack> before;
        private final List<ItemStack> remainders;
        private final ItemStack output;
        private final IngredientAllocation.Plan allocation;
        private final IngredientInventory inventory;

        private Candidate(ResourceLocation recipeId, int left, int top, int width, int height,
                          List<ItemStack> before, List<ItemStack> remainders, ItemStack output,
                          IngredientAllocation.Plan allocation, IngredientInventory inventory) {
            this.recipeId = recipeId;
            this.left = left;
            this.top = top;
            this.width = width;
            this.height = height;
            this.before = before.stream().map(ItemStack::copy).toList();
            this.remainders = remainders.stream().map(ItemStack::copy).toList();
            this.output = output.copy();
            this.allocation = allocation;
            this.inventory = inventory;
        }

        public IngredientAllocation.Plan allocation() {
            return allocation;
        }

        public ItemStack output() {
            return output.copy();
        }

        public Optional<IngredientInventory> inventory() {
            return Optional.of(inventory);
        }

        public boolean unchanged(ResourceLocation currentRecipe, CraftingInput.Positioned positioned,
                                 ItemStack result, List<ItemStack> returned, String currentBasisFingerprint) {
            if (!recipeId.equals(currentRecipe) || positioned == null || positioned.input() == null
                    || positioned.left() != left || positioned.top() != top
                    || !inventory.basisFingerprint().equals(currentBasisFingerprint)) {
                return false;
            }
            CraftingInput current = positioned.input();
            if (result == null || returned == null || current.width() != width
                    || current.height() != height || current.size() != before.size()
                    || returned.size() != remainders.size() || !ItemStack.matches(output, result)) {
                return false;
            }
            for (int slot = 0; slot < before.size(); slot++) {
                if (returned.get(slot) == null || !ItemStack.matches(before.get(slot), current.getItem(slot))
                        || !ItemStack.matches(remainders.get(slot), returned.get(slot))) {
                    return false;
                }
            }
            return true;
        }
    }
}
