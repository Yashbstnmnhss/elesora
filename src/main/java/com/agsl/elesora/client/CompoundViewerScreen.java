package com.agsl.elesora.client;

import java.util.List;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import com.agsl.elesora.compound.Compound;
import com.agsl.elesora.compound.CrystalRepeat;
import com.agsl.elesora.compound.MoleculeGraph;
import com.agsl.elesora.element.ElementTable;
import com.agsl.elesora.text.FormulaText;
import com.agsl.elesora.thermo.FreeEnergy;
import com.agsl.elesora.thermo.Phase;
import com.agsl.elesora.thermo.PhaseResolver;
import com.agsl.elesora.thermo.ThermoHolder;

public class CompoundViewerScreen extends Screen {
    private final ElementTable table;
    private final List<Compound> compounds;
    private int index;
    private float yaw = 0.7F;
    private float pitch = 0.45F;
    private float zoom = 1.0F;
    private boolean crystal;

    public CompoundViewerScreen(ElementTable table, List<Compound> compounds, int index) {
        super(Component.literal("Elesora Structure [DEBUG]"));
        this.table = table;
        this.compounds = compounds;
        this.index = compounds.isEmpty() ? -1 : Math.max(0, Math.min(index, compounds.size() - 1));
    }

    private Compound compound() {
        return compounds.get(index);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.fill(0, 0, width, height, 0x90000000);
        if (index < 0) {
            graphics.drawCenteredString(font, "no compound", width / 2, height / 2, 0xFFFFFF);
            return;
        }

        var rules = ThermoHolder.get();
        Compound compound = compound();
        Phase phase = PhaseResolver.resolve(compound, rules.standardTemperature(), rules.standardPressure(), rules);
        double gibbs = FreeEnergy.gibbs(compound, phase, rules.standardTemperature(), rules);

        graphics.drawCenteredString(font, FormulaText.of(table, compound), width / 2, 16, 0xFFFFFF);
        graphics.drawCenteredString(font, (index + 1) + " / " + compounds.size(), width / 2, 28, 0x888888);

        MoleculeGraph shown = crystal && compound.crystalline()
                ? CrystalRepeat.repeat(compound.graph(), compound.cellSize()) : compound.graph();

        graphics.pose().pushPose();
        graphics.pose().translate(width / 2.0, height / 2.0 - 10, 0.0);
        MoleculeRenderer3D.render(graphics, shown, table, 90.0F * zoom, yaw, pitch);
        graphics.pose().popPose();

        int panelY = height - 70;
        graphics.fill(8, panelY, width - 8, panelY + 52, 0xFF101010);
        int maxWidth = width - 32;
        graphics.drawString(font, fit("atoms " + shown.size() + "  bonds " + shown.bonds().size()
                + "  phase " + phase + "  G " + gibbs
                + (crystal && compound.crystalline() ? "  [crystal]" : "")), 16, panelY + 8, 0xDDDDDD);
        graphics.drawString(font, fit("A" + compound.polarity() + " C" + compound.cohesion()
                + " E" + compound.energy() + " M" + compound.mass() + " S" + compound.stability()
                + " cell " + compound.cellSize()), 16, panelY + 22, 0xDDDDDD);
        graphics.drawString(font, fit("< > browse   drag rotate   scroll zoom   C crystal   R reset   esc close"),
                16, panelY + 36, 0x888888);
    }

    private String fit(String text) {
        int maxWidth = width - 32;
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
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_D) {
            if (!compounds.isEmpty()) {
                index = (index + 1) % compounds.size();
            }
            return true;
        }
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_A) {
            if (!compounds.isEmpty()) {
                index = (index - 1 + compounds.size()) % compounds.size();
            }
            return true;
        }
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_C) {
            crystal = !crystal;
            return true;
        }
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_R) {
            yaw = 0.7F;
            pitch = 0.45F;
            zoom = 1.0F;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        yaw += (float) deltaX * 0.01F;
        pitch += (float) deltaY * 0.01F;
        pitch = Math.max(-1.5F, Math.min(1.5F, pitch));
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amountX, double amountY) {
        zoom = Math.max(0.4F, Math.min(3.0F, zoom * (amountY > 0 ? 1.1F : 0.9F)));
        return true;
    }
}
