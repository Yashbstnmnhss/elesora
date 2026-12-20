package com.agsl.elesora.text;

import com.agsl.elesora.presentation.text.FireworkPalettes;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FireworkPalettesTest {
    @Test
    void instanceColorsAndFadeSurviveNetworkCodecInOrder() {
        FireworkExplosion a = new FireworkExplosion(FireworkExplosion.Shape.STAR,
                IntList.of(0x123456, 0xABCDEF), IntList.of(0x102030), true, false);
        FireworkExplosion b = new FireworkExplosion(FireworkExplosion.Shape.BURST,
                IntList.of(0x998877), IntList.of(), false, true);
        Fireworks rocket = new Fireworks(2, List.of(a, b));
        var buffer = Unpooled.buffer();
        Fireworks.STREAM_CODEC.encode(buffer, rocket);
        var decoded = Fireworks.STREAM_CODEC.decode(buffer);
        var palettes = FireworkPalettes.of(decoded, null, 2);
        assertEquals(List.of(0x123456, 0xABCDEF), palettes.get(0).colors());
        assertEquals(List.of(0x102030), palettes.get(0).fades());
        assertEquals(List.of(0x998877), palettes.get(1).colors());
        assertEquals(1, FireworkPalettes.of(null, a, 2).size());
        assertEquals(1, FireworkPalettes.of(decoded, null, 1).size());
    }
}
