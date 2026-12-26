package com.agsl.elesora.platform;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.CraftingComposition;
import com.agsl.elesora.binding.FinishAssembly;
import com.agsl.elesora.binding.IngredientInventory;
import com.agsl.elesora.binding.compile.IngredientAllocation.Amount;
import com.agsl.elesora.binding.compile.UnitCalibration;
import com.agsl.elesora.binding.query.WorldMassBasisSavedData;
import com.agsl.elesora.materialize.form.BindingFormCalibration;
import com.agsl.elesora.materialize.form.WorldFormUnits;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.agsl.elesora.binding.domain.Domains;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.materialize.form.FormMaterializer;
import com.agsl.elesora.materialize.PlayerFluidExchange;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.event.entity.player.UseItemOnBlockEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.PistonEvent;
import com.agsl.elesora.materialize.form.OwnedBlockPolicy;
import com.agsl.elesora.materialize.form.OwnedCopperReaction;
import java.util.Optional;

import java.util.Map;
import java.util.TreeMap;
import java.util.WeakHashMap;

public final class FinishInteractions {
    private record Pending(BlockState placed, ItemStack hand, int count, CompoundTag data,
            PlayerFluidExchange.ChunkReceipt receipt) {
    }

    private static final Map<ServerLevel, Map<BlockPos, Pending>> PENDING = new WeakHashMap<>();

    private static final Map<ServerLevel, Map<BlockPos, CompoundTag>> REMOVED = new WeakHashMap<>();
    private static final Map<Player, ItemStack> HANDS = new WeakHashMap<>();

    private FinishInteractions() {
    }

    public static void begin(UseItemOnBlockEvent event) {
        if (event.getLevel() instanceof ServerLevel && event.getPlayer() != null
                && event.getUsePhase() == UseItemOnBlockEvent.UsePhase.ITEM_AFTER_BLOCK) {
            HANDS.put(event.getPlayer(), event.getItemStack());
        }
    }

    private static CompoundTag stored(ServerLevel level, BlockPos pos) {
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null || !chunk.hasData(ElesoraComponents.PLACED_FINISH)) {
            return new CompoundTag();
        }
        return chunk.getData(ElesoraComponents.PLACED_FINISH).getCompound(Long.toString(pos.asLong()));
    }

    // An independently calibrated inert form or an actual measured textile
    // inventory is supported. Other
    // owned items still fail closed until their transformations have a transfer
    // policy.
    private static boolean calibratedOwnedPlacement(ServerLevel level, BlockState placed, ItemStack stack) {
        if (!OwnedBlockPolicy.supports(stack, placed))
            return false;
        if (OwnedCopperReaction.isFullCopper(placed) || stack.has(ElesoraComponents.OWNED_COATING.get()))
            return OwnedCopperReaction.validates(level, stack);
        var nativeStack = stack.copyWithCount(1);
        var inventory = nativeStack.remove(ElesoraComponents.INGREDIENT_INVENTORY.get());
        if (inventory == null || !inventory.pools().isEmpty())
            return false;
        if (!ItemStack.isSameItemSameComponents(nativeStack, stack.getItem().getDefaultInstance()))
            return false;
        var table = ElementTableHolder.get();
        var basis = table == null ? null : WorldMassBasisSavedData.get(level).compatible(table).orElse(null);
        if (basis == null)
            return false;
        if (OwnedBlockPolicy.supportsTextile(stack, placed))
            return OwnedBlockPolicy.textileSources(inventory)
                    && UnitCalibration.inventoryMass(inventory, 1, basis.basis()).isPresent();
        var reference = BindingFormCalibration.one(nativeStack, table, basis, WorldFormUnits.get(level)).orElse(null);
        if (reference == null)
            return false;
        var sum = Amount.of(0, 1);
        for (var part : inventory.parts())
            for (var entry : part.entries()) {
                if (!entry.bindingIdentity().equals(reference.proof().identity()))
                    return false;
                sum = sum.add(entry.amount());
            }
        return sum.equals(reference.quantity().unitMoles())
                && UnitCalibration.inventoryMass(inventory, 1, basis.basis()).isPresent();
    }

    private static final Map<ServerLevel, java.util.Set<BlockPos>> REACTING = new WeakHashMap<>();

    /**
     * Called only at the native random-tick state change, never on an arbitrary
     * setblock.
     */
    public static boolean weatherOwned(ServerLevel level, BlockPos pos, BlockState target) {
        var old = level.getBlockState(pos);
        confirm(level, pos, old);
        var data = stored(level, pos);
        if (!owned(data))
            return false;
        var before = decodeOwned(level, data, old).orElse(null);
        if (before == null)
            return true;
        var plan = OwnedCopperReaction.oxidize(level, pos, before, target).orElse(null);
        if (plan == null)
            return true; // No verified environmental input, do not change the block.
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null)
            return true;
        var book = chunk.getData(ElesoraComponents.PLACED_FINISH);
        var key = Long.toString(pos.asLong());
        var set = REACTING.computeIfAbsent(level, ignored -> new java.util.HashSet<>());
        set.add(pos.immutable());
        try {
            if (level.setBlockAndUpdate(pos, target) && level.getBlockState(pos).is(target.getBlock())) {
                var next = new CompoundTag();
                next.putString("item", BuiltInRegistries.ITEM.getKey(target.getBlock().asItem()).toString());
                next.put("owned_stack", plan.product().saveOptional(level.registryAccess()));
                book.put(key, next);
                chunk.setUnsaved(true);
            } else if (!level.getBlockState(pos).is(old.getBlock())) {
                book.remove(key);
                retainOwnedResidue(level, pos, data);
                chunk.setUnsaved(true);
            }
        } finally {
            set.remove(pos);
        }
        return true;
    }

    private static boolean owned(CompoundTag data) {
        return data.contains("owned_stack", Tag.TAG_COMPOUND);
    }

    private static Optional<ItemStack> decodeOwned(ServerLevel level, CompoundTag data, BlockState state) {
        if (!owned(data)
                || !BuiltInRegistries.ITEM.getKey(state.getBlock().asItem()).toString().equals(data.getString("item")))
            return Optional.empty();
        try {
            var stack = ItemStack.parseOptional(level.registryAccess(), data.getCompound("owned_stack"));
            return stack.getCount() == 1 && stack.has(ElesoraComponents.INGREDIENT_INVENTORY.get())
                    && stack.is(state.getBlock().asItem())
                    && stack.saveOptional(level.registryAccess()).equals(data.getCompound("owned_stack"))
                            ? Optional.of(stack)
                            : Optional.empty();
        } catch (RuntimeException failure) {
            return Optional.empty();
        }
    }

    public static Optional<ItemStack> placedOwnedStack(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos))
            return Optional.empty();
        return decodeOwned(level, stored(level, pos), level.getBlockState(pos));
    }

    // A failed or nonmatching harvest never fabricates a drop. Keep the unclaimed
    // receipt in the chunk as inaccessible residue; it is not a second inventory.
    private static void retainOwnedResidue(ServerLevel level, BlockPos pos, CompoundTag data) {
        if (!owned(data))
            return;
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null)
            return;
        var book = chunk.getData(ElesoraComponents.PLACED_FINISH);
        var entries = book.getList("owned_unclaimed", Tag.TAG_COMPOUND);
        var row = data.copy();
        row.putLong("position", pos.asLong());
        entries.add(row);
        book.put("owned_unclaimed", entries);
        chunk.setUnsaved(true);
    }

    private static boolean reserved(ServerLevel level, BlockPos pos) {
        var pending = PENDING.get(level);
        return owned(stored(level, pos))
                || pending != null && pending.containsKey(pos) && owned(pending.get(pos).data());
    }

    public static void piston(PistonEvent.Pre event) {
        if (!(event.getLevel() instanceof ServerLevel level))
            return;
        var resolver = event.getStructureHelper();
        if (resolver != null && resolver.resolve()
                && (resolver.getToPush().stream().anyMatch(pos -> reserved(level, pos))
                        || resolver.getToDestroy().stream().anyMatch(pos -> reserved(level, pos))))
            event.setCanceled(true);
    }

    private static void retainResidue(CompoundTag tag, CompoundTag residue) {
        ListTag entries = tag.getList("residue", Tag.TAG_COMPOUND);
        for (int i = 0; i < entries.size(); i++) {
            var row = entries.getCompound(i);
            if (row.getCompound("material").equals(residue) && row.getLong("units") < Long.MAX_VALUE) {
                row.putLong("units", row.getLong("units") + 1);
                return;
            }
        }
        var row = new CompoundTag();
        row.put("material", residue);
        row.putLong("units", 1);
        entries.add(row);
        tag.put("residue", entries);
    }

    private static CompoundTag ownedRow(ServerLevel level, ItemStack stack) {
        var row = new CompoundTag();
        row.putString("item", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        row.put("owned_stack", stack.saveOptional(level.registryAccess()));
        return row;
    }

    private static void appendTransferResidue(ServerLevel level, BlockPos pos, CompoundTag book, String list,
            Tag material) {
        if (material == null)
            return;
        var entries = book.getList(list, Tag.TAG_COMPOUND);
        var row = new CompoundTag();
        row.putLong("position", pos.asLong());
        row.put("material", material.copy());
        entries.add(row);
        book.put(list, entries);
    }

    private static void recordCoating(CompoundTag data, String key, ItemStack stack) {
        var acquired = stack.get(ElesoraComponents.COATING_ACQUISITION.get());
        if (acquired == null)
            data.putString(key, "minecraft:honeycomb");
        else {
            var receipt = new CompoundTag();
            receipt.putString("item", "minecraft:honeycomb");
            receipt.putInt("count", 1);
            receipt.put("acquisition", com.agsl.elesora.materialize.BiologicalAcquisition.CODEC
                    .encodeStart(NbtOps.INSTANCE, acquired).getOrThrow());
            data.put(key, receipt);
        }
    }

    private static boolean planOwnedSurface(BlockEvent.EntityPlaceEvent event, ServerLevel level, Player player,
            ItemStack hand) {
        var pos = event.getPos();
        var old = event.getBlockSnapshot().getState();
        var target = event.getPlacedBlock();
        confirm(level, pos, old);
        var before = decodeOwned(level, stored(level, pos), old).orElse(null);
        if (before == null || hand == null || hand.isEmpty() || player.isCreative() || player.hasInfiniteMaterials()
                || event instanceof BlockEvent.EntityMultiPlaceEvent)
            return false;
        ItemStack product = null;
        IngredientInventory removed = null;
        boolean unwax = false, waxing = false;
        if (hand.canPerformAction(ItemAbilities.AXE_WAX_OFF)) {
            product = OwnedCopperReaction.unwax(level, before, target).orElse(null);
            unwax = product != null;
        }
        if (product == null && hand.canPerformAction(ItemAbilities.AXE_SCRAPE)) {
            var scrape = OwnedCopperReaction.scrape(level, before, target).orElse(null);
            if (scrape != null) {
                product = scrape.product();
                removed = scrape.exchanged();
            }
        }
        if (product == null) {
            product = OwnedCopperReaction.wax(level, before, hand, target).orElse(null);
            waxing = product != null;
        }
        if (product == null)
            return false;
        PlayerFluidExchange.ChunkReceipt receipt = null;
        if (waxing) {
            receipt = PlayerFluidExchange.prepare(level, level.getChunkAt(pos), player,
                    ElesoraComponents.EXCHANGES.get(), hand);
            if (receipt == null || !receipt.aligned())
                return false;
        }
        var data = ownedRow(level, product);
        data.putBoolean("from_owned", true);
        if (waxing)
            recordCoating(data, "consumed_coating", product);
        if (unwax)
            recordCoating(data, "removed_coating", before);
        if (removed != null)
            data.put("removed_oxidation", IngredientInventory.CODEC.encodeStart(NbtOps.INSTANCE, removed).getOrThrow());
        PENDING.computeIfAbsent(level, ignored -> new TreeMap<>()).put(pos.immutable(),
                new Pending(target, waxing ? hand : ItemStack.EMPTY, waxing ? hand.getCount() : 0, data, receipt));
        return true;
    }

    public static void place(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof Player player)) {
            return;
        }
        var hand = HANDS.remove(player);
        if (reserved(level, event.getPos())) {
            if (!planOwnedSurface(event, level, player, hand))
                event.setCanceled(true);
            return;
        }
        if (hand == null || hand.isEmpty())
            return;
        var initial = event.getBlockSnapshot().getState();
        if (hand.has(ElesoraComponents.INGREDIENT_INVENTORY.get())) {
            var placed = event.getPlacedBlock();
            if (player.isCreative() || player.hasInfiniteMaterials()
                    || event instanceof BlockEvent.EntityMultiPlaceEvent || !initial.isAir()
                    || !calibratedOwnedPlacement(level, placed, hand)) {
                event.setCanceled(true);
                return;
            }
            var receipt = PlayerFluidExchange.prepare(level, level.getChunkAt(event.getPos()), player,
                    ElesoraComponents.EXCHANGES.get(), hand);
            if (receipt == null || !receipt.aligned()) {
                event.setCanceled(true);
                return;
            }
            var data = new CompoundTag();
            data.putString("item", BuiltInRegistries.ITEM.getKey(hand.getItem()).toString());
            data.put("owned_stack", hand.copyWithCount(1).saveOptional(level.registryAccess()));
            PENDING.computeIfAbsent(level, key -> new TreeMap<>()).put(event.getPos().immutable(),
                    new Pending(placed, hand, hand.getCount(), data, receipt));
            return;
        }
        if (player.getAbilities().instabuild || event instanceof BlockEvent.EntityMultiPlaceEvent) {
            return;
        }
        var placed = event.getPlacedBlock();
        var old = event.getBlockSnapshot().getState();
        var output = placed.getBlock().asItem();
        var id = BuiltInRegistries.ITEM.getKey(output);
        var slots = Domains.assemblySlots(id);
        boolean substrate = Domains.isSubstrate(id);
        if (slots.size() != 2 && !substrate || old.is(placed.getBlock())) {
            return;
        }
        var original = BuiltInRegistries.ITEM.getKey(old.getBlock().asItem());
        confirm(level, event.getPos(), old);
        if (substrate && !old.isAir() && hand.canPerformAction(ItemAbilities.AXE_WAX_OFF)) {
            var previous = stored(level, event.getPos());
            if (original.toString().equals(previous.getString("item")) && previous.contains("parts")) {
                var parts = FinishAssembly.CODEC.parse(NbtOps.INSTANCE, previous.get("parts")).result().orElse(null);
                var total = CompositionData.CODEC.parse(NbtOps.INSTANCE, previous.getCompound("total")).result()
                        .orElse(null);
                if (parts != null && total != null && parts.counts().equals(total.counts())
                        && parts.inputs().size() == 2 && parts.inputs().getFirst().equals(id)
                        && parts.inputs().equals(Domains.assemblySlots(original))) {
                    var data = new CompoundTag();
                    data.putString("item", id.toString());
                    data.put("total", CompositionData.CODEC.encodeStart(NbtOps.INSTANCE, parts.base()).getOrThrow());
                    data.put("residue",
                            CompositionData.CODEC.encodeStart(NbtOps.INSTANCE, parts.finish()).getOrThrow());
                    PENDING.computeIfAbsent(level, key -> new TreeMap<>()).put(event.getPos().immutable(),
                            new Pending(placed, ItemStack.EMPTY, 0, data, null));
                    return;
                }
            }
        }
        boolean coating = slots.size() == 2 && original.equals(slots.getFirst());
        if (!old.isAir() && !coating) {
            return;
        }
        var expected = coating ? slots.getLast() : id;
        if (!BuiltInRegistries.ITEM.getKey(hand.getItem()).equals(expected)) {
            return;
        }
        var product = hand.copyWithCount(1);
        if (coating) {
            var base = new ItemStack(old.getBlock());
            var previous = stored(level, event.getPos());
            if (original.toString().equals(previous.getString("item"))) {
                var material = CompositionData.CODEC.parse(NbtOps.INSTANCE, previous.getCompound("total")).result();
                if (material.isEmpty() || previous.contains("parts")) {
                    return;
                }
                base.set(ElesoraComponents.COMPOSITION.get(), material.get());
            }
            var grid = new SimpleContainer(base, product);
            product = new ItemStack(output);
            if (!CraftingComposition.attachFinish(grid, product)) {
                return;
            }
        }
        var data = new CompoundTag();
        if (substrate && product.has(ElesoraComponents.COMPOSITION.get())
                && !product.has(ElesoraComponents.FINISH_ASSEMBLY.get())
                && !product.has(ElesoraComponents.CONTENT_CELL.get())) {
            data.putString("item", id.toString());
            data.put("total", CompositionData.CODEC.encodeStart(NbtOps.INSTANCE,
                    product.get(ElesoraComponents.COMPOSITION.get())).getOrThrow());
        } else if (FormMaterializer.planSeparation(product).isPresent()) {
            data.putString("item", id.toString());
            data.put("parts", FinishAssembly.CODEC.encodeStart(NbtOps.INSTANCE,
                    product.get(ElesoraComponents.FINISH_ASSEMBLY.get())).getOrThrow());
            data.put("total", CompositionData.CODEC.encodeStart(NbtOps.INSTANCE,
                    product.get(ElesoraComponents.COMPOSITION.get())).getOrThrow());
        }
        PlayerFluidExchange.ChunkReceipt receipt = null;
        if (!data.isEmpty()) {
            receipt = PlayerFluidExchange.prepare(level, level.getChunkAt(event.getPos()), player,
                    ElesoraComponents.EXCHANGES.get(), hand);
            if (receipt == null || !receipt.aligned()) {
                event.setCanceled(true);
                return;
            }
        }
        PENDING.computeIfAbsent(level, key -> new TreeMap<>()).put(event.getPos().immutable(),
                new Pending(placed, hand, hand.getCount(), data, receipt));
    }

    private static void confirm(ServerLevel level, BlockPos pos, BlockState state) {
        var pending = PENDING.get(level);
        if (pending == null) {
            return;
        }
        var candidate = pending.remove(pos);
        if (candidate == null || candidate.count() > 0 && candidate.hand().getCount() != candidate.count() - 1)
            return;
        if (!state.is(candidate.placed().getBlock())) {
            if (owned(candidate.data())) {
                if (!candidate.data().getBoolean("from_owned"))
                    retainOwnedResidue(level, pos, candidate.data());
                else if (candidate.data().contains("consumed_coating")) {
                    var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
                    if (chunk != null) {
                        appendTransferResidue(level, pos, chunk.getData(ElesoraComponents.PLACED_FINISH),
                                "owned_coating_residue", candidate.data().get("consumed_coating"));
                        chunk.setUnsaved(true);
                    }
                }
                if (candidate.receipt() != null)
                    candidate.receipt().commit(candidate.hand());
            }
            return;
        }
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) {
            return;
        }
        var tag = chunk.getData(ElesoraComponents.PLACED_FINISH);
        String key = Long.toString(pos.asLong());
        if (candidate.data().isEmpty()) {
            tag.remove(key);
        } else {
            if (candidate.data().contains("residue")) {
                retainResidue(tag, candidate.data().getCompound("residue"));
                candidate.data().remove("residue");
            }
            if (candidate.data().getBoolean("from_owned")) {
                appendTransferResidue(level, pos, tag, "owned_oxidation_residue",
                        candidate.data().get("removed_oxidation"));
                appendTransferResidue(level, pos, tag, "owned_coating_residue",
                        candidate.data().get("removed_coating"));
                candidate.data().remove("removed_oxidation");
                candidate.data().remove("removed_coating");
                candidate.data().remove("consumed_coating");
                candidate.data().remove("from_owned");
            }
            tag.put(key, candidate.data());
            if (candidate.receipt() != null) {
                candidate.receipt().commit(candidate.hand());
            }
        }
        chunk.setUnsaved(true);
    }

    public static void notifyPlacement(BlockEvent.NeighborNotifyEvent event) {
        if (event.getLevel() instanceof ServerLevel level && !level.captureBlockSnapshots
                && !level.restoringBlockSnapshots) {
            var pos = event.getPos();
            var state = event.getState();
            var reacting = REACTING.get(level);
            if (reacting != null && reacting.contains(pos))
                return;
            confirm(level, pos, state);
            var removed = REMOVED.get(level);
            if (removed != null && !state.isAir()) {
                var previous = removed.remove(pos);
                if (previous != null)
                    retainOwnedResidue(level, pos, previous);
            }
            var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk == null || !chunk.hasData(ElesoraComponents.PLACED_FINISH)) {
                return;
            }
            var tag = chunk.getData(ElesoraComponents.PLACED_FINISH);
            String key = Long.toString(pos.asLong());
            if (!tag.contains(key)) {
                return;
            }
            var data = tag.getCompound(key);
            if (!BuiltInRegistries.ITEM.getKey(state.getBlock().asItem()).toString().equals(data.getString("item"))) {
                tag.remove(key);
                chunk.setUnsaved(true);
                var previous = REMOVED.computeIfAbsent(level, ignored -> new TreeMap<>()).put(pos.immutable(), data);
                if (previous != null)
                    retainOwnedResidue(level, pos, previous);
            }
        }
    }

    public static void flush(ServerLevel level) {
        HANDS.keySet().removeIf(player -> player.level() == level);
        var removed = REMOVED.remove(level);
        if (removed != null)
            removed.forEach((pos, data) -> retainOwnedResidue(level, pos, data));
        var pending = PENDING.get(level);
        if (pending != null && !pending.isEmpty()) {
            for (var pos : pending.keySet().toArray(BlockPos[]::new)) {
                if (level.hasChunkAt(pos)) {
                    confirm(level, pos, level.getBlockState(pos));
                }
            }
            pending.clear();
        }
    }

    public static void drops(BlockDropsEvent event) {
        var level = event.getLevel();
        var pos = event.getPos();
        confirm(level, pos, event.getState());
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null || !chunk.hasData(ElesoraComponents.PLACED_FINISH)) {
            return;
        }
        var tag = chunk.getData(ElesoraComponents.PLACED_FINISH);
        String key = Long.toString(pos.asLong());
        var removed = REMOVED.get(level);
        CompoundTag data = removed == null ? null : removed.remove(pos);
        if (data == null) {
            if (!tag.contains(key)) {
                return;
            }
            data = tag.getCompound(key);
            tag.remove(key);
            chunk.setUnsaved(true);
        }
        var item = event.getState().getBlock().asItem();
        if (owned(data)) {
            var exact = decodeOwned(level, data, event.getState());
            var matches = event.getDrops().stream().filter(drop -> drop.getItem().is(item)).toList();
            if (exact.isPresent() && matches.size() == 1 && matches.getFirst().getItem().getCount() == 1
                    && ItemStack.isSameItemSameComponents(matches.getFirst().getItem(), item.getDefaultInstance())) {
                matches.getFirst().setItem(exact.orElseThrow());
            } else
                retainOwnedResidue(level, pos, data);
            return;
        }
        if (!BuiltInRegistries.ITEM.getKey(item).toString().equals(data.getString("item"))) {
            return;
        }
        var matches = event.getDrops().stream().filter(drop -> drop.getItem().is(item)).toList();
        if (matches.size() != 1 || matches.getFirst().getItem().getCount() != 1) {
            return;
        }
        var stack = matches.getFirst().getItem().copy();
        if (stack.has(ElesoraComponents.COMPOSITION.get()) || stack.has(ElesoraComponents.FINISH_ASSEMBLY.get())
                || stack.has(ElesoraComponents.INGREDIENT_INVENTORY.get())) {
            return;
        }
        var total = CompositionData.CODEC.parse(NbtOps.INSTANCE, data.getCompound("total")).result();
        if (!data.contains("parts") && Domains.isSubstrate(BuiltInRegistries.ITEM.getKey(item))) {
            total.filter(value -> !value.empty()).ifPresent(value -> {
                stack.set(ElesoraComponents.COMPOSITION.get(), value);
                matches.getFirst().setItem(stack);
            });
            return;
        }
        var parts = FinishAssembly.CODEC.parse(NbtOps.INSTANCE, data.getCompound("parts")).result();
        if (parts.isEmpty() || total.isEmpty()) {
            return;
        }
        stack.set(ElesoraComponents.FINISH_ASSEMBLY.get(), parts.get());
        stack.set(ElesoraComponents.COMPOSITION.get(), total.get());
        if (FormMaterializer.planSeparation(stack).isPresent()) {
            matches.getFirst().setItem(stack);
        }
    }
}
