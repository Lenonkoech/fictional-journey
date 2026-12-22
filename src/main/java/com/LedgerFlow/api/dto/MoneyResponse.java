package com.LedgerFlow.api.dto;

import com.LedgerFlow.domain.money.Money;
import java.math.BigDecimal;

public record MoneyResponse(String currency, BigDecimal amount) {
  public static MoneyResponse from(Money money) {
    return new MoneyResponse(money.getCurrency().getCurrencyCode(), money.getAmount());
  }
}
