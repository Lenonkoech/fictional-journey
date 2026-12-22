package com.LedgerFlow.domain.account;

import com.LedgerFlow.domain.money.Money;
import com.LedgerFlow.domain.money.MoneyErrors;
import com.LedgerFlow.util.Auditable;
import io.vavr.collection.Seq;
import io.vavr.control.Either;
import io.vavr.control.Validation;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.Currency;

public record Account(
    AccountId id,
    String name,
    AccountType type,
    Currency currency,
    Money balance,
    AccountStatus status,
    OverdraftPolicy overdraftPolicy,
    Auditable audit) {

  public static Validation<Seq<AccountErrors>, Account> create(
      String name, Currency currency, Clock clock) {
    return create(name, AccountType.CHECKING, currency, OverdraftPolicy.none(), clock);
  }

  public static Validation<Seq<AccountErrors>, Account> create(
      String name, AccountType type, Currency currency, Clock clock) {
    return create(name, type, currency, OverdraftPolicy.none(), clock);
  }

  public static Validation<Seq<AccountErrors>, Account> create(
      String name,
      AccountType type,
      Currency currency,
      OverdraftPolicy overdraftPolicy,
      Clock clock) {
    return Validation.combine(
            validateNameAccount(name),
            validateAccountType(type),
            validateCurrency(currency),
            validateOverdraftPolicy(overdraftPolicy),
            validateClock(clock))
        .ap(
            (validatedName,
                validatedType,
                validatedCurrency,
                validatedOverdraftPolicy,
                validatedClock) ->
                new Account(
                    AccountId.generate(),
                    validatedName,
                    validatedType,
                    validatedCurrency,
                    Money.create(validatedCurrency, BigDecimal.ZERO).get(),
                    AccountStatus.ACTIVE,
                    validatedOverdraftPolicy,
                    Auditable.createdNow(validatedClock)));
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

  static Validation<AccountErrors, AccountType> validateAccountType(AccountType type) {
    return type == null
        ? Validation.invalid(new AccountErrors.MissingAccountType())
        : Validation.valid(type);
  }

  static Validation<AccountErrors, OverdraftPolicy> validateOverdraftPolicy(
      OverdraftPolicy overdraftPolicy) {
    return overdraftPolicy == null
        ? Validation.invalid(new AccountErrors.MissingOverdraftPolicy())
        : Validation.valid(overdraftPolicy);
  }

  static Validation<AccountErrors, Clock> validateClock(Clock clock) {
    return clock == null
        ? Validation.invalid(new AccountErrors.MissingClock())
        : Validation.valid(clock);
  }

  public boolean isActive() {
    return status == AccountStatus.ACTIVE;
  }

  public Either<AccountErrors, Account> deposit(Money amount, Clock clock) {
    return requireActive()
        .flatMap(ignored -> validateOperationAmount(amount))
        .flatMap(validAmount -> validateOperationClock(clock).map(ignored -> validAmount))
        .flatMap(ignored -> balance.add(amount).mapLeft(Account::mapMoneyError))
        .map(updatedBalance -> copy(updatedBalance, status, audit.touched(clock)));
  }

  public Either<AccountErrors, Account> withdraw(Money amount, Clock clock) {
    return requireActive()
        .flatMap(ignored -> validateOperationAmount(amount))
        .flatMap(validAmount -> validateOperationClock(clock).map(ignored -> validAmount))
        .flatMap(ignored -> balance.subtract(amount).mapLeft(Account::mapMoneyError))
        .flatMap(updatedBalance -> {
          if (overdraftPolicy.permits(updatedBalance)) {
            return Either.right(copy(updatedBalance, status, audit.touched(clock)));
          }

          AccountErrors error =
              overdraftPolicy.limit().signum() == 0
                  ? new AccountErrors.InsufficientFunds(balance, amount)
                  : new AccountErrors.OverdraftLimitExceeded(
                      updatedBalance, amount, overdraftPolicy.limit());
          return Either.left(error);
        });
  }

  public Either<AccountErrors, Account> close(Clock clock) {
    return requireActive()
        .flatMap(ignored -> validateOperationClock(clock))
        .flatMap(ignored ->
            balance.isZero()
                ? Either.right(copy(balance, AccountStatus.INACTIVE, audit.touched(clock)))
                : Either.left(new AccountErrors.AccountHasBalance(balance)));
  }

  public Either<AccountErrors, Account> suspend(Clock clock) {
    return requireActive()
        .flatMap(ignored -> validateOperationClock(clock))
        .map(ignored -> copy(balance, AccountStatus.SUSPENDED, audit.touched(clock)));
  }

  public Either<AccountErrors, Account> activate(Clock clock) {
    if (status == AccountStatus.INACTIVE) {
      return Either.left(new AccountErrors.AccountNotActive(status));
    }
    if (status == AccountStatus.ACTIVE) {
      return Either.right(this);
    }
    return validateOperationClock(clock)
        .map(ignored -> copy(balance, AccountStatus.ACTIVE, audit.touched(clock)));
  }

  private Either<AccountErrors, Account> requireActive() {
    return isActive()
        ? Either.right(this)
        : Either.left(new AccountErrors.AccountNotActive(status));
  }

  private Either<AccountErrors, Money> validateOperationAmount(Money amount) {
    if (amount == null) {
      return Either.left(new AccountErrors.MissingMoney());
    }
    if (!amount.isPositive()) {
      return Either.left(new AccountErrors.AmountMustBePositive(amount.getAmount()));
    }
    return Either.right(amount);
  }

  private Either<AccountErrors, Clock> validateOperationClock(Clock clock) {
    return clock == null ? Either.left(new AccountErrors.MissingClock()) : Either.right(clock);
  }

  private Account copy(Money balance, AccountStatus status, Auditable audit) {
    return new Account(id, name, type, currency, balance, status, overdraftPolicy, audit);
  }

  private static AccountErrors mapMoneyError(MoneyErrors error) {
    if (error instanceof MoneyErrors.CurrencyMismatch mismatch) {
      return new AccountErrors.CurrencyMismatch(mismatch.Expected(), mismatch.Actual());
    }
    return new AccountErrors.MoneyOperationFailed(error);
  }
}
