package com.agsl.elesora.notation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class NotationHints {
    public static final int TEMPERATURE_MIN = 0;
    public static final int TEMPERATURE_MAX = NotationParser.MAX_TEMPERATURE;

    private static final List<String> TERM_START_CANDIDATES = List.of(
            "v1", "v2", "v3", "v4", "?", "*", ">", "@");
    private static final List<String> AFTER_ATOM_CANDIDATES = List.of(
            "-", "=", "#", ":", ".", "->", "<->", "(", "@");
    private static final List<String> AFTER_BOND_CANDIDATES = List.of(
            "v1", "v2", "v3", "v4", "?", "*", "[tag]");

    private NotationHints() {
    }

    public enum Expectation {
        TERM_START,
        AFTER_ATOM,
        AFTER_BOND,
        CONDITION_KEY,
        CONDITION_VALUE,
        SHORTCUT,
        TAG,
        AFTER_CONDITION,
        INVALID
    }

    public record Suggestion(Expectation expectation, List<String> candidates, int replaceStart) {
        public Suggestion {
            candidates = List.copyOf(candidates);
        }
    }

    public static Suggestion suggest(String text, int cursor) {
        return suggest(text, cursor, NotationRulesHolder.registry());
    }

    public static Suggestion suggest(String text, int cursor, NotationRegistry registry) {
        String source = text == null ? "" : text;
        int at = clampCursor(source, cursor);
        NotationRegistry effective = registry == null ? NotationRegistry.EMPTY : registry;
        return new PrefixScanner(source.substring(0, at), effective).scan();
    }

    public static HintSession session(String text, int cursor) {
        return session(text, cursor, NotationRulesHolder.registry());
    }

    public static HintSession session(String text, int cursor, NotationRegistry registry) {
        String source = text == null ? "" : text;
        int at = clampCursor(source, cursor);
        NotationRegistry effective = registry == null ? NotationRegistry.EMPTY : registry;
        return HintSession.create(effective, source, at);
    }

    private static int clampCursor(String text, int cursor) {
        return Math.max(0, Math.min(cursor, text.length()));
    }

    public static final class HintSession {
        private final NotationRegistry registry;
        private final String text;
        private final int cursor;
        private final Suggestion suggestion;
        private final int selected;
        private final boolean open;

        private HintSession(NotationRegistry registry, String text, int cursor,
                Suggestion suggestion, int selected, boolean open) {
            this.registry = registry;
            this.text = text;
            this.cursor = cursor;
            this.suggestion = suggestion;
            this.selected = selected;
            this.open = open;
        }

        private static HintSession create(NotationRegistry registry, String text, int cursor) {
            Suggestion suggestion = suggest(text, cursor, registry);
            boolean open = suggestion.expectation() != Expectation.INVALID
                    && !suggestion.candidates().isEmpty();
            return new HintSession(registry, text, cursor, suggestion, 0, open);
        }

        public String text() {
            return text;
        }

        public int cursor() {
            return cursor;
        }

        public Expectation expectation() {
            return suggestion.expectation();
        }

        public List<String> candidates() {
            return suggestion.candidates();
        }

        public int selected() {
            return selected;
        }

        public boolean open() {
            return open;
        }

        public String current() {
            if (!open || suggestion.candidates().isEmpty()) {
                return null;
            }
            return suggestion.candidates().get(selected);
        }

        public HintSession tab() {
            if (!open || suggestion.candidates().isEmpty()) {
                return this;
            }
            int next = (selected + 1) % suggestion.candidates().size();
            return new HintSession(registry, text, cursor, suggestion, next, true);
        }

        public HintSession accept() {
            if (!open || suggestion.candidates().isEmpty()) {
                return this;
            }
            String value = suggestion.candidates().get(selected);
            int replaceStart = suggestion.replaceStart();
            String nextText = text.substring(0, replaceStart) + value + text.substring(cursor);
            int nextCursor = replaceStart + value.length();
            return create(registry, nextText, nextCursor);
        }

        public HintSession close() {
            if (!open) {
                return this;
            }
            return new HintSession(registry, text, cursor, suggestion, selected, false);
        }
    }

    private static final class PrefixScanner {
        private final String prefix;
        private final NotationRegistry registry;
        private final int length;
        private int index;
        private Expectation state = Expectation.TERM_START;
        private boolean canArrow;
        private boolean arrowSeen;
        private boolean conditionAllowed = true;
        private boolean atomOpen;
        private boolean hasValence;
        private boolean hasPolarity;
        private boolean hasVariable;
        private int braceDepth;
        private boolean lastWasRing;

        PrefixScanner(String prefix, NotationRegistry registry) {
            this.prefix = prefix;
            this.registry = registry;
            this.length = prefix.length();
        }

        Suggestion scan() {
            while (index < length) {
                char c = prefix.charAt(index);
                if (Character.isWhitespace(c)) {
                    index++;
                    continue;
                }
                boolean afterRing = lastWasRing;
                lastWasRing = false;
                if (c == '~') {
                    if (state != Expectation.TERM_START) {
                        return invalid();
                    }
                    index++;
                    conditionAllowed = false;
                    canArrow = false;
                    clearAtom();
                    continue;
                }
                if (c == '(') {
                    if (!conditionAllowed || (state != Expectation.TERM_START
                            && state != Expectation.AFTER_ATOM
                            && state != Expectation.AFTER_CONDITION)) {
                        return invalid();
                    }
                    int close = prefix.indexOf(')', index + 1);
                    if (close < 0) {
                        return partialCondition();
                    }
                    if (!validCondition(prefix.substring(index + 1, close))) {
                        return invalid();
                    }
                    index = close + 1;
                    state = Expectation.AFTER_CONDITION;
                    atomOpen = false;
                    canArrow = false;
                    conditionAllowed = true;
                    clearAtom();
                    continue;
                }
                if (c == '@') {
                    if (state != Expectation.TERM_START && state != Expectation.AFTER_ATOM) {
                        return invalid();
                    }
                    Suggestion shortcut = suggestionOrConsumeShortcut();
                    if (shortcut != null) {
                        return shortcut;
                    }
                    continue;
                }
                if (c == '[') {
                    Suggestion tag = tag(afterRing);
                    if (tag != null) {
                        return tag;
                    }
                    continue;
                }
                if (c == '{') {
                    if (state != Expectation.AFTER_ATOM || !afterRing || braceDepth >= NotationParser.MAX_RING_DEPTH) {
                        return invalid();
                    }
                    index++;
                    braceDepth++;
                    state = Expectation.TERM_START;
                    atomOpen = false;
                    canArrow = false;
                    conditionAllowed = false;
                    clearAtom();
                    continue;
                }
                if (c == '}') {
                    if (braceDepth == 0) {
                        return invalid();
                    }
                    index++;
                    braceDepth--;
                    state = Expectation.AFTER_ATOM;
                    atomOpen = false;
                    canArrow = true;
                    conditionAllowed = true;
                    clearAtom();
                    continue;
                }
                if (c == '<') {
                    if (!prefix.startsWith("<->", index)) {
                        return invalid();
                    }
                    if (!canArrow || arrowSeen) {
                        return invalid();
                    }
                    index += 3;
                    arrowSeen = true;
                    state = Expectation.TERM_START;
                    atomOpen = false;
                    canArrow = false;
                    conditionAllowed = false;
                    clearAtom();
                    continue;
                }
                if (c == '-' && prefix.startsWith("->", index)) {
                    if (!canArrow || arrowSeen) {
                        return invalid();
                    }
                    index += 2;
                    arrowSeen = true;
                    state = Expectation.TERM_START;
                    atomOpen = false;
                    canArrow = false;
                    conditionAllowed = false;
                    clearAtom();
                    continue;
                }
                if (c == '>') {
                    if (state != Expectation.TERM_START) {
                        return invalid();
                    }
                    index++;
                    state = Expectation.AFTER_ATOM;
                    atomOpen = false;
                    canArrow = true;
                    conditionAllowed = true;
                    clearAtom();
                    continue;
                }
                if (c == '-' || c == '=' || c == '#' || c == ':') {
                    boolean bondAllowed = state == Expectation.AFTER_ATOM
                            || (state == Expectation.TERM_START && braceDepth > 0);
                    if (!bondAllowed) {
                        return invalid();
                    }
                    index++;
                    state = Expectation.AFTER_BOND;
                    atomOpen = false;
                    canArrow = false;
                    conditionAllowed = false;
                    clearAtom();
                    continue;
                }
                if (c == '.') {
                    if (state != Expectation.AFTER_ATOM) {
                        return invalid();
                    }
                    index++;
                    state = Expectation.TERM_START;
                    atomOpen = false;
                    canArrow = false;
                    conditionAllowed = false;
                    clearAtom();
                    continue;
                }
                if (c == '?' || c == '*') {
                    if (state != Expectation.TERM_START && state != Expectation.AFTER_BOND) {
                        return invalid();
                    }
                    index++;
                    state = Expectation.AFTER_ATOM;
                    atomOpen = false;
                    canArrow = true;
                    conditionAllowed = true;
                    clearAtom();
                    continue;
                }
                if (c == 'v') {
                    if (index + 1 >= length) {
                        return invalid();
                    }
                    char digit = prefix.charAt(index + 1);
                    if (digit < '1' || digit > '4') {
                        return invalid();
                    }
                    boolean continuing = state == Expectation.AFTER_ATOM && atomOpen;
                    if (state != Expectation.TERM_START && state != Expectation.AFTER_BOND && !continuing) {
                        return invalid();
                    }
                    if (continuing && hasValence) {
                        return invalid();
                    }
                    enterClass();
                    hasValence = true;
                    index += 2;
                    continue;
                }
                if (c == 'P' || c == 'N' || c == 'Z') {
                    boolean continuing = state == Expectation.AFTER_ATOM && atomOpen;
                    if (state != Expectation.TERM_START && state != Expectation.AFTER_BOND && !continuing) {
                        return invalid();
                    }
                    if (continuing && hasPolarity) {
                        return invalid();
                    }
                    enterClass();
                    hasPolarity = true;
                    index++;
                    continue;
                }
                if (c == '$') {
                    int end = index + 1;
                    while (end < length && Character.isDigit(prefix.charAt(end))) {
                        end++;
                    }
                    if (end == index + 1) {
                        return invalid();
                    }
                    int number;
                    try {
                        number = Integer.parseInt(prefix.substring(index + 1, end));
                    } catch (NumberFormatException error) {
                        return invalid();
                    }
                    if (number < 1 || number > NotationBinding.MAX_VARIABLE) {
                        return invalid();
                    }
                    boolean continuing = state == Expectation.AFTER_ATOM && atomOpen;
                    if (state != Expectation.TERM_START && state != Expectation.AFTER_BOND && !continuing) {
                        return invalid();
                    }
                    if (continuing && hasVariable) {
                        return invalid();
                    }
                    enterClass();
                    hasVariable = true;
                    index = end;
                    continue;
                }
                if (c == 'R') {
                    if (state != Expectation.TERM_START && state != Expectation.AFTER_BOND) {
                        return invalid();
                    }
                    int end = index + 1;
                    while (end < length && Character.isDigit(prefix.charAt(end))) {
                        end++;
                    }
                    if (end == index + 1) {
                        return invalid();
                    }
                    int size;
                    try {
                        size = Integer.parseInt(prefix.substring(index + 1, end));
                    } catch (NumberFormatException error) {
                        return invalid();
                    }
                    if (size < 3 || size > 12) {
                        return invalid();
                    }
                    index = end;
                    state = Expectation.AFTER_ATOM;
                    atomOpen = false;
                    canArrow = true;
                    conditionAllowed = true;
                    clearAtom();
                    lastWasRing = true;
                    continue;
                }
                return invalid();
            }
            return new Suggestion(state, candidatesFor(state), length);
        }

        private void enterClass() {
            if (state != Expectation.AFTER_ATOM || !atomOpen) {
                clearAtom();
            }
            state = Expectation.AFTER_ATOM;
            atomOpen = true;
            canArrow = true;
            conditionAllowed = true;
        }

        private void clearAtom() {
            hasValence = false;
            hasPolarity = false;
            hasVariable = false;
        }

        private Suggestion suggestionOrConsumeShortcut() {
            int end = index + 1;
            while (end < length && isNameChar(prefix.charAt(end))) {
                end++;
            }
            if (end == length) {
                String partial = prefix.substring(index + 1);
                if (registry.shortcut(partial) != null) {
                    index = end;
                    state = Expectation.AFTER_ATOM;
                    atomOpen = false;
                    canArrow = true;
                    conditionAllowed = true;
                    clearAtom();
                    return null;
                }
                List<String> names = new ArrayList<>(registry.shortcuts().keySet());
                names.sort(Comparator.naturalOrder());
                List<String> matches = new ArrayList<>();
                for (String name : names) {
                    if (name.startsWith(partial)) {
                        matches.add("@" + name);
                    }
                }
                return new Suggestion(Expectation.SHORTCUT, matches, index);
            }
            String name = prefix.substring(index + 1, end);
            if (registry.shortcut(name) == null) {
                return invalid();
            }
            index = end;
            state = Expectation.AFTER_ATOM;
            atomOpen = false;
            canArrow = true;
            conditionAllowed = true;
            clearAtom();
            return null;
        }

        private Suggestion tag(boolean afterRing) {
            boolean continuing = state == Expectation.AFTER_ATOM && atomOpen;
            if (state != Expectation.TERM_START && state != Expectation.AFTER_BOND && !continuing) {
                return invalid();
            }
            int close = prefix.indexOf(']', index + 1);
            if (close < 0) {
                String partial = prefix.substring(index + 1);
                if (!allNameChars(partial)) {
                    return invalid();
                }
                List<String> tags = registry.tags().stream().distinct().sorted().toList();
                List<String> matches = new ArrayList<>();
                if (tags.isEmpty()) {
                    if (partial.isEmpty()) {
                        matches.add("[tag]");
                    }
                } else {
                    for (String name : tags) {
                        if (name.startsWith(partial)) {
                            matches.add("[" + name + "]");
                        }
                    }
                }
                return new Suggestion(Expectation.TAG, matches, index);
            }
            String name = prefix.substring(index + 1, close);
            if (name.isEmpty() || !allNameChars(name) || !registry.hasTag(name)) {
                return invalid();
            }
            enterClass();
            index = close + 1;
            return null;
        }

        private Suggestion partialCondition() {
            int bodyStart = index + 1;
            String body = prefix.substring(bodyStart);
            for (int i = 0; i < body.length(); i++) {
                if (Character.isWhitespace(body.charAt(i))) {
                    return invalid();
                }
            }
            int colon = body.indexOf(':');
            if (colon < 0) {
                List<String> matches = new ArrayList<>();
                for (String key : NotationRegistry.CONDITION_ORDER) {
                    if (key.startsWith(body)) {
                        matches.add(key);
                    }
                }
                return new Suggestion(Expectation.CONDITION_KEY, matches, bodyStart);
            }
            String key = body.substring(0, colon);
            if (!NotationRegistry.CONDITION_ORDER.contains(key)) {
                return invalid();
            }
            String value = body.substring(colon + 1);
            if (!key.equals("T")) {
                return invalid();
            }
            for (int i = 0; i < value.length(); i++) {
                char digit = value.charAt(i);
                if (digit < '0' || digit > '9') {
                    return invalid();
                }
            }
            List<String> numbers = new ArrayList<>();
            for (int number = TEMPERATURE_MIN; number <= TEMPERATURE_MAX; number++) {
                String text = Integer.toString(number);
                if (text.startsWith(value)) {
                    numbers.add(text);
                }
            }
            return new Suggestion(Expectation.CONDITION_VALUE, numbers, bodyStart + colon + 1);
        }

        private boolean validCondition(String body) {
            if (body.isBlank()) {
                return false;
            }
            for (int i = 0; i < body.length(); i++) {
                if (Character.isWhitespace(body.charAt(i))) {
                    return false;
                }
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
                    return false;
                }
            }
            if (!NotationRegistry.CONDITION_ORDER.contains(key)) {
                return false;
            }
            return !key.equals("T") || (value >= TEMPERATURE_MIN && value <= TEMPERATURE_MAX);
        }

        private List<String> candidatesFor(Expectation expectation) {
            return switch (expectation) {
                case TERM_START -> TERM_START_CANDIDATES;
                case AFTER_ATOM -> AFTER_ATOM_CANDIDATES;
                case AFTER_BOND -> AFTER_BOND_CANDIDATES;
                case AFTER_CONDITION -> List.of("(");
                default -> List.of();
            };
        }

        private Suggestion invalid() {
            return new Suggestion(Expectation.INVALID, List.of(), length);
        }

        private static boolean allNameChars(String value) {
            for (int i = 0; i < value.length(); i++) {
                if (!isNameChar(value.charAt(i))) {
                    return false;
                }
            }
            return true;
        }

        private static boolean isNameChar(char c) {
            return (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_';
        }
    }
}
