package com.LedgerFlow.domain.ledgerEntry;

import com.LedgerFlow.domain.money.Money;
import com.LedgerFlow.util.Auditable;
import io.vavr.collection.Seq;
import io.vavr.control.Option;
import io.vavr.control.Validation;
import java.time.Clock;
import java.util.UUID;

public record LedgerEntry(
    UUID id,
    UUID accountId,
    TransactionType transactionType,
    Money amount,
    Option<String> description,
    Auditable audit) {
  public static Validation<Seq<LedgerEntryErrors>, LedgerEntry> create(
      UUID accountId,
      TransactionType transactionType,
      Money amount,
      Clock clock,
      String description) {
    return Validation.combine(
            validateAccountId(accountId), validateTransactionTypeExists(transactionType))
        .ap((accId, tranT) ->
            new LedgerEntry(
                UUID.randomUUID(),
                accId,
                tranT,
                amount,
                Option.some(description),
                Auditable.createdNow(clock)));
  }

  static Validation<LedgerEntryErrors, UUID> validateAccountId(UUID id) {
    return id == null
        ? Validation.invalid(new LedgerEntryErrors.MissingAccountId())
        : Validation.valid(id);
  }

  static Validation<LedgerEntryErrors, TransactionType> validateTransactionTypeExists(
      TransactionType T) {
    return T == null
        ? Validation.invalid(new LedgerEntryErrors.MissingTransactionType())
        : Validation.valid(T);
  }
}
