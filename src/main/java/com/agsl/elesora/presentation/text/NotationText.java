package com.agsl.elesora.presentation.text;

import com.agsl.elesora.binding.domain.ColorRules;
import com.agsl.elesora.notation.NotationCanonical;
import com.agsl.elesora.notation.Token;
import com.agsl.elesora.notation.Token.Kind;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.List;

public final class NotationText {
    private NotationText() {
    }

    public static Component render(List<Token> tokens) {
        String canonical = NotationCanonical.of(tokens);
        MutableComponent root = Component.empty();
        for (Token token : tokens) {
            root.append(span(token, canonical));
        }
        return root;
    }

    private static Component span(Token token, String canonical) {
        Style style = Style.EMPTY;
        int color = color(token.kind());
        if (color >= 0) {
            style = style.withColor(color);
        }
        if (token.kind() == Kind.BOND || token.kind() == Kind.ARROW) {
            style = style.withBold(true);
        }
        if (token.kind() == Kind.CONDITION || token.kind() == Kind.TILDE) {
            style = style.withItalic(true);
        }
        String hover = hoverText(token);
        if (!hover.isEmpty()) {
            style = style.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                    Component.literal(hover)));
        }
        if (copyable(token.kind())) {
            style = style.withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, canonical));
        }
        return Component.literal(NotationCanonical.spanText(token)).withStyle(style);
    }

    public static int color(Kind kind) {
        String key = switch (kind) {
            case VALENCE, POLARITY, TAG, ATTACH -> "notation.atom";
            case BOND -> "notation.bond";
            case RING, BRACE_OPEN, BRACE_CLOSE -> "notation.ring";
            case CONDITION -> "notation.condition";
            case ARROW -> "notation.arrow";
            case UNKNOWN, TILDE -> "notation.dim";
            default -> "";
        };
        if (key.isEmpty()) {
            return -1;
        }
        return ColorRules.colorOf(key);
    }

    public static String hoverText(Token token) {
        return switch (token.kind()) {
            case VALENCE -> "valence " + token.number();
            case POLARITY -> "affinity " + token.value();
            case TAG -> "tag " + token.value();
            case BOND -> switch (token.number()) {
                case 1 -> "single bond";
                case 2 -> "double bond";
                case 3 -> "triple bond";
                default -> "delocalized bond";
            };
            case RING -> token.number() + "-membered ring";
            case ATTACH -> "open valence";
            case ARROW -> token.value().equals("->") ? "yields" : "equilibrium";
            case CONDITION -> token.number() >= 0
                    ? token.value() + " >= " + token.number() : token.value() + " condition";
            case UNKNOWN -> "unknown";
            case TILDE -> "configuration unknown";
            default -> "";
        };
    }

    private static boolean copyable(Kind kind) {
        return switch (kind) {
            case VALENCE, POLARITY, TAG, BOND, RING, ATTACH, ARROW, CONDITION -> true;
            default -> false;
        };
    }
}
