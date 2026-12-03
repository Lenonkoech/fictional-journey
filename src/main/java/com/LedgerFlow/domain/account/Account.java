package com.LedgerFlow.domain.account;

import com.LedgerFlow.util.Auditable;
import io.vavr.collection.Seq;
import io.vavr.control.Validation;
import java.time.Clock;
import java.util.Currency;
import java.util.UUID;

public record Account(
    UUID id, String name, Currency currency, AccountStatus status, Auditable audit) {
  public static Validation<Seq<AccountErrors>, Account> create(
      String name, Currency currency, Clock clock) {
    return Validation.combine(validateNameAccount(name), validateCurrency(currency))
        .ap((n, c) ->
            new Account(
                UUID.randomUUID(), n, c, AccountStatus.ACTIVE, Auditable.createdNow(clock)));
  }

  static Validation<AccountErrors, String> validateNameAccount(String name) {
    if (name == null || name.isBlank()) return Validation.invalid(new AccountErrors.BlankName());
    String trimmed = name.strip();
    return trimmed.length() > 100
        ? Validation.invalid(new AccountErrors.NameTooLong(trimmed))
        : Validation.valid(trimmed);
  }

  static Validation<AccountErrors, Currency> validateCurrency(Currency currency) {
    return currency == null
        ? Validation.invalid(new AccountErrors.MissingCurrency())
        : Validation.valid(currency);
  }
}
