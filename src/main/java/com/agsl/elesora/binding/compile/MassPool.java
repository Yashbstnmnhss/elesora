package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.IngredientInventory;
import com.agsl.elesora.binding.compile.IngredientAllocation.Amount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.math.BigInteger;
import java.util.Optional;

public final class MassPool {
    private MassPool() {}

    public enum Status { CLOSED, ACCOUNTED_POOL, UNREPRESENTED_MASS, DEFICIT, POOL_MISMATCH, UNVERIFIED }

    public record Pool(String basis, ResourceLocation source, Amount mass) {
        public Pool {
            if (basis == null || basis.isBlank() || basis.length() > 128 || source == null || mass == null || !mass.positive()) {
                throw new IllegalArgumentException("Invalid unrepresented mass pool");
            }
        }
    }

    public record Account(Status status, Optional<Amount> total, Optional<Amount> represented,
                         Optional<Amount> difference, Optional<Pool> pool) {}

    public record Release(Pool original, ResourceLocation openBoundary, Amount released, Optional<Pool> remaining) {}

    private record RawAmount(String numerator, String denominator) {}
    private static final Codec<RawAmount> RAW_AMOUNT = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("numerator").forGetter(RawAmount::numerator),
            Codec.STRING.fieldOf("denominator").forGetter(RawAmount::denominator)
    ).apply(instance, RawAmount::new));
    private static final Codec<Amount> AMOUNT = RAW_AMOUNT.flatXmap(raw -> {
        try {
            if (raw.numerator().isEmpty() || raw.denominator().isEmpty() || raw.numerator().length() > 78
                    || raw.denominator().length() > 78 || !raw.numerator().chars().allMatch(Character::isDigit)
                    || !raw.denominator().chars().allMatch(Character::isDigit)) {
                return DataResult.error(() -> "Invalid mass amount");
            }
            return DataResult.success(new Amount(new BigInteger(raw.numerator()), new BigInteger(raw.denominator())));
        } catch (RuntimeException error) {
            return DataResult.error(() -> "Invalid mass amount");
        }
    }, value -> DataResult.success(new RawAmount(value.numerator().toString(), value.denominator().toString())));

    private record RawPool(String basis, ResourceLocation source, Amount mass) {}
    private static final Codec<RawPool> RAW_POOL = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("basis").forGetter(RawPool::basis),
            ResourceLocation.CODEC.fieldOf("source").forGetter(RawPool::source),
            AMOUNT.fieldOf("mass").forGetter(RawPool::mass)
    ).apply(instance, RawPool::new));
    public static final Codec<Pool> CODEC = RAW_POOL.flatXmap(raw -> {
        try {
            return DataResult.success(new Pool(raw.basis(), raw.source(), raw.mass()));
        } catch (RuntimeException error) {
            return DataResult.error(() -> "Invalid mass pool");
        }
    }, pool -> DataResult.success(new RawPool(pool.basis(), pool.source(), pool.mass())));

    public static Account fromInventory(IngredientInventory inventory, int count, Amount independentlyKnownTotal,
                                         UnitCalibration.MassBasis basis, Optional<Pool> declaredPool) {
        var represented = UnitCalibration.representedInventoryMass(inventory, count, basis).map(UnitCalibration.InventoryMass::total);
        return assess(represented, independentlyKnownTotal, basis, declaredPool);
    }

    public static Optional<IngredientInventory> reconcile(IngredientInventory inventory, Amount independentlyKnownUnitTotal,
                                                           UnitCalibration.MassBasis basis, Pool declaredPool) {
        if (inventory == null || !inventory.pools().isEmpty() || declaredPool == null) {
            return Optional.empty();
        }
        var account = fromInventory(inventory, 1, independentlyKnownUnitTotal, basis, Optional.of(declaredPool));
        if (account.status() != Status.ACCOUNTED_POOL) {
            return Optional.empty();
        }
        try {
            return Optional.of(new IngredientInventory(inventory.basisFingerprint(), inventory.parts(), java.util.List.of(declaredPool)));
        } catch (ArithmeticException | IllegalArgumentException error) {
            return Optional.empty();
        }
    }

    public static Account fromMoles(SpeciesIdentity identity, Amount independentlyKnownMoles, Amount independentlyKnownTotal,
                                     UnitCalibration.MassBasis basis, Optional<Pool> declaredPool) {
        var represented = UnitCalibration.fromMoles(identity, independentlyKnownMoles, basis).map(UnitCalibration.Quantity::unitMass);
        return assess(represented, independentlyKnownTotal, basis, declaredPool);
    }

    private static Account assess(Optional<Amount> represented, Amount total, UnitCalibration.MassBasis basis, Optional<Pool> pool) {
        var knownTotal = Optional.ofNullable(total);
        var declared = pool == null ? Optional.<Pool>empty() : pool;
        if (represented.isEmpty() || total == null || basis == null) {
            return new Account(Status.UNVERIFIED, knownTotal, represented, Optional.empty(), declared);
        }
        try {
            var pure = represented.orElseThrow();
            int order = compare(total, pure);
            if (order < 0) {
                return new Account(Status.DEFICIT, knownTotal, represented, Optional.of(pure.subtract(total)), declared);
            }
            var extra = total.subtract(pure);
            Status status = declared.map(value -> value.basis().equals(basis.fingerprint()) && value.mass().equals(extra)
                    ? Status.ACCOUNTED_POOL : Status.POOL_MISMATCH).orElse(extra.positive() ? Status.UNREPRESENTED_MASS : Status.CLOSED);
            return new Account(status, knownTotal, represented, Optional.of(extra), declared);
        } catch (ArithmeticException | IllegalArgumentException error) {
            return new Account(Status.UNVERIFIED, knownTotal, represented, Optional.empty(), declared);
        }
    }

    public static Optional<Release> planRelease(Pool source, Amount amount, ResourceLocation boundary,
                                                 boolean open, UnitCalibration.MassBasis basis) {
        if (source == null || amount == null || !amount.positive() || boundary == null || !open || basis == null
                || !source.basis().equals(basis.fingerprint()) || compare(amount, source.mass()) > 0) {
            return Optional.empty();
        }
        try {
            Amount remaining = source.mass().subtract(amount);
            return Optional.of(new Release(source, boundary, amount, remaining.positive()
                    ? Optional.of(new Pool(source.basis(), source.source(), remaining)) : Optional.empty()));
        } catch (ArithmeticException | IllegalArgumentException error) {
            return Optional.empty();
        }
    }

    private static int compare(Amount left, Amount right) {
        return left.numerator().multiply(right.denominator()).compareTo(right.numerator().multiply(left.denominator()));
    }
}
