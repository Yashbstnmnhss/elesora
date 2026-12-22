package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.content.ElesoraComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.WeakHashMap;

final class NativeLiquidReceipts {
    private static final String KEY = "elesora_native_liquid_receipts";
    private static final int BUDGET = 32;
    private static final Map<ServerLevel, ArrayDeque<Receipt>> PENDING = new WeakHashMap<>();

    private record Receipt(BlockPos pos, String reservoir, CompoundTag block) {}

    private NativeLiquidReceipts() {
    }

    static void record(ServerLevel level, BlockPos pos, BlockState before, String reservoir) {
        if (reservoir == null || !level.hasChunkAt(pos)) {
            return;
        }
        LevelChunk chunk = level.getChunkAt(pos);
        CompoundTag book = chunk.getData(ElesoraComponents.EXCHANGES.get());
        CompoundTag entries = book.getCompound(KEY);
        CompoundTag receipt = new CompoundTag();
        receipt.putLong("pos", pos.asLong());
        receipt.putString("reservoir", reservoir);
        receipt.put("block", NbtUtils.writeBlockState(before));
        entries.put(Long.toString(pos.asLong()), receipt);
        book.put(KEY, entries);
        chunk.setUnsaved(true);
    }

    static void loaded(ServerLevel level, LevelChunk chunk) {
        if (!chunk.hasData(ElesoraComponents.EXCHANGES.get())) {
            return;
        }
        CompoundTag book = chunk.getData(ElesoraComponents.EXCHANGES.get());
        if (!book.contains(KEY, Tag.TAG_COMPOUND)) {
            return;
        }
        CompoundTag entries = book.getCompound(KEY);
        var queue = PENDING.computeIfAbsent(level, ignored -> new ArrayDeque<>());
        entries.getAllKeys().stream().sorted().forEach(key -> {
            CompoundTag receipt = entries.getCompound(key);
            if (receipt.contains("pos", Tag.TAG_LONG) && receipt.contains("reservoir", Tag.TAG_STRING)
                    && receipt.contains("block", Tag.TAG_COMPOUND)) {
                queue.addLast(new Receipt(BlockPos.of(receipt.getLong("pos")),
                        receipt.getString("reservoir"), receipt.getCompound("block").copy()));
            }
        });
    }

    static void recover(ServerLevel level) {
        var queue = PENDING.get(level);
        if (queue == null) {
            return;
        }
        int budget = BUDGET;
        while (budget-- > 0 && !queue.isEmpty()) {
            Receipt receipt = queue.removeFirst();
            BlockPos pos = receipt.pos();
            if (!level.hasChunkAt(pos)) {
                continue;
            }
            ContentField field = ContentField.get(level);
            if (field.nativeOwned(pos) || !field.cell(pos).empty()
                    || !receipt.reservoir().isEmpty() && !ReservoirHeat.hasStoredKey(level, receipt.reservoir())
                    || !level.getBlockState(pos).isAir()) {
                continue;
            }
            BlockState restored = NbtUtils.readBlockState(level.registryAccess().lookupOrThrow(Registries.BLOCK),
                    receipt.block());
            if (restored.getBlock() instanceof LiquidBlock && !(restored.getBlock() instanceof SubstanceLiquidBlock)
                    && restored.getFluidState().isSource() && level.setBlock(pos, restored, 2)) {
                ReservoirBody.invalidate(level, pos);
                level.scheduleTick(pos, restored.getFluidState().getType(), 1);
            }
        }
        if (queue.isEmpty()) {
            PENDING.remove(level);
        }
    }
}
