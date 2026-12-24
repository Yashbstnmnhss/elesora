package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.ContentField;
import com.agsl.elesora.materialize.liquid.LiquidFieldManager;
import com.agsl.elesora.materialize.liquid.presentation.LiquidFieldPayload;
import com.agsl.elesora.materialize.liquid.SubstanceLiquidBlockEntity;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class LiquidSceneProbe {
    private static final int MOVE = 45;
    private static final int SCENE = 80;
    private static final int TOP_DOWN_FROM = 90;
    private static final int TOP_DOWN_TO = 160;
    private static final int CAPTURE_A = 145;
    private static final int ANGLED_FROM = TOP_DOWN_TO;
    private static final int ANGLED_TO = 180;
    private static final int CAPTURE_B = 176;
    private static final int NO_PHYSICS = 180;
    private static final int INSIDE = 185;
    private static final int CAPTURE_INSIDE = 200;
    private static final int OUTSIDE = 205;
    private static final int BREAK = 215;
    private static final int LOG_BREAK = 220;
    private static final int CAPTURE_BREAK = 225;
    private static final int LOG_FLOW = 235;
    private static final int BREAK_NATURAL = 245;
    private static final int LOG_NATURAL = 255;
    private static final int CAPTURE_NATURAL = 265;
    private static final int EXIT = 285;
    private static final int EXIT_DEADLINE = EXIT + 60;
    private static final int DEMO_FROM = 100;
    private static final int DEMO_TO = 175;
    private static final int DEMO_EVERY = 5;
    private static final int DEMO_CLEAR = 182;

    private static int ticks;
    private static int pending;
    private static BlockPos base;
    private static BlockPos target;
    private static BlockPos demoLow;
    private static BlockPos demoStack;
    private static BlockPos demoFree;

    private LiquidSceneProbe() {
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (System.getenv("ELESORA_LIQUID_MATRIX") != null) {
            LiquidVisualMatrixProbe.tick(minecraft);
            return;
        }
        if (System.getenv("ELESORA_LIQUID_SCENE") == null) {
            return;
        }
        if (minecraft.level == null || minecraft.player == null) {
            return;
        }
        ticks++;
        if (ticks == MOVE) {
            base = minecraft.player.blockPosition();
            target = base.above(2);
            minecraft.player.connection.sendCommand("time set day");
            minecraft.player.connection.sendCommand("weather clear");
            minecraft.player.connection.sendCommand("gamerule doDaylightCycle false");
            minecraft.player.connection.sendCommand("effect give @s night_vision 99999 0 true");
            Elesora.LOGGER.info("liquid scene: staying at {} sea={}", target,
                    minecraft.level.getSeaLevel());
        }
        if (ticks == SCENE) {
            minecraft.player.connection.sendCommand("elesora debugscene " + target.getX()
                    + " " + target.getY() + " " + target.getZ() + " 10 confirm");
            Elesora.LOGGER.info("liquid scene: debug scene at {}", target);
        }
        if (System.getenv("ELESORA_LIQUID_DEMO") != null) {
            if (ticks == DEMO_FROM) {
                startDemo(minecraft);
            }
            if (ticks >= DEMO_FROM && ticks <= DEMO_TO && (ticks - DEMO_FROM) % DEMO_EVERY == 0) {
                injectDemo(minecraft);
            }
            if (ticks == DEMO_CLEAR) {
                clearDemo(minecraft);
            }
        }
        if (ticks >= TOP_DOWN_FROM && ticks < TOP_DOWN_TO && target != null) {
            minecraft.player.setPos(target.getX() + 0.5, target.getY() + 2.0,
                    target.getZ() + 0.5);
            minecraft.player.setXRot(90.0F);
            minecraft.player.setYRot(0.0F);
        }
        if (ticks >= ANGLED_FROM && ticks < ANGLED_TO && target != null) {
            minecraft.player.setPos(target.getX() + 2.0, target.getY() + 1.5,
                    target.getZ() + 2.0);
            minecraft.player.setXRot(45.0F);
            minecraft.player.setYRot(135.0F);
        }
        if (ticks == CAPTURE_A) {
            logScene(minecraft, "top down");
            capture(minecraft, "liquid_scene_a.png");
        }
        if (ticks == CAPTURE_B) {
            capture(minecraft, "liquid_scene_b.png");
        }
        if (ticks == NO_PHYSICS && minecraft.player != null) {
            minecraft.player.noPhysics = true;
        }
        if (ticks == INSIDE && target != null) {
            minecraft.player.setPos(target.getX() + 0.5, target.getY() + 0.7,
                    target.getZ() + 0.5);
            minecraft.player.setXRot(0.0F);
        }
        if (ticks == CAPTURE_INSIDE) {
            capture(minecraft, "liquid_inside.png");
        }
        if (ticks == OUTSIDE && target != null) {
            minecraft.player.noPhysics = false;
            minecraft.player.setPos(target.getX() + 3.0, target.getY() + 1.0,
                    target.getZ() + 3.0);
            minecraft.player.setXRot(30.0F);
            minecraft.player.setYRot(135.0F);
        }
        if (ticks == BREAK && target != null) {
            minecraft.player.connection.sendCommand("setblock " + target.getX() + " "
                    + target.getY() + " " + target.getZ() + " air");
            Elesora.LOGGER.info("liquid scene: broke ledger waterlogged block at {}", target);
        }
        if (ticks == LOG_BREAK && target != null) {
            logScene(minecraft, "after ledger break");
        }
        if (ticks == CAPTURE_BREAK) {
            capture(minecraft, "liquid_break.png");
        }
        if (ticks == LOG_FLOW && target != null) {
            logScene(minecraft, "after flow ticks");
        }
        if (ticks == BREAK_NATURAL && target != null) {
            minecraft.player.connection.sendCommand("setblock " + target.getX() + " "
                    + target.getY() + " " + target.getZ() + " air");
            minecraft.player.connection.sendCommand("setblock " + (target.getX() + 1) + " "
                    + target.getY() + " " + target.getZ() + " air");
            Elesora.LOGGER.info("liquid scene: broke natural waterlogged neighbour");
        }
        if (ticks == LOG_NATURAL && target != null) {
            logScene(minecraft, "after natural break");
        }
        if (ticks == CAPTURE_NATURAL) {
            capture(minecraft, "liquid_natural_break.png");
        }
        if (System.getenv("ELESORA_SCENE_EXIT") != null && ticks >= EXIT
                && (pending == 0 || ticks >= EXIT_DEADLINE)) {
            Elesora.LOGGER.info("liquid scene: exit requested pending={}", pending);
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

    private static void capture(Minecraft minecraft, String name) {
        if (minecraft.getMainRenderTarget().width <= 0
                || minecraft.getMainRenderTarget().height <= 0
                || minecraft.getWindow().getScreenWidth() <= 0
                || minecraft.getWindow().getScreenHeight() <= 0) {
            Elesora.LOGGER.warn("liquid scene: framebuffer not ready for {}", name);
            return;
        }
        pending++;
        Screenshot.grab(minecraft.gameDirectory, name, minecraft.getMainRenderTarget(),
                message -> {
                    pending--;
                    Elesora.LOGGER.info("liquid scene: {} written: {}", name,
                            message.getString());
                });
        Elesora.LOGGER.info("liquid scene: screenshot {} requested pos={} rot={}/{}", name,
                minecraft.player.blockPosition(), minecraft.player.getXRot(),
                minecraft.player.getYRot());
    }

    private static void startDemo(Minecraft minecraft) {
        if (target == null) {
            return;
        }
        demoLow = target.below();
        demoFree = target.west();
        demoStack = target.east();
        setBlock(minecraft, demoLow, "elesora:content_display");
        setBlock(minecraft, demoFree, "elesora:content_display");
    }

    private static void setBlock(Minecraft minecraft, BlockPos pos, String block) {
        minecraft.player.connection.sendCommand("setblock " + pos.getX() + " " + pos.getY()
                + " " + pos.getZ() + " " + block);
    }

    private static void injectDemo(Minecraft minecraft) {
        var server = minecraft.getSingleplayerServer();
        ElementTable table = ElementTableState.table();
        if (server == null || table == null || table.elements().size() < 3 || demoLow == null) {
            return;
        }
        List<Element> ordered = new ArrayList<>(table.elements());
        ordered.sort(Comparator.comparingDouble(Element::affinity));
        Element low = ordered.getFirst();
        Element near = ordered.get(1);
        Element high = ordered.getLast();
        CompositionData polar = species(table, List.of(new ElementCount(high.index(), 2),
                new ElementCount(low.index(), 1)));
        CompositionData weak = species(table, List.of(new ElementCount(near.index(), 2),
                new ElementCount(low.index(), 1)));
        if (polar.equals(weak)) {
            return;
        }
        ContentCell lowCell = new ContentCell(0.2,
                new LinkedHashMap<>(Map.of(polar, 0.5)));
        ContentCell stackCell = new ContentCell(0.25,
                new LinkedHashMap<>(Map.of(polar, 1.0, weak, 1.0)));
        server.execute(() -> {
            ServerLevel level = server.overworld();
            ContentField field = ContentField.get(level);
            if (!field.cell(demoLow).equals(lowCell)) {
                field.put(demoLow, lowCell);
                LiquidFieldManager.sync(level, demoLow);
            }
            if (!field.cell(demoFree).equals(stackCell)) {
                field.put(demoFree, stackCell);
                LiquidFieldManager.sync(level, demoFree);
            }
            if (!field.cell(demoStack).equals(stackCell)) {
                field.put(demoStack, stackCell);
                LiquidFieldManager.sync(level, demoStack);
            }
        });
    }

    private static void clearDemo(Minecraft minecraft) {
        if (demoLow == null) {
            return;
        }
        setBlock(minecraft, demoLow, "minecraft:stone");
        setBlock(minecraft, demoFree, "minecraft:air");
        List<BlockPos> positions = List.of(demoLow, demoFree, demoStack);
        var server = minecraft.getSingleplayerServer();
        if (server == null) {
            return;
        }
        server.execute(() -> {
            ServerLevel level = server.overworld();
            ContentField field = ContentField.get(level);
            for (BlockPos pos : positions) {
                field.put(pos, ContentCell.EMPTY);
                LiquidFieldManager.sync(level, pos);
            }
            Elesora.LOGGER.info("liquid scene: demo cells cleared");
        });
    }

    private static CompositionData species(ElementTable table, List<ElementCount> raw) {
        List<ElementCount> counts = GasSubstance.canonical(raw);
        return new CompositionData(GasSubstance.of(table, counts).formula(), counts);
    }

    private static void logScene(Minecraft minecraft, String label) {
        var server = minecraft.getSingleplayerServer();
        if (server == null || target == null) {
            return;
        }
        ServerLevel level = server.overworld();
        ContentField field = ContentField.get(level);
        StringBuilder cells = new StringBuilder();
        for (Map.Entry<BlockPos, ContentCell> entry : field.snapshot().entrySet()) {
            if (entry.getKey().distManhattan(target) <= 4 && !entry.getValue().empty()) {
                cells.append(' ').append(entry.getKey().toShortString())
                        .append('v').append(entry.getValue().volume())
                        .append('m').append(entry.getValue().totalMoles());
            }
        }
        for (LiquidFieldPayload.Cell cell : LiquidFieldState.cells()) {
            if (new BlockPos(cell.x(), cell.y(), cell.z()).distManhattan(target) <= 4) {
                cells.append(" [").append(cell.x()).append(',').append(cell.y())
                        .append(',').append(cell.z()).append('v').append(cell.volume())
                        .append(" l").append(cell.layers().size());
                for (LiquidFieldPayload.Layer layer : cell.layers()) {
                    cells.append(' ').append(Integer.toHexString(layer.tint()))
                            .append('@').append(layer.height());
                }
                cells.append(']');
            }
        }
        for (BlockPos cursor : BlockPos.betweenClosed(target.offset(-4, -4, -4),
                target.offset(4, 4, 4))) {
            if (level.getBlockEntity(cursor) instanceof SubstanceLiquidBlockEntity holder) {
                ContentCell held = holder.cell();
                cells.append(' ').append(cursor.immutable().toShortString()).append("BEv")
                        .append(held.volume()).append("m").append(held.totalMoles());
            }
        }
        Elesora.LOGGER.info("liquid scene: {} cells=[{}] target={} above={} east={} "
                        + "north={} below={}", label, cells,
                level.getBlockState(target), level.getBlockState(target.above()),
                level.getBlockState(target.east()), level.getBlockState(target.north()),
                level.getBlockState(target.below()));
    }
}
