package com.LedgerFlow.domain.ledger;

import io.vavr.control.Validation;
import java.util.Objects;
import java.util.UUID;

public final class LedgerId {
  private final UUID value;

  private LedgerId(UUID value) {
    this.value = value;
  }

  public static LedgerId generate() {
    return new LedgerId(UUID.randomUUID());
  }

  public static Validation<LedgerErrors, LedgerId> of(UUID value) {
    return value == null
        ? Validation.invalid(new LedgerErrors.MissingIdentifier())
        : Validation.valid(new LedgerId(value));
  }

  public UUID value() {
    return value;
  }

  @Override
  public boolean equals(Object other) {
    return this == other || other instanceof LedgerId id && value.equals(id.value);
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
