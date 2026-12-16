package com.agsl.elesora.presentation.client;

import com.agsl.elesora.presentation.text.NotationBoard;
import com.agsl.elesora.presentation.text.NotationText;
import com.agsl.elesora.notation.Token;
import com.agsl.elesora.notation.Token.Kind;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

import java.util.List;

public final class ClientNotationBoard implements ClientTooltipComponent {
    private static final int WIDTH = 96;
    private static final int HEIGHT = 48;
    private static final int ROW = 10;

    private final NotationBoard board;

    public ClientNotationBoard(NotationBoard board) {
        this.board = board;
    }

    @Override
    public int getHeight() {
        return HEIGHT;
    }

    @Override
    public int getWidth(Font font) {
        return WIDTH;
    }

    @Override
    public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
        graphics.fill(x, y, x + WIDTH, y + HEIGHT, 0xFF101010);
        List<Token> tokens = board.tokens();
        int cursor = x + 2;
        int row = y + 2;
        for (Token token : tokens) {
            Kind kind = token.kind();
            if (kind == Kind.DOT || kind == Kind.BRACE_OPEN || kind == Kind.BRACE_CLOSE) {
                continue;
            }
            String label = label(token);
            int width = font.width(label) + 2;
            if (cursor + width > x + WIDTH - 2) {
                cursor = x + 2;
                row += ROW;
            }
            if (row + ROW > y + HEIGHT - 2) {
                break;
            }
            int color = NotationText.color(kind);
            int tint = color >= 0 ? 0xFF000000 | color : 0xFFB0B0B0;
            graphics.drawString(font, label, cursor, row, tint, false);
            if (kind == Kind.BOND) {
                graphics.fill(cursor, row + ROW - 3, Math.min(cursor + width, x + WIDTH - 2),
                        row + ROW - 2, tint);
            }
            cursor += width;
        }
        graphics.renderOutline(x - 1, y - 1, WIDTH + 2, HEIGHT + 2, 0xFF000000);
    }

    private static String label(Token token) {
        return switch (token.kind()) {
            case ARROW -> token.value().equals("->") ? ">" : "<>";
            case CONDITION -> token.number() >= 0 ? token.value() + token.number() : token.value();
            case UNKNOWN -> "?";
            case TILDE -> "~";
            default -> token.text();
        };
    }
}
