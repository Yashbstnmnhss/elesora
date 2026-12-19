package com.agsl.elesora.binding.biology;

import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.UUID;

public final class BreedingEventPlan {
    public static final int VERSION = 1;

    private BreedingEventPlan() {
    }

    public record Context(int algorithmVersion, long worldSeed, long snapshotVersion, UUID event,
                          UUID firstParent, UUID secondParent, int offspringIndex) {
    }

    public record Candidate(Context context, SortedMap<String, HeredityPlan.Alleles> firstSnapshot,
                            SortedMap<String, HeredityPlan.Alleles> secondSnapshot,
                            SortedMap<String, HeredityPlan.Selection> choices,
                            HeredityPlan.Offspring offspring) {
        public Candidate {
            firstSnapshot = Collections.unmodifiableSortedMap(new TreeMap<>(firstSnapshot));
            secondSnapshot = Collections.unmodifiableSortedMap(new TreeMap<>(secondSnapshot));
            choices = Collections.unmodifiableSortedMap(new TreeMap<>(choices));
        }
    }

    public static Optional<Candidate> plan(Context context, Map<String, HeredityPlan.Alleles> first,
                                           Map<String, HeredityPlan.Alleles> second,
                                           int maxLoci, int maxTextBytes) {
        if (context == null || context.algorithmVersion() != VERSION || context.event() == null
                || context.firstParent() == null || context.secondParent() == null || context.offspringIndex() < 0
                || first == null || second == null || first.isEmpty() || maxLoci <= 0 || maxTextBytes <= 0
                || first.size() > maxLoci || !first.keySet().equals(second.keySet())
                || context.firstParent().equals(context.secondParent()) && !first.equals(second)) {
            return Optional.empty();
        }
        long bytes = 0;
        for (var entry : first.entrySet()) {
            String locus = entry.getKey();
            var a = entry.getValue();
            var b = second.get(locus);
            if (locus == null || locus.isBlank() || a == null || b == null) {
                return Optional.empty();
            }
            for (String text : new String[]{locus, a.first(), a.second(), b.first(), b.second()}) {
                if (!validText(text) || text.length() > maxTextBytes) {
                    return Optional.empty();
                }
                bytes += text.getBytes(StandardCharsets.UTF_8).length;
                if (bytes > maxTextBytes) {
                    return Optional.empty();
                }
            }
        }
        var ordered = new TreeMap<>(first);
        var other = new TreeMap<>(second);
        try {
            MessageDigest digest = sha256();
            try (var out = new DataOutputStream(new DigestOutputStream(OutputStream.nullOutputStream(), digest))) {
                out.writeInt(context.algorithmVersion());
                out.writeLong(context.worldSeed());
                out.writeLong(context.snapshotVersion());
                writeUuid(out, context.event());
                writeUuid(out, context.firstParent());
                writeUuid(out, context.secondParent());
                out.writeInt(context.offspringIndex());
                out.writeInt(ordered.size());
                for (var entry : ordered.entrySet()) {
                    writeText(out, entry.getKey());
                    writeAlleles(out, entry.getValue());
                    writeAlleles(out, other.get(entry.getKey()));
                }
            }
            byte[] base = digest.digest();
            var choices = new TreeMap<String, HeredityPlan.Selection>();
            for (String locus : ordered.keySet()) {
                choices.put(locus, new HeredityPlan.Selection(select(base, locus, 0), select(base, locus, 1)));
            }
            return HeredityPlan.recombine(ordered, other, choices)
                    .map(offspring -> new Candidate(context, ordered, other, choices, offspring));
        } catch (IOException error) {
            throw new IllegalStateException("Unable to encode breeding context", error);
        }
    }

    private static boolean validText(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isHighSurrogate(c)) {
                if (++i >= value.length() || !Character.isLowSurrogate(value.charAt(i))) {
                    return false;
                }
            } else if (Character.isLowSurrogate(c)) {
                return false;
            }
        }
        return true;
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 is unavailable", error);
        }
    }

    private static int select(byte[] base, String locus, int role) throws IOException {
        MessageDigest digest = sha256();
        try (var out = new DataOutputStream(new DigestOutputStream(OutputStream.nullOutputStream(), digest))) {
            out.write(base);
            writeText(out, locus);
            out.writeByte(role);
        }
        return digest.digest()[0] & 1;
    }

    private static void writeUuid(DataOutputStream out, UUID value) throws IOException {
        out.writeLong(value.getMostSignificantBits());
        out.writeLong(value.getLeastSignificantBits());
    }

    private static void writeText(DataOutputStream out, String value) throws IOException {
        byte[] encoded = value.getBytes(StandardCharsets.UTF_8);
        out.writeInt(encoded.length);
        out.write(encoded);
    }

    private static void writeAlleles(DataOutputStream out, HeredityPlan.Alleles value) throws IOException {
        writeText(out, value.first());
        writeText(out, value.second());
    }
}
