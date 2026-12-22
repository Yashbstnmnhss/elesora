package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.content.ElesoraComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

final class LiquidCreationReceipts {
    private static final String KEY = "elesora_liquid_creation";

    private LiquidCreationReceipts() {}

    static long applied(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkAt(pos);
        if (!chunk.hasData(ElesoraComponents.EXCHANGES.get())) {
            return 0;
        }
        return chunk.getData(ElesoraComponents.EXCHANGES.get()).getCompound(KEY)
                .getLong(Long.toString(pos.asLong()));
    }

    static void record(ServerLevel level, BlockPos pos, long id) {
        LevelChunk chunk = level.getChunkAt(pos);
        CompoundTag book = chunk.getData(ElesoraComponents.EXCHANGES.get());
        CompoundTag receipts = book.getCompound(KEY);
        String key = Long.toString(pos.asLong());
        if (receipts.getLong(key) < id) {
            receipts.putLong(key, id);
            book.put(KEY, receipts);
            chunk.setUnsaved(true);
        }
    }
}
