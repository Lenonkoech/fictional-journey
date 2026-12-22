package com.LedgerFlow.domain.account;

import io.vavr.control.Validation;
import java.util.Objects;
import java.util.UUID;

public final class AccountId {
  private final UUID value;

  private AccountId(UUID value) {
    this.value = value;
  }

  public UUID value() {
    return value;
  }

  public static AccountId generate() {
    return new AccountId(UUID.randomUUID());
  }

  public static Validation<AccountErrors, AccountId> create(UUID value) {
    return value == null
        ? Validation.invalid(new AccountErrors.MissingAccountId())
        : Validation.valid(new AccountId(value));
  }

  @Override
  public boolean equals(Object other) {
    return this == other || other instanceof AccountId accountId && value.equals(accountId.value);
  }

  @Override
  public int hashCode() {
    return Objects.hash(value);
  }
}
