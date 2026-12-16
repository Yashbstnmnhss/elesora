package com.agsl.elesora.discovery;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

public final class DiscoveryLedger {
    private long versionHash;
    private final TreeMap<CompoundIdentity, Identification> entries = new TreeMap<>();

    public DiscoveryLedger(long versionHash) {
        this.versionHash = versionHash;
    }

    public long versionHash() {
        return versionHash;
    }

    public void adoptVersion(long versionHash) {
        this.versionHash = versionHash;
    }

    public int size() {
        return entries.size();
    }

    public boolean knows(CompoundIdentity identity) {
        return entries.containsKey(identity);
    }

    public void record(CompoundIdentity identity, Identification identification) {
        entries.put(identity, identification);
    }

    public Optional<Identification> identificationOf(CompoundIdentity identity) {
        return Optional.ofNullable(entries.get(identity));
    }

    public List<CompoundIdentity> ids() {
        return List.copyOf(entries.keySet());
    }

    public Map<CompoundIdentity, Identification> entries() {
        return Collections.unmodifiableMap(entries);
    }
}
