package com.agsl.elesora.rules;

public record VersionInput(long presentationHash, long identityHash) {
    public static VersionInput of(long presentationHash, long identityHash) {
        return new VersionInput(presentationHash, identityHash);
    }
}
