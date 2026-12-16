package com.agsl.elesora.notation;

public enum NotationError {
    E_EMPTY,
    E_EXPECTED_ATOM,
    E_EXPECTED_BOND,
    E_EXPECTED_DOT,
    E_UNCLOSED_RING,
    E_UNKNOWN_TAG,
    E_UNKNOWN_SHORTCUT,
    E_RECURSIVE_SHORTCUT,
    E_TOO_MANY_TOKENS,
    E_CONDITION_RANGE,
    E_ARROW_SIDE_EMPTY,
    E_RING_TOO_DEEP,
    E_INVALID_VARIABLE,
    E_DUPLICATE_VARIABLE,
    E_INVALID_BINDING;

    public String code() {
        return name();
    }
}
