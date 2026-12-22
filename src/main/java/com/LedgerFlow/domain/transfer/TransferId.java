package com.LedgerFlow.domain.transfer;

import io.vavr.control.Validation;
import java.util.Objects;
import java.util.UUID;

public final class TransferId {
  private final UUID value;

  private TransferId(UUID value) {
    this.value = value;
  }

  public static TransferId generate() {
    return new TransferId(UUID.randomUUID());
  }

  public static Validation<TransferErrors, TransferId> of(UUID value) {
    return value == null
        ? Validation.invalid(new TransferErrors.MissingTransferId())
        : Validation.valid(new TransferId(value));
  }

  public UUID value() {
    return value;
  }

  @Override
  public boolean equals(Object other) {
    return this == other || other instanceof TransferId id && value.equals(id.value);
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
