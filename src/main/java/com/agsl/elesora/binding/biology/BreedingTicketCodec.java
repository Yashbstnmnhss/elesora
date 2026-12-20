package com.agsl.elesora.binding.biology;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;

public final class BreedingTicketCodec {
    private static final int MAGIC = 0x454C4254;
    private static final int FORMAT = 1;

    private BreedingTicketCodec() {
    }

    public static Optional<byte[]> encode(BreedingPreflight.Ticket ticket, int maxLoci, int maxTextBytes,
                                           int maxRecordBytes) {
        if (ticket == null || maxRecordBytes <= 0 || BreedingPreflight.prepare(ticket.candidate(),
                ticket.first(), ticket.second(), maxLoci, maxTextBytes).isEmpty()) {
            return Optional.empty();
        }
        var buffer = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(new LimitedOutput(buffer, maxRecordBytes))) {
            var context = ticket.candidate().context();
            out.writeInt(MAGIC);
            out.writeInt(FORMAT);
            out.writeInt(context.algorithmVersion());
            out.writeLong(context.worldSeed());
            out.writeLong(context.snapshotVersion());
            writeUuid(out, context.event());
            writeUuid(out, context.firstParent());
            writeUuid(out, context.secondParent());
            out.writeInt(context.offspringIndex());
            out.writeLong(ticket.first().generation());
            out.writeLong(ticket.first().revision());
            out.writeLong(ticket.second().generation());
            out.writeLong(ticket.second().revision());
            out.writeInt(ticket.first().loci().size());
            for (var entry : ticket.first().loci().entrySet()) {
                writeText(out, entry.getKey());
                var first = entry.getValue();
                var second = ticket.second().loci().get(entry.getKey());
                writeText(out, first.first());
                writeText(out, first.second());
                writeText(out, second.first());
                writeText(out, second.second());
            }
            return Optional.of(buffer.toByteArray());
        } catch (IOException error) {
            return Optional.empty();
        }
    }

    public static Optional<BreedingPreflight.Ticket> decode(byte[] bytes, int maxLoci, int maxTextBytes,
                                                             int maxRecordBytes) {
        if (bytes == null || maxLoci <= 0 || maxTextBytes <= 0 || maxRecordBytes <= 0
                || bytes.length > maxRecordBytes) {
            return Optional.empty();
        }
        try (var in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            if (in.readInt() != MAGIC || in.readInt() != FORMAT) {
                return Optional.empty();
            }
            int algorithm = in.readInt();
            long seed = in.readLong();
            long snapshot = in.readLong();
            UUID event = readUuid(in);
            UUID firstId = readUuid(in);
            UUID secondId = readUuid(in);
            int offspringIndex = in.readInt();
            long firstGeneration = in.readLong();
            long firstRevision = in.readLong();
            long secondGeneration = in.readLong();
            long secondRevision = in.readLong();
            int count = in.readInt();
            if (count <= 0 || count > maxLoci) {
                return Optional.empty();
            }
            var budget = new TextBudget(maxTextBytes);
            var first = new TreeMap<String, HeredityPlan.Alleles>();
            var second = new TreeMap<String, HeredityPlan.Alleles>();
            String previous = null;
            for (int i = 0; i < count; i++) {
                String locus = readText(in, budget);
                if (previous != null && previous.compareTo(locus) >= 0) {
                    return Optional.empty();
                }
                previous = locus;
                first.put(locus, new HeredityPlan.Alleles(readText(in, budget), readText(in, budget)));
                second.put(locus, new HeredityPlan.Alleles(readText(in, budget), readText(in, budget)));
            }
            if (in.available() != 0) {
                return Optional.empty();
            }
            var context = new BreedingEventPlan.Context(algorithm, seed, snapshot, event, firstId, secondId,
                    offspringIndex);
            var candidate = BreedingEventPlan.plan(context, first, second, maxLoci, maxTextBytes);
            if (candidate.isEmpty()) {
                return Optional.empty();
            }
            var firstParent = new BreedingPreflight.Parent(firstId, firstGeneration, firstRevision, first);
            var secondParent = new BreedingPreflight.Parent(secondId, secondGeneration, secondRevision, second);
            return BreedingPreflight.prepare(candidate.get(), firstParent, secondParent, maxLoci, maxTextBytes);
        } catch (IOException | IllegalArgumentException error) {
            return Optional.empty();
        }
    }

    private static void writeUuid(DataOutputStream out, UUID id) throws IOException {
        out.writeLong(id.getMostSignificantBits());
        out.writeLong(id.getLeastSignificantBits());
    }

    private static UUID readUuid(DataInputStream in) throws IOException {
        return new UUID(in.readLong(), in.readLong());
    }

    private static void writeText(DataOutputStream out, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    private static String readText(DataInputStream in, TextBudget budget) throws IOException {
        int length = in.readInt();
        if (length <= 0 || length > budget.remaining || length > in.available()) {
            throw new IOException("Invalid breeding text length");
        }
        byte[] bytes = in.readNBytes(length);
        budget.remaining -= length;
        return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
    }

    private static final class TextBudget {
        private int remaining;

        private TextBudget(int remaining) {
            this.remaining = remaining;
        }
    }

    private static final class LimitedOutput extends OutputStream {
        private final ByteArrayOutputStream target;
        private final int limit;
        private int count;

        private LimitedOutput(ByteArrayOutputStream target, int limit) {
            this.target = target;
            this.limit = limit;
        }

        @Override
        public void write(int value) throws IOException {
            if (count >= limit) {
                throw new IOException("Breeding record exceeds budget");
            }
            target.write(value);
            count++;
        }

        @Override
        public void write(byte[] bytes, int offset, int length) throws IOException {
            if (length > limit - count) {
                throw new IOException("Breeding record exceeds budget");
            }
            target.write(bytes, offset, length);
            count += length;
        }
    }
}
