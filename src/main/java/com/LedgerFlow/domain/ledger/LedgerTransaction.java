package com.LedgerFlow.domain.ledger;

import com.LedgerFlow.util.Auditable;
import io.vavr.collection.List;
import io.vavr.control.Either;
import io.vavr.control.Option;
import io.vavr.control.Validation;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.Currency;

public record LedgerTransaction(
    LedgerId id,
    String reference,
    List<LedgerEntry> entries,
    LedgerStatus status,
    Option<LedgerId> reversalOf,
    Auditable audit) {

  public static Validation<LedgerErrors, LedgerTransaction> create(
      String reference, List<LedgerEntry> entries, Clock clock) {
    if (reference == null || reference.isBlank()) {
      return Validation.invalid(LedgerErrors.missingReference());
    }
    if (clock == null) {
      return Validation.invalid(LedgerErrors.missingClock());
    }
    if (entries == null || entries.isEmpty()) {
      return Validation.invalid(LedgerErrors.noEntries());
    }
    return Validation.valid(
        new LedgerTransaction(
            LedgerId.generate(),
            reference.strip(),
            entries,
            LedgerStatus.DRAFT,
            Option.none(),
            Auditable.createdNow(clock)));
  }

  public Either<LedgerErrors, LedgerTransaction> post(Clock clock) {
    if (status != LedgerStatus.DRAFT) {
      return Either.left(LedgerErrors.invalidPostingState(status));
    }
    if (clock == null) {
      return Either.left(LedgerErrors.missingClock());
    }
    if (entries.size() < 2) {
      return Either.left(LedgerErrors.tooFewEntries());
    }
    Currency currency = entries.head().amount().getCurrency();
    if (!entries.forAll(entry -> entry.amount().getCurrency().equals(currency))) {
      return Either.left(LedgerErrors.mixedCurrencies());
    }
    BigDecimal debits =
        entries
            .filter(entry -> entry.type() == EntryType.DEBIT)
            .map(entry -> entry.amount().getAmount())
            .foldLeft(BigDecimal.ZERO, BigDecimal::add);
    BigDecimal credits =
        entries
            .filter(entry -> entry.type() == EntryType.CREDIT)
            .map(entry -> entry.amount().getAmount())
            .foldLeft(BigDecimal.ZERO, BigDecimal::add);
    if (debits.compareTo(credits) != 0) {
      return Either.left(LedgerErrors.unbalanced());
    }
    return Either.right(
        new LedgerTransaction(
            id, reference, entries, LedgerStatus.POSTED, reversalOf, audit.touched(clock)));
  }

  public Either<LedgerErrors, Reversal> reverse(Clock clock) {
    if (status != LedgerStatus.POSTED) {
      return Either.left(LedgerErrors.notPosted(status));
    }
    if (clock == null) {
      return Either.left(LedgerErrors.missingClock());
    }
    List<LedgerEntry> reversed =
        entries.map(entry ->
            new LedgerEntry(
                LedgerEntryId.generate(),
                entry.accountId(),
                entry.type().opposite(),
                entry.amount(),
                entry.description(),
                Auditable.createdNow(clock)));
    LedgerTransaction reversal =
        new LedgerTransaction(
            LedgerId.generate(),
            reference + "-reversal",
            reversed,
            LedgerStatus.POSTED,
            Option.some(id),
            Auditable.createdNow(clock));
    LedgerTransaction updated =
        new LedgerTransaction(
            id, reference, entries, LedgerStatus.REVERSED, reversalOf, audit.touched(clock));
    return Either.right(new Reversal(updated, reversal));
  }

  public record Reversal(LedgerTransaction original, LedgerTransaction reversal) {}
}
