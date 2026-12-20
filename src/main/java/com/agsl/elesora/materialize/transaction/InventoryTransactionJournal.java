package com.agsl.elesora.materialize.transaction;

import com.mojang.logging.LogUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.zip.CRC32C;
import org.slf4j.Logger;

public final class InventoryTransactionJournal {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int MAGIC = 0x45495431;
    private static final int MAX_FRAME = 4 << 20;
    private static final int MAX_CHANGES = 128;
    private static final long MAX_FILE = 16L << 20;
    private final Path file;
    private long observedSize;
    private int observedChecksum;
    private Pending pending;
    private boolean failed;

    public record Pending(UUID id, List<InventoryRecovery.Change> changes,
                          Optional<InventoryRecovery.Decision> decision) {
        public Pending {
            if (id == null || !InventoryRecovery.validChanges(changes)
                    || decision == null) {
                throw new IllegalArgumentException("Invalid inventory transaction");
            }
            TreeMap<InventoryRecovery.Slot, InventoryRecovery.Change> ordered = new TreeMap<>();
            for (var change : changes) {
                if (change == null || ordered.put(change.slot(), change) != null) {
                    throw new IllegalArgumentException("Duplicate transaction slot");
                }
            }
            changes = List.copyOf(ordered.values());
        }
    }

    public InventoryTransactionJournal(Path file) {
        if (file == null) {
            throw new IllegalArgumentException("Missing inventory transaction journal");
        }
        this.file = file;
        if (Files.notExists(file)) {
            return;
        }
        try (RandomAccessFile input = new RandomAccessFile(file.toFile(), "r")) {
            observedSize = input.length();
            if (observedSize > MAX_FILE) {
                throw new IOException("Inventory journal exceeds budget");
            }
            while (input.getFilePointer() < observedSize) {
                if (observedSize - input.getFilePointer() < 16) {
                    throw new IOException("Truncated inventory journal header");
                }
                int magic = input.readInt();
                int size = input.readInt();
                int inverse = input.readInt();
                int checksum = input.readInt();
                if (magic != MAGIC || size <= 0 || size > MAX_FRAME || inverse != ~size
                        || observedSize - input.getFilePointer() < size) {
                    throw new IOException("Invalid inventory journal frame");
                }
                byte[] bytes = new byte[size];
                input.readFully(bytes);
                if (checksum(bytes) != checksum) {
                    throw new IOException("Inventory journal checksum mismatch");
                }
                try (DataInputStream data = new DataInputStream(new ByteArrayInputStream(bytes))) {
                    CompoundTag record = NbtIo.read(data, NbtAccounter.create(MAX_FRAME * 4L));
                    if (data.available() != 0) {
                        throw new IOException("Trailing inventory journal data");
                    }
                    index(record);
                }
            }
            observedChecksum = checksumFile(input);
        } catch (IOException | RuntimeException error) {
            fail(error);
        }
    }

    public synchronized boolean available() {
        return !failed;
    }

    public synchronized Optional<Pending> pending() {
        return failed ? Optional.empty() : Optional.ofNullable(pending);
    }

    public synchronized boolean prepare(UUID id, List<InventoryRecovery.Change> changes) {
        if (failed || pending != null) {
            return false;
        }
        try {
            Pending candidate = new Pending(id, changes, Optional.empty());
            CompoundTag record = new CompoundTag();
            record.putString("type", "prepare");
            record.putUUID("id", id);
            ListTag rows = new ListTag();
            for (var change : candidate.changes()) {
                rows.add(writeChange(change));
            }
            record.put("changes", rows);
            append(record);
            pending = candidate;
            return true;
        } catch (IOException | RuntimeException error) {
            fail(error);
            return false;
        }
    }

    public synchronized boolean decide(UUID id, InventoryRecovery.Decision decision) {
        if (failed || pending == null || pending.decision().isPresent()
                || id == null || !pending.id().equals(id) || decision == null) {
            return false;
        }
        try {
            CompoundTag record = new CompoundTag();
            record.putString("type", "decision");
            record.putUUID("id", id);
            record.putString("decision", decision.name());
            append(record);
            pending = new Pending(id, pending.changes(), Optional.of(decision));
            return true;
        } catch (IOException | RuntimeException error) {
            fail(error);
            return false;
        }
    }

    private void append(CompoundTag record) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(new LimitedOutput(bytes))) {
            NbtIo.write(record, output);
        }
        byte[] payload = bytes.toByteArray();
        if (payload.length == 0 || payload.length > MAX_FRAME || observedSize + 16L + payload.length > MAX_FILE) {
            throw new IOException("Inventory journal exceeds budget");
        }
        try (RandomAccessFile output = new RandomAccessFile(file.toFile(), "rw");
             var lock = output.getChannel().lock()) {
            if (output.length() != observedSize || checksumFile(output) != observedChecksum) {
                throw new IOException("Inventory journal changed externally");
            }
            output.seek(observedSize);
            output.writeInt(MAGIC);
            output.writeInt(payload.length);
            output.writeInt(~payload.length);
            output.writeInt(checksum(payload));
            output.write(payload);
            output.getChannel().force(true);
            observedSize = output.length();
            observedChecksum = checksumFile(output);
        }
    }

    private void fail(Exception error) {
        failed = true;
        LOG.error("Inventory transactions suspended for journal {}", file, error);
    }

    private void index(CompoundTag record) throws IOException {
        if (!record.contains("type", Tag.TAG_STRING) || !record.hasUUID("id")) {
            throw new IOException("Invalid inventory journal record");
        }
        UUID id = record.getUUID("id");
        if (record.getString("type").equals("prepare")) {
            if (pending != null || !(record.get("changes") instanceof ListTag rows) || rows.isEmpty()
                    || rows.size() > MAX_CHANGES || rows.getElementType() != Tag.TAG_COMPOUND) {
                throw new IOException("Invalid inventory preparation");
            }
            List<InventoryRecovery.Change> changes = new ArrayList<>(rows.size());
            for (int i = 0; i < rows.size(); i++) {
                changes.add(readChange(rows.getCompound(i)));
            }
            pending = new Pending(id, changes, Optional.empty());
        } else if (record.getString("type").equals("decision")) {
            if (pending == null || pending.decision().isPresent() || !pending.id().equals(id)
                    || !record.contains("decision", Tag.TAG_STRING)) {
                throw new IOException("Invalid inventory decision");
            }
            var decision = InventoryRecovery.Decision.valueOf(record.getString("decision"));
            pending = new Pending(id, pending.changes(), Optional.of(decision));
        } else {
            throw new IOException("Unknown inventory journal record");
        }
    }

    private static CompoundTag writeChange(InventoryRecovery.Change change) {
        var slot = change.slot();
        var owner = slot.owner();
        CompoundTag tag = new CompoundTag();
        tag.putString("kind", owner.kind().name());
        if (owner.dimension() != null) {
            tag.putString("dimension", owner.dimension().toString());
        }
        tag.putUUID("owner", owner.id());
        tag.putLong("position", owner.position());
        tag.putInt("slot", slot.index());
        tag.put("before", change.before());
        tag.put("after", change.after());
        return tag;
    }

    private static InventoryRecovery.Change readChange(CompoundTag tag) throws IOException {
        if (!tag.contains("kind", Tag.TAG_STRING) || !tag.hasUUID("owner")
                || !tag.contains("position", Tag.TAG_LONG) || !tag.contains("slot", Tag.TAG_INT)
                || !tag.contains("before", Tag.TAG_COMPOUND) || !tag.contains("after", Tag.TAG_COMPOUND)
                || tag.contains("dimension") && !tag.contains("dimension", Tag.TAG_STRING)) {
            throw new IOException("Invalid inventory transaction member");
        }
        var kind = InventoryRecovery.Kind.valueOf(tag.getString("kind"));
        ResourceLocation dimension = tag.contains("dimension") ? ResourceLocation.tryParse(tag.getString("dimension")) : null;
        if (tag.contains("dimension") && dimension == null) {
            throw new IOException("Invalid inventory transaction dimension");
        }
        var owner = new InventoryRecovery.Owner(kind, dimension, tag.getUUID("owner"), tag.getLong("position"));
        return new InventoryRecovery.Change(new InventoryRecovery.Slot(owner, tag.getInt("slot")),
                tag.getCompound("before"), tag.getCompound("after"));
    }

    private static int checksum(byte[] bytes) {
        CRC32C crc = new CRC32C();
        crc.update(bytes);
        return (int) crc.getValue();
    }

    private static int checksumFile(RandomAccessFile file) throws IOException {
        file.seek(0);
        CRC32C crc = new CRC32C();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = file.read(buffer)) != -1) {
            crc.update(buffer, 0, count);
        }
        return (int) crc.getValue();
    }

    private static final class LimitedOutput extends OutputStream {
        private final ByteArrayOutputStream output;
        private int size;

        private LimitedOutput(ByteArrayOutputStream output) {
            this.output = output;
        }

        @Override
        public void write(int value) throws IOException {
            if (size >= MAX_FRAME) {
                throw new IOException("Inventory journal frame exceeds budget");
            }
            output.write(value);
            size++;
        }

        @Override
        public void write(byte[] bytes, int offset, int length) throws IOException {
            if (length < 0 || size > MAX_FRAME - length) {
                throw new IOException("Inventory journal frame exceeds budget");
            }
            output.write(bytes, offset, length);
            size += length;
        }
    }
}
