package com.agsl.elesora.presentation.client;

import com.agsl.elesora.presentation.lang.LocalizedNames;
import com.agsl.elesora.presentation.text.FormulaText;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.MoleculeGraph;
import com.agsl.elesora.substance.element.*;
import com.agsl.elesora.thermo.Phase;
import com.agsl.elesora.thermo.PhaseResolver;
import com.agsl.elesora.thermo.ThermoHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class ElebookScreen extends Screen {
    public static final int BOARD_COMPOUND = 0;
    public static final int BOARD_BAG = 1;
    public static final int BOARD_ELEMENT = 2;
    public static final int BOARD_BOOK = 3;
    private static final int BOARD_COUNT = 4;
    private static final String[] BOARD_KEYS = {
            "elebook.board.compound", "elebook.board.bag", "elebook.board.element", "elebook.board.book"
    };

    private static final ResourceLocation BOOK =
            ResourceLocation.fromNamespaceAndPath("elesora", "textures/gui/book.png");
    private static final ResourceLocation PHASE_SOLID =
            ResourceLocation.fromNamespaceAndPath("elesora", "textures/gui/phase/solid.png");
    private static final ResourceLocation PHASE_LIQUID =
            ResourceLocation.fromNamespaceAndPath("elesora", "textures/gui/phase/liquid.png");
    private static final ResourceLocation PHASE_GAS =
            ResourceLocation.fromNamespaceAndPath("elesora", "textures/gui/phase/gas.png");
    private static final ResourceLocation PHASE_PLASMA =
            ResourceLocation.fromNamespaceAndPath("elesora", "textures/gui/phase/plasam.png");

    private static final Style UNKNOWN = Style.EMPTY.withFont(ResourceLocation.withDefaultNamespace("alt"));

    private static final int SHEET_U = 20;
    private static final int SHEET_V = 2;
    private static final int SHEET_W = 292;
    private static final int SHEET_H = 180;
    private static final int PAGE_LEFT_X = 8;
    private static final int PAGE_RIGHT_X = 153;
    private static final int PAGE_Y = 7;
    private static final int PAGE_W = 132;
    private static final int PAGE_H = 164;

    private static final int TAB_NORMAL_U = 47;
    private static final int TAB_HOVER_U = 81;
    private static final int TAB_V = 193;
    private static final int TAB_W = 30;
    private static final int TAB_W_HOVER = 32;
    private static final int TAB_H = 26;
    private static final int TAB_GAP = 2;
    private static final int TAB_OVERLAP = 4;
    private static final int[] ICON_U = {0, 27, 54, 81};
    private static final int ICON_V = 221;
    private static final int ICON_W = 27;
    private static final int ICON_H = 18;

    private static final int ARROW_U_NORMAL = 2;
    private static final int ARROW_U_HOVER = 26;
    private static final int ARROW_V_NEXT = 194;
    private static final int ARROW_V_PREV = 207;
    private static final int ARROW_W = 20;
    private static final int ARROW_H = 10;

    private static final int INK = 0xFF1F1B16;
    private static final int INK_SOFT = 0xFF5C5546;
    private static final int INK_FAINT = 0x225C5546;
    private static final int RULE = 0x335C5546;
    private static final int LABEL_FILL = 0xFFFBF3DC;

    private final ElementTable table;
    private final List<PeriodicCell> cells;
    private final int columns;
    private final int rows;
    private final int[] phaseColors;

    private int board = BOARD_COMPOUND;
    private int elementIndex;
    private int compoundIndex;
    private int cacheElement = -1;
    private List<Compound> compounds = List.of();

    private float yaw = 0.7F;
    private float pitch = 0.45F;
    private float zoom = 1.0F;

    private int originX;
    private int originY;

    public ElebookScreen() {
        super(Component.literal("Elesora Book"));
        var singleplayer = Minecraft.getInstance().getSingleplayerServer();
        long seed = singleplayer != null && singleplayer.getLevel(Level.OVERWORLD) != null
                ? Objects.requireNonNull(singleplayer.getLevel(Level.OVERWORLD)).getSeed() : 0L;
        this.table = ElementTableState.ready() ? ElementTableState.table()
                : ElementTableGenerator.generate(seed, ElesoraRules.law(), ElesoraRules.names());
        this.cells = PeriodicLayout.layout(table);
        this.columns = cells.stream().mapToInt(PeriodicCell::column).max().orElse(17) + 1;
        this.rows = cells.stream().mapToInt(PeriodicCell::row).max().orElse(6) + 1;
        this.phaseColors = new int[table.elements().size()];
        for (int i = 0; i < table.elements().size(); i++) {
            Compound substance = CompoundGenerator.simpleSubstance(table, table.at(i));
            Phase phase = PhaseResolver.resolve(substance, ThermoHolder.get().standardTemperature(),
                    ThermoHolder.get().standardPressure(), ThermoHolder.get());
            phaseColors[i] = PhasePalette.color(phase);
        }
    }

    private static String number(double value) {
        return String.format("%.2f", value);
    }

    private static String galactic(long seed) {
        long state = seed;
        StringBuilder builder = new StringBuilder(7);
        for (int i = 0; i < 7; i++) {
            state = state * 6364136223846793005L + 1442695040888963407L;
            int letter = Math.floorMod(state >>> 33, 26);
            builder.append((char) ('a' + letter));
        }
        return builder.toString();
    }

    @Override
    protected void init() {
        originX = (width - SHEET_W - (TAB_W - TAB_OVERLAP)) / 2 + (TAB_W - TAB_OVERLAP);
        originY = (height - SHEET_H) / 2;
        addRenderableWidget(new PageButton(originX + PAGE_LEFT_X + 4, originY + PAGE_Y + PAGE_H - 14,
                false, button -> browse(-1)));
        addRenderableWidget(new PageButton(originX + PAGE_RIGHT_X + PAGE_W - 24, originY + PAGE_Y + PAGE_H - 14,
                true, button -> browse(1)));
    }

    private Element element() {
        return table.at(Math.max(0, Math.min(elementIndex, table.elements().size() - 1)));
    }

    private List<Compound> compoundsFor(int index) {
        if (cacheElement == index) {
            return compounds;
        }
        List<Compound> next = new ArrayList<>();
        Element element = table.at(index);
        next.add(CompoundGenerator.simpleSubstance(table, element));
        next.addAll(CompoundGenerator.sample(table, 24));
        compounds = next;
        cacheElement = index;
        compoundIndex = 0;
        return compounds;
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (minecraft == null) {
            return;
        }
        graphics.fill(0, 0, width, height, 0x90000000);
        graphics.blit(BOOK, originX, originY, SHEET_U, SHEET_V, SHEET_W, SHEET_H, 512, 256);
        switch (board) {
            case BOARD_COMPOUND -> renderSubstancePage(graphics);
            case BOARD_ELEMENT -> renderElementPage(graphics);
            default -> renderEmptyBoard(graphics);
        }
        renderTabs(graphics, mouseX, mouseY);
        for (Renderable renderable : renderables) {
            renderable.render(graphics, mouseX, mouseY, partialTick);
        }
        int hintY = Math.min(originY + SHEET_H + 4, height - 10);
        textCentered(graphics, Component.translatable("elebook.hint"), width / 2, hintY, 0xFF9C9C9C);
    }

    private int railX() {
        return originX - (TAB_W - TAB_OVERLAP);
    }

    private int railY() {
        int railHeight = BOARD_COUNT * TAB_H + (BOARD_COUNT - 1) * TAB_GAP;
        return originY + PAGE_Y + (PAGE_H - railHeight) / 2;
    }

    private int tabY(int index) {
        return railY() + index * (TAB_H + TAB_GAP);
    }

    private void renderTabs(GuiGraphics graphics, int mouseX, int mouseY) {
        int x = railX();
        for (int i = 0; i < BOARD_COUNT; i++) {
            int y = tabY(i);
            boolean active = board == i;
            boolean hovered = mouseX >= x && mouseX < x + TAB_W && mouseY >= y && mouseY < y + TAB_H;
            boolean wide = active || hovered;
            graphics.blit(BOOK, x, y, wide ? TAB_HOVER_U : TAB_NORMAL_U, TAB_V,
                    wide ? TAB_W_HOVER : TAB_W, TAB_H, 512, 256);
            graphics.blit(BOOK, x + 1, y + 4, ICON_U[i], ICON_V, ICON_W, ICON_H, 512, 256);
            if (hovered && !active) {
                graphics.fill(x, y, x + TAB_W_HOVER, y + TAB_H, 0x22FFFFFF);
            }
            if (hovered) {
                Component label = Component.translatable(BOARD_KEYS[i]);
                int labelWidth = font.width(label);
                int boxX = x + TAB_W_HOVER + 4;
                graphics.fill(boxX, y + 7, boxX + labelWidth + 4, y + 19, LABEL_FILL);
                graphics.renderOutline(boxX, y + 7, labelWidth + 4, 12, INK);
                text(graphics, label, boxX + 2, y + 9, INK);
            }
        }
    }

    private void renderEmptyBoard(GuiGraphics graphics) {
        int lx = originX + PAGE_LEFT_X;
        int ly = originY + PAGE_Y;
        text(graphics, Component.translatable(BOARD_KEYS[board]), lx + 10, ly + 10, INK);
        graphics.fill(lx + 8, ly + 24, lx + PAGE_W - 8, ly + 25, RULE);
        text(graphics, Component.translatable("elebook.board.empty"), lx + 10, ly + 34, INK_SOFT);
    }

    private void renderElementPage(GuiGraphics graphics) {
        Element element = element();
        int lx = originX + PAGE_LEFT_X;
        int ly = originY + PAGE_Y;
        int margin = 11;
        int boxX = lx + margin;
        int boxCenter = boxX + 23;

        frame(graphics, boxX, ly + 10, 46, 46);
        graphics.pose().pushPose();
        graphics.pose().translate(boxCenter - font.width(element.symbol()), ly + 22, 0.0F);
        graphics.pose().scale(2.0F, 2.0F, 1.0F);
        graphics.drawString(font, element.symbol(), 0, 0, INK, false);
        graphics.pose().popPose();
        textCentered(graphics, Component.literal("v" + element.valence()), boxCenter, ly + 44, INK_SOFT);

        text(graphics, element.key(), lx + 65, ly + 14, INK);
        text(graphics, "P" + element.period() + "  G" + element.group(), lx + 65, ly + 26, INK_SOFT);
        if (element.anomalous()) {
            text(graphics, Component.translatable("elebook.element.anomaly"), lx + 65, ly + 38, INK_SOFT);
        }

        graphics.fill(lx + margin, ly + 62, lx + PAGE_W - margin, ly + 63, RULE);

        int line = ly + 70;
        text(graphics, "A " + number(element.affinity()) + "   C " + number(element.cohesion()), lx + margin, line, INK);
        text(graphics, "R " + number(element.reactivity()) + "   E " + number(element.energy()), lx + margin, line + 11, INK);
        text(graphics, Component.translatable("elebook.element.tags"), lx + margin, line + 24, INK_SOFT);
        int tagLine = line + 34;
        for (String tag : element.tags()) {
            if (tagLine > ly + PAGE_H - 10) {
                break;
            }
            String key = "tag." + tag;
            String localized = LocalizedNames.get(
                    Minecraft.getInstance().getLanguageManager().getSelected(), key);
            text(graphics, "- " + (localized.equals(key) ? tag : localized),
                    lx + margin + 2, tagLine, INK);
            tagLine += 10;
        }

        renderMiniTable(graphics, ly);
    }

    private void renderMiniTable(GuiGraphics graphics, int ly) {
        int rx = originX + PAGE_RIGHT_X;
        int cell = Math.max(3, Math.min(7, (PAGE_W - 22) / columns));
        int tableWidth = columns * cell;
        int tableHeight = rows * cell;
        int tx = rx + (PAGE_W - tableWidth) / 2;
        int ty = ly + 12;

        for (PeriodicCell cellInfo : cells) {
            int x = tx + cellInfo.column() * cell;
            int y = ty + cellInfo.row() * cell;
            if (cellInfo.placeholder()) {
                graphics.fill(x, y, x + cell - 1, y + cell - 1, INK_FAINT);
                continue;
            }
            graphics.fill(x, y, x + cell - 1, y + cell - 1, phaseColors[cellInfo.elementIndex()]);
            if (cellInfo.elementIndex() == elementIndex) {
                graphics.renderOutline(x - 1, y - 1, cell + 1, cell + 1, INK);
            }
        }

        int captionY = ty + tableHeight + 10;
        Element element = element();
        textCentered(graphics, Component.literal(element.symbol() + "  P" + element.period() + "  G" + element.group()),
                rx + PAGE_W / 2, captionY, INK);
        textCentered(graphics, Component.translatable("elebook.element.mini_caption"), rx + PAGE_W / 2,
                captionY + 12, INK_SOFT);
        Compound substance = CompoundGenerator.simpleSubstance(table, element);
        textCentered(graphics, Component.translatable("elebook.element.substance",
                        FormulaText.of(table, substance), substance.graph().size()),
                rx + PAGE_W / 2, captionY + 28, INK_SOFT);
    }

    private void renderSubstancePage(GuiGraphics graphics) {
        List<Compound> list = compoundsFor(elementIndex);
        Compound compound = list.get(Math.max(0, Math.min(compoundIndex, list.size() - 1)));
        Phase phase = PhaseResolver.resolve(compound, ThermoHolder.get().standardTemperature(),
                ThermoHolder.get().standardPressure(), ThermoHolder.get());

        int lx = originX + PAGE_LEFT_X;
        int ly = originY + PAGE_Y;
        int margin = 11;
        int inner = PAGE_W - margin * 2;

        text(graphics, Component.translatable("elebook.substance.name_label"), lx + margin, ly + 8, INK_SOFT);
        frame(graphics, lx + margin, ly + 17, inner, 13);
        text(graphics, "<", lx + margin + 4, ly + 20, INK_SOFT);
        long hash = compound.structureHash();
        String hashKey = "substance." + hash;
        String language = Minecraft.getInstance().getLanguageManager().getSelected();
        String named = LocalizedNames.get(language, hashKey);
        Component shownName = named.equals(hashKey)
                ? Component.literal(galactic(hash)).withStyle(UNKNOWN)
                : Component.literal(named);
        text(graphics, shownName, lx + margin + 9, ly + 20, INK);
        text(graphics, ">", lx + margin + 54, ly + 20, INK_SOFT);

        graphics.pose().pushPose();
        graphics.pose().translate(lx + margin, ly + 36, 0.0F);
        graphics.pose().scale(2.0F, 2.0F, 1.0F);
        graphics.drawString(font, FormulaText.of(table, compound), 0, 0, INK, false);
        graphics.pose().popPose();

        graphics.blit(phaseIcon(phase), lx + margin, ly + 60, 0, 0, 16, 16, 16, 16);
        text(graphics, Component.literal(phase.name()), lx + margin + 20, ly + 64, INK);

        graphics.fill(lx + margin, ly + 80, lx + PAGE_W - margin, ly + 81, RULE);

        MoleculeGraph graph = compound.graph();
        int line = ly + 86;
        text(graphics, Component.translatable("elebook.substance.atoms", graph.size(), graph.bonds().size()),
                lx + margin, line, INK);
        text(graphics, "A " + number(compound.polarity()) + "   C " + number(compound.cohesion()), lx + margin, line + 11, INK);
        text(graphics, "E " + number(compound.energy()) + "   M " + number(compound.mass()), lx + margin, line + 22, INK);
        text(graphics, "S " + number(compound.stability()), lx + margin, line + 33, INK);
        if (compound.crystalline()) {
            text(graphics, Component.translatable("elebook.substance.cell", number(compound.cellSize())),
                    lx + margin, line + 44, INK_SOFT);
        }

        renderViewer(graphics, compound);
    }

    private void renderViewer(GuiGraphics graphics, Compound compound) {
        int rx = originX + PAGE_RIGHT_X;
        int ry = originY + PAGE_Y;
        int vx = rx + 11;
        int vy = ry + 7;
        int vw = PAGE_W - 22;
        int vh = 116;

        frame(graphics, vx, vy, vw, vh);
        graphics.enableScissor(vx + 1, vy + 1, vx + vw - 1, vy + vh - 1);
        graphics.pose().pushPose();
        graphics.pose().translate(vx + vw / 2.0, vy + vh / 2.0, 0.0);
        MoleculeRenderer3D.render(graphics, compound.graph(), table, vh * 0.42F * zoom, yaw, pitch);
        graphics.pose().popPose();
        graphics.disableScissor();

        textCentered(graphics, Component.translatable("elebook.viewer.hint"), rx + PAGE_W / 2, vy + vh + 6, INK_SOFT);
        textCentered(graphics, Component.literal((compoundIndex + 1) + " / " + compounds.size()),
                rx + PAGE_W / 2, vy + vh + 17, INK_SOFT);
    }

    private ResourceLocation phaseIcon(Phase phase) {
        return switch (phase) {
            case SOLID -> PHASE_SOLID;
            case LIQUID -> PHASE_LIQUID;
            case GAS -> PHASE_GAS;
            case PLASMA -> PHASE_PLASMA;
        };
    }

    private void frame(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.renderOutline(x, y, width, height, INK);
    }

    private void text(GuiGraphics graphics, String value, int x, int y, int color) {
        graphics.drawString(font, value, x, y, color, false);
    }

    private void text(GuiGraphics graphics, Component value, int x, int y, int color) {
        graphics.drawString(font, value, x, y, color, false);
    }

    private void textCentered(GuiGraphics graphics, Component value, int centerX, int y, int color) {
        graphics.drawString(font, value, centerX - width(value) / 2, y, color, false);
    }

    private int width(Component value) {
        return font.width(value);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_TAB) {
            board = (board + 1) % BOARD_COUNT;
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_RIGHT || keyCode == GLFW.GLFW_KEY_D) {
            browse(1);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_A) {
            browse(-1);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_R) {
            yaw = 0.7F;
            pitch = 0.45F;
            zoom = 1.0F;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void browse(int direction) {
        if (board == BOARD_ELEMENT) {
            elementIndex = Math.floorMod(elementIndex + direction, table.elements().size());
            cacheElement = -1;
        } else if (board == BOARD_COMPOUND) {
            List<Compound> list = compoundsFor(elementIndex);
            compoundIndex = Math.floorMod(compoundIndex + direction, Math.max(1, list.size()));
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int x = railX();
        for (int i = 0; i < BOARD_COUNT; i++) {
            int y = tabY(i);
            if (mouseX >= x && mouseX < x + TAB_W && mouseY >= y && mouseY < y + TAB_H) {
                board = i;
                Minecraft.getInstance().getSoundManager()
                        .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (board == BOARD_COMPOUND) {
            yaw += (float) deltaX * 0.01F;
            pitch = Math.max(-1.5F, Math.min(1.5F, pitch + (float) deltaY * 0.01F));
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amountX, double amountY) {
        if (board == BOARD_COMPOUND) {
            zoom = Math.max(0.4F, Math.min(3.0F, zoom * (amountY > 0 ? 1.1F : 0.9F)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, amountX, amountY);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static final class PageButton extends Button {
        private final boolean forward;

        private PageButton(int x, int y, boolean forward, OnPress onPress) {
            super(x, y, ARROW_W, ARROW_H, Component.empty(), onPress, DEFAULT_NARRATION);
            this.forward = forward;
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            boolean hot = mouseX >= getX() && mouseX < getX() + width
                    && mouseY >= getY() && mouseY < getY() + height;
            int u = hot ? ARROW_U_HOVER : ARROW_U_NORMAL;
            int v = forward ? ARROW_V_NEXT : ARROW_V_PREV;
            graphics.blit(BOOK, getX(), getY(), u, v, ARROW_W, ARROW_H, 512, 256);
        }
    }
}
