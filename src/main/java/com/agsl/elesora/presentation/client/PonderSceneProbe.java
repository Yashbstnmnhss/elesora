package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import net.createmod.ponder.foundation.PonderIndex;
import net.createmod.ponder.foundation.PonderTag;
import net.createmod.ponder.foundation.ui.PonderIndexScreen;
import net.createmod.ponder.foundation.ui.PonderTagIndexScreen;
import net.createmod.ponder.foundation.ui.PonderTagScreen;
import net.createmod.ponder.foundation.ui.PonderUI;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class PonderSceneProbe {
    private static int ticks;
    private static String screenshot = "ponder_scene.png";
    private static PonderUI ponder;

    private PonderSceneProbe() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (System.getenv("ELESORA_PONDER_SCENE") == null
                && System.getenv("ELESORA_PONDER_SAMPLE") == null
                && System.getenv("ELESORA_PONDER_INDEX") == null
                && System.getenv("ELESORA_PONDER_TAGS") == null
                && System.getenv("ELESORA_PONDER_TAG") == null
                && System.getenv("ELESORA_PONDER_ROUNDTRIP") == null) {
            return;
        }
        if (!ModList.get().isLoaded("ponder")) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            return;
        }
        ticks++;
        if (ticks == 20) {
            ProbeOptions.quietTooltips(minecraft);
        }
        if (ticks == 30) {
            for (String path : new String[]{"content_display", "compound_sample"}) {
                ResourceLocation component = ResourceLocation.fromNamespaceAndPath(Elesora.MODID,
                        path);
                var scenes = PonderIndex.getSceneAccess().compile(component);
                Elesora.LOGGER.info("ponder structure: {} -> {}",
                        component,
                        scenes.stream().map(scene -> scene.getId().toString()).toList());
            }
            if (System.getenv("ELESORA_PONDER_INDEX") != null) {
                screenshot = "ponder_index.png";
                minecraft.execute(() -> minecraft.setScreen(new PonderIndexScreen()));
                Elesora.LOGGER.info("ponder scene: opened index");
            } else if (System.getenv("ELESORA_PONDER_TAGS") != null) {
                screenshot = "ponder_tags.png";
                minecraft.execute(() -> minecraft.setScreen(new PonderTagIndexScreen()));
                Elesora.LOGGER.info("ponder scene: opened tags");
            } else if (System.getenv("ELESORA_PONDER_TAG") != null) {
                screenshot = "ponder_tag.png";
                ResourceLocation tagId = ResourceLocation.fromNamespaceAndPath(Elesora.MODID,
                        "fluids");
                PonderTag tag = PonderIndex.getTagAccess().getRegisteredTag(tagId);
                minecraft.execute(() -> minecraft.setScreen(new PonderTagScreen(tag)));
                Elesora.LOGGER.info("ponder scene: opened tag {} present={}", tagId, tag != null);
            } else {
                String path = System.getenv("ELESORA_PONDER_SAMPLE") != null
                        || System.getenv("ELESORA_PONDER_ROUNDTRIP") != null
                        ? "compound_sample" : "content_display";
                ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, path);
                screenshot = System.getenv("ELESORA_PONDER_ROUNDTRIP") != null
                        ? "ponder_roundtrip.png"
                        : System.getenv("ELESORA_PONDER_SAMPLE") != null
                        ? "ponder_sample_scene.png" : "ponder_scene.png";
                ponder = PonderUI.of(id);
                PonderUI screen = ponder;
                minecraft.execute(() -> minecraft.setScreen(screen));
                Elesora.LOGGER.info("ponder scene: opened {}", id);
            }
        }
        if (ticks == 70 && ponder != null && System.getenv("ELESORA_PONDER_ROUNDTRIP") != null) {
            ponder.mouseScrolled(0, 0, 0, 1);
            Elesora.LOGGER.info("ponder scene: advanced to next scene");
        }
        if (ticks == 150) {
            long window = minecraft.getWindow().getWindow();
            GLFW.glfwSetCursorPos(window, 4, 4);
        }
        if (ticks == 160) {
            Screenshot.grab(minecraft.gameDirectory, screenshot,
                    minecraft.getMainRenderTarget(), message -> {
                    });
            Elesora.LOGGER.info("ponder scene: screenshot requested {}", screenshot);
        }
        if (ticks == 220 && System.getenv("ELESORA_SCENE_EXIT") != null) {
            ProbeOptions.restore(minecraft);
            Elesora.LOGGER.info("ponder scene: exit requested");
            Thread exitThread = new Thread(() -> {
                try {
                    Thread.sleep(300);
                } catch (InterruptedException ignored) {
                }
                Runtime.getRuntime().halt(0);
            }, "elesora-probe-exit");
            exitThread.setDaemon(true);
            exitThread.start();
        }
    }
}
