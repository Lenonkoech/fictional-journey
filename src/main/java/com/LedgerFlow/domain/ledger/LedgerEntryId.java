package com.LedgerFlow.domain.ledger;

import io.vavr.control.Validation;
import java.util.Objects;
import java.util.UUID;

public final class LedgerEntryId {
  private final UUID value;

  private LedgerEntryId(UUID value) {
    this.value = value;
  }

  public static LedgerEntryId generate() {
    return new LedgerEntryId(UUID.randomUUID());
  }

  public static Validation<LedgerErrors, LedgerEntryId> of(UUID value) {
    return value == null
        ? Validation.invalid(new LedgerErrors.MissingIdentifier())
        : Validation.valid(new LedgerEntryId(value));
  }

  public UUID value() {
    return value;
  }

  @Override
  public boolean equals(Object other) {
    return this == other || other instanceof LedgerEntryId id && value.equals(id.value);
  }

  @Override
  public int hashCode() {
    return Objects.hash(value);
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
