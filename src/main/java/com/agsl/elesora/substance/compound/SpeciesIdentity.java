package com.agsl.elesora.substance.compound;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

public record SpeciesIdentity(List<ElementCount> counts, Optional<Long> structureHash) {
    public SpeciesIdentity {
        Objects.requireNonNull(structureHash);
        TreeMap<ElementVariantKey, Integer> totals = new TreeMap<>();
        for (ElementCount count : counts) {
            if (count.variantId() < 0) {
                throw new IllegalArgumentException("Negative species variant");
            }
            totals.merge(ElementVariantKey.of(count), count.count(), Math::addExact);
        }
        counts = totals.entrySet().stream().map(e -> e.getKey().withCount(e.getValue())).toList();
    }

    public static SpeciesIdentity of(Compound compound) {
        return new SpeciesIdentity(compound.composition(), Optional.of(compound.structureHash()));
    }

    public static final StreamCodec<FriendlyByteBuf, SpeciesIdentity> STREAM_CODEC = StreamCodec.of(
            (buf, identity) -> {
                int size = identity.counts().size();
                buf.writeVarInt(identity.structureHash().isPresent() ? ~size : size);
                identity.structureHash().ifPresent(buf::writeLong);
                for (ElementCount count : identity.counts()) {
                    ElementCount.STREAM_CODEC.encode(buf, count);
                }
            },
            buf -> {
                int header = buf.readVarInt();
                int size = header < 0 ? ~header : header;
                Optional<Long> hash = header < 0 ? Optional.of(buf.readLong()) : Optional.empty();
                if (size > buf.readableBytes() / 3) {
                    throw new IllegalArgumentException("Truncated composition");
                }
                List<ElementCount> counts = new ArrayList<>(size);
                for (int i = 0; i < size; i++) {
                    counts.add(ElementCount.STREAM_CODEC.decode(buf));
                }
                return new SpeciesIdentity(counts, hash);
            });

    public void write(CompoundTag tag) {
        structureHash.ifPresent(hash -> tag.putLong("structure_hash", hash));
        ListTag list = new ListTag();
        for (ElementCount atom : counts) {
            CompoundTag value = new CompoundTag();
            value.putInt("element", atom.elementIndex());
            value.putInt("variant", atom.variantId());
            value.putInt("count", atom.count());
            list.add(value);
        }
        tag.put("counts", list);
    }

    public static SpeciesIdentity read(CompoundTag tag) {
        List<ElementCount> counts = new ArrayList<>();
        ListTag list = tag.getList("counts", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag atom = list.getCompound(i);
            if (atom.contains("variant") && !atom.contains("variant", Tag.TAG_INT)) {
                throw new IllegalArgumentException("Invalid species variant");
            }
            counts.add(new ElementCount(atom.getInt("element"), atom.getInt("variant"), atom.getInt("count")));
        }
        if (tag.contains("structure_hash") && !tag.contains("structure_hash", Tag.TAG_LONG)) {
            throw new IllegalArgumentException("Invalid species structure hash");
        }
        return new SpeciesIdentity(counts, tag.contains("structure_hash")
                ? Optional.of(tag.getLong("structure_hash")) : Optional.empty());
    }

    public String key() {
        StringBuilder key = new StringBuilder();
        for (ElementCount count : counts) {
            key.append(count.elementIndex()).append(':').append(count.variantId())
                    .append(':').append(count.count()).append(',');
        }
        structureHash.ifPresent(hash -> key.append('#').append(hash));
        return key.toString();
    }
}
