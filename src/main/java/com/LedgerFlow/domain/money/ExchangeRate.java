package com.LedgerFlow.domain.money;

import java.math.BigDecimal;
import java.util.Currency;

public record ExchangeRate(Currency baseCurrency, Currency targetCurrency, BigDecimal rate) {}
