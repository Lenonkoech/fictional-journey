package com.LedgerFlow.domain.ledger;

import com.LedgerFlow.domain.account.AccountId;
import com.LedgerFlow.domain.money.Money;
import com.LedgerFlow.util.Auditable;
import io.vavr.collection.Seq;
import io.vavr.control.Option;
import io.vavr.control.Validation;
import java.time.Clock;

public record LedgerEntry(
    LedgerEntryId id,
    AccountId accountId,
    EntryType type,
    Money amount,
    Option<String> description,
    Auditable audit) {

  public static Validation<Seq<LedgerErrors>, LedgerEntry> create(
      AccountId accountId, EntryType type, Money amount, String description, Clock clock) {
    return Validation.combine(
            validateAccountId(accountId),
            validateType(type),
            validateAmount(amount),
            validateClock(clock))
        .ap((validAccount, validType, validAmount, validClock) ->
            new LedgerEntry(
                LedgerEntryId.generate(),
                validAccount,
                validType,
                validAmount,
                Option.of(description).map(String::strip).filter(value -> !value.isBlank()),
                Auditable.createdNow(validClock)));
  }

  private static Validation<LedgerErrors, AccountId> validateAccountId(AccountId accountId) {
    return accountId == null
        ? Validation.invalid(LedgerErrors.missingAccountId())
        : Validation.valid(accountId);
  }

  private static Validation<LedgerErrors, EntryType> validateType(EntryType type) {
    return type == null
        ? Validation.invalid(LedgerErrors.missingEntryType())
        : Validation.valid(type);
  }

  private static Validation<LedgerErrors, Money> validateAmount(Money amount) {
    if (amount == null) {
      return Validation.invalid(LedgerErrors.missingAmount());
    }
    return amount.isPositive()
        ? Validation.valid(amount)
        : Validation.invalid(LedgerErrors.amountMustBePositive(amount.getAmount()));
  }

  private static Validation<LedgerErrors, Clock> validateClock(Clock clock) {
    return clock == null
        ? Validation.invalid(LedgerErrors.missingClock())
        : Validation.valid(clock);
  }
}
