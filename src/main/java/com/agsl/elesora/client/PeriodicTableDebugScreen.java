package com.agsl.elesora.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

import com.agsl.elesora.compound.Compound;
import com.agsl.elesora.compound.CompoundGenerator;
import com.agsl.elesora.element.Element;
import com.agsl.elesora.element.ElementTable;
import com.agsl.elesora.element.ElementTableGenerator;
import com.agsl.elesora.element.ElesoraRules;
import com.agsl.elesora.element.PeriodicCell;
import com.agsl.elesora.element.PeriodicLayout;
import com.agsl.elesora.text.NumeralPatterns;
import com.agsl.elesora.text.NumeralRenderer;
import com.agsl.elesora.thermo.Phase;
import com.agsl.elesora.thermo.PhaseResolver;
import com.agsl.elesora.thermo.ThermoHolder;

public class PeriodicTableDebugScreen extends Screen {
    private static final int CELL = 40;
    private static final int GAP = 2;
    private static final int PHASE_SOLID = 0xFF3E5C76;
    private static final int PHASE_LIQUID = 0xFF2E6F95;
    private static final int PHASE_GAS = 0xFF356B6B;
    private static final int PHASE_PLASMA = 0xFF6B3E8E;

    private final ElementTable table;
    private final List<PeriodicCell> cells;
    private int startX;
    private int startY;
    private int tableBottom;
    private float panX;
    private float panY;
    private float zoom = 1.0F;
    private PeriodicCell pressed;
    private double pressX;
    private double pressY;

    public PeriodicTableDebugScreen() {
        super(Component.literal("Elesora Periodic Table [DEBUG]"));
        var singleplayer = Minecraft.getInstance().getSingleplayerServer();
        long seed = singleplayer != null && singleplayer.getLevel(Level.OVERWORLD) != null
                ? singleplayer.getLevel(Level.OVERWORLD).getSeed() : 0L;
        this.table = ElementTableGenerator.generate(seed, ElesoraRules.law(), ElesoraRules.names());
        this.cells = PeriodicLayout.layout(table);
    }

    @Override
    protected void init() {
        int columns = cells.stream().mapToInt(PeriodicCell::column).max().orElse(8) + 1;
        int rows = cells.stream().mapToInt(PeriodicCell::row).max().orElse(4) + 1;
        startX = (width - (columns * (CELL + GAP) - GAP)) / 2;
        startY = 60;
        tableBottom = startY + rows * (CELL + GAP);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.fill(0, 0, width, height, 0x90000000);
        graphics.drawCenteredString(font, title, width / 2, 18, 0xFFFFFF);

        float localMouseX = (mouseX - panX) / zoom;
        float localMouseY = (mouseY - panY) / zoom;

        graphics.pose().pushPose();
        graphics.pose().translate(panX, panY, 0.0F);
        graphics.pose().scale(zoom, zoom, 1.0F);

        PeriodicCell hoveredCell = null;
        for (PeriodicCell cell : cells) {
            int x = startX + cell.column() * (CELL + GAP);
            int y = startY + cell.row() * (CELL + GAP);
            if (cell.placeholder()) {
                graphics.fill(x, y, x + CELL, y + CELL, 0x14FFFFFF);
                graphics.fill(x + 8, y + CELL / 2 - 1, x + CELL - 8, y + CELL / 2 + 1, 0x30FFFFFF);
                continue;
            }
            Element element = table.at(cell.elementIndex());
            Phase phase = PhaseResolver.resolve(
                    CompoundGenerator.simpleSubstance(table, element),
                    ThermoHolder.get().standardTemperature(), ThermoHolder.get().standardPressure(), ThermoHolder.get());
            int color = switch (phase) {
                case SOLID -> PHASE_SOLID;
                case LIQUID -> PHASE_LIQUID;
                case GAS -> PHASE_GAS;
                case PLASMA -> PHASE_PLASMA;
            };
            graphics.fill(x, y, x + CELL, y + CELL, color);
            if (element.anomalous()) {
                graphics.renderOutline(x, y, CELL, CELL, 0xFFFF5555);
            }
            if (cell.detached()) {
                graphics.renderOutline(x, y, CELL, CELL, 0xFF7FB77F);
            }
            graphics.drawCenteredString(font, element.symbol(), x + CELL / 2, y + 6, 0xFFFFFF);
            graphics.drawString(font, String.valueOf(element.valence()), x + 5, y + 26, 0xFFDDDDDD, false);
            NumeralRenderer.render(graphics, NumeralPatterns.get(element.index()), x + 22, y + 22, 16, 0xFFDDDDDD);
            if (localMouseX >= x && localMouseX < x + CELL && localMouseY >= y && localMouseY < y + CELL) {
                hoveredCell = cell;
            }
        }
        graphics.pose().popPose();

        graphics.drawCenteredString(font, "drag to pan / scroll to zoom / click for structure", width / 2, height - 14, 0xAAAAAA);

        int panelY = Math.min(tableBottom + 14, height - 62);
        graphics.fill(8, panelY, width - 8, panelY + 46, 0xFF101010);
        if (hoveredCell != null && !hoveredCell.placeholder()) {
            Element element = table.at(hoveredCell.elementIndex());
            graphics.drawString(font, fit(element.symbol() + "  " + element.key()
                    + "   P" + element.period() + " G" + element.group() + " v" + element.valence()), 16, panelY + 8, 0xFFFFFF);
            graphics.drawString(font, fit("A" + element.affinity() + " C" + element.cohesion()
                    + " R" + element.reactivity() + " E" + element.energy()
                    + "   tags: " + String.join(", ", element.tags())), 16, panelY + 20, 0xDDDDDD);
            graphics.drawString(font, fit("cell color = phase at standard state; red = anomalous; green = inner series"),
                    16, panelY + 32, 0x888888);
        } else {
            graphics.drawString(font, "hover an element for details", 16, panelY + 8, 0x888888);
        }
    }

    private String fit(String text) {
        int maxWidth = width - 40;
        if (font.width(text) <= maxWidth) {
            return text;
        }
        StringBuilder builder = new StringBuilder();
        for (char c : text.toCharArray()) {
            if (font.width(builder.toString() + c + "...") > maxWidth) {
                break;
            }
            builder.append(c);
        }
        return builder + "...";
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        float localMouseX = (float) ((mouseX - panX) / zoom);
        float localMouseY = (float) ((mouseY - panY) / zoom);
        for (PeriodicCell cell : cells) {
            if (cell.placeholder()) {
                continue;
            }
            int x = startX + cell.column() * (CELL + GAP);
            int y = startY + cell.row() * (CELL + GAP);
            if (localMouseX >= x && localMouseX < x + CELL && localMouseY >= y && localMouseY < y + CELL) {
                pressed = cell;
                pressX = mouseX;
                pressY = mouseY;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (pressed != null) {
            PeriodicCell cell = pressed;
            pressed = null;
            if (Math.abs(mouseX - pressX) + Math.abs(mouseY - pressY) < 6.0) {
                Element element = table.at(cell.elementIndex());
                List<Compound> compounds = new ArrayList<>();
                compounds.add(CompoundGenerator.simpleSubstance(table, element));
                compounds.addAll(CompoundGenerator.sample(table, 100));
                Minecraft.getInstance().setScreen(new CompoundViewerScreen(table, compounds, 0));
                return true;
            }
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        panX += (float) deltaX;
        panY += (float) deltaY;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amountX, double amountY) {
        float factor = amountY > 0 ? 1.1F : 0.9F;
        zoom = Math.max(0.4F, Math.min(3.0F, zoom * factor));
        return true;
    }
}
