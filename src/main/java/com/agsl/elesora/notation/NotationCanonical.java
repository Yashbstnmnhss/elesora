package com.agsl.elesora.notation;

import com.agsl.elesora.notation.Token.Kind;

import java.util.List;

public final class NotationCanonical {
    private NotationCanonical() {
    }

    public static String of(List<Token> tokens) {
        StringBuilder text = new StringBuilder();
        for (Token token : tokens) {
            Kind kind = token.kind();
            if (kind == Kind.ARROW) {
                space(text);
                text.append(token.text()).append(' ');
            } else if (kind == Kind.CONDITION) {
                space(text);
                text.append(token.text());
            } else {
                text.append(token.text());
            }
        }
        return text.toString().strip();
    }

    public static String spanText(Token token) {
        return switch (token.kind()) {
            case ARROW -> " " + token.text() + " ";
            case CONDITION -> " " + token.text();
            default -> token.text();
        };
    }

    private static void space(StringBuilder text) {
        if (!text.isEmpty() && text.charAt(text.length() - 1) != ' ') {
            text.append(' ');
        }
    }
}
