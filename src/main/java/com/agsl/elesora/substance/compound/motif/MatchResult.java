package com.agsl.elesora.substance.compound.motif;

import java.util.Arrays;
import java.util.List;

public record MatchResult(MatchKind kind, int[] patternToHost, List<Integer> unmatchedAtoms) {
    public MatchResult {
        patternToHost = patternToHost.clone();
        unmatchedAtoms = List.copyOf(unmatchedAtoms);
    }

    @Override
    public int[] patternToHost() {
        return patternToHost.clone();
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }
        if (!(object instanceof MatchResult other)) {
            return false;
        }
        return kind == other.kind
                && Arrays.equals(patternToHost, other.patternToHost)
                && unmatchedAtoms.equals(other.unmatchedAtoms);
    }

    @Override
    public int hashCode() {
        int result = kind.hashCode();
        result = 31 * result + Arrays.hashCode(patternToHost);
        result = 31 * result + unmatchedAtoms.hashCode();
        return result;
    }
}
