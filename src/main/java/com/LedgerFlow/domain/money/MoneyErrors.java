package com.LedgerFlow.domain.money;

import com.LedgerFlow.util.NamedLogger;
import java.math.BigDecimal;

public interface MoneyErrors {
  record MissingAmount() implements MoneyErrors {}

  record NegativeAmount(BigDecimal amount) implements MoneyErrors {}

  record MissingCurrency() implements MoneyErrors {}

  record CurrencyMismatch(String Expected, String Actual) implements MoneyErrors, NamedLogger {
    public CurrencyMismatch {
      log().warn("Currency mismatch expected: {} actual: {}", Expected, Actual);
    }
  }

  record ArithmeticError() implements MoneyErrors {}
}
