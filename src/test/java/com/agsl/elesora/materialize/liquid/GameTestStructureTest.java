package com.agsl.elesora.materialize.liquid;

import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class GameTestStructureTest {
    @Test
    void shippedEmptyTemplateParses() throws Exception {
        SharedConstants.tryDetectVersion();
        Path path = Path.of("src/main/resources/data/elesora/structure/empty.nbt");
        CompoundTag tag;
        try (InputStream stream = Files.newInputStream(path)) {
            tag = NbtIo.readCompressed(stream, NbtAccounter.unlimitedHeap());
        }
        assertNotNull(tag);
        ListTag size = tag.getList("size", 3);
        assertEquals(3, size.size());
        assertEquals(3, size.getInt(0));
        assertEquals(3, size.getInt(1));
        assertEquals(3, size.getInt(2));
        assertEquals(1, tag.getList("palette", 10).size());
        assertEquals(0, tag.getList("blocks", 10).size());
    }
}
