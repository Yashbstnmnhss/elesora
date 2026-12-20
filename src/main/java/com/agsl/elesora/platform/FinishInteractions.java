package com.agsl.elesora.platform;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.CraftingComposition;
import com.agsl.elesora.binding.FinishAssembly;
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

import java.util.Map;
import java.util.TreeMap;
import java.util.WeakHashMap;

public final class FinishInteractions {
    private record Pending(BlockState placed, ItemStack hand, int count, CompoundTag data,
                           PlayerFluidExchange.ChunkReceipt receipt) {}
    private static final Map<ServerLevel, Map<BlockPos, Pending>> PENDING = new WeakHashMap<>();

    private static final Map<ServerLevel, Map<BlockPos, CompoundTag>> REMOVED = new WeakHashMap<>();
    private static final Map<Player, ItemStack> HANDS = new WeakHashMap<>();

    private FinishInteractions() {}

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

    public static void place(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof Player player)) {
            return;
        }
        var hand = HANDS.remove(player);
        if (hand == null || hand.isEmpty()) {
            return;
        }
        if (hand.has(ElesoraComponents.INGREDIENT_INVENTORY.get())) {
            event.setCanceled(true);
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
                var total = CompositionData.CODEC.parse(NbtOps.INSTANCE, previous.getCompound("total")).result().orElse(null);
                if (parts != null && total != null && parts.counts().equals(total.counts())
                        && parts.inputs().size() == 2 && parts.inputs().getFirst().equals(id)
                        && parts.inputs().equals(Domains.assemblySlots(original))) {
                    var data = new CompoundTag();
                    data.putString("item", id.toString());
                    data.put("total", CompositionData.CODEC.encodeStart(NbtOps.INSTANCE, parts.base()).getOrThrow());
                    data.put("residue", CompositionData.CODEC.encodeStart(NbtOps.INSTANCE, parts.finish()).getOrThrow());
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
        if (candidate == null || candidate.count() > 0 && candidate.hand().getCount() != candidate.count() - 1
                || !state.is(candidate.placed().getBlock())) {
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
            confirm(level, pos, state);
            var removed = REMOVED.get(level);
            if (removed != null && !state.isAir()) {
                removed.remove(pos);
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
                REMOVED.computeIfAbsent(level, ignored -> new TreeMap<>()).put(pos.immutable(), data);
            }
        }
    }

    public static void flush(ServerLevel level) {
        HANDS.keySet().removeIf(player -> player.level() == level);
        REMOVED.remove(level);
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
