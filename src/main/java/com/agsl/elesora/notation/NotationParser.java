package com.agsl.elesora.notation;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.notation.Token.Kind;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;

public final class NotationParser {
    public static final int MAX_TOKENS = 64;
    public static final int MAX_RING_DEPTH = 4;
    public static final int MAX_EXPAND_DEPTH = 8;
    public static final int MAX_TEMPERATURE = 2000;

    private NotationParser() {
    }

    public static ParseResult parse(String text) {
        return parse(text, NotationRulesHolder.registry());
    }

    public static ParseResult parse(String text, NotationRegistry registry) {
        return parse(text, registry, new ArrayDeque<>());
    }

    private static ParseResult parse(String text, NotationRegistry registry, Deque<String> expanding) {
        if (text == null || text.isBlank()) {
            return fail(NotationError.E_EMPTY, -1, text);
        }
        try {
            ParseResult result = new Scanner(text, registry, expanding).scan();
            if (result.ok()) {
                NotationError binding = NotationBinding.validate(result.tokens());
                if (binding != null) {
                    Elesora.LOGGER.warn("notation rejected {}: {}", binding.code(), text);
                    return new ParseResult(List.of(), binding);
                }
            }
            return result;
        } catch (Rejected rejection) {
            Elesora.LOGGER.warn("notation rejected {}: {}", rejection.error.code(), text);
            return new ParseResult(List.of(), rejection.error);
        }
    }

    public record ParseResult(List<Token> tokens, NotationError error) {
        public ParseResult {
            tokens = List.copyOf(tokens);
        }

        public static ParseResult ok(List<Token> tokens) {
            return new ParseResult(tokens, null);
        }

        public boolean ok() {
            return error == null;
        }
    }

    private static ParseResult fail(NotationError error, int index, String text) {
        Elesora.LOGGER.warn("notation rejected {} at {}: {}", error.code(), index, text);
        return new ParseResult(List.of(), error);
    }

    private static final class Rejected extends RuntimeException {
        final NotationError error;

        Rejected(NotationError error) {
            this.error = error;
        }
    }

    private static final class Scanner {
        private final String source;
        private final NotationRegistry registry;
        private final Deque<String> expanding;
        private final List<Token> output = new ArrayList<>();
        private final List<Token> atom = new ArrayList<>();
        private final List<Token> conditions = new ArrayList<>();
        private int index;
        private int depth;
        private int atoms;
        private int atomsBeforeArrow = -1;
        private boolean tildePending;
        private boolean arrowSeen;

        Scanner(String source, NotationRegistry registry, Deque<String> expanding) {
            this.source = source;
            this.registry = registry;
            this.expanding = expanding;
        }

        ParseResult scan() {
            while (index < source.length()) {
                char c = source.charAt(index);
                if (Character.isWhitespace(c)) {
                    index++;
                    continue;
                }
                if (c == '~') {
                    rejectIfPending();
                    output.add(Token.tilde());
                    tildePending = true;
                    index++;
                    continue;
                }
                if (c == '(') {
                    condition();
                    continue;
                }
                if (c == '@') {
                    shortcut();
                    continue;
                }
                if (c == '[') {
                    tag();
                    continue;
                }
                if (c == '{') {
                    rejectIfPending();
                    flushAtom();
                    output.add(Token.braceOpen());
                    if (++depth > MAX_RING_DEPTH) {
                        throw new Rejected(NotationError.E_RING_TOO_DEEP);
                    }
                    index++;
                    continue;
                }
                if (c == '}') {
                    rejectIfPending();
                    flushAtom();
                    output.add(Token.braceClose());
                    if (--depth < 0) {
                        throw new Rejected(NotationError.E_UNCLOSED_RING);
                    }
                    index++;
                    continue;
                }
                if (c == '<' && starts("<->")) {
                    arrow("<->");
                    continue;
                }
                if (c == '-' && starts("->")) {
                    arrow("->");
                    continue;
                }
                if (c == '>') {
                    rejectIfPending();
                    addStandalone(Token.attach());
                    index++;
                    continue;
                }
                if (c == '-' || c == '=' || c == '#' || c == ':') {
                    rejectIfPending();
                    addStandalone(Token.bond(String.valueOf(c)));
                    index++;
                    continue;
                }
                if (c == '.') {
                    rejectIfPending();
                    addStandalone(Token.dot());
                    index++;
                    continue;
                }
                if (c == '?') {
                    addStandalone(Token.unknown());
                    tildePending = false;
                    atoms++;
                    index++;
                    continue;
                }
                if (c == '*') {
                    addStandalone(Token.any());
                    tildePending = false;
                    atoms++;
                    index++;
                    continue;
                }
                if (c == '$') {
                    variable();
                    continue;
                }
                if (c == 'v') {
                    valence();
                    continue;
                }
                if (c == 'R') {
                    ring();
                    continue;
                }
                if (c == 'P' || c == 'N' || c == 'Z') {
                    addClass(Token.polarity(String.valueOf(c)));
                    index++;
                    continue;
                }
                throw new Rejected(NotationError.E_EXPECTED_ATOM);
            }
            flushAtom();
            if (tildePending) {
                throw new Rejected(NotationError.E_EXPECTED_ATOM);
            }
            if (depth != 0) {
                throw new Rejected(NotationError.E_UNCLOSED_RING);
            }
            if (arrowSeen && (atomsBeforeArrow <= 0 || atoms - atomsBeforeArrow <= 0)) {
                throw new Rejected(NotationError.E_ARROW_SIDE_EMPTY);
            }
            conditions.sort(Comparator.comparingInt(token -> registry.conditionRank(token.value())));
            output.addAll(conditions);
            if (output.size() > MAX_TOKENS) {
                throw new Rejected(NotationError.E_TOO_MANY_TOKENS);
            }
            validateBonds();
            return ParseResult.ok(output);
        }

        private void rejectIfPending() {
            if (tildePending) {
                throw new Rejected(NotationError.E_EXPECTED_ATOM);
            }
        }

        private boolean starts(String prefix) {
            return source.startsWith(prefix, index);
        }

        private void addStandalone(Token token) {
            flushAtom();
            output.add(token);
        }

        private void addClass(Token token) {
            if (atom.isEmpty()) {
                atoms++;
            }
            for (Token existing : atom) {
                if (existing.kind() == token.kind()
                        && (token.kind() == Kind.VALENCE || token.kind() == Kind.POLARITY)) {
                    throw new Rejected(NotationError.E_EXPECTED_DOT);
                }
            }
            atom.add(token);
            tildePending = false;
        }

        private void flushAtom() {
            if (atom.isEmpty()) {
                return;
            }
            output.addAll(Token.sortedAtom(atom));
            atom.clear();
        }

        private void valence() {
            if (index + 1 >= source.length()) {
                throw new Rejected(NotationError.E_EXPECTED_ATOM);
            }
            char digit = source.charAt(index + 1);
            int number = digit - '0';
            if (number < 1 || number > 4) {
                throw new Rejected(NotationError.E_EXPECTED_ATOM);
            }
            addClass(Token.valence(number));
            index += 2;
        }

        private void variable() {
            int cursor = index + 1;
            while (cursor < source.length() && Character.isDigit(source.charAt(cursor))) {
                cursor++;
            }
            if (cursor == index + 1) {
                throw new Rejected(NotationError.E_INVALID_VARIABLE);
            }
            int number;
            try {
                number = Integer.parseInt(source.substring(index + 1, cursor));
            } catch (NumberFormatException error) {
                throw new Rejected(NotationError.E_INVALID_VARIABLE);
            }
            if (number < 1 || number > NotationBinding.MAX_VARIABLE) {
                throw new Rejected(NotationError.E_INVALID_VARIABLE);
            }
            for (Token existing : atom) {
                if (existing.kind() == Kind.VARIABLE) {
                    throw new Rejected(NotationError.E_DUPLICATE_VARIABLE);
                }
            }
            if (atom.isEmpty()) {
                atoms++;
            }
            atom.add(Token.variable(number));
            tildePending = false;
            index = cursor;
        }

        private void tag() {
            int close = source.indexOf(']', index + 1);
            if (close < 0) {
                throw new Rejected(NotationError.E_EXPECTED_ATOM);
            }
            String name = source.substring(index + 1, close);
            if (!name.matches("[a-z0-9_]+")) {
                throw new Rejected(NotationError.E_EXPECTED_ATOM);
            }
            if (!registry.hasTag(name)) {
                throw new Rejected(NotationError.E_UNKNOWN_TAG);
            }
            addClass(Token.tag(name));
            index = close + 1;
        }

        private void ring() {
            int cursor = index + 1;
            while (cursor < source.length() && Character.isDigit(source.charAt(cursor))) {
                cursor++;
            }
            if (cursor == index + 1) {
                throw new Rejected(NotationError.E_EXPECTED_ATOM);
            }
            int size;
            try {
                size = Integer.parseInt(source.substring(index + 1, cursor));
            } catch (NumberFormatException error) {
                throw new Rejected(NotationError.E_EXPECTED_ATOM);
            }
            if (size < 3 || size > 12) {
                throw new Rejected(NotationError.E_EXPECTED_ATOM);
            }
            addStandalone(Token.ring(size));
            atoms++;
            index = cursor;
        }

        private void condition() {
            rejectIfPending();
            int close = source.indexOf(')', index + 1);
            if (close < 0) {
                throw new Rejected(NotationError.E_CONDITION_RANGE);
            }
            String body = source.substring(index + 1, close);
            if (body.isBlank() || !body.chars().noneMatch(Character::isWhitespace)) {
                throw new Rejected(NotationError.E_CONDITION_RANGE);
            }
            String key = body;
            int value = -1;
            int separator = body.indexOf(':');
            if (separator >= 0) {
                key = body.substring(0, separator);
                String digits = body.substring(separator + 1);
                try {
                    value = Integer.parseInt(digits);
                } catch (NumberFormatException error) {
                    throw new Rejected(NotationError.E_CONDITION_RANGE);
                }
            }
            if (!NotationRegistry.CONDITION_ORDER.contains(key)) {
                throw new Rejected(NotationError.E_CONDITION_RANGE);
            }
            if (key.equals("T") && (value < 0 || value > MAX_TEMPERATURE)) {
                throw new Rejected(NotationError.E_CONDITION_RANGE);
            }
            flushAtom();
            conditions.add(Token.condition(key, value));
            index = close + 1;
        }

        private void shortcut() {
            int cursor = index + 1;
            while (cursor < source.length()) {
                char c = source.charAt(cursor);
                if (!(c >= 'a' && c <= 'z') && !(c >= '0' && c <= '9') && c != '_') {
                    break;
                }
                cursor++;
            }
            if (cursor == index + 1) {
                throw new Rejected(NotationError.E_UNKNOWN_SHORTCUT);
            }
            String name = source.substring(index + 1, cursor);
            if (expanding.contains(name)) {
                throw new Rejected(NotationError.E_RECURSIVE_SHORTCUT);
            }
            String expansion = registry.shortcut(name);
            if (expansion == null) {
                throw new Rejected(NotationError.E_UNKNOWN_SHORTCUT);
            }
            if (expanding.size() >= MAX_EXPAND_DEPTH) {
                throw new Rejected(NotationError.E_TOO_MANY_TOKENS);
            }
            expanding.push(name);
            ParseResult result = parse(expansion, registry, expanding);
            expanding.pop();
            if (!result.ok()) {
                throw new Rejected(result.error());
            }
            flushAtom();
            tildePending = false;
            for (Token token : result.tokens()) {
                if (token.kind() == Kind.CONDITION) {
                    conditions.add(token);
                } else {
                    output.add(token);
                    if (token.kind() == Kind.VALENCE || token.kind() == Kind.UNKNOWN
                            || token.kind() == Kind.ANY || token.kind() == Kind.RING) {
                        atoms++;
                    }
                }
            }
            index = cursor;
        }

        private void arrow(String symbol) {
            rejectIfPending();
            if (arrowSeen) {
                throw new Rejected(NotationError.E_ARROW_SIDE_EMPTY);
            }
            flushAtom();
            output.add(Token.arrow(symbol));
            atomsBeforeArrow = atoms;
            arrowSeen = true;
            index += symbol.length();
        }

        private void validateBonds() {
            for (int i = 0; i < output.size(); i++) {
                if (output.get(i).kind() != Kind.BOND) {
                    continue;
                }
                boolean before = i > 0 && Token.atomLike(output.get(i - 1).kind());
                boolean after = i + 1 < output.size() && Token.atomLike(output.get(i + 1).kind());
                if (!before || !after) {
                    throw new Rejected(NotationError.E_EXPECTED_ATOM);
                }
            }
        }
    }
}
