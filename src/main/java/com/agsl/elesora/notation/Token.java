package com.agsl.elesora.notation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public record Token(Kind kind, String text, String value, int number) {
    public enum Kind {
        VALENCE, POLARITY, TAG, UNKNOWN, ANY, VARIABLE, ATTACH, BOND, RING,
        DOT, ARROW, CONDITION, SHORTCUT, TILDE, BRACE_OPEN, BRACE_CLOSE
    }

    private static final Comparator<Token> ATOM_ORDER = Comparator
            .comparingInt((Token token) -> rank(token.kind()))
            .thenComparing(Token::value);

    public static Token valence(int number) {
        return new Token(Kind.VALENCE, "v" + number, "", number);
    }

    public static Token polarity(String value) {
        return new Token(Kind.POLARITY, value, value, 0);
    }

    public static Token tag(String name) {
        return new Token(Kind.TAG, "[" + name + "]", name, 0);
    }

    public static Token unknown() {
        return new Token(Kind.UNKNOWN, "?", "", 0);
    }

    public static Token any() {
        return new Token(Kind.ANY, "*", "", 0);
    }

    public static Token variable(int number) {
        return new Token(Kind.VARIABLE, "$" + number, "$" + number, number);
    }

    public static Token attach() {
        return new Token(Kind.ATTACH, ">", "", 0);
    }

    public static Token bond(String symbol) {
        return new Token(Kind.BOND, symbol, symbol, bondOrder(symbol));
    }

    public static Token ring(int size) {
        return new Token(Kind.RING, "R" + size, "", size);
    }

    public static Token dot() {
        return new Token(Kind.DOT, ".", "", 0);
    }

    public static Token arrow(String symbol) {
        return new Token(Kind.ARROW, symbol, symbol, 0);
    }

    public static Token condition(String key, int number) {
        String text = number >= 0 ? "(" + key + ":" + number + ")" : "(" + key + ")";
        return new Token(Kind.CONDITION, text, key, number);
    }

    public static Token shortcut(String name) {
        return new Token(Kind.SHORTCUT, "@" + name, name, 0);
    }

    public static Token tilde() {
        return new Token(Kind.TILDE, "~", "", 0);
    }

    public static Token braceOpen() {
        return new Token(Kind.BRACE_OPEN, "{", "", 0);
    }

    public static Token braceClose() {
        return new Token(Kind.BRACE_CLOSE, "}", "", 0);
    }

    public static int bondOrder(String symbol) {
        return switch (symbol) {
            case "-" -> 1;
            case "=" -> 2;
            case "#" -> 3;
            default -> 0;
        };
    }

    public static boolean classLike(Kind kind) {
        return kind == Kind.VALENCE || kind == Kind.POLARITY || kind == Kind.TAG;
    }

    public static boolean atomLike(Kind kind) {
        return classLike(kind) || kind == Kind.UNKNOWN || kind == Kind.ANY || kind == Kind.VARIABLE
                || kind == Kind.RING || kind == Kind.BRACE_OPEN || kind == Kind.BRACE_CLOSE;
    }

    public static List<Token> sortedAtom(List<Token> classes) {
        List<Token> sorted = new ArrayList<>(classes);
        sorted.sort(ATOM_ORDER);
        return sorted;
    }

    private static int rank(Kind kind) {
        return switch (kind) {
            case VALENCE -> 0;
            case POLARITY -> 1;
            case TAG -> 2;
            case VARIABLE -> 3;
            default -> 3;
        };
    }
}
