package com.agsl.elesora.materialize.form;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FormTextureTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/elesora/textures");
    private static final List<String> ITEM_TEXTURES = List.of(
            "item/form_raw.png", "item/form_nugget.png", "item/form_dust.png",
            "item/form_gem.png", "item/form_ingot.png", "item/form_plate.png",
            "item/form_rod.png", "item/form_brick.png", "item/form_shard.png",
            "item/form_door.png");
    private static final List<String> BLOCK_TEXTURES = List.of(
            "block/form_block.png", "block/form_pillar_side.png", "block/form_pillar_top.png",
            "block/form_pane.png", "block/form_bars.png", "block/form_door_bottom.png",
            "block/form_door_top.png", "block/form_trapdoor.png", "block/form_carpet.png",
            "block/form_cluster.png");

    @Test
    void formTexturesAreGrayscaleTintMasks() throws IOException {
        for (String name : ITEM_TEXTURES) {
            check(name);
        }
        for (String name : BLOCK_TEXTURES) {
            check(name);
        }
    }

    private static void check(String name) throws IOException {
        Path path = ASSETS.resolve(name);
        assertTrue(Files.isRegularFile(path), "missing form texture: " + name);
        BufferedImage image = ImageIO.read(path.toFile());
        assertEquals(16, image.getWidth(), name);
        assertEquals(16, image.getHeight(), name);
        boolean hasVisible = false;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int argb = image.getRGB(x, y);
                int alpha = (argb >>> 24) & 0xFF;
                if (alpha == 0) {
                    continue;
                }
                hasVisible = true;
                int red = (argb >>> 16) & 0xFF;
                int green = (argb >>> 8) & 0xFF;
                int blue = argb & 0xFF;
                assertEquals(red, green, name + " not grayscale at " + x + "," + y);
                assertEquals(green, blue, name + " not grayscale at " + x + "," + y);
            }
        }
        assertTrue(hasVisible, "texture has no visible pixels: " + name);
    }
}
