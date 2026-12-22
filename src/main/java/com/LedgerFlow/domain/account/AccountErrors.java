package com.LedgerFlow.domain.account;

import com.LedgerFlow.domain.money.Money;
import com.LedgerFlow.domain.money.MoneyErrors;
import com.LedgerFlow.util.NamedLogger;
import java.math.BigDecimal;

public interface AccountErrors {
  record MissingAccountId() implements AccountErrors {}

  record NameTooLong(String name) implements AccountErrors, NamedLogger {
    public NameTooLong {
      log().warn("Account name cannot exceed 100 chars: {}", name);
    }
  }

  record BlankName() implements AccountErrors, NamedLogger {
    public BlankName {
      log().warn("Account name cannot be blank");
    }
  }

  record MissingCurrency() implements AccountErrors {}

  record MissingAccountType() implements AccountErrors {}

  record MissingOverdraftPolicy() implements AccountErrors {}

  record MissingClock() implements AccountErrors {}

  record InvalidOverdraftLimit(BigDecimal limit) implements AccountErrors {}

  record MissingMoney() implements AccountErrors {}

  record AmountMustBePositive(BigDecimal amount) implements AccountErrors {}

  record AccountNotActive(AccountStatus status) implements AccountErrors {}

  record CurrencyMismatch(String expected, String actual) implements AccountErrors {}

  record InsufficientFunds(Money available, Money requested) implements AccountErrors {}

  record OverdraftLimitExceeded(Money balance, Money requested, BigDecimal limit)
      implements AccountErrors {}

  record AccountHasBalance(Money balance) implements AccountErrors {}

  record MoneyOperationFailed(MoneyErrors error) implements AccountErrors {}
}
